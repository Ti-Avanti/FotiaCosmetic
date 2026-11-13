package gg.fotia.cosmetic.sets;

import gg.fotia.cosmetic.catalog.*;
import gg.fotia.cosmetic.item.ItemSourceRegistry;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/** 配置错误隔离到单个套装，绝不修改单件定义或玩家资料。 */
public final class CosmeticSetLoader {
    public record Result(CosmeticSetCatalog catalog, List<String> errors) {
        public Result { errors = List.copyOf(errors); }
    }
    private final Path directory;
    private final CosmeticCatalog cosmetics;
    private final ItemSpecParser items;
    private final gg.fotia.cosmetic.rarity.RarityCatalog rarities;
    public CosmeticSetLoader(Path directory, CosmeticCatalog cosmetics, ItemSourceRegistry sources) {
        this(directory, cosmetics, sources, gg.fotia.cosmetic.rarity.RarityCatalog.empty());
    }
    public CosmeticSetLoader(Path directory, CosmeticCatalog cosmetics, ItemSourceRegistry sources, gg.fotia.cosmetic.rarity.RarityCatalog rarities) {
        this.rarities = rarities;
        this.directory = directory; this.cosmetics = cosmetics; this.items = new ItemSpecParser(sources);
    }
    public Result load() {
        var definitions = new ArrayList<CosmeticSetDefinition>();
        var errors = new ArrayList<String>();
        var seen = new HashSet<String>();
        List<Path> files;
        try (var walk = Files.walk(directory)) {
            files = walk.filter(Files::isRegularFile).filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(".yml"))
                    .sorted().toList();
        } catch (IOException e) { throw new IllegalArgumentException("无法读取套装目录：" + directory, e); }
        for (Path file : files) {
            var yaml = new YamlConfiguration();
            try { yaml.load(file.toFile()); }
            catch (Exception e) { errors.add(file + "：YAML 无法读取 - " + e.getMessage()); continue; }
            var root = yaml.getConfigurationSection("sets");
            if (root == null) { errors.add(file + "：缺少 sets 节点"); continue; }
            for (String raw : root.getKeys(false)) {
                String path = file + "#sets." + raw;
                var section = root.getConfigurationSection(raw);
                try {
                    if (section == null) throw new IllegalArgumentException("套装节点必须是对象");
                    if (!section.getBoolean("enabled", true)) continue;
                    String id = raw.toLowerCase(Locale.ROOT);
                    if (!seen.add(id)) throw new IllegalArgumentException("套装 ID 重复：" + id);
                    definitions.add(parse(id, section, path));
                } catch (IllegalArgumentException e) { errors.add(path + "：" + e.getMessage()); }
            }
        }
        return new Result(new CosmeticSetCatalog(definitions), errors);
    }
    private CosmeticSetDefinition parse(String id, ConfigurationSection section, String path) {
        var names = ItemSpecParser.parseLocalizedNames(section, "name", path);
        if (names.isEmpty() || names.values().stream().anyMatch(String::isBlank))
            throw new IllegalArgumentException("name 必须提供非空名称");
        var icon = section.getConfigurationSection("icon");
        if (icon == null) throw new IllegalArgumentException("缺少 icon 节点");
        var spec = items.parse(icon, path + ".icon", false);
        var rawMembers = section.getList("members");
        if (rawMembers == null) throw new IllegalArgumentException("members 必须是 ID 列表");
        var members = new ArrayList<String>();
        for (Object value : rawMembers) {
            if (!(value instanceof String name) || name.isBlank()) throw new IllegalArgumentException("members 包含无效 ID");
            String member = name.trim().toLowerCase(Locale.ROOT);
            if (cosmetics.find(member).isEmpty()) throw new IllegalArgumentException("members 引用了不存在或已禁用的时装：" + member);
            members.add(member);
        }
        String uiIcon = section.getString("futureui-icon", "golden_helmet");
        if (uiIcon.isBlank()) throw new IllegalArgumentException("futureui-icon 不能为空");
        return new CosmeticSetDefinition(id, section.getInt("sort-order", 0), new LocalizedText(names, Map.of()), spec, uiIcon, members, rarities.require(section.getString("rarity", "none"), path + ".rarity"));
    }
}
