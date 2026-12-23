package gg.fotia.cosmetic.storage;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.config.PluginSettings;
import gg.fotia.cosmetic.util.SerialOperationQueue;
import org.bukkit.plugin.Plugin;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

public final class JdbcProfileRepository implements ProfileRepository {
    private final Plugin plugin;
    private final PluginSettings.Database settings;
    private final ExecutorService executor;
    private final AtomicBoolean closing = new AtomicBoolean();
    private final SerialOperationQueue<UUID> playerOperations = new SerialOperationQueue<>();
    private final gg.fotia.basictool.bridge.storage.SourceEntitlements levelRewards;
    private final ProfileTables tables;
    private final ProfileVersions versions;
    private final ProfileDeltaWriter deltaWriter;
    private volatile HikariDataSource dataSource;
    private volatile CompletableFuture<Void> initialization;

    public JdbcProfileRepository(Plugin plugin, PluginSettings.Database settings) {
        this(plugin, settings, "default");
    }

    public JdbcProfileRepository(Plugin plugin, PluginSettings.Database settings, String dataGroup) {
        tables = ProfileTables.forGroup(dataGroup);
        versions = new ProfileVersions(tables, settings.type() == PluginSettings.DatabaseType.SQLITE);
        deltaWriter = new ProfileDeltaWriter(tables);
        levelRewards = new gg.fotia.basictool.bridge.storage.SourceEntitlements(tables.name("level_rewards"));
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.settings = Objects.requireNonNull(settings, "settings");
        int threads = settings.type() == PluginSettings.DatabaseType.SQLITE
                ? 1
                : Math.max(2, Math.min(4, settings.pool().maximumSize()));
        this.executor = Executors.newFixedThreadPool(threads, threadFactory());
    }

    @Override
    public synchronized CompletableFuture<Void> initialize() {
        if (initialization != null) {
            return initialization;
        }
        initialization = submit(() -> {
            HikariDataSource created = new HikariDataSource(createHikariConfig());
            try {
                migrate(created);
                try (var connection = created.getConnection()) { levelRewards.initialize(connection); }
                catch (SQLException error) { throw databaseFailure("初始化等级奖励", error); }
                dataSource = created;
                return null;
            } catch (RuntimeException | Error throwable) {
                created.close();
                throw throwable;
            }
        });
        return initialization;
    }

    @Override
    public CompletableFuture<ProfileData> load(UUID playerId) {
        Objects.requireNonNull(playerId, "playerId");
        return playerOperations.submit(playerId, () -> afterInitialization(() -> loadBlocking(playerId)));
    }

    @Override
    public CompletableFuture<Void> save(ProfileData profile) {
        return saveChanges(null, profile);
    }

    @Override
    public CompletableFuture<Void> saveChanges(ProfileData before, ProfileData profile) {
        Objects.requireNonNull(profile, "profile");
        if (before != null && (!before.playerId().equals(profile.playerId()) || before.revision() != profile.revision()))
            throw new IllegalArgumentException("玩家或资料版本不匹配");
        return playerOperations.submit(profile.playerId(), () -> afterInitialization(() -> {
                saveBlocking(profile, before);
                return null;
            })
        );
    }

    @Override
    public CompletableFuture<Map<UUID, Long>> revisions(Set<UUID> players) {
        Set<UUID> copy = Set.copyOf(players);
        return afterInitialization(() -> {
            try (var connection = requireDataSource().getConnection()) { return versions.read(connection, copy); }
            catch (SQLException error) { throw databaseFailure("同步玩家资料版本", error); }
        });
    }

    @Override
    public CompletableFuture<Set<UUID>> knownPlayerIds() {
        return afterInitialization(this::knownPlayerIdsBlocking);
    }

    @Override
    public CompletableFuture<Void> close() {
        if (!closing.compareAndSet(false, true)) {
            return CompletableFuture.completedFuture(null);
        }
        CompletableFuture<Void> future;
        try {
            future = CompletableFuture.runAsync(() -> {
                HikariDataSource current = dataSource;
                if (current != null) {
                    current.close();
                }
            }, executor);
        } catch (RejectedExecutionException exception) {
            future = CompletableFuture.completedFuture(null);
        }
        return future.whenComplete((ignored, throwable) -> executor.shutdown());
    }

    @Override
    public CompletableFuture<Void> applyLevelReward(UUID player, String source, String resource, long expires, long version, boolean revoke) {
        return playerOperations.submit(player, () -> afterInitialization(() -> {
            try (var connection = requireDataSource().getConnection()) {
                versions.ensurePlayer(connection, player);
                connection.setAutoCommit(false);
                try { versions.invalidate(connection, player); levelRewards.apply(connection, player, source, resource, expires, version, revoke); connection.commit(); }
                catch (SQLException | RuntimeException error) { connection.rollback(); throw error; }
            } catch (SQLException error) { throw databaseFailure("更新等级奖励", error); }
            return null;
        }));
    }

    @Override
    public CompletableFuture<Map<String, Long>> levelRewards(UUID player) {
        return afterInitialization(() -> {
            try (var connection = requireDataSource().getConnection()) { return levelRewards.active(connection, player); }
            catch (SQLException error) { throw databaseFailure("读取等级奖励", error); }
        });
    }

    private ProfileData loadBlocking(UUID playerId) {
        Map<String, Long> ownershipExpirations = new HashMap<>();
        EnumMap<CosmeticSlot, String> equipped = new EnumMap<>(CosmeticSlot.class);
        EnumMap<WeaponType, String> weapons = new EnumMap<>(WeaponType.class);
        Map<String, String> itemWeapons = new HashMap<>();
        String uuid = playerId.toString();
        Map<String, Long> external = new HashMap<>();
        long revision;
        gg.fotia.cosmetic.api.model.ArmorTrimProfile armorTrims;
        Map<String, Long> upgrades;

        try (Connection connection = requireDataSource().getConnection()) {
            versions.ensurePlayer(connection, playerId);
            connection.setAutoCommit(false);
            revision = versions.read(connection, playerId);
            armorTrims = new ArmorTrimStore(tables).load(connection, uuid);
            upgrades = new UpgradeStore(tables).load(connection, uuid);
            external.putAll(levelRewards.active(connection, playerId));
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT cosmetic_id, expires_at FROM " + tables.name("owned_cosmetics") + " WHERE player_uuid = ?"
            )) {
                statement.setString(1, uuid);
                try (ResultSet result = statement.executeQuery()) {
                    while (result.next()) {
                        long expiresAt = result.getLong("expires_at");
                        if (result.wasNull()) {
                            expiresAt = 0L;
                        }
                        ownershipExpirations.put(result.getString("cosmetic_id"), expiresAt);
                    }
                }
            }

            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT target_key, cosmetic_id FROM " + tables.name("selected_cosmetics") + " WHERE player_uuid = ?"
            )) {
                statement.setString(1, uuid);
                try (ResultSet result = statement.executeQuery()) {
                    while (result.next()) {
                        readSelection(
                                result.getString("target_key"),
                                result.getString("cosmetic_id"),
                                equipped,
                                weapons,
                                itemWeapons
                        );
                    }
                }
            }
            connection.commit();
        } catch (SQLException exception) {
            throw databaseFailure("读取玩家资料", exception);
        }
        return new ProfileData(playerId, ownershipExpirations, equipped, weapons, itemWeapons, external, revision, armorTrims, upgrades);
    }

    private void saveBlocking(ProfileData profile, ProfileData before) {
        String uuid = profile.playerId().toString();
        try (Connection connection = requireDataSource().getConnection()) {
            versions.ensurePlayer(connection, profile.playerId());
            boolean originalAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                versions.advance(connection, profile.playerId(), profile.revision());
                deltaWriter.write(connection, profile);
                new ArmorTrimStore(tables).save(connection, uuid, profile.armorTrims());
                if (!profile.upgrades().isEmpty() && (before == null || !before.upgrades().equals(profile.upgrades()))) {
                    new UpgradeStore(tables).append(connection, uuid, before, profile.upgrades());
                }
                connection.commit();
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            } finally {
                connection.setAutoCommit(originalAutoCommit);
            }
        } catch (SQLException exception) {
            if ("40001".equals(exception.getSQLState()) || exception.getErrorCode() == 1213
                    || exception.getErrorCode() == 1205 || exception.getErrorCode() == 5)
                throw new ProfileConflictException(exception);
            throw databaseFailure("保存玩家资料", exception);
        }
    }

    private Set<UUID> knownPlayerIdsBlocking() {
        Set<UUID> players = new HashSet<>();
        try (Connection connection = requireDataSource().getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT player_uuid FROM " + tables.name("players"));
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                String raw = result.getString("player_uuid");
                try {
                    players.add(UUID.fromString(raw));
                } catch (IllegalArgumentException exception) {
                    plugin.getLogger().warning("忽略数据库中的无效玩家 UUID：" + raw);
                }
            }
            return Set.copyOf(players);
        } catch (SQLException exception) {
            throw databaseFailure("读取已知玩家列表", exception);
        }
    }

    private void readSelection(
            String target,
            String cosmeticId,
            EnumMap<CosmeticSlot, String> equipped,
            EnumMap<WeaponType, String> weapons,
            Map<String, String> itemWeapons
    ) {
        String[] parts = target.split(":", 2);
        if (parts.length != 2) {
            plugin.getLogger().warning("忽略数据库中的无效 target_key：" + target);
            return;
        }
        try {
            if (parts[0].equals("slot")) {
                equipped.put(CosmeticSlot.valueOf(parts[1].toUpperCase(Locale.ROOT)), cosmeticId);
            } else if (parts[0].equals("weapon")) {
                var parsed = gg.fotia.cosmetic.api.model.WeaponTarget.fromKey(target);
                if (parsed.itemScoped()) itemWeapons.put(parsed.key(), cosmeticId);
                else weapons.put(parsed.weaponType(), cosmeticId);
            } else {
                plugin.getLogger().warning("忽略数据库中的未知 target_key：" + target);
            }
        } catch (IllegalArgumentException exception) {
            plugin.getLogger().warning("忽略数据库中当前版本不支持的 target_key：" + target);
        }
    }

    private void migrate(HikariDataSource source) {
        try {
            new DatabaseSchemaMigrator(tables).migrate(source);
        } catch (SQLException exception) {
            throw databaseFailure("初始化数据库结构", exception);
        }
    }

    private HikariConfig createHikariConfig() {
        HikariConfig config = new HikariConfig();
        config.setPoolName("FotiaCosmetic-Database");
        if (settings.type() != PluginSettings.DatabaseType.SQLITE) config.setTransactionIsolation("TRANSACTION_REPEATABLE_READ");
        config.setConnectionTimeout(settings.pool().connectionTimeout().toMillis());
        config.setMaximumPoolSize(settings.type() == PluginSettings.DatabaseType.SQLITE
                ? 1
                : settings.pool().maximumSize());
        config.setMinimumIdle(settings.type() == PluginSettings.DatabaseType.SQLITE
                ? 0
                : settings.pool().minimumIdle());
        config.setInitializationFailTimeout(settings.pool().connectionTimeout().toMillis());

        if (settings.type() == PluginSettings.DatabaseType.SQLITE) {
            config.setDriverClassName("org.sqlite.JDBC");
            config.setJdbcUrl("jdbc:sqlite:" + settings.sqliteFile());
            config.setConnectionTestQuery("SELECT 1");
        } else if (settings.type() == PluginSettings.DatabaseType.MYSQL) {
            PluginSettings.Mysql mysql = settings.mysql();
            config.setDriverClassName("com.mysql.cj.jdbc.Driver");
            config.setJdbcUrl("jdbc:mysql://" + mysql.host() + ":" + mysql.port() + "/" + mysql.database()
                    + "?useUnicode=true&characterEncoding=utf8&useSSL=" + mysql.useSsl()
                    + "&connectionTimeZone=UTC");
            config.setUsername(mysql.username());
            config.setPassword(mysql.password());
            config.addDataSourceProperty("cachePrepStmts", "true");
            config.addDataSourceProperty("prepStmtCacheSize", "250");
            config.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        } else {
            PluginSettings.Mysql mariadb = settings.mysql();
            config.setDriverClassName("org.mariadb.jdbc.Driver");
            config.setJdbcUrl("jdbc:mariadb://" + mariadb.host() + ":" + mariadb.port() + "/" + mariadb.database()
                    + "?useUnicode=true&characterEncoding=utf8&sslMode="
                    + (mariadb.useSsl() ? "verify-full" : "disable"));
            config.setUsername(mariadb.username());
            config.setPassword(mariadb.password());
        }
        return config;
    }

    private <T> CompletableFuture<T> afterInitialization(Supplier<T> action) {
        return initialize().thenCompose(ignored -> submit(action));
    }

    private <T> CompletableFuture<T> submit(Supplier<T> action) {
        if (closing.get()) {
            return CompletableFuture.failedFuture(new IllegalStateException("数据库已关闭"));
        }
        try {
            return CompletableFuture.supplyAsync(action, executor);
        } catch (RejectedExecutionException exception) {
            return CompletableFuture.failedFuture(exception);
        }
    }

    private HikariDataSource requireDataSource() {
        HikariDataSource current = dataSource;
        if (current == null) {
            throw new IllegalStateException("数据库尚未初始化");
        }
        return current;
    }

    private CompletionException databaseFailure(String action, SQLException exception) {
        return new CompletionException(action + "失败：" + exception.getMessage(), exception);
    }

    private void rollback(Connection connection, Throwable cause) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
    }

    private ThreadFactory threadFactory() {
        AtomicInteger sequence = new AtomicInteger();
        return runnable -> {
            Thread thread = new Thread(runnable, "FotiaCosmetic-Database-" + sequence.incrementAndGet());
            thread.setDaemon(false);
            thread.setUncaughtExceptionHandler((ignored, throwable) ->
                    plugin.getLogger().severe("数据库线程发生未捕获异常：" + throwable.getMessage())
            );
            return thread;
        };
    }
}
