package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.WeaponType;

public sealed interface MenuAction permits
        MenuAction.SelectSection, MenuAction.OpenSpawn,
        MenuAction.SelectExternalCategory,
        MenuAction.SelectExternal,
        MenuAction.OwnedFilter,
        MenuAction.QualityFilter,
        MenuAction.SelectLegendary,
        MenuAction.SelectSet,
        MenuAction.Trim,
        MenuAction.SelectCategory,
        MenuAction.SelectWeapon,
        MenuAction.OpenWeapons,
        MenuAction.BackToMain,
        MenuAction.SelectCosmetic,
        MenuAction.PreviousWeaponTypePage,
        MenuAction.NextWeaponTypePage,
        MenuAction.PreviousPage,
        MenuAction.NextPage,
        MenuAction.Unequip,
        MenuAction.Back,
        MenuAction.Close {

    record OpenSpawn() implements MenuAction {}
    record SelectSection(MenuView view) implements MenuAction {}
    record SelectExternalCategory(String id) implements MenuAction {}
    record SelectExternal(String id) implements MenuAction {}
    record OwnedFilter() implements MenuAction {}
    record QualityFilter() implements MenuAction {}
    record SelectLegendary(String itemId) implements MenuAction {}
    record SelectSet(String id) implements MenuAction {}
    record Trim(Kind kind, String id) implements MenuAction {
        enum Kind { SETS, TRIMS, SLOT, PATTERN, COLOR, APPLY }
    }

    record SelectCategory(String categoryId) implements MenuAction {
    }

    record SelectWeapon(WeaponType weaponType) implements MenuAction {
    }

    record OpenWeapons() implements MenuAction {
    }

    record BackToMain() implements MenuAction {
    }

    record SelectCosmetic(String cosmeticId) implements MenuAction {
    }

    record PreviousWeaponTypePage() implements MenuAction {
    }

    record NextWeaponTypePage() implements MenuAction {
    }

    record PreviousPage() implements MenuAction {
    }

    record NextPage() implements MenuAction {
    }

    record Unequip() implements MenuAction {
    }

    record Close() implements MenuAction {
    }

    record Back() implements MenuAction {
    }
}
