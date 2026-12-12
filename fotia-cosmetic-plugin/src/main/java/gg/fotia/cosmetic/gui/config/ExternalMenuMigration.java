package gg.fotia.cosmetic.gui.config;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** 新增外部分类时保留已有按钮外观，标准布局自动升级，自定义布局只占用空位或重复导航格。 */
public final class ExternalMenuMigration {
    private ExternalMenuMigration() {}
    public static void migrate(JavaPlugin plugin) {
        try {
            var path = plugin.getDataFolder().toPath().resolve("menus/main.yml");
            var yaml = new YamlConfiguration(); yaml.load(path.toFile());
            var defaults = bundled(plugin, "menus/main.yml");
            boolean newlyAdded = !yaml.contains("external-menu");
            boolean changed = false;
            var categories = yaml.getConfigurationSection("categories");
            if (categories != null && !categories.contains("parachute") && categories.getKeys(false).stream()
                    .noneMatch(id -> "slot:parachute".equalsIgnoreCase(categories.getString(id + ".target"))))
                changed |= copyMissing(defaults, yaml, "categories.parachute");
            for (String section : List.of("external-menu", "effects-menu", "controls.owned-filter", "controls.quality-filter", "controls.effects-unequip"))
                if (!yaml.contains(section)) changed |= copyMissing(defaults, yaml, section);
            var rows = new ArrayList<>(yaml.getStringList("layout"));
            boolean standard = newlyAdded && rows.equals(List.of("MMMWWWGGG", "LCCCCCCCR", "SSSSSSSSS", "SSSSSSSSS", "SSSSSSSSS", "PB..U...N"));
            for (String role : List.of("effects-menu", "owned-filter", "quality-filter")) {
                if (yaml.contains("roles." + role)) continue;
                String preferred = defaults.getString("roles." + role);
                Set<String> used = new HashSet<>();
                Objects.requireNonNull(yaml.getConfigurationSection("roles")).getValues(false).values().forEach(value -> used.add(String.valueOf(value)));
                if (yaml.isConfigurationSection("buttons")) used.addAll(Objects.requireNonNull(yaml.getConfigurationSection("buttons")).getKeys(false));
                String symbol = preferred;
                if (used.contains(symbol)) {
                    symbol = null;
                    for (char candidate = 'a'; candidate <= 'z'; candidate++) if (!used.contains(String.valueOf(candidate))) { symbol = String.valueOf(candidate); break; }
                    if (symbol == null) throw new IllegalArgumentException("没有可用的菜单按钮字符");
                }
                yaml.set("roles." + role, symbol); changed = true;
                String marker = symbol;
                if (!standard && rows.stream().noneMatch(row -> row.contains(marker)) && newlyAdded && !place(rows, yaml, symbol, role.equals("effects-menu")))
                    plugin.getLogger().warning("自定义菜单没有空位，请在 layout 中放置 roles." + role + " 对应的字符 " + symbol);
            }
            if (standard) {
                String effects = yaml.getString("roles.effects-menu");
                rows.set(0, "MMWW.GG" + effects + effects);
                rows.set(5, "PB" + yaml.getString("roles.owned-filter") + yaml.getString("roles.quality-filter") + "U...N");
            }
            for (String section : List.of("spawn-menu", "external-menu.categories.spawn_skin", "external-menu.categories.spawn_effect"))
                if (!yaml.contains(section)) changed |= copyMissing(defaults, yaml, section);
            String split = "external-menu.split-spawn-tab";
            if (!yaml.contains(split)) {
                yaml.set(split, defaults.getBoolean(split, false));
                yaml.setComments(split, defaults.getComments(split));
                changed = true;
            }
            if (!rows.equals(yaml.getStringList("layout"))) { yaml.set("layout", rows); changed = true; }
            changed |= ensureSpawnTab(yaml);
            if (changed) {
                var backup = path.resolveSibling("main.yml.before-effects.bak");
                if (!Files.exists(backup)) Files.copy(path, backup);
                Files.writeString(path, yaml.saveToString(), StandardCharsets.UTF_8);
            }
            try (var files = Files.list(plugin.getDataFolder().toPath().resolve("languages"))) {
                for (var file : files.filter(p -> p.toString().endsWith(".yml")).toList()) {
                    var language = new YamlConfiguration(); language.load(file.toFile());
                    var source = bundled(plugin, "languages/" + file.getFileName());
                    boolean languageChanged = copyMissing(source, language, "external-menu") | copyMissing(source, language, "ownership-filter");
                    if (!language.contains("category.parachute")) {
                        language.set("category.parachute", source.getString("category.parachute", "<!i><gold>Parachutes"));
                        languageChanged = true;
                    }
                    if (!language.contains("command.cosmetic-unavailable") && source.contains("command.cosmetic-unavailable")) {
                        language.set("command.cosmetic-unavailable", source.get("command.cosmetic-unavailable")); languageChanged = true;
                    }
                    if (languageChanged) Files.writeString(file, language.saveToString(), StandardCharsets.UTF_8);
                }
            }
        } catch (Exception error) { throw new IllegalStateException("统一特效菜单配置升级失败", error); }
    }
    // 启动迁移和热重载共用。合并时保留原布局，切回独立入口仍可复用管理员设置的位置。
    static boolean ensureSpawnTab(YamlConfiguration yaml) {
        if (!ExternalMenuConfig.splitSpawnTab(yaml.getConfigurationSection("external-menu"))) return false;
        var rows = new ArrayList<>(yaml.getStringList("layout"));
        String layout = String.join("", rows);
        String marker = yaml.getString("roles.spawn-menu", "");
        if (!marker.isEmpty() && layout.contains(marker)) return false;
        var buttons = yaml.getConfigurationSection("buttons");
        if (buttons != null) for (String key : buttons.getKeys(false)) {
            if (layout.contains(key) && "spawn-menu".equalsIgnoreCase(buttons.getString(key + ".action", "").trim()))
                return false;
        }
        if (marker.isEmpty()) {
            var roles = Objects.requireNonNull(yaml.getConfigurationSection("roles"), "roles 缺失");
            Set<String> used = new HashSet<>();
            roles.getValues(false).values().forEach(value -> used.add(String.valueOf(value)));
            if (buttons != null) used.addAll(buttons.getKeys(false));
            for (char ch : "Zabcdefghijklmnopqrstuvwxyz0123456789".toCharArray()) {
                String candidate = String.valueOf(ch);
                if (!used.contains(candidate) && !layout.contains(candidate)) { marker = candidate; break; }
            }
        }
        if (marker.length() != 1 || !place(rows, yaml, marker, true)) {
            java.util.logging.Logger.getLogger(ExternalMenuMigration.class.getName()).warning(
                    "独立出生点入口没有可用位置，请在 layout 中配置 spawn-menu 或关闭 external-menu.split-spawn-tab");
            return false;
        }
        yaml.set("roles.spawn-menu", marker);
        yaml.set("layout", rows);
        return true;
    }

    private static boolean place(List<String> rows, YamlConfiguration yaml, String symbol, boolean tab) {
        char empty = yaml.getString("roles.empty", ".").charAt(0);
        if (tab && !rows.isEmpty()) {
            int slot = rows.getFirst().indexOf(empty);
            if (slot >= 0) { replace(rows, 0, slot, symbol); return true; }
            for (String role : List.of("legendary-menu", "weapon-menu", "main-menu")) {
                char old = yaml.getString("roles." + role).charAt(0);
                if (rows.getFirst().chars().filter(value -> value == old).count() > 1) {
                    replace(rows, 0, rows.getFirst().lastIndexOf(old), symbol); return true;
                }
            }
        }
        int first = tab ? 0 : rows.size() - 1;
        for (int offset = 0; offset < rows.size(); offset++) {
            int row = Math.floorMod(first + (tab ? offset : -offset), rows.size());
            int slot = rows.get(row).indexOf(empty);
            if (slot >= 0) { replace(rows, row, slot, symbol); return true; }
        }
        if (tab) for (String role : List.of("legendary-menu", "weapon-menu", "main-menu")) {
            char old = yaml.getString("roles." + role).charAt(0);
            String joined = String.join("", rows);
            if (joined.chars().filter(value -> value == old).count() < 2) continue;
            for (int row = 0; row < rows.size(); row++) {
                int slot = rows.get(row).lastIndexOf(old);
                if (slot >= 0) { replace(rows, row, slot, symbol); return true; }
            }
        }
        return false;
    }
    private static void replace(List<String> rows, int row, int slot, String symbol) {
        String value = rows.get(row); rows.set(row, value.substring(0, slot) + symbol + value.substring(slot + 1));
    }
    private static boolean copyMissing(YamlConfiguration from, YamlConfiguration to, String prefix) {
        var section = from.getConfigurationSection(prefix);
        if (section == null) return false;
        boolean changed = false;
        for (String key : section.getKeys(true)) {
            String path = prefix + "." + key;
            if (from.isConfigurationSection(path) || to.contains(path)) continue;
            to.set(path, from.get(path)); to.setComments(path, from.getComments(path)); changed = true;
        }
        if (changed) to.setComments(prefix, from.getComments(prefix));
        return changed;
    }
    private static YamlConfiguration bundled(JavaPlugin plugin, String resource) throws Exception {
        try (var stream = plugin.getResource(resource)) {
            return stream == null ? new YamlConfiguration() : YamlConfiguration.loadConfiguration(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
    }
}
