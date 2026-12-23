package gg.fotia.cosmetic.config;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;

public record PluginSettings(
        String serverId,
        String defaultLocale,
        Database database,
        Profile profile,
        Render render,
        Gui gui,
        NetworkSettings network
) {
    public PluginSettings(String serverId, String defaultLocale, Database database, Profile profile, Render render, Gui gui) {
        this(serverId, defaultLocale, database, profile, render, gui, NetworkSettings.defaults());
    }

    public PluginSettings {
        Objects.requireNonNull(network, "network");
        requireText(serverId, "server-id");
        requireText(defaultLocale, "default-locale");
        Objects.requireNonNull(database, "database");
        Objects.requireNonNull(profile, "profile");
        Objects.requireNonNull(render, "render");
        Objects.requireNonNull(gui, "gui");
    }

    public static PluginSettings load(JavaPlugin plugin) {
        plugin.reloadConfig();
        FileConfiguration config = plugin.getConfig();
        int configVersion = config.getInt("config-version", 1);
        if (configVersion != 1) {
            throw new IllegalArgumentException("不支持的 config-version：" + configVersion + "，当前仅支持 1");
        }
        Path dataFolder = plugin.getDataFolder().toPath().toAbsolutePath().normalize();

        String serverId = config.getString("server-id", "default").trim();
        String defaultLocale = normalizeLocale(config.getString("default-locale", "zh_cn"));
        DatabaseType databaseType = enumValue(
                DatabaseType.class,
                config.getString("database.type", "SQLITE"),
                "database.type"
        );

        String sqliteName = config.getString("database.sqlite.file", "data.db");
        Path sqliteFile = dataFolder.resolve(sqliteName).normalize();
        if (!sqliteFile.startsWith(dataFolder)) {
            throw new IllegalArgumentException("database.sqlite.file 必须位于插件数据目录内");
        }

        Pool pool = new Pool(
                positive(config.getInt("database.pool.maximum-size", 6), "database.pool.maximum-size"),
                nonNegative(config.getInt("database.pool.minimum-idle", 1), "database.pool.minimum-idle"),
                Duration.ofMillis(positive(
                        config.getLong("database.pool.connection-timeout-ms", 10_000L),
                        "database.pool.connection-timeout-ms"
                ))
        );
        if (pool.minimumIdle() > pool.maximumSize()) {
            throw new IllegalArgumentException("database.pool.minimum-idle 不能大于 maximum-size");
        }

        Database database = new Database(
                databaseType,
                sqliteFile,
                new Mysql(
                        config.getString("database.mysql.host", "127.0.0.1"),
                        positive(config.getInt("database.mysql.port", 3306), "database.mysql.port"),
                        config.getString("database.mysql.database", "minecraft"),
                        config.getString("database.mysql.username", "root"),
                        config.getString("database.mysql.password", ""),
                        config.getBoolean("database.mysql.use-ssl", false)
                ),
                pool
        );

        Profile profile = new Profile(
                Duration.ofSeconds(positive(
                        config.getLong("profile.load-timeout-seconds", 10L),
                        "profile.load-timeout-seconds"
                )),
                Duration.ofSeconds(nonNegative(
                        config.getLong("profile.autosave-seconds", 120L),
                        "profile.autosave-seconds"
                )),
                Duration.ofSeconds(positive(
                        config.getLong("profile.expiration-check-seconds", 30L),
                        "profile.expiration-check-seconds"
                )),
                positive(config.getInt("profile.autosave-batch-size", 20), "profile.autosave-batch-size"),
                config.getInt("profile.load-retries", 3)
        );

        if (config.contains("render.back-rotation-interpolation-ticks", true)) {
            plugin.getLogger().warning("背饰已使用原版盔甲架转向，可移除 render.back-rotation-interpolation-ticks。");
        }
        Render render = new Render(
                positive(config.getDouble("render.view-distance", 64.0D), "render.view-distance"),
                positive(config.getInt("render.accessory-update-ticks", 2), "render.accessory-update-ticks"),
                config.getBoolean("render.respect-player-visibility", true),
                config.getBoolean("render.actual-equipment.re-equip-after-death", true),
                config.getBoolean("render.actual-equipment.restore-on-quit", true),
                BackpackSettings.load(config),
                config.getInt("render.balloon.wearer-compensation-ticks", 3)
        );

        Gui gui = new Gui(nonNegative(
                config.getLong("gui.click-cooldown-ms", 150L),
                "gui.click-cooldown-ms"
        ));

        return new PluginSettings(
                serverId,
                defaultLocale,
                database,
                profile,
                render,
                gui,
                NetworkSettings.load(config)
        );
    }

    public static String normalizeLocale(String locale) {
        return requireText(locale, "locale").trim().replace('-', '_').toLowerCase(Locale.ROOT);
    }

    private static <E extends Enum<E>> E enumValue(Class<E> type, String raw, String path) {
        try {
            return Enum.valueOf(type, requireText(raw, path).trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(path + " 的值无效：" + raw, exception);
        }
    }

    private static int positive(int value, String path) {
        if (value <= 0) {
            throw new IllegalArgumentException(path + " 必须大于 0");
        }
        return value;
    }

    private static long positive(long value, String path) {
        if (value <= 0L) {
            throw new IllegalArgumentException(path + " 必须大于 0");
        }
        return value;
    }

    private static double positive(double value, String path) {
        if (!Double.isFinite(value) || value <= 0.0D) {
            throw new IllegalArgumentException(path + " 必须是大于 0 的有限数值");
        }
        return value;
    }

    private static int nonNegative(int value, String path) {
        if (value < 0) {
            throw new IllegalArgumentException(path + " 不能小于 0");
        }
        return value;
    }

    private static long nonNegative(long value, String path) {
        if (value < 0L) {
            throw new IllegalArgumentException(path + " 不能小于 0");
        }
        return value;
    }

    private static String requireText(String value, String path) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(path + " 不能为空");
        }
        return value;
    }

    public enum DatabaseType {
        SQLITE,
        MYSQL,
        MARIADB
    }

    public record Database(DatabaseType type, Path sqliteFile, Mysql mysql, Pool pool) {
        public Database {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(sqliteFile, "sqliteFile");
            Objects.requireNonNull(mysql, "mysql");
            Objects.requireNonNull(pool, "pool");
        }
    }

    public record Mysql(
            String host,
            int port,
            String database,
            String username,
            String password,
            boolean useSsl
    ) {
        public Mysql {
            requireText(host, "database.mysql.host");
            requireText(database, "database.mysql.database");
            requireText(username, "database.mysql.username");
            Objects.requireNonNull(password, "password");
        }
    }

    public record Pool(int maximumSize, int minimumIdle, Duration connectionTimeout) {
    }

    public record Profile(
            Duration loadTimeout,
            Duration autosaveInterval,
            Duration expirationCheckInterval,
            int autosaveBatchSize,
            int loadRetries
    ) {
        public Profile {
            if (loadRetries < 0 || loadRetries > 20) {
                throw new IllegalArgumentException("profile.load-retries 必须为 0 至 20");
            }
        }
    }

    public record Render(
            double viewDistance,
            int accessoryUpdateTicks,
            boolean respectPlayerVisibility,
            boolean reEquipAfterDeath,
            boolean restoreOnQuit,
            BackpackSettings backpack,
            int balloonWearerCompensationTicks
    ) {
        public Render {
            if (balloonWearerCompensationTicks < 0 || balloonWearerCompensationTicks > 4)
                throw new IllegalArgumentException("render.balloon.wearer-compensation-ticks 必须为 0 至 4");
        }

        public Render(double viewDistance, int accessoryUpdateTicks, boolean respectPlayerVisibility,
                      boolean reEquipAfterDeath, boolean restoreOnQuit, BackpackSettings backpack) {
            this(viewDistance, accessoryUpdateTicks, respectPlayerVisibility, reEquipAfterDeath, restoreOnQuit,
                    backpack, 3);
        }

        public Render(double viewDistance, int accessoryUpdateTicks, boolean respectPlayerVisibility,
                      boolean reEquipAfterDeath, boolean restoreOnQuit) {
            this(viewDistance, accessoryUpdateTicks, respectPlayerVisibility, reEquipAfterDeath, restoreOnQuit,
                    BackpackSettings.DEFAULT);
        }
    }

    public record Gui(long clickCooldownMillis) {
    }
}
