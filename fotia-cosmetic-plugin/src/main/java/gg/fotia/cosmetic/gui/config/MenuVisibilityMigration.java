package gg.fotia.cosmetic.gui.config;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** 补齐普通菜单的显示开关，并移除会隐藏传奇皮肤的旧选项。 */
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
                    if (current.contains("show-unowned")) continue;
                    var stream = plugin.getResource(resource);
                    if (stream == null) throw new IllegalStateException("缺少默认菜单 " + resource);
                    try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                        var defaults = YamlConfiguration.loadConfiguration(reader);
                        current.set("show-unowned", defaults.getBoolean("show-unowned", false));
                        current.setComments("show-unowned", defaults.getComments("show-unowned"));
                    }
                }
                Files.writeString(path, current.saveToString(), StandardCharsets.UTF_8);
            } catch (Exception error) {
                throw new IllegalStateException("菜单显示配置升级失败：" + resource, error);
            }
        }
    }
}
