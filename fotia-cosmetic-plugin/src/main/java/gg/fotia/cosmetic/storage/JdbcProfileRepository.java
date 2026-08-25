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
import java.sql.Types;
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
    private volatile HikariDataSource dataSource;
    private volatile CompletableFuture<Void> initialization;

    public JdbcProfileRepository(Plugin plugin, PluginSettings.Database settings) {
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
        Objects.requireNonNull(profile, "profile");
        return playerOperations.submit(profile.playerId(), () -> afterInitialization(() -> {
                saveBlocking(profile);
                return null;
            })
        );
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

    private ProfileData loadBlocking(UUID playerId) {
        Map<String, Long> ownershipExpirations = new HashMap<>();
        EnumMap<CosmeticSlot, String> equipped = new EnumMap<>(CosmeticSlot.class);
        EnumMap<WeaponType, String> weapons = new EnumMap<>(WeaponType.class);
        String uuid = playerId.toString();

        try (Connection connection = requireDataSource().getConnection()) {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT cosmetic_id, expires_at FROM fc_owned_cosmetics WHERE player_uuid = ?"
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
                    "SELECT target_key, cosmetic_id FROM fc_selected_cosmetics WHERE player_uuid = ?"
            )) {
                statement.setString(1, uuid);
                try (ResultSet result = statement.executeQuery()) {
                    while (result.next()) {
                        readSelection(
                                result.getString("target_key"),
                                result.getString("cosmetic_id"),
                                equipped,
                                weapons
                        );
                    }
                }
            }
        } catch (SQLException exception) {
            throw databaseFailure("读取玩家资料", exception);
        }
        return new ProfileData(playerId, ownershipExpirations, equipped, weapons);
    }

    private void saveBlocking(ProfileData profile) {
        String uuid = profile.playerId().toString();
        try (Connection connection = requireDataSource().getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                upsertPlayer(connection, uuid);
                deletePlayerRows(connection, uuid);
                insertOwned(connection, uuid, profile);
                insertSelections(connection, uuid, profile);
                connection.commit();
            } catch (SQLException exception) {
                rollback(connection, exception);
                throw exception;
            } finally {
                connection.setAutoCommit(originalAutoCommit);
            }
        } catch (SQLException exception) {
            throw databaseFailure("保存玩家资料", exception);
        }
    }

    private void deletePlayerRows(Connection connection, String uuid) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM fc_owned_cosmetics WHERE player_uuid = ?"
        )) {
            statement.setString(1, uuid);
            statement.executeUpdate();
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM fc_selected_cosmetics WHERE player_uuid = ?"
        )) {
            statement.setString(1, uuid);
            statement.executeUpdate();
        }
    }

    private void insertOwned(Connection connection, String uuid, ProfileData profile) throws SQLException {
        if (profile.ownedCosmetics().isEmpty()) {
            return;
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO fc_owned_cosmetics(player_uuid, cosmetic_id, granted_at, expires_at) VALUES (?, ?, ?, ?)"
        )) {
            long now = Instant.now().toEpochMilli();
            for (String cosmeticId : profile.ownedCosmetics()) {
                statement.setString(1, uuid);
                statement.setString(2, cosmeticId);
                statement.setLong(3, now);
                long expiresAt = profile.ownershipExpirations().getOrDefault(cosmeticId, 0L);
                if (expiresAt == 0L) {
                    statement.setNull(4, Types.BIGINT);
                } else {
                    statement.setLong(4, expiresAt);
                }
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private void upsertPlayer(Connection connection, String uuid) throws SQLException {
        long now = Instant.now().toEpochMilli();
        try (PreparedStatement update = connection.prepareStatement(
                "UPDATE fc_players SET last_seen = ? WHERE player_uuid = ?"
        )) {
            update.setLong(1, now);
            update.setString(2, uuid);
            if (update.executeUpdate() > 0) {
                return;
            }
        }
        try (PreparedStatement exists = connection.prepareStatement(
                "SELECT player_uuid FROM fc_players WHERE player_uuid = ?"
        )) {
            exists.setString(1, uuid);
            try (ResultSet result = exists.executeQuery()) {
                if (result.next()) {
                    return;
                }
            }
        }
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO fc_players(player_uuid, last_seen) VALUES (?, ?)"
        )) {
            insert.setString(1, uuid);
            insert.setLong(2, now);
            insert.executeUpdate();
        }
    }

    private Set<UUID> knownPlayerIdsBlocking() {
        Set<UUID> players = new HashSet<>();
        try (Connection connection = requireDataSource().getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT player_uuid FROM fc_players");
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

    private void insertSelections(Connection connection, String uuid, ProfileData profile) throws SQLException {
        if (profile.equippedCosmetics().isEmpty() && profile.selectedWeaponSkins().isEmpty()) {
            return;
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO fc_selected_cosmetics(player_uuid, target_key, cosmetic_id) VALUES (?, ?, ?)"
        )) {
            for (var entry : profile.equippedCosmetics().entrySet()) {
                addSelection(statement, uuid, "slot:" + entry.getKey().name().toLowerCase(Locale.ROOT), entry.getValue());
            }
            for (var entry : profile.selectedWeaponSkins().entrySet()) {
                addSelection(statement, uuid, "weapon:" + entry.getKey().name().toLowerCase(Locale.ROOT), entry.getValue());
            }
            statement.executeBatch();
        }
    }

    private void addSelection(PreparedStatement statement, String uuid, String target, String cosmeticId)
            throws SQLException {
        statement.setString(1, uuid);
        statement.setString(2, target);
        statement.setString(3, cosmeticId);
        statement.addBatch();
    }

    private void readSelection(
            String target,
            String cosmeticId,
            EnumMap<CosmeticSlot, String> equipped,
            EnumMap<WeaponType, String> weapons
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
                weapons.put(WeaponType.valueOf(parts[1].toUpperCase(Locale.ROOT)), cosmeticId);
            } else {
                plugin.getLogger().warning("忽略数据库中的未知 target_key：" + target);
            }
        } catch (IllegalArgumentException exception) {
            plugin.getLogger().warning("忽略数据库中当前版本不支持的 target_key：" + target);
        }
    }

    private void migrate(HikariDataSource source) {
        try {
            new DatabaseSchemaMigrator().migrate(source);
        } catch (SQLException exception) {
            throw databaseFailure("初始化数据库结构", exception);
        }
    }

    private HikariConfig createHikariConfig() {
        HikariConfig config = new HikariConfig();
        config.setPoolName("FotiaCosmetic-Database");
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

    private void rollback(Connection connection, SQLException cause) {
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
