package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.*;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.catalog.CosmeticTargets;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.gui.config.MenuItemTemplate;
import java.util.List;
import org.bukkit.entity.Player;

/** 箱子和 FutureUI 共用分类、过滤和分页规则。 */
final class CosmeticMenuData {
    private CosmeticMenuData() {}
    record Category(String id, CosmeticTarget target, MenuItemTemplate selected, MenuItemTemplate unselected) {}

    static List<Category> categories(ContentSnapshot c, MenuView view) {
        return switch (view) {
            case EFFECTS -> c.menu().external().categories().values().stream()
                    .map(v -> new Category(v.id(), null, v.selected(), v.unselected())).toList();
            case MAIN -> c.menu().categories().values().stream()
                    .map(v -> new Category(v.id(), CosmeticTargets.parse(v.target()), v.selected(), v.unselected())).toList();
            case WEAPONS -> c.weaponMenu().weaponTabs().values().stream()
                    .map(v -> new Category(v.weaponType().name().toLowerCase(java.util.Locale.ROOT),
                            new WeaponTarget(v.weaponType()), v.selected(), v.unselected())).toList();
            case LEGENDARY -> c.legendaryMenu().weapons().values().stream()
                    .map(v -> new Category(v.id(), v.target(), v.selected(), v.unselected())).toList();
        };
    }

    static MenuState normalize(ContentSnapshot c, MenuState requested) {
        MenuState state = requested == null ? MenuState.main(c.menu().categories().keySet().iterator().next()) : requested;
        var categories = categories(c, state.view());
        String selected = state.selectedCategory();
        if (state.view() == MenuView.LEGENDARY) {
            if (!state.legendaryOverview() && categories.stream().noneMatch(v -> v.id().equals(selected)))
                state = state.legendaryOverviewState();
        } else if (!categories.isEmpty() && categories.stream().noneMatch(v -> v.id().equals(selected))) {
            state = select(state, categories.getFirst().id());
        }
        return state;
    }

    static MenuState select(MenuState state, String category) {
        return switch (state.view()) {
            case EFFECTS -> state.withExternal(new ExternalMenuState(category, state.external().ownedOnly(), "")).withPage(0);
            case MAIN -> state.withCategory(category);
            case WEAPONS -> state.withWeapon(WeaponType.valueOf(category.toUpperCase(java.util.Locale.ROOT)));
            case LEGENDARY -> state.withLegendary(category);
        };
    }

    static List<CosmeticDefinition> entries(ContentSnapshot c, PlayerCosmeticSnapshot profile, MenuState state) {
        CosmeticTarget target = state.target(c);
        if (target == null) return List.of();
        boolean showUnowned = switch (state.view()) {
            case EFFECTS -> false;
            case MAIN -> c.menu().showUnowned();
            case WEAPONS -> c.weaponMenu().showUnowned();
            case LEGENDARY -> true;
        };
        return c.catalog().forTarget(target).stream()
                .filter(v -> showUnowned || profile.ownedCosmetics().contains(v.id())).toList();
    }

    static int entryCount(ContentSnapshot c, PlayerCosmeticSnapshot profile, MenuState state) {
        return state.legendaryOverview() ? c.legendaryMenu().weapons().size() : entries(c, profile, state).size();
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
