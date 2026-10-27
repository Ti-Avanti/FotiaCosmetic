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
        int weaponTypePage,
        String legendaryId,
        ExternalMenuState external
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
        legendaryId = legendaryId == null ? "" : legendaryId;
        external = external == null ? ExternalMenuState.empty() : external;
    }

    public MenuState(MenuView view, String categoryId, WeaponType weaponType, int page, int categoryPage, String legendaryId) {
        this(view, categoryId, weaponType, page, categoryPage, legendaryId, ExternalMenuState.empty());
    }

    public MenuState(MenuView view, String categoryId, WeaponType weaponType, int page, int categoryPage) {
        this(view, categoryId, weaponType, page, categoryPage, "");
    }

    public MenuState(String categoryId, WeaponType weaponType, int page) {
        this(MenuView.MAIN, categoryId, weaponType, page, 0);
    }

    public static MenuState main(String categoryId) {
        return new MenuState(MenuView.MAIN, categoryId, WeaponType.SWORD, 0, 0);
    }

    public CosmeticTarget target(MenuConfig config) {
        if (view == MenuView.EFFECTS) return null;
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

    public CosmeticTarget target(gg.fotia.cosmetic.config.ContentSnapshot content) {
        if (view == MenuView.LEGENDARY) {
            var entry = content.legendaryMenu().weapons().get(legendaryId);
            return entry == null ? null : entry.target();
        }
        return target(content.menu());
    }

    public String selectedCategory() {
        return switch (view) {
            case MAIN -> categoryId;
            case WEAPONS -> weaponType.name().toLowerCase(java.util.Locale.ROOT);
            case LEGENDARY -> legendaryId;
            case EFFECTS -> external.category();
        };
    }

    public MenuState withLegendary(String id) {
        return new MenuState(MenuView.LEGENDARY, categoryId, weaponType, 0, weaponTypePage, id);
    }

    public boolean legendaryOverview() {
        return view == MenuView.LEGENDARY && legendaryId.isEmpty();
    }

    public MenuState legendaryOverviewState() {
        return new MenuState(MenuView.LEGENDARY, categoryId, weaponType, 0, 0, "");
    }

    public MenuState withSection(MenuView section) {
        return new MenuState(section, categoryId, weaponType, 0, 0, legendaryId, external);
    }

    public MenuState withCategoryPage(int value) {
        return new MenuState(view, categoryId, weaponType, page, value, legendaryId, external);
    }

    public boolean weapons(MenuConfig config) {
        if (view == MenuView.WEAPONS) {
            return true;
        }
        MenuConfig.Category category = config.categories().get(categoryId);
        return category != null && category.target().equalsIgnoreCase("weapons");
    }

    public MenuState withCategory(String categoryId) {
        return new MenuState(MenuView.MAIN, categoryId, weaponType, 0, weaponTypePage, legendaryId);
    }

    public MenuState withWeapon(WeaponType weaponType) {
        return new MenuState(view, categoryId, weaponType, 0, weaponTypePage, legendaryId);
    }

    public MenuState withPage(int page) {
        return new MenuState(view, categoryId, weaponType, page, weaponTypePage, legendaryId, external);
    }

    public MenuState withExternal(ExternalMenuState value) {
        return new MenuState(MenuView.EFFECTS, categoryId, weaponType, page, weaponTypePage, legendaryId, value);
    }

    public MenuState withWeaponTypePage(int weaponTypePage, WeaponType weaponType) {
        return new MenuState(view, categoryId, weaponType, 0, weaponTypePage, legendaryId);
    }

    public MenuState openWeapons() {
        return new MenuState(MenuView.WEAPONS, categoryId, WeaponType.SWORD, 0, 0, legendaryId);
    }

    public MenuState backToMain() {
        return new MenuState(MenuView.MAIN, categoryId, weaponType, 0, 0, legendaryId);
    }
}
