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
        if ((iconRequired || replaceIcon) && id == null) {
            throw new IllegalArgumentException(section.getCurrentPath() + ".id 不能为空");
        }
        if (id != null) {
            ItemSource source = sources.source(sourceType).orElseThrow(() ->
                    new IllegalArgumentException(section.getCurrentPath() + ".source 所需插件未启用：" + sourceType)
            );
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
