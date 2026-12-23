package gg.fotia.cosmetic.gui.config;

import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** 仅在旧菜单中补入新装备。不覆盖服主的排序、显示设置和已禁用的条目。 */
public final class LegendaryMenuMigration {
    private LegendaryMenuMigration() {}

    public static void migrate(JavaPlugin plugin) {
        String path = "menus/legendary.yml";
        File file = new File(plugin.getDataFolder(), path);
        try (var input = plugin.getResource(path)) {
            if (input == null) throw new IllegalStateException(path);
            var current = new YamlConfiguration();
            current.load(file);
            var bundled = new YamlConfiguration();
            bundled.load(new InputStreamReader(input, StandardCharsets.UTF_8));
            boolean changed = false;
            for (String id : List.of("jiefeng", "blood_blade", "soul_lantern", "iron_vest", "mountain_cannon")) {
                String key = "weapons." + id;
                if (current.contains(key)) {
                    String model = key + ".icon.item-model";
                    String previous = switch (id) {
                        case "jiefeng" -> "fotia:huilan";
                        case "blood_blade" -> "fotia:life_debt_unbound";
                        case "soul_lantern" -> "fotia:soul_lantern";
                        case "iron_vest" -> "fotia:undying_heart";
                        default -> "";
                    };
                    if (!previous.isEmpty() && previous.equals(current.getString(model))) {
                        current.set(model, bundled.getString(model));
                        changed = true;
                    }
                    continue;
                }
                var entry = bundled.getConfigurationSection(key);
                if (entry == null) throw new IllegalStateException(key);
                current.createSection(key, entry.getValues(false));
                changed = true;
            }
            if (changed) current.save(file);
        } catch (Exception failure) {
            throw new IllegalStateException("无法更新传奇装备菜单 " + file, failure);
        }
    }
}
