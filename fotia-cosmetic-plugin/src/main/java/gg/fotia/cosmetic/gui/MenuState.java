package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.CosmeticTarget;
import gg.fotia.cosmetic.api.model.WeaponTarget;
import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.catalog.CosmeticTargets;
import gg.fotia.cosmetic.gui.config.MenuConfig;

public record MenuState(
        MenuView view,
        String categoryId,
        WeaponType weaponType,
        int page,
        int weaponTypePage
) {
    public MenuState {
        if (view == null) {
            view = MenuView.MAIN;
        }
        if (page < 0) {
            page = 0;
        }
        if (weaponTypePage < 0) {
            weaponTypePage = 0;
        }
        if (weaponType == null) {
            weaponType = WeaponType.SWORD;
        }
    }

    public MenuState(String categoryId, WeaponType weaponType, int page) {
        this(MenuView.MAIN, categoryId, weaponType, page, 0);
    }

    public static MenuState main(String categoryId) {
        return new MenuState(MenuView.MAIN, categoryId, WeaponType.SWORD, 0, 0);
    }

    public CosmeticTarget target(MenuConfig config) {
        if (view == MenuView.WEAPONS) {
            return new WeaponTarget(weaponType);
        }
        MenuConfig.Category category = config.categories().get(categoryId);
        if (category == null) {
            throw new IllegalArgumentException("菜单分类不存在：" + categoryId);
        }
        if (category.target().equalsIgnoreCase("weapons")) {
            return new WeaponTarget(weaponType);
        }
        return CosmeticTargets.parse(category.target());
    }

    public boolean weapons(MenuConfig config) {
        if (view == MenuView.WEAPONS) {
            return true;
        }
        MenuConfig.Category category = config.categories().get(categoryId);
        return category != null && category.target().equalsIgnoreCase("weapons");
    }

    public MenuState withCategory(String categoryId) {
        return new MenuState(MenuView.MAIN, categoryId, weaponType, 0, 0);
    }

    public MenuState withWeapon(WeaponType weaponType) {
        return new MenuState(view, categoryId, weaponType, 0, weaponTypePage);
    }

    public MenuState withPage(int page) {
        return new MenuState(view, categoryId, weaponType, page, weaponTypePage);
    }

    public MenuState withWeaponTypePage(int weaponTypePage, WeaponType weaponType) {
        return new MenuState(view, categoryId, weaponType, 0, weaponTypePage);
    }

    public MenuState openWeapons() {
        return new MenuState(MenuView.WEAPONS, categoryId, WeaponType.SWORD, 0, 0);
    }

    public MenuState backToMain() {
        return new MenuState(MenuView.MAIN, categoryId, weaponType, 0, 0);
    }
}
