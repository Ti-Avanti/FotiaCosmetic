package gg.fotia.cosmetic.gui.config;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** 为仍使用默认图标的旧配置补齐备用材质，不覆盖自定义图标或已有备用设置。 */
public final class MenuMaterialMigration {
    private MenuMaterialMigration() {
    }

    public static void migrate(JavaPlugin plugin) {
        var path = plugin.getDataFolder().toPath().resolve("menus/weapons.yml");
        try (var stream = plugin.getResource("menus/weapons.yml")) {
            if (stream == null) throw new IllegalStateException("缺少内置武器菜单配置");
            var defaults = YamlConfiguration.loadConfiguration(new InputStreamReader(stream, StandardCharsets.UTF_8));
            var current = new YamlConfiguration();
            current.load(path.toFile());
            if (!merge(current, defaults)) return;
            var backup = path.resolveSibling("weapons.yml.before-material-fallback.bak");
            if (!Files.exists(backup)) Files.copy(path, backup);
            Files.writeString(path, current.saveToString(), StandardCharsets.UTF_8);
        } catch (Exception error) {
            throw new IllegalStateException("武器菜单备用材质配置升级失败", error);
        }
    }

    static boolean merge(YamlConfiguration current, YamlConfiguration defaults) {
        boolean changed = false;
        for (String key : defaults.getKeys(true)) {
            if (!key.endsWith(".fallback-material") || current.contains(key)) continue;
            String parent = key.substring(0, key.lastIndexOf('.'));
            if (!current.getString(parent + ".source", "VANILLA").equalsIgnoreCase("VANILLA")) continue;
            String configured = current.getString(parent + ".material", current.getString(parent + ".id", ""));
            if (!configured.equalsIgnoreCase(defaults.getString(parent + ".id", ""))) continue;
            current.set(key, defaults.getString(key));
            current.setComments(key, defaults.getComments(key));
            changed = true;
        }
        return changed;
    }
}
