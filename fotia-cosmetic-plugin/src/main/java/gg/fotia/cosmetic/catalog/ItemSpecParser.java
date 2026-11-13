package gg.fotia.cosmetic.catalog;

import gg.fotia.cosmetic.item.ItemSource;
import gg.fotia.cosmetic.item.ItemSourceRegistry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemFlag;
import java.util.*;

/** 时装和套装封面共享物品来源、名称与模型校验。 */
public final class ItemSpecParser {
    private final ItemSourceRegistry sources;
    public ItemSpecParser(ItemSourceRegistry sources) { this.sources = sources; }

    public ItemSpec parse(ConfigurationSection section, String path, boolean previewOnlyAllowed) {
        ItemSourceType sourceType = parseEnum(
                ItemSourceType.class,
                section.getString("source", "VANILLA"),
                path + ".source"
        );
        String id = requiredString(section, "id");
        int amount = section.getInt("amount", 1);
        String itemModel = optionalString(section, "item-model");
        Integer customModelData = section.contains("custom-model-data")
                ? section.getInt("custom-model-data")
                : null;
        String tooltipStyle = optionalString(section, "tooltip-style");
        Boolean glow = section.contains("glow") ? section.getBoolean("glow") : null;
        Set<ItemFlag> flags = new LinkedHashSet<>();
        for (String rawFlag : section.getStringList("flags")) {
            flags.add(parseEnum(ItemFlag.class, rawFlag, path + ".flags"));
        }
        LocalizedText text = new LocalizedText(
                parseLocalizedNames(section, "name", path),
                parseLocalizedLore(section, "lore", path)
        );

        ItemSpec spec = new ItemSpec(
                sourceType,
                id,
                amount,
                itemModel,
                customModelData,
                tooltipStyle,
                glow,
                flags,
                text
        );
        // 传奇预选允许大厅服缺少模型来源；VANILLA 和配置格式仍严格校验。
        if (!previewOnlyAllowed || sourceType == ItemSourceType.VANILLA) validateSource(spec, path);
        validateNamespacedKey(itemModel, path + ".item-model");
        validateNamespacedKey(tooltipStyle, path + ".tooltip-style");
        return spec;
    }

    private void validateSource(ItemSpec spec, String path) {
        ItemSource source = sources.source(spec.source()).orElseThrow(() ->
                new IllegalArgumentException(path + ".source 所需插件未启用：" + spec.source())
        );
        if (!source.valid(spec.id())) {
            throw new IllegalArgumentException(path + ".id 无法由 " + spec.source() + " 构建：" + spec.id());
        }
    }

    private void validateNamespacedKey(String value, String path) {
        if (value != null && org.bukkit.NamespacedKey.fromString(value) == null) {
            throw new IllegalArgumentException(path + " 不是有效命名空间键：" + value);
        }
    }

    public static Map<String, String> parseLocalizedNames(ConfigurationSection section, String key, String path) {
        Object raw = section.get(key);
        if (raw == null) {
            return Map.of();
        }
        if (raw instanceof String value) {
            return Map.of("default", value);
        }
        ConfigurationSection localized = section.getConfigurationSection(key);
        if (localized == null) {
            throw new IllegalArgumentException(path + "." + key + " 必须是字符串或语言映射");
        }
        LinkedHashMap<String, String> values = new LinkedHashMap<>();
        for (String locale : localized.getKeys(false)) {
            if (!localized.isString(locale)) {
                throw new IllegalArgumentException(path + "." + key + "." + locale + " 必须是字符串");
            }
            values.put(locale.toLowerCase(Locale.ROOT), localized.getString(locale, ""));
        }
        return values;
    }

    public static Map<String, List<String>> parseLocalizedLore(ConfigurationSection section, String key, String path) {
        Object raw = section.get(key);
        if (raw == null) {
            return Map.of();
        }
        if (raw instanceof List<?>) {
            return Map.of("default", section.getStringList(key));
        }
        ConfigurationSection localized = section.getConfigurationSection(key);
        if (localized == null) {
            throw new IllegalArgumentException(path + "." + key + " 必须是字符串列表或语言映射");
        }
        LinkedHashMap<String, List<String>> values = new LinkedHashMap<>();
        for (String locale : localized.getKeys(false)) {
            Object localeValue = localized.get(locale);
            if (localeValue instanceof String text) {
                values.put(locale.toLowerCase(Locale.ROOT), List.of(text));
            } else if (localeValue instanceof List<?>) {
                values.put(locale.toLowerCase(Locale.ROOT), localized.getStringList(locale));
            } else {
                throw new IllegalArgumentException(path + "." + key + "." + locale + " 必须是字符串或字符串列表");
            }
        }
        return values;
    }

    private String requiredString(ConfigurationSection section, String path) {
        String value = section.getString(path);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("缺少字符串 " + path);
        }
        return value.trim();
    }

    private String optionalString(ConfigurationSection section, String path) {
        String value = section.getString(path);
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
