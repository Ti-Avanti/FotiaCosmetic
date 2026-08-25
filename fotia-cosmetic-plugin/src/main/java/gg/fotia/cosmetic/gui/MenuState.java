package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.CosmeticTarget;
import gg.fotia.cosmetic.api.model.WeaponTarget;
import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.catalog.CosmeticTargets;
import gg.fotia.cosmetic.gui.config.MenuConfig;

public record MenuState(String categoryId, WeaponType weaponType, int page) {
    public MenuState {
        if (page < 0) {
            page = 0;
        }
        if (weaponType == null) {
            weaponType = WeaponType.SWORD;
        }
    }

    public CosmeticTarget target(MenuConfig config) {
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
        MenuConfig.Category category = config.categories().get(categoryId);
        return category != null && category.target().equalsIgnoreCase("weapons");
    }

    public MenuState withCategory(String categoryId) {
        return new MenuState(categoryId, weaponType, 0);
    }

    public MenuState withWeapon(WeaponType weaponType) {
        return new MenuState(categoryId, weaponType, 0);
    }

    public MenuState withPage(int page) {
        return new MenuState(categoryId, weaponType, page);
    }
}
