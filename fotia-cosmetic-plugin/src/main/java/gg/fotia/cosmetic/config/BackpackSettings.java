package gg.fotia.cosmetic.config;

import org.bukkit.configuration.ConfigurationSection;

public record BackpackSettings(int refreshTicks, boolean forceRidingPacket, boolean preventDarkness,
                               boolean interceptPassengerPackets) {
    public static final BackpackSettings DEFAULT = new BackpackSettings(20, true, true, false);

    static BackpackSettings load(ConfigurationSection config) {
        int refresh = config.getInt("render.backpack.refresh-ticks", DEFAULT.refreshTicks);
        if (refresh != -1 && refresh < 1) {
            throw new IllegalArgumentException("render.backpack.refresh-ticks 必须为正整数，或用 -1 关闭定期同步");
        }
        return new BackpackSettings(refresh,
                config.getBoolean("render.backpack.force-riding-packet", DEFAULT.forceRidingPacket),
                config.getBoolean("render.backpack.prevent-darkness", DEFAULT.preventDarkness),
                config.getBoolean("render.backpack.intercept-passenger-packets", DEFAULT.interceptPassengerPackets));
    }
}
