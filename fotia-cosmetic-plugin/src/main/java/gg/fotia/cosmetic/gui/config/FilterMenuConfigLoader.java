package gg.fotia.cosmetic.gui.config;

import gg.fotia.cosmetic.item.ItemSourceRegistry;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.inventory.ClickType;

public final class FilterMenuConfigLoader {
    private final File file;
    private final MenuTemplateParser parser;
    public FilterMenuConfigLoader(File file, ItemSourceRegistry sources) { this.file = file; parser = new MenuTemplateParser(sources); }

    public FilterMenuConfig load() {
        try {
            var yaml = new YamlConfiguration(); yaml.load(file);
            var defaults = new YamlConfiguration();
            try (var reader = new InputStreamReader(Objects.requireNonNull(getClass().getResourceAsStream("/menus/filters.yml")), StandardCharsets.UTF_8)) {
                defaults.load(reader);
            }
            FilterMenuMigration.migrate(file.toPath(), yaml, defaults);
            var actions = new LinkedHashMap<ClickType, FilterClickAction>();
            var clicks = section(yaml, "click-actions");
            for (String key : clicks.getKeys(false)) {
                try {
                    ClickType click = ClickType.valueOf(key.toUpperCase(Locale.ROOT).replace('-', '_'));
                    if (!Set.of(ClickType.LEFT, ClickType.RIGHT, ClickType.SHIFT_LEFT, ClickType.SHIFT_RIGHT, ClickType.MIDDLE).contains(click))
                        throw new IllegalArgumentException("仅支持鼠标左右键、Shift 组合键和中键");
                    var action = FilterClickAction.valueOf(clicks.getString(key, "").toUpperCase(Locale.ROOT));
                    if (actions.putIfAbsent(click, action) != null) throw new IllegalArgumentException("重复的点击类型");
                } catch (IllegalArgumentException invalid) {
                    throw new IllegalArgumentException("click-actions." + key + "：" + invalid.getMessage(), invalid);
                }
            }
            String hint = yaml.getString("hint-key", "");
            if (hint.isBlank()) throw new IllegalArgumentException("hint-key 不能为空");
            int pageSize = yaml.getInt("futureui.page-size", 6);
            if (pageSize < 1 || pageSize > 6) throw new IllegalArgumentException("futureui.page-size 必须为 1..6");
            return new FilterMenuConfig(actions, parser.parse(section(yaml, "entry"), false), hint, pageSize,
                    yaml.getBoolean("futureui.install-template-updates", true),
                    yaml.getBoolean("upgrades.filter", defaults.getBoolean("upgrades.filter")),
                    yaml.getBoolean("upgrades.show-hint", defaults.getBoolean("upgrades.show-hint")));
        } catch (Exception error) { throw new IllegalArgumentException(file + "：" + error.getMessage(), error); }
    }

    private ConfigurationSection section(ConfigurationSection root, String key) {
        var section = root.getConfigurationSection(key);
        if (section == null) throw new IllegalArgumentException("缺少 " + key);
        return section;
    }
}
