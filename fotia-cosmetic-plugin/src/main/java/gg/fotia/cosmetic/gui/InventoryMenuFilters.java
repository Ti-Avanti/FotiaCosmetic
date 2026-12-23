package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.gui.config.FilterClickAction;
import java.util.*;
import org.bukkit.event.inventory.ClickType;

/** 原筛选按钮直接更新条件；稀有度候选只取当前分类，与拥有筛选相互独立。 */
final class InventoryMenuFilters {
    private InventoryMenuFilters() { }

    static Optional<MenuState> click(ContentSnapshot content, MenuState state, ClickType click) {
        return click(content, state, click, null);
    }

    static Optional<MenuState> click(ContentSnapshot content, MenuState state, ClickType click, PlayerCosmeticSnapshot profile) {
        if (state.view() == MenuView.EFFECTS || state.legendaryOverview() || content.filterMenu() == null) return Optional.empty();
        var action = content.filterMenu().clickActions().get(click);
        if (action == null) return Optional.empty();
        state = CosmeticMenuData.normalize(content, state).closeFilters();
        MenuState next = switch (action) {
            case OWNERSHIP -> {
                var filter = state.ownership().next(CosmeticMenuData.showUnowned(content, state),
                        MenuUpgrade.supportsFilter(content, state));
                yield state.withOwnership(filter);
            }
            case RARITY -> {
                var rarities = rarityIds(content, state, profile);
                String rarity = rarities.get((rarities.indexOf(state.filters().rarity()) + 1) % rarities.size());
                yield state.withRarity(rarity);
            }
            case RESET -> state.withOwnership(MenuFilterController.ownership(content, state,
                    CosmeticMenuData.defaultOwnership(content, state.view()))).withRarity("");
        };
        if (action == FilterClickAction.OWNERSHIP && next.ownership() == state.ownership()) return Optional.empty();
        next = next.withPage(0);
        return Optional.of(next.setDetail() ? next.withSetFocus("") : next);
    }

    static List<String> rarityIds(ContentSnapshot content, MenuState state) {
        return rarityIds(content, state, null);
    }

    static List<String> rarityIds(ContentSnapshot content, MenuState state, PlayerCosmeticSnapshot profile) {
        Set<String> present = new HashSet<>();
        if (state.trimming()) {
            content.armorTrims().patterns().forEach(pattern -> present.add(pattern.rarity()));
        } else if (state.setOverview()) {
            if (SetMenuData.enabled(content) && content.sets() != null) content.sets().level(state.set().id()).stream()
                    .filter(set -> !SetMenuData.members(content, set.id(), profile).isEmpty()).forEach(set -> present.add(set.rarity()));
        } else {
            var target = state.target(content);
            var entries = state.setDetail() ? SetMenuData.members(content, state.set().id())
                    : target == null ? List.<CosmeticDefinition>of() : content.catalog().forTarget(target);
            entries.stream().filter(CosmeticDefinition::obtainable)
                    .map(d -> CosmeticDefinition.appearance(d, profile)).filter(Objects::nonNull)
                    .forEach(item -> present.add(item.rarity()));
        }
        var result = new ArrayList<String>();
        result.add("");
        MenuRarity.catalog(content).ordered().stream().filter(rarity -> present.contains(rarity.id()))
                .forEach(rarity -> result.add(rarity.id()));
        return List.copyOf(result);
    }
}
