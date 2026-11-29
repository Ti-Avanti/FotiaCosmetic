package gg.fotia.cosmetic.gui.config;

import gg.fotia.cosmetic.item.ItemSourceRegistry;
import java.io.File;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/** 复用主菜单解析器，未覆盖的字段完整沿用主菜单，含重复按钮和状态外观。 */
public final class SetMenuConfigLoader {
    private final File file;
    private final File main;
    private final ItemSourceRegistry sources;
    public SetMenuConfigLoader(File file, File main, ItemSourceRegistry sources) {
        this.file = file; this.main = main; this.sources = sources;
    }
    public SetMenuConfig load() {
        var yaml = read(file);
        if (!yaml.getBoolean("enabled", true)) return SetMenuConfig.disabled();
        var base = read(main);
        if (base.contains("categories." + SetMenuConfig.CATEGORY_ID))
            throw new IllegalArgumentException("categories.sets 为套装入口保留，请在 menus/sets.yml 配置");
        var templates = new MenuTemplateParser(sources);
        int position = yaml.getInt("category.position", 0);
        if (position < 0) throw new IllegalArgumentException("menus/sets.yml#category.position 不能小于 0");
        return new SetMenuConfig(true, position,
                templates.parse(section(yaml, "category.selected"), true),
                templates.parse(section(yaml, "category.unselected"), true),
                templates.parse(section(yaml, "cover"), false),
                page(base, yaml.getConfigurationSection("inventory.list")),
                page(base, yaml.getConfigurationSection("inventory.detail")), TrimMenuConfig.load(yaml, templates));
    }
    private MenuConfig page(YamlConfiguration base, ConfigurationSection override) {
        var merged = new YamlConfiguration();
        merge(merged, base);
        if (override != null) merge(merged, override);
        return new MenuConfigLoader(file, sources).load(merged);
    }
    static void merge(ConfigurationSection target, ConfigurationSection source) {
        for (String key : source.getKeys(false)) {
            if (source.isConfigurationSection(key)) {
                var nested = target.getConfigurationSection(key);
                if (nested == null) nested = target.createSection(key);
                merge(nested, source.getConfigurationSection(key));
            } else target.set(key, source.get(key));
        }
    }
    private ConfigurationSection section(ConfigurationSection parent, String path) {
        var value = parent.getConfigurationSection(path);
        if (value == null) throw new IllegalArgumentException(file + "#" + path + " 缺少对象节点");
        return value;
    }
    private static YamlConfiguration read(File file) {
        var yaml = new YamlConfiguration();
        try { yaml.load(file); return yaml; }
        catch (Exception e) { throw new IllegalArgumentException(file + " 无法读取：" + e.getMessage(), e); }
    }
}
