package gg.fotia.cosmetic.storage;

import gg.fotia.cosmetic.config.NetworkSettings;

/** 默认组沿用旧表；其他组使用独立表，包含等级奖励与玩家索引。 */
record ProfileTables(String prefix) {
    static ProfileTables forGroup(String group) {
        new NetworkSettings(group, 20, 100, 5);
        return new ProfileTables(group.equals("default") ? "fc_" : "fc_g_" + group + "_");
    }

    String name(String suffix) { return prefix + suffix; }
}
