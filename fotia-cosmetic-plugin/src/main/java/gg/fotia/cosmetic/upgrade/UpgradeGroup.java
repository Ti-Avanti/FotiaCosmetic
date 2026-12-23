package gg.fotia.cosmetic.upgrade;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 分组和系列只供管理命令使用。加载时展开成员，保留每件普通版所属分组的保底时长。 */
public record UpgradeGroup(String name, List<String> cosmetics, Map<String, String> durations,
                           List<String> children, Substitute substitute, List<String> compensation) {
    public enum Mode { RANDOM, ORDERED }

    public record Substitute(boolean preferUpgrade, Mode mode, List<String> targets) {
        static final Substitute OFF = new Substitute(true, Mode.RANDOM, List.of());

        public Substitute {
            targets = normalize(targets);
        }
    }

    public UpgradeGroup {
        cosmetics = normalize(cosmetics);
        durations = Map.copyOf(durations);
        children = List.copyOf(children);
        compensation = List.copyOf(compensation);
    }

    public UpgradeGroup(String name, List<String> cosmetics, boolean fallback, String duration) {
        this(name, cosmetics, fallback ? deadlines(cosmetics, duration) : Map.of(), List.of(), Substitute.OFF, List.of());
    }

    public boolean fallback() { return !durations.isEmpty(); }

    static List<String> normalize(List<String> ids) {
        return ids.stream().map(id -> id.strip().toLowerCase(Locale.ROOT))
                .filter(id -> !id.isEmpty()).distinct().toList();
    }

    static Map<String, String> deadlines(List<String> cosmetics, String duration) {
        var result = new LinkedHashMap<String, String>();
        for (String id : normalize(cosmetics)) result.put(id, duration);
        return result;
    }

    static UpgradeGroup series(String name, List<String> children, Map<String, UpgradeGroup> resolved,
                               Substitute substitute, List<String> compensation) {
        var cosmetics = new LinkedHashSet<String>();
        var durations = new LinkedHashMap<String, String>();
        for (String child : children) {
            var group = resolved.get(child);
            cosmetics.addAll(group.cosmetics());
            // 同一时装跨组出现时只抽一次，按声明顺序使用首个开启保底的分组。
            group.durations().forEach(durations::putIfAbsent);
        }
        return new UpgradeGroup(name, List.copyOf(cosmetics), durations, children, substitute, compensation);
    }

    public static Map<String, UpgradeGroup> load(File file) {
        return UpgradeGroupLoader.load(file);
    }
}
