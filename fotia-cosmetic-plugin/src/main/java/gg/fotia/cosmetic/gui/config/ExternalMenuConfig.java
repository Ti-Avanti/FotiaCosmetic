package gg.fotia.cosmetic.gui.config;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;

/** 外部分类的导航、筛选默认值和刷新频率由菜单宿主配置。 */
public record ExternalMenuConfig(boolean enabled, String provider, boolean splitSpawnTab, boolean showUnowned,
                                 boolean defaultOwnedOnly, int refreshTicks, Map<String, Category> categories,
                                 Map<org.bukkit.event.inventory.ClickType, gg.fotia.cosmetic.api.menu.ExternalMenuAction> clickActions,
                                 MenuItemTemplate unavailable, MenuItemTemplate empty, boolean equippedGlow,
                                 List<Integer> categorySlots) {
    public record Category(String id, MenuItemTemplate selected, MenuItemTemplate unselected) {}
    public ExternalMenuConfig {
        categories = Collections.unmodifiableMap(new LinkedHashMap<>(categories));
        clickActions = Map.copyOf(clickActions);
        categorySlots = List.copyOf(categorySlots);
    }
    public static ExternalMenuConfig disabled() { return new ExternalMenuConfig(false, "", false, true, false, 20, Map.of(), Map.of(), null, null, true, List.of()); }
    static boolean splitSpawnTab(ConfigurationSection root) {
        return root != null && root.getBoolean("split-spawn-tab", false);
    }

    public static boolean spawnCategory(String id) {
        return "spawn_skin".equals(id) || "spawn_effect".equals(id);
    }

    public boolean usesSpawnTab(String category) {
        return splitSpawnTab && spawnCategory(category);
    }

    public boolean sameTab(String category, String selected) {
        return !splitSpawnTab || spawnCategory(category) == spawnCategory(selected);
    }

    static ExternalMenuConfig parse(ConfigurationSection root, MenuTemplateParser parser, List<Integer> availableSlots) {
        if (root == null) return disabled();
        String provider = root.getString("provider", "").trim();
        int refresh = root.getInt("refresh-ticks", 20);
        if (!provider.matches("[a-z0-9_.-]+") || refresh < 10 || refresh > 1200) throw new IllegalArgumentException("external-menu 的 provider 或 refresh-ticks 无效");
        var categories = new LinkedHashMap<String, Category>();
        var section = root.getConfigurationSection("categories");
        if (section != null) for (String id : section.getKeys(false)) {
            var value = section.getConfigurationSection(id);
            if (value == null) throw new IllegalArgumentException("external-menu.categories." + id + " 必须是对象");
            categories.put(id, new Category(id, parser.variant(value, "selected", "item"), parser.variant(value, "unselected", "item")));
        }
        if (categories.isEmpty()) throw new IllegalArgumentException("external-menu.categories 不能为空");
        var actions = new java.util.EnumMap<org.bukkit.event.inventory.ClickType, gg.fotia.cosmetic.api.menu.ExternalMenuAction>(org.bukkit.event.inventory.ClickType.class);
        var actionSection = root.getConfigurationSection("click-actions");
        if (actionSection != null) for (String click : actionSection.getKeys(false)) {
            actions.put(org.bukkit.event.inventory.ClickType.valueOf(click.toUpperCase(java.util.Locale.ROOT)),
                    gg.fotia.cosmetic.api.menu.ExternalMenuAction.valueOf(actionSection.getString(click, "").toUpperCase(java.util.Locale.ROOT)));
        }
        if (root.getBoolean("advanced-preview", true) && !actions.isEmpty())
            actions.putIfAbsent(org.bukkit.event.inventory.ClickType.SHIFT_RIGHT, gg.fotia.cosmetic.api.menu.ExternalMenuAction.PREVIEW_ADVANCED);
        if (actions.isEmpty()) throw new IllegalArgumentException("external-menu.click-actions 不能为空");
        var unavailable = root.getConfigurationSection("unavailable");
        var empty = root.getConfigurationSection("empty");
        if (unavailable == null || empty == null) throw new IllegalArgumentException("external-menu 缺少 unavailable/empty 物品配置");
        return new ExternalMenuConfig(root.getBoolean("enabled", true), provider, splitSpawnTab(root), root.getBoolean("show-unowned", true),
                root.getBoolean("default-owned-only", false), refresh, categories, actions, parser.parse(unavailable, true), parser.parse(empty, true),
                root.getBoolean("equipped-glow", true), categorySlots(root, availableSlots));
    }

    /** 仅选择主布局已有的分类格，防止覆盖内容条目或导航按钮。 */
    private static List<Integer> categorySlots(ConfigurationSection root, List<Integer> availableSlots) {
        if (!root.contains("category-slots")) return availableSlots;
        List<?> configured = root.getList("category-slots");
        if (configured == null) throw new IllegalArgumentException("external-menu.category-slots 必须是整数列表");
        if (configured.isEmpty()) return availableSlots;
        var slots = new ArrayList<Integer>();
        var seen = new HashSet<Integer>();
        for (Object value : configured) {
            if (!(value instanceof Integer slot) || !availableSlots.contains(slot) || !seen.add(slot))
                throw new IllegalArgumentException("external-menu.category-slots 只能包含 layout 中不重复的 category 槽位");
            slots.add(slot);
        }
        return slots;
    }
}
