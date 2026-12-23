package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.config.ContentSnapshot;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

final class MenuFilterText {
    private MenuFilterText() { }
    static Component ownership(ContentSnapshot c, Player p, OwnershipFilter filter) {
        return c.locales().component(p, filter.languageKey(), Map.of());
    }
    static Map<String, Component> variables(ContentSnapshot c, Player p, MenuState state) {
        return Map.of("filter", ownership(c, p, state.ownership()), "rarity", MenuRarity.name(c, p, state.filters().rarity()),
                "filter_hint", c.locales().component(p, "filter-menu.hint", Map.of()));
    }
    static Component message(ContentSnapshot c, Player p, String key) { return c.locales().component(p, "filter-menu." + key, Map.of()); }

    static void appendClickHints(ContentSnapshot c, Player player, MenuState state, org.bukkit.inventory.ItemStack item) {
        if (item == null) return;
        item.editMeta(meta -> {
            var lore = meta.lore() == null ? new java.util.ArrayList<Component>() : new java.util.ArrayList<>(meta.lore());
            c.filterMenu().clickActions().forEach((click, action) -> {
                String key = action.languageKey();
                if (action == gg.fotia.cosmetic.gui.config.FilterClickAction.OWNERSHIP) {
                    if (MenuUpgrade.supportsFilter(c, state)) key = "filter-controls.ownership-upgraded";
                    else if (!CosmeticMenuData.showUnowned(c, state)) key = "filter-menu.locked";
                }
                var variables = Map.of("click", c.locales().component(player, "filter-controls.click." + click.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-'), Map.of()),
                        "action", c.locales().component(player, key, Map.of()));
                lore.add(c.locales().component(c.locales().localeOf(player), c.filterMenu().hintKey(), Map.of(), variables));
            });
            meta.lore(lore);
        });
    }
}
