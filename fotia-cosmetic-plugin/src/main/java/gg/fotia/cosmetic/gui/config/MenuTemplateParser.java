package gg.fotia.cosmetic.gui.config;

import gg.fotia.cosmetic.catalog.ItemSourceType;
import gg.fotia.cosmetic.item.ItemSource;
import gg.fotia.cosmetic.item.ItemSourceRegistry;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemFlag;

import java.util.LinkedHashSet;
import java.util.Locale;

final class MenuTemplateParser {
    private final ItemSourceRegistry sources;

    MenuTemplateParser(ItemSourceRegistry sources) {
        this.sources = sources;
    }

    MenuItemTemplate parse(ConfigurationSection section, boolean iconRequired) {
        boolean replaceIcon = section.getBoolean("replace-icon", false);
        ItemSourceType sourceType = parseEnum(
                ItemSourceType.class,
                section.getString("source", "VANILLA"),
                section.getCurrentPath() + ".source"
        );
        String id = optionalString(section, "id");
        String material = optionalString(section, "material");
        if (material != null) {
            if (sourceType != ItemSourceType.VANILLA)
                throw new IllegalArgumentException(section.getCurrentPath() + ".material 只适用于 VANILLA 图标");
            if (id != null && !id.equalsIgnoreCase(material))
                throw new IllegalArgumentException(section.getCurrentPath() + ".id 与 material 不能指定不同材质");
            id = material;
        }
        if ((iconRequired || replaceIcon) && id == null) {
            throw new IllegalArgumentException(section.getCurrentPath() + ".id 不能为空");
        }
        if (id != null) {
            ItemSource source = sources.source(sourceType).orElseThrow(() ->
                    new IllegalArgumentException(section.getCurrentPath() + ".source 所需插件未启用：" + sourceType)
            );
            String fallback = optionalString(section, "fallback-material");
            if (fallback != null && (sourceType != ItemSourceType.VANILLA || !source.valid(fallback))) {
                throw new IllegalArgumentException(section.getCurrentPath() + ".fallback-material 必须是有效的原版物品材质");
            }
            if (!source.valid(id) && fallback != null) {
                id = fallback;
            }
            if (!source.valid(id)) {
                throw new IllegalArgumentException(section.getCurrentPath() + ".id 无法构建：" + id);
            }
        }

        String itemModel = optionalString(section, "item-model");
        String tooltipStyle = optionalString(section, "tooltip-style");
        validateKey(itemModel, section.getCurrentPath() + ".item-model");
        validateKey(tooltipStyle, section.getCurrentPath() + ".tooltip-style");

        LinkedHashSet<ItemFlag> flags = new LinkedHashSet<>();
        for (String raw : section.getStringList("flags")) {
            flags.add(parseEnum(ItemFlag.class, raw, section.getCurrentPath() + ".flags"));
        }
        return new MenuItemTemplate(
                replaceIcon,
                sourceType,
                id,
                section.getInt("amount", 1),
                optionalString(section, "name-key"),
                optionalString(section, "name"),
                section.getStringList("lore-keys"),
                section.getStringList("lore"),
                itemModel,
                section.contains("custom-model-data") ? section.getInt("custom-model-data") : null,
                tooltipStyle,
                section.contains("glow") ? section.getBoolean("glow") : null,
                flags
        );
    }

    /** 状态只需覆盖不同字段；旧 item/icon 仍可作为公共配置。 */
    MenuItemTemplate variant(ConfigurationSection parent, String state, String fallbackKey) {
        ConfigurationSection fallback = parent.getConfigurationSection(fallbackKey);
        ConfigurationSection override = parent.getConfigurationSection(state);
        if (fallback == null && override == null)
            throw new IllegalArgumentException(parent.getCurrentPath() + "." + state + " 缺失");
        var merged = new org.bukkit.configuration.file.YamlConfiguration()
                .createSection(parent.getCurrentPath() + "." + state);
        copy(fallback, merged);
        copy(override, merged);
        if (override != null) {
            if (override.contains("material") && !override.contains("id")) merged.set("id", null);
            if (override.contains("id") && !override.contains("material")) merged.set("material", null);
            if (override.contains("name") && !override.contains("name-key")) merged.set("name-key", null);
            // 明确配置材质或来源时默认替换提供器图标，避免状态材质被真实武器图标覆盖。
            if (!override.contains("replace-icon")
                    && (override.contains("id") || override.contains("material") || override.contains("source")))
                merged.set("replace-icon", true);
        }
        if (!merged.contains("glow")) merged.set("glow", state.equals("selected"));
        return parse(merged, true);
    }

    /** 原功能状态 → 实例公共外观 → 实例状态；每层的材质和文本别名一起覆盖。 */
    MenuItemTemplate layered(String path, Boolean defaultGlow, ConfigurationSection... layers) {
        var merged = new org.bukkit.configuration.file.YamlConfiguration().createSection(path);
        for (ConfigurationSection layer : layers) {
            if (layer == null) continue;
            if (layer.contains("material") && !layer.contains("id")) merged.set("id", null);
            if (layer.contains("id") && !layer.contains("material")) merged.set("material", null);
            if ((layer.contains("id") || layer.contains("material") || layer.contains("source"))
                    && !layer.contains("fallback-material")) merged.set("fallback-material", null);
            if (layer.contains("name") && !layer.contains("name-key")) merged.set("name-key", null);
            if (layer.contains("name-key") && !layer.contains("name")) merged.set("name", null);
            if (layer.contains("lore") && !layer.contains("lore-keys")) merged.set("lore-keys", null);
            if (layer.contains("lore-keys") && !layer.contains("lore")) merged.set("lore", null);
            copy(layer, merged);
        }
        if (defaultGlow != null && !merged.contains("glow")) merged.set("glow", defaultGlow);
        return parse(merged, true);
    }

    private void copy(ConfigurationSection from, ConfigurationSection to) {
        if (from == null) return;
        for (String key : from.getKeys(true))
            if (!from.isConfigurationSection(key)) to.set(key, from.get(key));
    }

    private void validateKey(String value, String path) {
        if (value != null && NamespacedKey.fromString(value) == null) {
            throw new IllegalArgumentException(path + " 不是有效命名空间键：" + value);
        }
    }

    private String optionalString(ConfigurationSection section, String child) {
        String value = section.getString(child);
        return value == null || value.isBlank() ? null : value.trim();
    }

    private <E extends Enum<E>> E parseEnum(Class<E> type, String raw, String path) {
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException(path + " 的值无效：" + raw, exception);
        }
    }
}
