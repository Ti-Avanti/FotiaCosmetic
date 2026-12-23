package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.*;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.catalog.CosmeticTargets;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.gui.config.MenuItemTemplate;
import gg.fotia.cosmetic.sets.CosmeticSetDefinition;
import java.util.List;
import org.bukkit.entity.Player;

/** 箱子和 FutureUI 共用分类、过滤和分页规则。 */
final class CosmeticMenuData {
    private CosmeticMenuData() {}
    record Category(String id, CosmeticTarget target, MenuItemTemplate selected, MenuItemTemplate unselected) {}

    static MenuState initial(ContentSnapshot c, MenuView view) {
        return MenuState.main(c.menu().categories().keySet().iterator().next())
                .withSection(view).withOwnership(defaultOwnership(c, view));
    }

    static OwnershipFilter defaultOwnership(ContentSnapshot c, MenuView view) {
        boolean ownedOnly = switch (view) {
            case MAIN -> c.menu().defaultOwnedOnly();
            case WEAPONS -> c.weaponMenu().defaultOwnedOnly();
            case LEGENDARY, EFFECTS -> false;
        };
        return ownedOnly ? OwnershipFilter.OWNED : OwnershipFilter.ALL;
    }

    static List<Category> categories(ContentSnapshot c, MenuView view) {
        return switch (view) {
            case EFFECTS -> c.menu().external().categories().values().stream()
                    .map(v -> new Category(v.id(), null, v.selected(), v.unselected())).toList();
            case MAIN -> SetMenuData.categories(c);
            case WEAPONS -> c.weaponMenu().weaponTabs().values().stream()
                    .map(v -> new Category(v.weaponType().name().toLowerCase(java.util.Locale.ROOT),
                            new WeaponTarget(v.weaponType()), v.selected(), v.unselected())).toList();
            case LEGENDARY -> c.legendaryMenu().weapons().values().stream()
                    .map(v -> new Category(v.id(), v.target(), v.selected(), v.unselected())).toList();
        };
    }

    static MenuState normalize(ContentSnapshot c, MenuState requested) {
        MenuState state = requested == null ? initial(c, MenuView.MAIN) : requested;
        if (state.trimming()) {
            var trim = state.set().trim();
            if (c.armorTrims() == null || !c.armorTrims().enabled()) state = state.parentSetState();
            else if (trim.colors() && c.armorTrims().pattern(trim.pattern()) == null)
                state = state.withTrim(TrimMenuState.patterns(trim.slot()), trim.patternPage());
        }
        // 配置重载后，只保留仍然有效的上级路径，避免把已移动的套装当作原菜单的子项。
        while (state.insideSet() && !SetMenuData.validPath(c, state)) state = state.parentSetState();
        var categories = categories(c, state.view());
        String selected = state.selectedCategory();
        if (state.view() == MenuView.LEGENDARY) {
            if (!state.legendaryOverview() && categories.stream().noneMatch(v -> v.id().equals(selected)))
                state = state.legendaryOverviewState();
        } else if (!categories.isEmpty() && categories.stream().noneMatch(v -> v.id().equals(selected))) {
            state = select(state, categories.getFirst().id());
        }
        if (state.view() != MenuView.EFFECTS) {
            var allowed = MenuFilterController.ownership(c, state, state.ownership());
            if (state.ownership() != allowed) state = state.withOwnership(allowed);
        }
        return MenuFilterController.normalize(c, state, 1);
    }

    static MenuState select(MenuState state, String category) {
        return switch (state.view()) {
            case EFFECTS -> state.withExternal(new ExternalMenuState(category, state.external().filter(), "")).withPage(0);
            case MAIN -> state.withCategory(category);
            case WEAPONS -> state.withWeapon(WeaponType.valueOf(category.toUpperCase(java.util.Locale.ROOT)));
            case LEGENDARY -> state.withLegendary(category);
        };
    }

    static List<CosmeticDefinition> entries(ContentSnapshot c, PlayerCosmeticSnapshot profile, MenuState state) {
        if (state.trimming()) return List.of();
        if (state.sets()) return state.setOverview() ? List.of() : SetMenuData.entries(c, profile, state);
        CosmeticTarget target = state.target(c);
        if (target == null) return List.of();
        OwnershipFilter filter = MenuFilterController.ownership(c, state, state.ownership());
        return c.catalog().forTarget(target).stream().filter(CosmeticDefinition::obtainable)
                .map(d -> CosmeticDefinition.appearance(d, profile)).filter(java.util.Objects::nonNull)
                .filter(v -> filter.matches(profile, v.id()))
                .filter(v -> MenuRarity.matches(state, v.rarity())).sorted(MenuRarity.order(c)).toList();
    }

    static boolean showUnowned(ContentSnapshot c, MenuState state) {
        if (state.sets() && SetMenuData.enabled(c)) return SetMenuData.layout(c, state).showUnowned();
        return switch (state.view()) {
            case EFFECTS -> false;
            case MAIN -> c.menu().showUnowned();
            case WEAPONS -> c.weaponMenu().showUnowned();
            case LEGENDARY -> true;
        };
    }

    /** 页数和槽位取同一份筛选结果，避免限时条目恰好到期时数量与列表不一致。 */
    record Listing(List<CosmeticDefinition> items, List<CosmeticSetDefinition> covers, int count) {}

    static Listing listing(ContentSnapshot c, PlayerCosmeticSnapshot profile, MenuState state) {
        if (state.setOverview()) {
            var covers = SetMenuData.covers(c, profile, state);
            return new Listing(List.of(), covers, covers.size());
        }
        if (state.legendaryOverview()) return new Listing(List.of(), List.of(), c.legendaryMenu().weapons().size());
        var items = entries(c, profile, state);
        return new Listing(items, List.of(), items.size());
    }

    static String selected(PlayerCosmeticSnapshot p, CosmeticTarget target) {
        return target instanceof SlotTarget slot ? p.equippedCosmetics().get(slot.slot())
                : target instanceof WeaponTarget weapon ? p.weaponSkin(weapon) : null;
    }

    static boolean hidden(ContentSnapshot c, Player p, CosmeticTarget target) {
        if (target == null) return false;
        // 专属武器菜单保存跨服预选，不能由大厅服的本地显示策略清除或阻断。
        if (target instanceof WeaponTarget weapon && weapon.itemScoped()) return false;
        RenderMode mode = target instanceof SlotTarget slot
                ? c.displayPolicy().mode(c.settings().serverId(), p.getWorld().getName(), slot.slot())
                : c.displayPolicy().weaponMode(c.settings().serverId(), p.getWorld().getName(), ((WeaponTarget) target).weaponType());
        return mode == RenderMode.HIDDEN;
    }

    static int pages(int count, int size) { return Math.max(1, (count + size - 1) / size); }
    static int page(int requested, int count, int size) { return Math.clamp(requested, 0, pages(count, size) - 1); }
}
