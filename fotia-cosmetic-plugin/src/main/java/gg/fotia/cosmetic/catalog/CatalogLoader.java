package gg.fotia.cosmetic.catalog;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.CosmeticTarget;
import gg.fotia.cosmetic.api.model.SlotTarget;
import gg.fotia.cosmetic.api.model.WeaponTarget;
import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.item.ItemSource;
import gg.fotia.cosmetic.item.ItemSourceRegistry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class CatalogLoader {
    private static final Map<WeaponType, Set<String>> DEFAULT_WEAPON_MATERIALS = defaults();
    static final Vector3d DEFAULT_BALLOON_LEAD_OFFSET = new Vector3d(0.0D, 0.0D, 0.0D);

    private final Plugin plugin;
    private final ItemSourceRegistry sources;

    public CatalogLoader(Plugin plugin, ItemSourceRegistry sources) {
        this.plugin = plugin;
        this.sources = sources;
    }

    public CatalogLoadResult load() {
        File directory = new File(plugin.getDataFolder(), "cosmetics");
        List<File> files;
        try (var walk = java.nio.file.Files.walk(directory.toPath())) {
            files = walk.filter(java.nio.file.Files::isRegularFile).filter(path -> path.toString().toLowerCase(Locale.ROOT).endsWith(".yml"))
                    .sorted().map(java.nio.file.Path::toFile).toList();
        } catch (IOException error) {
            throw new IllegalStateException("无法读取 cosmetics 目录：" + directory.getAbsolutePath(), error);
        }

        List<CosmeticDefinition> definitions = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        for (File file : files) {
            loadFile(file, definitions, errors, seenIds);
        }
        return new CatalogLoadResult(new CosmeticCatalog(definitions), errors);
    }

    private void loadFile(
            File file,
            Collection<CosmeticDefinition> definitions,
            List<String> errors,
            Set<String> seenIds
    ) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException exception) {
            errors.add(file.getAbsolutePath() + "：YAML 无法读取 - " + exception.getMessage());
            return;
        }
        ConfigurationSection root = yaml.getConfigurationSection("cosmetics");
        if (root == null) {
            errors.add(file.getAbsolutePath() + "：缺少 cosmetics 节点");
            return;
        }

        for (String rawId : root.getKeys(false)) {
            String id = rawId.toLowerCase(Locale.ROOT);
            ConfigurationSection section = root.getConfigurationSection(rawId);
            String path = file.getAbsolutePath() + "#cosmetics." + rawId;
            if (section == null) {
                errors.add(path + "：节点必须是对象");
                continue;
            }
            if (!section.getBoolean("enabled", true)) {
                continue;
            }
            if (!seenIds.add(id)) {
                errors.add(path + "：时装 id 重复");
                continue;
            }
            try {
                definitions.add(parseDefinition(id, section, path));
            } catch (IllegalArgumentException exception) {
                errors.add(path + "：" + exception.getMessage());
            }
        }
    }

    private CosmeticDefinition parseDefinition(String id, ConfigurationSection section, String path) {
        CosmeticTarget target = CosmeticTargets.parse(requiredString(section, "target"));
        String category = requiredString(section, "category").toLowerCase(Locale.ROOT);
        int sortOrder = section.getInt("sort-order", 0);

        boolean previewOnlyAllowed = target instanceof WeaponTarget weapon && weapon.itemScoped();
        ItemSpec icon = parseItem(requiredSection(section, "icon"), path + ".icon", previewOnlyAllowed);
        ItemSpec visual = parseItem(requiredSection(section, "visual-item"), path + ".visual-item", previewOnlyAllowed);
        ConfigurationSection actualSection = section.getConfigurationSection("actual-item");
        ItemSpec actual = actualSection == null ? null : parseItem(actualSection, path + ".actual-item", previewOnlyAllowed);

        VisualTransform transform = parseTransform(section.getConfigurationSection("transform"));
        Set<String> compatibleMaterials = parseCompatibleMaterials(section, target);
        boolean replaceMaterial = section.getBoolean("weapon.replace-material", false);
        boolean lead = section.getBoolean("balloon.lead", true);
        Vector3d leadOffset = vector(
                section.getConfigurationSection("balloon"),
                "lead-offset",
                DEFAULT_BALLOON_LEAD_OFFSET,
                "balloon.lead-offset"
        );

        return new CosmeticDefinition(
                id,
                target,
                category,
                sortOrder,
                icon,
                visual,
                actual,
                transform,
                compatibleMaterials,
                replaceMaterial,
                lead,
                leadOffset
        );
    }

    private ItemSpec parseItem(ConfigurationSection section, String path, boolean previewOnlyAllowed) {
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

    private Map<String, String> parseLocalizedNames(ConfigurationSection section, String key, String path) {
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

    private Map<String, List<String>> parseLocalizedLore(ConfigurationSection section, String key, String path) {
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

    private Set<String> parseCompatibleMaterials(ConfigurationSection section, CosmeticTarget target) {
        if (!(target instanceof WeaponTarget weaponTarget)) {
            if (section.contains("compatible-materials")) {
                throw new IllegalArgumentException("compatible-materials 只能用于武器皮肤");
            }
            return Set.of();
        }
        List<String> configured = section.getStringList("compatible-materials");
        Collection<String> materials = configured.isEmpty()
                ? DEFAULT_WEAPON_MATERIALS.getOrDefault(weaponTarget.weaponType(), Set.of())
                : configured;
        if (materials.isEmpty()) {
            throw new IllegalArgumentException("武器皮肤必须提供 compatible-materials");
        }
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        for (String material : materials) {
            if (material == null || material.isBlank()) {
                throw new IllegalArgumentException("compatible-materials 不能包含空值");
            }
            normalized.add(material.trim().toUpperCase(Locale.ROOT));
        }
        return normalized;
    }

    private VisualTransform parseTransform(ConfigurationSection section) {
        if (section == null) {
            return VisualTransform.IDENTITY;
        }
        if (section.contains("rotation") || section.contains("scale")) {
            throw new IllegalArgumentException("transform 仅支持真实生效的 offset 字段");
        }
        return new VisualTransform(vector(
                section,
                "offset",
                new Vector3d(0.0D, 0.0D, 0.0D),
                "transform.offset"
        ));
    }

    private Vector3d vector(ConfigurationSection section, String key, Vector3d fallback, String path) {
        if (section == null || !section.contains(key)) {
            return fallback;
        }
        List<Double> values = section.getDoubleList(key);
        if (values.size() != 3) {
            throw new IllegalArgumentException(path + " 必须包含三个数值");
        }
        return new Vector3d(values.get(0), values.get(1), values.get(2));
    }

    private ConfigurationSection requiredSection(ConfigurationSection parent, String path) {
        ConfigurationSection section = parent.getConfigurationSection(path);
        if (section == null) {
            throw new IllegalArgumentException("缺少对象节点 " + path);
        }
        return section;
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

    private static Map<WeaponType, Set<String>> defaults() {
        EnumMap<WeaponType, Set<String>> values = new EnumMap<>(WeaponType.class);
        values.put(WeaponType.SWORD, Set.of(
                "WOODEN_SWORD", "STONE_SWORD", "IRON_SWORD", "GOLDEN_SWORD", "DIAMOND_SWORD", "NETHERITE_SWORD"
        ));
        values.put(WeaponType.BOW, Set.of("BOW"));
        values.put(WeaponType.AXE, Set.of(
                "WOODEN_AXE", "STONE_AXE", "IRON_AXE", "GOLDEN_AXE", "DIAMOND_AXE", "NETHERITE_AXE"
        ));
        values.put(WeaponType.PICKAXE, Set.of(
                "WOODEN_PICKAXE", "STONE_PICKAXE", "IRON_PICKAXE", "GOLDEN_PICKAXE", "DIAMOND_PICKAXE", "NETHERITE_PICKAXE"
        ));
        values.put(WeaponType.CROSSBOW, Set.of("CROSSBOW"));
        values.put(WeaponType.MACE, Set.of("MACE"));
        values.put(WeaponType.SPEAR, Set.of(
                "WOODEN_SPEAR", "STONE_SPEAR", "COPPER_SPEAR", "IRON_SPEAR", "GOLDEN_SPEAR", "DIAMOND_SPEAR", "NETHERITE_SPEAR"
        ));
        values.put(WeaponType.TRIDENT, Set.of("TRIDENT"));
        values.put(WeaponType.SHIELD, Set.of("SHIELD"));
        return Map.copyOf(values);
    }
}
