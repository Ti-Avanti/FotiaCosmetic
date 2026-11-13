package gg.fotia.cosmetic.gui.config;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;

/** 旧筛选页改为原按钮的点击配置，保留入口外观、自定义提示与现有集成选项。 */
final class FilterMenuMigration {
    private FilterMenuMigration() { }

    static void migrate(Path file, YamlConfiguration yaml, YamlConfiguration defaults) throws java.io.IOException {
        boolean changed = false;
        for (String key : List.of("click-actions", "hint-key")) if (!yaml.contains(key)) {
            if (defaults.isConfigurationSection(key)) yaml.createSection(key, defaults.getConfigurationSection(key).getValues(false));
            else yaml.set(key, defaults.get(key));
            changed = true;
        }
        for (String key : List.of("title-key", "layout", "roles", "ownership", "rarity", "back", "reset", "apply", "previous", "next", "filler")) {
            if (yaml.contains(key)) { yaml.set(key, null); changed = true; }
        }
        var lore = yaml.getStringList("entry.lore-keys");
        if (lore.removeIf("filter-menu.hint"::equals)) { yaml.set("entry.lore-keys", lore); changed = true; }
        if (!changed) return;
        Path backup = file.resolveSibling(file.getFileName() + ".before-inline-filter.bak");
        if (!Files.exists(backup)) Files.copy(file, backup);
        Files.writeString(file, yaml.saveToString(), StandardCharsets.UTF_8);
    }
}
