package gg.fotia.cosmetic.gui.config;

import gg.fotia.cosmetic.api.model.WeaponTarget;
import gg.fotia.cosmetic.catalog.ItemSourceType;
import gg.fotia.cosmetic.item.ItemSourceRegistry;
import java.io.File;
import java.util.LinkedHashMap;
import org.bukkit.configuration.file.YamlConfiguration;

public final class LegendaryMenuConfigLoader {
    private final File file;
    private final MenuTemplateParser templates;
    public LegendaryMenuConfigLoader(File file, ItemSourceRegistry sources) {
        this.file = file;
        templates = new MenuTemplateParser(sources);
    }
    public LegendaryMenuConfig load() {
        var yaml = new YamlConfiguration();
        try { yaml.load(file); }
        catch (Exception error) { throw new IllegalArgumentException(file + " 无法读取", error); }
        var root = yaml.getConfigurationSection("weapons");
        if (root == null) throw new IllegalArgumentException(file + "#weapons 必须是对象");
        var entries = new LinkedHashMap<String, LegendaryMenuConfig.Entry>();
        for (String id : root.getKeys(false)) {
            var section = root.getConfigurationSection(id);
            if (section == null) throw new IllegalArgumentException(file + "#weapons." + id + " 必须是对象");
            if (!section.getBoolean("enabled", true)) continue;
            var target = WeaponTarget.fromKey(section.getString("target", ""));
            if (!target.itemScoped() || !target.itemId().equals(id))
                throw new IllegalArgumentException(file + "#weapons." + id + " 必须绑定同名自定义武器 id");
            var iconSection = section.getConfigurationSection("icon");
            if (iconSection == null) throw new IllegalArgumentException(file + "#weapons." + id + ".icon 缺失");
            var icon = templates.parse(iconSection, true);
            if (icon.source() != ItemSourceType.VANILLA)
                throw new IllegalArgumentException(file + "#weapons." + id + ".icon 必须提供不依赖其他插件的 VANILLA 图标");
            var selected = templates.variant(section, "selected", "icon");
            var unselected = templates.variant(section, "unselected", "icon");
            if (selected.source() != ItemSourceType.VANILLA || unselected.source() != ItemSourceType.VANILLA)
                throw new IllegalArgumentException(file + "#weapons." + id + " 的分类状态必须使用 VANILLA 图标");
            entries.put(id, new LegendaryMenuConfig.Entry(id, target, icon, section.getBoolean("provider-icon", true), selected, unselected));
        }
        return new LegendaryMenuConfig(entries);
    }
}
