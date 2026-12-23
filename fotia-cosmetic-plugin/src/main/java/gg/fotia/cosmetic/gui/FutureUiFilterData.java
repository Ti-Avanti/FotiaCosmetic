package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.futureui.config.Node;
import java.util.*;
import org.bukkit.entity.Player;

final class FutureUiFilterData {
    private FutureUiFilterData() { }
    static Map<String, Object> page(ContentSnapshot c, Player p, MenuState state) {
        var data = new LinkedHashMap<String, Object>();
        data.put("filter-open", state.filtering()); data.put("browse-open", !state.filtering());
        for (String key : List.of("title", "ownership-title", "rarity-title", "apply", "reset", "back", "hint"))
            data.put("filter-" + key, MenuFilterText.message(c, p, key));
        data.put("filter-label", MenuFilterText.message(c, p, "open"));
        data.put("filter-previous-label", MenuFilterText.message(c, p, "previous"));
        data.put("filter-next-label", MenuFilterText.message(c, p, "next"));
        data.put("filter-summary", MenuFilterText.ownership(c, p, state.ownership()).append(net.kyori.adventure.text.Component.text(" · "))
                .append(MenuRarity.name(c, p, state.filters().rarity())));
        var draft = state.filters().draft();
        int page = draft == null ? 0 : draft.page();
        int pages = CosmeticMenuData.pages(MenuFilterController.rarityIds(c).size(), c.filterMenu().futureUiPageSize());
        data.put("filter-page", page + 1); data.put("filter-pages", pages);
        data.put("filter-previous", page > 0); data.put("filter-next", page + 1 < pages);
        return data;
    }
    static List<Node> ownership(ContentSnapshot c, Player p, MenuState state) {
        if (!state.filtering()) return List.of();
        return Arrays.stream(OwnershipFilter.values())
                .filter(filter -> filter != OwnershipFilter.UPGRADED || MenuUpgrade.supportsFilter(c, state))
                .map(filter -> Node.of(Map.of(
                "id", filter.name(), "name", MenuFilterText.ownership(c, p, filter),
                "selected", filter == state.filters().draft().ownership(),
                "enabled", filter == MenuFilterController.ownership(c, state, filter),
                "hint", MenuFilterText.message(c, p, filter == MenuFilterController.ownership(c, state, filter) ? "choice" : "locked")))).toList();
    }
    static List<Node> rarities(ContentSnapshot c, Player p, MenuState state) {
        if (!state.filtering()) return List.of();
        int size = c.filterMenu().futureUiPageSize(); var draft = state.filters().draft();
        return MenuFilterController.rarityIds(c).stream().skip((long) draft.page() * size).limit(size)
                .map(id -> Node.of(Map.of("id", id, "name", MenuRarity.name(c, p, id), "selected", id.equals(draft.rarity())))).toList();
    }
}
