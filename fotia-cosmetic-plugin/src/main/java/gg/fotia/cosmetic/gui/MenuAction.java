package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.WeaponType;

public sealed interface MenuAction permits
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
        MenuAction.Close {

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
}
