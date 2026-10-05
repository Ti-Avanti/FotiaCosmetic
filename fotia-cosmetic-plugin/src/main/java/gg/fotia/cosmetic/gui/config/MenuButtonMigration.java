package gg.fotia.cosmetic.gui.config;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** 仅补齐新增的按钮设置，保留管理员已有的图标、模型和状态覆盖。 */
public final class MenuButtonMigration {
    private MenuButtonMigration() {}

    public static void migrate(JavaPlugin plugin) {
        for (String file : List.of("main.yml", "legendary.yml")) {
            var path = plugin.getDataFolder().toPath().resolve("menus").resolve(file);
            try {
                var yaml = new YamlConfiguration();
                yaml.load(path.toFile());
                boolean changed = false;
                if (file.equals("main.yml")) {
                    for (String control : List.of("previous", "next", "category-previous", "category-next")) {
                        String key = "controls." + control + ".hide-when-disabled";
                        if (!yaml.contains(key)) {
                            yaml.set(key, true);
                            yaml.setComments(key, List.of("无可翻页内容时隐藏按钮；false 则显示 disabled 物品。"));
                            changed = true;
                        }
                    }
                    for (String tab : List.of("main-menu", "weapon-menu", "legendary-menu"))
                        changed |= states(yaml.getConfigurationSection(tab));
                } else {
                    var weapons = yaml.getConfigurationSection("weapons");
                    if (weapons != null) for (String id : weapons.getKeys(false))
                        changed |= states(weapons.getConfigurationSection(id));
                }
                if (!changed) continue;
                var backup = path.resolveSibling(file + ".before-button-states.bak");
                if (!Files.exists(backup)) Files.copy(path, backup);
                Files.writeString(path, yaml.saveToString(), StandardCharsets.UTF_8);
            } catch (Exception error) {
                throw new IllegalStateException("菜单按钮配置升级失败：" + file, error);
            }
        }
    }

    private static boolean states(ConfigurationSection parent) {
        if (parent == null) return false;
        boolean changed = false;
        var base = parent.getConfigurationSection("item");
        if (base == null) base = parent.getConfigurationSection("icon");
        for (String state : List.of("selected", "unselected")) {
            if (parent.contains(state)) continue;
            boolean glow = base == null ? state.equals("selected") : base.getBoolean("glow", state.equals("selected"));
            parent.createSection(state).set("glow", glow);
            parent.setComments(state, List.of("可分别覆盖 material（或 id）、item-model、name、lore、glow；未填写的字段沿用 item/icon。"));
            changed = true;
        }
        return changed;
    }
}
