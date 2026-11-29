package gg.fotia.cosmetic.trim;

import gg.fotia.cosmetic.api.model.ArmorTrimProfile.Selection;
import gg.fotia.cosmetic.rarity.RarityCatalog;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;

import java.io.File;
import java.util.*;

/** 只在加载配置时读取当前服务端的原版注册表。资料里的键不受本服白名单影响。 */
public final class ArmorTrimCatalog {
    public record Pattern(String id, TrimPattern value, Material icon, String rarity, int order) {}
    public record Color(String id, TrimMaterial value, Material icon) {}
    public static final ArmorTrimCatalog DISABLED = new ArmorTrimCatalog(false, List.of(), List.of());
    private final boolean enabled;
    private final Map<String,Pattern> patterns = new LinkedHashMap<>();
    private final Map<String,Color> colors = new LinkedHashMap<>();

    private ArmorTrimCatalog(boolean enabled, List<Pattern> patterns, List<Color> colors) {
        this.enabled = enabled;
        patterns.forEach(pattern -> this.patterns.put(pattern.id(), pattern));
        colors.forEach(color -> this.colors.put(color.id(), color));
    }

    public static ArmorTrimCatalog load(File file, RarityCatalog rarities) {
        var yaml = new YamlConfiguration();
        try { yaml.load(file); }
        catch (Exception e) { throw new IllegalArgumentException(file + " 无法读取", e); }
        if (!yaml.getBoolean("enabled", true)) return DISABLED;
        var access = RegistryAccess.registryAccess();
        var patterns = new ArrayList<Pattern>();
        var colors = new ArrayList<Color>();
        var allowedPatterns = allowed(yaml, "allowed-patterns");
        var allowedColors = allowed(yaml, "allowed-materials");
        for (var pattern : access.getRegistry(RegistryKey.TRIM_PATTERN)) {
            String key = pattern.getKey().toString();
            if (!accepts(allowedPatterns, pattern.getKey())) continue;
            String path = "patterns." + key;
            var icon = Material.matchMaterial(pattern.getKey().getKey() + "_armor_trim_smithing_template");
            if (icon == null || !icon.isItem()) {
                if (allowedPatterns.contains(pattern.getKey().toString()))
                    throw new IllegalArgumentException("找不到配置的原版模板物品 " + pattern.getKey().toString());
                continue;
            }
            patterns.add(new Pattern(key, pattern, icon, rarities.require(yaml.getString(path + ".rarity"), path),
                    yaml.getInt(path + ".sort-order", 100)));
        }
        for (var material : access.getRegistry(RegistryKey.TRIM_MATERIAL)) {
            if (!accepts(allowedColors, material.getKey())) continue;
            String id = material.getKey().getKey();
            String item = switch (id) {
                case "amethyst" -> "amethyst_shard";
                case "lapis" -> "lapis_lazuli";
                case "resin" -> "resin_brick";
                case "gold", "netherite", "copper", "iron" -> id + "_ingot";
                default -> id;
            };
            var icon = Material.matchMaterial(item);
            if (icon == null || !icon.isItem()) {
                if (allowedColors.contains(material.getKey().toString()))
                    throw new IllegalArgumentException("找不到配置的原版纹饰材料物品 " + material.getKey().toString());
                continue;
            }
            colors.add(new Color(material.getKey().toString(), material, icon));
        }
        patterns.sort(Comparator.comparingInt((Pattern p) -> rarities.rank(p.rarity())).thenComparingInt(Pattern::order).thenComparing(Pattern::id));
        colors.sort(Comparator.comparing(Color::id));
        return new ArmorTrimCatalog(true, patterns, colors);
    }

    private static Set<String> allowed(YamlConfiguration yaml, String path) {
        if (!yaml.isList(path)) throw new IllegalArgumentException("armor-trims.yml#" + path + " 应为列表");
        var result = new HashSet<String>();
        for (String value : yaml.getStringList(path)) {
            if (value.equals("*")) result.add(value);
            else {
                var key = NamespacedKey.fromString(value);
                if (key == null || !key.getNamespace().equals("minecraft")) throw new IllegalArgumentException("无效的原版纹饰键 " + value);
                result.add(key.toString());
            }
        }
        return result;
    }

    private static boolean accepts(Set<String> allowed, NamespacedKey key) {
        return key.getNamespace().equals("minecraft") && (allowed.contains("*") || allowed.contains(key.toString()));
    }

    public boolean enabled() { return enabled; }
    public Collection<Pattern> patterns() { return Collections.unmodifiableCollection(patterns.values()); }
    public Collection<Color> colors() { return Collections.unmodifiableCollection(colors.values()); }
    public Pattern pattern(String id) { return patterns.get(id); }
    public Color color(String id) { return colors.get(id); }
    public ArmorTrim resolve(Selection selection) {
        var pattern = pattern(selection.pattern());
        var color = color(selection.material());
        return pattern == null || color == null ? null : new ArmorTrim(color.value(), pattern.value());
    }
}
