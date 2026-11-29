package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.menu.ExternalMenuEntry;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.inventory.ItemStack;

/** 箱子与画布共用本次渲染已筛选、已排序的条目。 */
final class WardrobeEffects {
    private final List<ExternalMenuEntry> entries;
    private final boolean equippedGlow;
    private final Map<Integer, ItemStack> icons = new HashMap<>();
    final Map<String, String> globals;

    WardrobeEffects(MenuState state, List<ExternalMenuEntry> entries, int capacity, boolean equippedGlow) {
        this.entries = List.copyOf(entries);
        this.equippedGlow = equippedGlow;
        globals = Map.of("wardrobe_section", "effects",
                "page", Integer.toString(state.page() + 1),
                "pages", Integer.toString(CosmeticMenuData.pages(entries.size(), capacity)),
                "entries", Integer.toString(entries.size()), "panel_capacity", Integer.toString(capacity),
                "category", state.external().category(), "ownership", state.external().filter().name(),
                "quality", state.external().quality());
    }

    int size() { return entries.size(); }
    String id(int index) { return entries.get(index).id(); }

    ItemStack icon(int index) {
        return icons.computeIfAbsent(index, i -> {
            var entry = entries.get(i);
            var icon = entry.icon();
            if (equippedGlow && entry.equipped()) icon.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
            return icon;
        });
    }
}
