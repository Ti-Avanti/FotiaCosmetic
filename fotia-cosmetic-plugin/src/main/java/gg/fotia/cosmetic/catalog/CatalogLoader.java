package gg.fotia.cosmetic.catalog;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.CosmeticTarget;
import gg.fotia.cosmetic.api.model.SlotTarget;
import gg.fotia.cosmetic.api.model.WeaponTarget;
import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.item.ItemSourceRegistry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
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
    static final VisualTransform DEFAULT_BALLOON_TRANSFORM = new VisualTransform(new Vector3d(0.8D, 2.8D, 0.8D));
    static final Vector3d DEFAULT_BALLOON_LEAD_OFFSET = new Vector3d(0.0D, 0.0D, 0.0D);

    private final Plugin plugin;
    private final ItemSourceRegistry sources;
    private final gg.fotia.cosmetic.rarity.RarityCatalog rarities;

    public CatalogLoader(Plugin plugin, ItemSourceRegistry sources) {
        this(plugin, sources, gg.fotia.cosmetic.rarity.RarityCatalog.empty());
    }

    public CatalogLoader(Plugin plugin, ItemSourceRegistry sources, gg.fotia.cosmetic.rarity.RarityCatalog rarities) {
        this.rarities = rarities;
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
                var base = parseDefinition(id, section, path, yaml.getBoolean("defaults.obtainable", true));
                if (section.contains("advanced") && section.getBoolean("advanced.enabled", true)) {
                    try {
                        var advanced = requiredSection(section, "advanced");
                        base = base.withAdvanced(parseAdvanced(base, advanced, path + ".advanced"));
                    } catch (IllegalArgumentException invalid) {
                        errors.add(path + ".advanced：" + invalid.getMessage());
                    }
                }
                definitions.add(base);
            } catch (IllegalArgumentException exception) {
                errors.add(path + "：" + exception.getMessage());
            }
        }
    }

    private CosmeticDefinition parseDefinition(String id, ConfigurationSection section, String path, boolean defaultObtainable) {
        CosmeticTarget target = CosmeticTargets.parse(requiredString(section, "target"));
        String category = requiredString(section, "category").toLowerCase(Locale.ROOT);
        int sortOrder = section.getInt("sort-order", 0);

        boolean previewOnlyAllowed = target instanceof WeaponTarget weapon && weapon.itemScoped();
        ItemSpec icon = parseItem(requiredSection(section, "icon"), path + ".icon", previewOnlyAllowed);
        ItemSpec visual = parseItem(requiredSection(section, "visual-item"), path + ".visual-item", previewOnlyAllowed);
        ConfigurationSection actualSection = section.getConfigurationSection("actual-item");
        ItemSpec actual = actualSection == null ? null : parseItem(actualSection, path + ".actual-item", previewOnlyAllowed);

        boolean backpack = target instanceof SlotTarget slot && slot.slot() == CosmeticSlot.BACK;
        if (backpack && section.contains("transform.offset")) {
            plugin.getLogger().warning(path + " 的背饰使用原版盔甲架挂载，请将旧 transform.offset 调整到资源包模型的 display.head 中。");
        }
        boolean balloon = target instanceof SlotTarget slot && slot.slot() == CosmeticSlot.BALLOON;
        VisualTransform transform = backpack ? VisualTransform.IDENTITY
                : parseTransform(section.getConfigurationSection("transform"),
                        balloon ? DEFAULT_BALLOON_TRANSFORM : VisualTransform.IDENTITY);
        FirstPersonBackpack firstPerson = null;
        if (section.contains("firstperson-item")) {
            if (!backpack) {
                throw new IllegalArgumentException("firstperson-item 和 height 仅用于背饰");
            }
            if (section.contains("height") && !section.isInt("height")) {
                throw new IllegalArgumentException("背饰 height 必须为整数");
            }
            ItemSpec item = parseItem(requiredSection(section, "firstperson-item"), path + ".firstperson-item", false);
            firstPerson = new FirstPersonBackpack(item, section.getInt("height", 5));
        }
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
                leadOffset,
                section.getBoolean("obtainable", defaultObtainable),
                rarities.require(section.getString("rarity", "none"), path + ".rarity"),
                firstPerson
        );
    }

    private CosmeticDefinition parseAdvanced(CosmeticDefinition base, ConfigurationSection section, String path) {
        for (String key : section.getKeys(false)) {
            if (!Set.of("enabled", "icon", "visual-item", "actual-item", "rarity", "transform",
                    "firstperson-item", "height").contains(key)) {
                throw new IllegalArgumentException("进阶外观不支持字段 " + key);
            }
        }
        boolean previewOnly = base.target() instanceof WeaponTarget w && w.itemScoped();
        boolean back = base.target() instanceof SlotTarget s && s.slot() == CosmeticSlot.BACK;
        var icon = parseItem(requiredSection(section, "icon"), path + ".icon", previewOnly);
        var visual = parseItem(requiredSection(section, "visual-item"), path + ".visual-item", previewOnly);
        var actual = section.contains("actual-item")
                ? parseItem(requiredSection(section, "actual-item"), path + ".actual-item", previewOnly)
                : base.actualItem() == null ? null : visual;
        FirstPersonBackpack firstPerson = null;
        if (section.contains("firstperson-item") || section.contains("height")) {
            if (!back || section.contains("height") && !section.isInt("height")) {
                throw new IllegalArgumentException("仅背饰可设置 firstperson-item，height 必须为整数");
            }
            var first = parseItem(requiredSection(section, "firstperson-item"), path + ".firstperson-item", false);
            firstPerson = new FirstPersonBackpack(first, section.getInt("height", 5));
        }
        if (back && section.contains("transform")) throw new IllegalArgumentException("背饰位置请使用模型 display.head");
        return new CosmeticDefinition(base.id(), base.target(), base.category(), base.sortOrder(), icon, visual,
                actual, parseTransform(section.getConfigurationSection("transform"), base.transform()),
                base.compatibleMaterials(), base.replaceWeaponMaterial(), base.balloonLead(), base.balloonLeadOffset(),
                base.obtainable(), rarities.require(section.getString("rarity", base.rarity()), path + ".rarity"), firstPerson);
    }

    private ItemSpec parseItem(ConfigurationSection section, String path, boolean previewOnlyAllowed) {
        return new ItemSpecParser(sources).parse(section, path, previewOnlyAllowed);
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

    private VisualTransform parseTransform(ConfigurationSection section, VisualTransform fallback) {
        if (section == null) {
            return fallback;
        }
        if (section.contains("rotation") || section.contains("scale")) {
            throw new IllegalArgumentException("transform 仅支持真实生效的 offset 字段");
        }
        return new VisualTransform(vector(
                section,
                "offset",
                fallback.offset(),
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
