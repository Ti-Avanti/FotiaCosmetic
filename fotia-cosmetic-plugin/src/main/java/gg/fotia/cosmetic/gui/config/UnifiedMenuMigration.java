package gg.fotia.cosmetic.gui.config;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** 一次性升级布局，先备份，保留分类图标、状态模板、语言键和管理员选择的引擎。 */
public final class UnifiedMenuMigration {
    private UnifiedMenuMigration() {}
    public static void migrate(JavaPlugin plugin) {
        try {
            Path mainPath = plugin.getDataFolder().toPath().resolve("menus/main.yml");
            var main = new YamlConfiguration(); main.load(mainPath.toFile());
            if (main.getInt("menu-version", 1) < 2) {
                var stream = plugin.getResource("menus/main.yml");
                if (stream == null) throw new IllegalStateException("缺少默认主菜单");
                YamlConfiguration upgraded;
                try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                    upgraded = YamlConfiguration.loadConfiguration(reader);
                }
                for (String key : List.of("title-key", "categories", "weapon-menu", "cosmetic-states", "filler.item", "ui-engine", "futureui"))
                    if (main.contains(key)) upgraded.set(key, main.get(key));
                if (main.isConfigurationSection("categories.weapons")) {
                    upgraded.set("weapon-menu.item", main.get("categories.weapons.unselected"));
                    upgraded.set("categories.weapons", null);
                }
                var categories = upgraded.getConfigurationSection("categories");
                if (categories != null) for (String id : categories.getKeys(false)) upgraded.set("categories." + id + ".slot", null);
                for (String key : List.of("previous", "next", "unequip", "close")) {
                    if (main.contains("controls." + key)) upgraded.set("controls." + key, main.get("controls." + key));
                    upgraded.set("controls." + key + ".slot", null);
                }
                if (List.of("fotiacosmetic/main", "fotiacosmetic/weapons").contains(upgraded.getString("futureui.menu", "")))
                    upgraded.set("futureui.menu", "fotiacosmetic/wardrobe");
                if (List.of("fotiacosmetic/main_compact", "fotiacosmetic/weapons_compact").contains(upgraded.getString("futureui.compact.menu", "")))
                    upgraded.set("futureui.compact.menu", "fotiacosmetic/wardrobe_compact");
                backup(mainPath);
                Files.writeString(mainPath, upgraded.saveToString(), StandardCharsets.UTF_8);
                plugin.getLogger().info("已升级 main.yml 为两层分类菜单；原配置保存在 main.yml.before-unified.bak");
            }
            Path weaponsPath = plugin.getDataFolder().toPath().resolve("menus/weapons.yml");
            var weapons = new YamlConfiguration(); weapons.load(weaponsPath.toFile());
            if (weapons.contains("layout")) {
                backup(weaponsPath);
                for (String key : List.of("layout", "roles", "title-key", "controls", "filler", "ui-engine", "futureui")) weapons.set(key, null);
                Files.writeString(weaponsPath, weapons.saveToString(), StandardCharsets.UTF_8);
            }
        } catch (Exception error) { throw new IllegalStateException("统一菜单配置升级失败，已保留升级前备份", error); }
    }
    private static void backup(Path source) throws java.io.IOException {
        Path backup = source.resolveSibling(source.getFileName() + ".before-unified.bak");
        if (!Files.exists(backup)) Files.copy(source, backup);
    }
}
