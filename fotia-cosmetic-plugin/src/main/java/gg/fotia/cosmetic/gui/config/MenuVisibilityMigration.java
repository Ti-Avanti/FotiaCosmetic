package gg.fotia.cosmetic.gui.config;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** 升级默认筛选和未拥有图标，保留布局以及升级后的管理员设置。 */
public final class MenuVisibilityMigration {
    private MenuVisibilityMigration() {}

    public static void migrate(JavaPlugin plugin) {
        for (String resource : java.util.List.of("menus/main.yml", "menus/weapons.yml", "menus/legendary.yml")) {
            Path path = plugin.getDataFolder().toPath().resolve(resource);
            try {
                var current = new YamlConfiguration();
                current.load(path.toFile());
                if (resource.endsWith("legendary.yml")) {
                    if (!current.contains("show-locked")) continue;
                    Path backup = path.resolveSibling("legendary.yml.before-all-skins.bak");
                    if (!Files.exists(backup)) Files.copy(path, backup);
                    current.set("show-locked", null);
                } else {
                    var stream = plugin.getResource(resource);
                    if (stream == null) throw new IllegalStateException("缺少默认菜单 " + resource);
                    try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                        var defaults = YamlConfiguration.loadConfiguration(reader);
                        if (!merge(current, defaults)) continue;
                    }
                    Path backup = path.resolveSibling(path.getFileName() + ".before-ownership-filter.bak");
                    if (!Files.exists(backup)) Files.copy(path, backup);
                }
                Files.writeString(path, current.saveToString(), StandardCharsets.UTF_8);
            } catch (Exception error) {
                throw new IllegalStateException("菜单显示配置升级失败：" + resource, error);
            }
        }
    }

    static boolean merge(YamlConfiguration current, YamlConfiguration defaults) {
        boolean newFilter = !current.contains("default-owned-only");
        boolean changed = false;
        if (newFilter || !current.contains("show-unowned")) {
            // 旧版以隐藏未拥有实现“只看自己的”；升级为默认已拥有，同时允许主动浏览全部。
            current.set("show-unowned", defaults.getBoolean("show-unowned", true));
            current.setComments("show-unowned", defaults.getComments("show-unowned"));
            changed = true;
        }
        if (newFilter) {
            current.set("default-owned-only", defaults.getBoolean("default-owned-only", true));
            current.setComments("default-owned-only", defaults.getComments("default-owned-only"));
            String locked = "cosmetic-states.locked";
            String icon = current.getString(locked + ".material", current.getString(locked + ".id", ""));
            if (icon.equalsIgnoreCase("BARRIER")
                    && current.getString(locked + ".source", "VANILLA").equalsIgnoreCase("VANILLA")
                    && !current.contains(locked + ".item-model") && !current.contains(locked + ".custom-model-data")) {
                current.set(locked + ".replace-icon", false);
                current.set(locked + ".id", null);
                current.set(locked + ".material", null);
                current.setComments(locked + ".replace-icon", defaults.getComments(locked + ".replace-icon"));
            }
            changed = true;
        }
        return changed;
    }
}
