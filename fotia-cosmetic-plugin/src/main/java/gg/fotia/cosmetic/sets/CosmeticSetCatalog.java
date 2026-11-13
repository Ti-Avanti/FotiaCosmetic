package gg.fotia.cosmetic.sets;

import java.util.*;

public final class CosmeticSetCatalog {
    private final Map<String, CosmeticSetDefinition> entries;
    public CosmeticSetCatalog(Collection<CosmeticSetDefinition> definitions) {
        var sorted = new LinkedHashMap<String, CosmeticSetDefinition>();
        definitions.stream().sorted(Comparator.comparingInt(CosmeticSetDefinition::sortOrder)
                .thenComparing(CosmeticSetDefinition::id)).forEach(d -> {
            if (sorted.putIfAbsent(d.id(), d) != null) throw new IllegalArgumentException("套装 ID 重复：" + d.id());
        });
        entries = Collections.unmodifiableMap(sorted);
    }
    public List<CosmeticSetDefinition> definitions() { return List.copyOf(entries.values()); }
    public Optional<CosmeticSetDefinition> find(String id) { return Optional.ofNullable(entries.get(id)); }
    public static CosmeticSetCatalog empty() { return new CosmeticSetCatalog(List.of()); }
}
