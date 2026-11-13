package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.rarity.RarityCatalog;
import java.util.*;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

final class MenuRarity {
    private MenuRarity() { }
    static RarityCatalog catalog(ContentSnapshot c) { return c.rarities() == null ? RarityCatalog.empty() : c.rarities(); }
    static boolean matches(MenuState state, String rarity) { return state.filters().rarity().isEmpty() || state.filters().rarity().equals(RarityCatalog.id(rarity)); }
    static Comparator<CosmeticDefinition> order(ContentSnapshot c) {
        // 目录已按 sort-order、ID 排序；稳定排序只增加品质优先级。
        return Comparator.comparingInt((CosmeticDefinition d) -> catalog(c).rank(d.rarity()));
    }
    static Component name(ContentSnapshot c, Player player, String id) {
        if (id.isEmpty()) return c.locales().component(player, "filter-menu.all-rarities", Map.of());
        var definition = catalog(c).find(id);
        if (!definition.nameKey().isBlank()) return c.locales().component(player, definition.nameKey(), Map.of());
        return definition.text().name(c.locales().localeOf(player), c.settings().defaultLocale())
                .map(c.locales()::parse).orElse(Component.text(id));
    }
    static Component label(ContentSnapshot c, Player player, String id) {
        return catalog(c).find(id).showLabel()
                ? c.locales().component(c.locales().localeOf(player), "filter-menu.rarity-line", Map.of(), Map.of("rarity", name(c, player, RarityCatalog.id(id))))
                : Component.empty();
    }
    static void append(ContentSnapshot c, Player player, String id, ItemStack item) {
        if (item == null || !catalog(c).find(id).showLabel()) return;
        item.editMeta(meta -> {
            var lore = meta.lore() == null ? new ArrayList<Component>() : new ArrayList<>(meta.lore());
            lore.add(label(c, player, id)); meta.lore(lore);
        });
    }
}
