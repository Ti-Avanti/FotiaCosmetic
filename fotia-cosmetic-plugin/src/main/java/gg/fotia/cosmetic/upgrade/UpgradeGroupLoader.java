package gg.fotia.cosmetic.upgrade;

import gg.fotia.cosmetic.command.GrantDeadlineParser;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import static gg.fotia.cosmetic.upgrade.UpgradeGroup.*;

/** 先解析基础组，再展开最多两层系列。替补引用独立校验，不参与成员合并。 */
final class UpgradeGroupLoader {
    private static final Pattern RECURSIVE = Pattern.compile(
            "(?i)(?:^|\\s)/?(?:[\\w.-]+:)?(?:fc|cosmetic|fotiacosmetic)\\s+upgrade(?:\\s|$)");
    private final Map<String, Section> series = new LinkedHashMap<>();
    private final Map<String, UpgradeGroup> resolved = new LinkedHashMap<>();

    static Map<String, UpgradeGroup> load(File file) {
        if (!file.isFile()) return Map.of();
        var options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        try (var reader = Files.newBufferedReader(file.toPath())) {
            Object root = new Yaml(new SafeConstructor(options)).load(reader);
            if (!(root instanceof Map<?, ?> map) || !map.containsKey("groups"))
                throw new IllegalArgumentException("upgrade-groups.yml 缺少 groups 节点");
            return new UpgradeGroupLoader().parse(new Section("upgrade-groups.yml", map));
        } catch (IOException | YAMLException error) {
            throw new IllegalArgumentException("读取 upgrade-groups.yml 失败：" + error.getMessage(), error);
        }
    }

    private Map<String, UpgradeGroup> parse(Section root) {
        var groups = root.child("groups");
        for (Object raw : groups.values.keySet()) {
            String id = uniqueId(groups, raw);
            var entry = groups.child(raw);
            entry.reject("groups", "subseries");
            var cosmetics = entry.ids("cosmetics", true);
            var fallback = entry.child("fallback");
            String duration = fallback.text("duration", "permanent");
            boolean enabled = fallback.flag("enabled", false);
            if (enabled && GrantDeadlineParser.parse(duration, System.currentTimeMillis()).isEmpty())
                throw fallback.error("duration 无效");
            resolved.put(id, new UpgradeGroup(entry.text("name", id), cosmetics,
                    enabled ? deadlines(cosmetics, duration) : Map.of(), List.of(), substitutes(entry), commands(entry)));
        }
        var parents = root.child("series");
        for (Object raw : parents.values.keySet()) {
            String id = uniqueId(parents, raw);
            var entry = parents.child(raw);
            entry.reject("cosmetics", "fallback");
            series.put(id, entry);
        }
        for (String id : series.keySet()) resolveSeries(id, false);
        validateSubstitutes(root);
        return Map.copyOf(resolved);
    }

    private String uniqueId(Section parent, Object raw) {
        String id = String.valueOf(raw).toLowerCase(Locale.ROOT);
        if (raw == null || !id.matches("[a-z0-9_-]+") || series.containsKey(id) || resolved.containsKey(id))
            throw parent.error("ID 无效或重复：" + raw);
        return id;
    }

    private void resolveSeries(String id, boolean nested) {
        var entry = series.get(id);
        var parents = entry.ids("subseries", false);
        // 即使子系列已展开，也要对当前引用路径检查深度。
        if (nested && !parents.isEmpty()) throw entry.error("系列循环引用或超过三级：" + parents);
        if (resolved.containsKey(id)) return;
        var children = new ArrayList<>(entry.ids("groups", false));
        for (String child : children) {
            if (!resolved.containsKey(child) || series.containsKey(child)) throw entry.error("未知基础组：" + child);
        }
        for (String child : parents) {
            if (!series.containsKey(child)) throw entry.error("未知子系列：" + child);
            resolveSeries(child, true);
            children.add(child);
        }
        if (children.isEmpty()) throw entry.error("必须指定 groups 或 subseries");
        resolved.put(id, UpgradeGroup.series(entry.text("name", id), children, resolved,
                substitutes(entry), commands(entry)));
    }

    private static Substitute substitutes(Section entry) {
        var config = entry.child("substitute");
        if (!config.flag("enabled", false)) return Substitute.OFF;
        var targets = config.ids("targets", true);
        if (targets.isEmpty()) throw config.error("targets 不能为空");
        Mode mode;
        try {
            mode = Mode.valueOf(config.text("mode", "RANDOM").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException error) {
            throw config.error("mode 只能为 RANDOM 或 ORDERED");
        }
        return new Substitute(config.flag("prefer-upgrade", true), mode, targets);
    }

    private static List<String> commands(Section entry) {
        var config = entry.child("compensation");
        if (!config.flag("enabled", false)) return List.of();
        var commands = config.strings("commands", true).stream()
                .map(s -> s.startsWith("/") ? s.substring(1).strip() : s).toList();
        if (commands.isEmpty() || commands.stream().anyMatch(s -> s.isEmpty() || s.startsWith("/")
                || s.chars().anyMatch(Character::isISOControl) || RECURSIVE.matcher(s).find()))
            throw config.error("补偿命令不能为空、包含控制字符或再次调用进阶命令");
        return commands;
    }

    private void validateSubstitutes(Section root) {
        var references = new HashMap<String, Integer>();
        resolved.keySet().forEach(id -> references.put(id, 0));
        resolved.forEach((id, group) -> {
            for (var target : group.substitute().targets()) {
                if (!resolved.containsKey(target) || target.equals(id))
                    throw root.error(id + " 替补组不存在或指向自身：" + target);
                references.merge(target, 1, Integer::sum);
            }
        });
        var queue = new ArrayDeque<String>();
        references.forEach((id, count) -> { if (count == 0) queue.add(id); });
        while (!queue.isEmpty()) {
            var id = queue.remove();
            references.remove(id);
            for (var target : resolved.get(id).substitute().targets()) {
                if (references.merge(target, -1, Integer::sum) == 0) queue.add(target);
            }
        }
        if (!references.isEmpty()) throw root.error("替补组循环引用：" + references.keySet());
    }

    private record Section(String path, Map<?, ?> values) {
        IllegalArgumentException error(String message) {
            return new IllegalArgumentException(path + "：" + message);
        }

        void reject(String... keys) {
            for (String key : keys) if (values.containsKey(key)) throw error("此处不支持 " + key);
        }

        Section child(Object key) {
            if (!values.containsKey(key)) return new Section(path + "." + key, Map.of());
            if (values.get(key) instanceof Map<?, ?> map) return new Section(path + "." + key, map);
            throw error(key + " 必须是配置节点");
        }

        String text(String key, String defaultValue) {
            if (!values.containsKey(key)) return defaultValue;
            if (values.get(key) instanceof String text && !text.isBlank()) return text.strip();
            throw error(key + " 必须是非空文本");
        }

        boolean flag(String key, boolean defaultValue) {
            if (!values.containsKey(key)) return defaultValue;
            if (values.get(key) instanceof Boolean flag) return flag;
            throw error(key + " 必须为 true 或 false");
        }

        List<String> ids(String key, boolean required) {
            return normalize(strings(key, required));
        }

        List<String> strings(String key, boolean required) {
            if (!required && !values.containsKey(key)) return List.of();
            if (!(values.get(key) instanceof List<?> list)) throw error(key + " 必须是列表");
            var result = new ArrayList<String>();
            for (var value : list) {
                if (value instanceof String text && !text.isBlank()) result.add(text.strip());
                else if (value instanceof Number && !key.equals("commands")) result.add(value.toString());
                else throw error(key + " 含无效条目：" + value);
            }
            return result;
        }
    }
}
