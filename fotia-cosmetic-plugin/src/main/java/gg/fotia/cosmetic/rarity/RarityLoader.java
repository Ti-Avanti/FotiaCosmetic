package gg.fotia.cosmetic.rarity;

import gg.fotia.cosmetic.catalog.ItemSpecParser;
import gg.fotia.cosmetic.catalog.LocalizedText;
import java.io.File;
import java.util.*;
import org.bukkit.configuration.file.YamlConfiguration;

public final class RarityLoader {
    private RarityLoader() { }
    public static RarityCatalog load(File file) {
        try {
            var yaml = new YamlConfiguration(); yaml.load(file);
            var root = yaml.getConfigurationSection("rarities");
            if (root == null) throw new IllegalArgumentException("缺少 rarities 节点");
            var entries = new ArrayList<RarityDefinition>();
            for (String id : root.getKeys(false)) {
                if (!id.matches("[a-z0-9_-]+")) throw new IllegalArgumentException("稀有度 ID 必须为小写字母、数字、下划线或连字符：" + id);
                var node = root.getConfigurationSection(id);
                if (node == null) throw new IllegalArgumentException("rarities." + id + " 必须是对象");
                var names = ItemSpecParser.parseLocalizedNames(node, "name", file + "#rarities." + id);
                String key = node.getString("name-key", "");
                if (key.isBlank() && names.isEmpty()) throw new IllegalArgumentException("rarities." + id + " 必须设置 name 或 name-key");
                entries.add(new RarityDefinition(id, key, new LocalizedText(names, Map.of()), node.getBoolean("show-label", !id.equals("none"))));
            }
            return new RarityCatalog(entries, yaml.getStringList("menu-sort-order"));
        } catch (Exception error) { throw new IllegalArgumentException(file + "：" + error.getMessage(), error); }
    }
}
