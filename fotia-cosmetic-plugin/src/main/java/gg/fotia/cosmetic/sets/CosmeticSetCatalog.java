package gg.fotia.cosmetic.sets;

import java.util.*;
import java.util.function.BiConsumer;

/** 加载时校验全部文件间的引用并建立索引。共有子套装可从多个上级进入，进度按单件 ID 去重。 */
public final class CosmeticSetCatalog {
    private static final int MAX_LEVELS = 3;
    private final Map<String, CosmeticSetDefinition> entries;
    private final Map<String, List<CosmeticSetDefinition>> levels;
    private final Map<String, List<CosmeticSetDefinition>> leaves;
    private final Map<String, List<String>> members;

    public CosmeticSetCatalog(Collection<CosmeticSetDefinition> definitions) {
        this(definitions, (id, message) -> { throw new IllegalArgumentException(id + "：" + message); });
    }

    CosmeticSetCatalog(Collection<CosmeticSetDefinition> definitions, BiConsumer<String, String> invalid) {
        var sorted = new LinkedHashMap<String, CosmeticSetDefinition>();
        definitions.stream().sorted(Comparator.comparingInt(CosmeticSetDefinition::sortOrder)
                .thenComparing(CosmeticSetDefinition::id)).forEach(d -> {
            if (sorted.putIfAbsent(d.id(), d) != null) throw new IllegalArgumentException("套装 ID 重复：" + d.id());
        });
        var valid = new LinkedHashMap<String, CosmeticSetDefinition>();
        var terminal = new HashMap<String, List<CosmeticSetDefinition>>();
        var uniqueMembers = new HashMap<String, List<String>>();
        var childIds = new HashSet<String>();
        for (var set : sorted.values()) {
            var found = new LinkedHashMap<String, CosmeticSetDefinition>();
            try {
                collect(sorted, set.id(), new ArrayDeque<>(), found);
            } catch (IllegalArgumentException error) {
                invalid.accept(set.id(), error.getMessage());
                continue;
            }
            valid.put(set.id(), set);
            childIds.addAll(set.children());
            terminal.put(set.id(), List.copyOf(found.values()));
            uniqueMembers.put(set.id(), found.values().stream().flatMap(d -> d.members().stream()).distinct().toList());
        }
        var pages = new HashMap<String, List<CosmeticSetDefinition>>();
        pages.put("", valid.values().stream().filter(d -> !childIds.contains(d.id())).toList());
        for (var set : valid.values()) {
            if (set.hasChildren()) pages.put(set.id(), set.children().stream().map(valid::get).toList());
        }
        entries = Collections.unmodifiableMap(valid);
        levels = Map.copyOf(pages);
        leaves = Map.copyOf(terminal);
        members = Map.copyOf(uniqueMembers);
    }

    private static void collect(Map<String, CosmeticSetDefinition> all, String id, Deque<String> path,
                                Map<String, CosmeticSetDefinition> found) {
        var current = all.get(id);
        if (current == null) throw new IllegalArgumentException("children 引用了不存在或已禁用的套装：" + id);
        if (path.contains(id)) throw new IllegalArgumentException("套装循环引用：" + String.join(" → ", path) + " → " + id);
        if (path.size() >= MAX_LEVELS)
            throw new IllegalArgumentException("套装层级超过三级：" + String.join(" → ", path) + " → " + id);
        if (!current.hasChildren()) {
            found.put(id, current);
            return;
        }
        path.addLast(id);
        for (var child : current.children()) collect(all, child, path, found);
        path.removeLast();
    }

    public List<CosmeticSetDefinition> definitions() { return List.copyOf(entries.values()); }
    public Optional<CosmeticSetDefinition> find(String id) { return Optional.ofNullable(entries.get(id)); }
    public List<CosmeticSetDefinition> level(String parent) { return levels.getOrDefault(parent, List.of()); }
    public List<CosmeticSetDefinition> leaves(String id) { return leaves.getOrDefault(id, List.of()); }
    public List<String> memberIds(String id) { return members.getOrDefault(id, List.of()); }
    public static CosmeticSetCatalog empty() { return new CosmeticSetCatalog(List.of()); }
}
