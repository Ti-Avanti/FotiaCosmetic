package gg.fotia.cosmetic.rarity;

import gg.fotia.cosmetic.catalog.LocalizedText;
import java.util.*;

public final class RarityCatalog {
    private final Map<String, RarityDefinition> definitions;
    private final Map<String, Integer> ranks;

    public RarityCatalog(List<RarityDefinition> definitions, List<String> order) {
        var byId = new LinkedHashMap<String, RarityDefinition>();
        for (var definition : definitions)
            if (byId.putIfAbsent(definition.id(), definition) != null)
                throw new IllegalArgumentException("重复稀有度：" + definition.id());
        if (!byId.containsKey("none")) throw new IllegalArgumentException("rarities 必须保留 none，用于兼容未分级时装");
        var positions = new LinkedHashMap<String, Integer>();
        for (String id : order) {
            if (!byId.containsKey(id)) throw new IllegalArgumentException("menu-sort-order 引用了不存在的稀有度：" + id);
            if (positions.putIfAbsent(id, positions.size()) != null) throw new IllegalArgumentException("menu-sort-order 重复：" + id);
        }
        this.ranks = Map.copyOf(positions);
        this.definitions = Collections.unmodifiableMap(byId);
    }

    public static RarityCatalog empty() {
        return new RarityCatalog(List.of(new RarityDefinition("none", "rarity.none", LocalizedText.EMPTY, false)), List.of());
    }
    public static String id(String value) { return value == null ? "none" : value.trim().toLowerCase(Locale.ROOT); }
    public String require(String value, String path) {
        String id = id(value);
        if (!definitions.containsKey(id)) throw new IllegalArgumentException(path + " 引用了不存在的稀有度：" + value);
        return id;
    }
    public boolean contains(String id) { return definitions.containsKey(id); }
    public RarityDefinition find(String id) { return definitions.getOrDefault(id(id), definitions.get("none")); }
    public int rank(String id) { return ranks.getOrDefault(id(id), Integer.MAX_VALUE); }
    public List<RarityDefinition> ordered() {
        return definitions.values().stream().sorted(Comparator.comparingInt((RarityDefinition d) -> rank(d.id()))
                .thenComparing(RarityDefinition::id)).toList();
    }
}
