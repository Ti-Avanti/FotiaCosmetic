package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.config.ContentSnapshot;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

final class OwnershipFilterText {
    private OwnershipFilterText() { }
    static Map<String, Component> variables(ContentSnapshot content, Player player, OwnershipFilter filter, boolean locked) {
        var locales = content.locales(); var locale = locales.localeOf(player);
        return Map.of("filter", locales.component(locale, filter.languageKey(), Map.of(), Map.of()),
                "filter_hint", locales.component(locale, locked ? "ownership-filter.locked" : "ownership-filter.cycle", Map.of(), Map.of()));
    }
}
