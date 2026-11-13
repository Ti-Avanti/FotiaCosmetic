package gg.fotia.cosmetic.config;

import org.bukkit.configuration.ConfigurationSection;

/** 数据组与异步同步参数；不依赖玩家连接的代理节点。 */
public record NetworkSettings(String dataGroup, int syncIntervalTicks, int batchSize, int conflictRetries, int retryDelayMillis) {
    public NetworkSettings(String dataGroup, int syncIntervalTicks, int batchSize, int conflictRetries) {
        this(dataGroup, syncIntervalTicks, batchSize, conflictRetries, 50);
    }
    public static NetworkSettings defaults() { return new NetworkSettings("default", 20, 100, 5); }

    public NetworkSettings {
        if (dataGroup == null || !dataGroup.matches("[a-z0-9][a-z0-9_]{0,23}"))
            throw new IllegalArgumentException("network.data-group 必须为 1 至 24 位小写字母、数字或下划线");
        if (syncIntervalTicks < 1 || batchSize < 1 || batchSize > 1000 || conflictRetries < 0 || conflictRetries > 20)
            throw new IllegalArgumentException("network 同步间隔必须大于 0，batch-size 为 1 至 1000，conflict-retries 为 0 至 20");
        if (retryDelayMillis < 1 || retryDelayMillis > 1000)
            throw new IllegalArgumentException("network.conflict-retry-delay-ms 必须为 1 至 1000");
    }

    public static NetworkSettings load(ConfigurationSection config) {
        return new NetworkSettings(config.getString("network.data-group", "default"),
                config.getInt("network.sync-interval-ticks", 20), config.getInt("network.batch-size", 100),
                config.getInt("network.conflict-retries", 5), config.getInt("network.conflict-retry-delay-ms", 50));
    }
}
