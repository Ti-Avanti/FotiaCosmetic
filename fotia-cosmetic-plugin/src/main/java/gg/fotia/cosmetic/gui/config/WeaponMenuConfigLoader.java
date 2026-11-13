package gg.fotia.cosmetic.gui.config;

import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.item.ItemSourceRegistry;
import java.io.File;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

public final class WeaponMenuConfigLoader {
    private final File file;
    private final MenuTemplateParser templates;
    public WeaponMenuConfigLoader(File file, ItemSourceRegistry sources) {
        this.file = file;
        templates = new MenuTemplateParser(sources);
    }
    public WeaponMenuConfig load() {
        var yaml = new YamlConfiguration();
        try { yaml.load(file); }
        catch (Exception error) { throw new IllegalArgumentException(file + " 无法读取", error); }
        var tabs = new EnumMap<WeaponType, WeaponMenuConfig.WeaponTab>(WeaponType.class);
        var root = require(yaml, "weapon-types");
        for (String key : root.getKeys(false)) {
            WeaponType type = WeaponType.valueOf(key.toUpperCase(Locale.ROOT));
            var section = require(root, key);
            if (!section.getBoolean("enabled", true)) continue;
            tabs.put(type, new WeaponMenuConfig.WeaponTab(type,
                    templates.parse(require(section, "selected"), true),
                    templates.parse(require(section, "unselected"), true)));
        }
        if (tabs.isEmpty()) throw new IllegalArgumentException(file + "#weapon-types 至少启用一个分类");
        var states = new LinkedHashMap<String, MenuItemTemplate>();
        var stateRoot = require(yaml, "cosmetic-states");
        for (String key : stateRoot.getKeys(false)) states.put(key, templates.parse(require(stateRoot, key), false));
        if (!states.keySet().containsAll(Set.of("available", "equipped", "locked", "hidden")))
            throw new IllegalArgumentException(file + "#cosmetic-states 缺少状态");
        return new WeaponMenuConfig(tabs, states, yaml.getBoolean("show-unowned", true),
                yaml.getBoolean("default-owned-only", true));
    }
    private ConfigurationSection require(ConfigurationSection parent, String key) {
        var result = parent.getConfigurationSection(key);
        if (result == null) throw new IllegalArgumentException(file + "#" + parent.getCurrentPath() + "." + key + " 必须是对象");
        return result;
    }
}
