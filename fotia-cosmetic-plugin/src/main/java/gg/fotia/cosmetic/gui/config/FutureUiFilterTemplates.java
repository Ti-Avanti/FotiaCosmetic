package gg.fotia.cosmetic.gui.config;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** 随 FotiaCosmetic 交付筛选模板；仅增量适配可识别的内置衣橱结构。 */
public final class FutureUiFilterTemplates {
    private FutureUiFilterTemplates() { }
    public static void installAsync(JavaPlugin plugin, boolean enabled) {
        if (!enabled) return;
        var futureUi = plugin.getServer().getPluginManager().getPlugin("FutureUI");
        if (futureUi == null) return;
        Path directory = futureUi.getDataFolder().toPath().resolve("templates/integrations/fotiacosmetic");
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                Files.createDirectories(directory);
                boolean changed = false;
                Path template = directory.resolve("filters_unified.yml");
                if (!Files.exists(template)) {
                    try (var stream = Objects.requireNonNull(plugin.getResource("futureui/filters_unified.yml"))) {
                        Files.copy(stream, template);
                    }
                    changed = true;
                }
                for (String name : List.of("page_unified", "page_unified_compact", "entry_unified", "entry_unified_compact", "entry_grid", "entry_cards_compact")) {
                    Path file = directory.resolve(name + ".yml");
                    if (!Files.isRegularFile(file)) continue;
                    var yaml = new YamlConfiguration(); yaml.load(file.toFile());
                    boolean updated;
                    if (name.startsWith("page_")) {
                        var components = yaml.get("components"); updated = upgradePage(components);
                        if (updated) yaml.set("components", components);
                    } else {
                        var children = yaml.get("children"); updated = upgradeTooltips(children);
                        if (updated) yaml.set("children", children);
                    }
                    if (!updated) continue;
                    Path backup = file.resolveSibling(file.getFileName() + ".before-unified-filters.bak");
                    if (!Files.exists(backup)) Files.copy(file, backup);
                    Files.writeString(file, yaml.saveToString(), StandardCharsets.UTF_8);
                    changed = true;
                }
                if (changed && plugin.isEnabled()) reloadWhenReady(plugin);
            } catch (Exception error) { plugin.getLogger().severe("安装 FutureUI 筛选模板失败：" + error.getMessage()); }
        });
    }

    private static void reloadWhenReady(JavaPlugin plugin) {
        new org.bukkit.scheduler.BukkitRunnable() {
            private int attempts;
            @Override public void run() {
                if (!plugin.isEnabled() || !plugin.getServer().getPluginManager().isPluginEnabled("FutureUI")) { cancel(); return; }
                // FutureUI 异步初始化资源后才发布服务，启动中发重载会与原加载任务冲突。
                if (plugin.getServer().getServicesManager().load(gg.fotia.futureui.api.FutureUIService.class) != null) {
                    cancel();
                    plugin.getLogger().info("已安装统一筛选模板；原衣橱模板已备份，正在重载 FutureUI 菜单。");
                    plugin.getServer().dispatchCommand(plugin.getServer().getConsoleSender(), "futureui reload");
                } else if (++attempts >= 120) {
                    cancel(); plugin.getLogger().warning("筛选模板已安装；FutureUI 尚未就绪，请在其恢复后执行 futureui reload。");
                }
            }
        }.runTaskTimer(plugin, 20L, 20L);
    }

    static boolean upgradePage(Object value) {
        boolean updated = wrapPanel(value);
        if (updated) updateControls(value);
        return updated;
    }
    @SuppressWarnings("unchecked")
    private static boolean wrapPanel(Object value) {
        if (value instanceof Map<?, ?> raw) {
            var node = (Map<String, Object>) raw;
            if ("selection_panel".equals(node.get("id")) && node.get("children") instanceof List<?> children) {
                var ids = children.stream().filter(Map.class::isInstance).map(Map.class::cast).map(m -> m.get("id")).toList();
                if (ids.contains("filter_panel")) return false;
                if (!ids.containsAll(List.of("category_navigation", "toolbar", "selection_items", "paging"))) return false;
                var browse = new LinkedHashMap<String, Object>();
                browse.put("id", "browse_panel"); browse.put("type", "column"); browse.put("gap", node.getOrDefault("gap", 0));
                browse.put("visible", condition(false)); browse.put("children", children);
                var filter = new LinkedHashMap<String, Object>();
                filter.put("id", "filter_panel"); filter.put("template", "integrations/fotiacosmetic/filters_unified"); filter.put("visible", condition(true));
                node.put("children", List.of(browse, filter)); node.put("gap", 0);
                return true;
            }
            boolean changed = false;
            for (Object child : new ArrayList<>(node.values())) changed |= wrapPanel(child);
            return changed;
        }
        if (value instanceof List<?> list) { boolean changed = false; for (Object child : list) changed |= wrapPanel(child); return changed; }
        return false;
    }
    @SuppressWarnings("unchecked")
    private static void updateControls(Object value) {
        if (value instanceof Map<?, ?> raw) {
            var node = (Map<String, Object>) raw;
            if ("ownership".equals(node.get("id"))) {
                node.put("text", "<!i>{item.filter-label}");
                node.put("tooltip", List.of("<!i>{item.filter-summary}", "<!i>{item.filter-hint}"));
            }
            if (Set.of("main_tab", "weapons_tab", "legendary_tab", "layout_choice").contains(Objects.toString(node.get("id"), ""))) {
                Object enabled = node.get("enabled");
                node.put("enabled", enabled == null ? condition(false) : Map.of("type", "all", "conditions", List.of(enabled, condition(false))));
            }
            for (Object child : node.values()) updateControls(child);
        } else if (value instanceof List<?> list) for (Object child : list) updateControls(child);
    }
    @SuppressWarnings("unchecked")
    private static boolean upgradeTooltips(Object value) {
        if (value instanceof Map<?, ?> raw) {
            var node = (Map<String, Object>) raw; boolean changed = false;
            if (node.get("tooltip") instanceof List<?> tooltip && tooltip.contains("<!i>{item.name}") && !tooltip.contains("<!i>{item.rarity-label}")) {
                var lines = new ArrayList<Object>(tooltip); lines.add("<!i>{item.rarity-label}"); node.put("tooltip", lines); changed = true;
            }
            for (Object child : node.values()) changed |= upgradeTooltips(child);
            return changed;
        }
        if (value instanceof List<?> list) { boolean changed = false; for (Object child : list) changed |= upgradeTooltips(child); return changed; }
        return false;
    }
    private static Map<String, Object> condition(boolean open) { return Map.of("type", "equals", "input", "{item.filter-open}", "output", Boolean.toString(open)); }
}
