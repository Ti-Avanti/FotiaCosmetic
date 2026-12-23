package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.config.ContentSnapshot;
import java.util.*;

/** 两种界面共用的草稿状态机；在应用时再次执行当前配置约束。 */
final class MenuFilterController {
    private MenuFilterController() { }
    static List<String> rarityIds(ContentSnapshot c) {
        var result = new ArrayList<String>(); result.add("");
        MenuRarity.catalog(c).ordered().forEach(d -> result.add(d.id()));
        return List.copyOf(result);
    }
    static MenuState normalize(ContentSnapshot c, MenuState state, int pageSize) {
        String rarity = valid(c, state.filters().rarity());
        var draft = state.filters().draft();
        if (draft != null) draft = new MenuFilterState.Draft(ownership(c, state, draft.ownership()), valid(c, draft.rarity()),
                CosmeticMenuData.page(draft.page(), rarityIds(c).size(), pageSize));
        return state.withFilters(new MenuFilterState(rarity, draft));
    }
    static Optional<MenuState> change(ContentSnapshot c, MenuState state, String operation, String id, int pageSize) {
        if (state.view() == MenuView.EFFECTS || state.legendaryOverview()) return Optional.empty();
        state = normalize(c, state, pageSize);
        var draft = state.filters().draft();
        if (operation.equals("open")) {
            draft = new MenuFilterState.Draft(ownership(c, state, state.ownership()), state.filters().rarity(), 0);
        } else {
            if (draft == null) return Optional.empty();
            switch (operation) {
                case "ownership" -> {
                    OwnershipFilter selected;
                    try { selected = OwnershipFilter.valueOf(id.toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException invalid) { return Optional.empty(); }
                    if (selected != ownership(c, state, selected)) return Optional.empty();
                    draft = new MenuFilterState.Draft(selected, draft.rarity(), draft.page());
                }
                case "rarity" -> {
                    if (!id.isEmpty() && !MenuRarity.catalog(c).contains(id)) return Optional.empty();
                    draft = new MenuFilterState.Draft(draft.ownership(), id, draft.page());
                }
                case "previous", "next" -> draft = new MenuFilterState.Draft(draft.ownership(), draft.rarity(),
                        CosmeticMenuData.page(draft.page() + (operation.equals("next") ? 1 : -1), rarityIds(c).size(), pageSize));
                case "reset" -> draft = new MenuFilterState.Draft(ownership(c, state, CosmeticMenuData.defaultOwnership(c, state.view())), "", 0);
                case "cancel" -> { return Optional.of(state.closeFilters()); }
                case "apply" -> {
                    var applied = state.withOwnership(ownership(c, state, draft.ownership())).withFilters(new MenuFilterState(draft.rarity(), null));
                    return Optional.of(applied.setDetail() ? applied.withSetFocus("") : applied);
                }
                default -> { return Optional.empty(); }
            }
        }
        return Optional.of(state.withFilters(new MenuFilterState(state.filters().rarity(), draft)));
    }
    static OwnershipFilter ownership(ContentSnapshot c, MenuState state, OwnershipFilter requested) {
        if (requested == OwnershipFilter.UPGRADED)
            return MenuUpgrade.supportsFilter(c, state) ? requested : OwnershipFilter.OWNED;
        return CosmeticMenuData.showUnowned(c, state) ? requested : OwnershipFilter.OWNED;
    }
    private static String valid(ContentSnapshot c, String rarity) { return rarity.isEmpty() || MenuRarity.catalog(c).contains(rarity) ? rarity : ""; }
}
