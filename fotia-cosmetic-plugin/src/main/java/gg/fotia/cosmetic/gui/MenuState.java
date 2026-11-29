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
        ExternalMenuState external,
        OwnershipFilter ownership,
        SetMenuState set,
        MenuFilterState filters
) {
    public MenuState(MenuView view, String categoryId, WeaponType weaponType, int page, int categoryPage,
                     String legendaryId, ExternalMenuState external, OwnershipFilter ownership, SetMenuState set) {
        this(view, categoryId, weaponType, page, categoryPage, legendaryId, external, ownership, set, MenuFilterState.empty());
    }

    public MenuState {
        filters = filters == null ? MenuFilterState.empty() : filters;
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
        ownership = ownership == null ? OwnershipFilter.ALL : ownership;
        set = set == null ? SetMenuState.empty() : set;
    }

    public MenuState(MenuView view, String categoryId, WeaponType weaponType, int page,
                     int categoryPage, String legendaryId, ExternalMenuState external, OwnershipFilter ownership) {
        this(view, categoryId, weaponType, page, categoryPage, legendaryId, external, ownership, SetMenuState.empty(), MenuFilterState.empty());
    }

    public MenuState(MenuView view, String categoryId, WeaponType weaponType, int page,
                     int categoryPage, String legendaryId, ExternalMenuState external) {
        this(view, categoryId, weaponType, page, categoryPage, legendaryId, external, OwnershipFilter.ALL);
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
        if (view == MenuView.EFFECTS || sets()) return null;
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
        if (sets()) return setDetail() && SetMenuData.member(content, set.id(), set.focused()).isPresent()
                ? content.catalog().find(set.focused()).map(gg.fotia.cosmetic.catalog.CosmeticDefinition::target).orElse(null) : null;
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
        return new MenuState(MenuView.LEGENDARY, categoryId, weaponType, 0, weaponTypePage, id, external, ownership, set, filters);
    }

    public boolean legendaryOverview() {
        return view == MenuView.LEGENDARY && legendaryId.isEmpty();
    }

    public MenuState legendaryOverviewState() {
        return new MenuState(MenuView.LEGENDARY, categoryId, weaponType, 0, 0, "", external, ownership, set, filters);
    }

    public MenuState withSection(MenuView section) {
        return new MenuState(section, categoryId, weaponType, 0, 0, legendaryId, external, ownership, set, filters);
    }

    public MenuState withCategoryPage(int value) {
        return new MenuState(view, categoryId, weaponType, page, value, legendaryId, external, ownership, set, filters);
    }

    public boolean weapons(MenuConfig config) {
        if (view == MenuView.WEAPONS) {
            return true;
        }
        MenuConfig.Category category = config.categories().get(categoryId);
        return category != null && category.target().equalsIgnoreCase("weapons");
    }

    public MenuState withCategory(String categoryId) {
        return new MenuState(MenuView.MAIN, categoryId, weaponType, 0, weaponTypePage, legendaryId, external, ownership, SetMenuState.empty(), filters);
    }

    public MenuState withWeapon(WeaponType weaponType) {
        return new MenuState(view, categoryId, weaponType, 0, weaponTypePage, legendaryId, external, ownership, set, filters);
    }

    public MenuState withPage(int page) {
        return new MenuState(view, categoryId, weaponType, page, weaponTypePage, legendaryId, external, ownership, set, filters);
    }

    public MenuState withExternal(ExternalMenuState value) {
        return new MenuState(MenuView.EFFECTS, categoryId, weaponType, page, weaponTypePage, legendaryId, value, ownership, set, filters);
    }

    public MenuState withWeaponTypePage(int weaponTypePage, WeaponType weaponType) {
        return new MenuState(view, categoryId, weaponType, 0, weaponTypePage, legendaryId, external, ownership, set, filters);
    }

    public MenuState openWeapons() {
        return new MenuState(MenuView.WEAPONS, categoryId, WeaponType.SWORD, 0, 0, legendaryId, external, ownership, set, filters);
    }

    public MenuState backToMain() {
        return new MenuState(MenuView.MAIN, categoryId, weaponType, 0, 0, legendaryId, external, ownership, set, filters);
    }
    public MenuState withOwnership(OwnershipFilter filter) {
        return new MenuState(view, categoryId, weaponType, 0, weaponTypePage, legendaryId, external, filter, set, filters);
    }


    public boolean sets() { return view == MenuView.MAIN && gg.fotia.cosmetic.gui.config.SetMenuConfig.CATEGORY_ID.equals(categoryId); }
    public boolean trimming() { return sets() && set.trim() != null; }
    public boolean setOverview() { return sets() && !trimming() && set.id().isEmpty(); }
    public boolean setDetail() { return sets() && !trimming() && !set.id().isEmpty(); }
    MenuState withTrim(TrimMenuState next, int nextPage) {
        var parent = trimming() ? set : new SetMenuState("", page, ownership, "", filters.rarity());
        return new MenuState(view, categoryId, weaponType, nextPage, weaponTypePage, legendaryId, external,
                ownership, new SetMenuState("", parent.overviewPage(), parent.overviewOwnership(), "", parent.overviewRarity(), next), filters);
    }
    MenuState discardTrimDraft() {
        var trim = set.trim();
        return trimming() && trim.colors() ? withTrim(TrimMenuState.patterns(trim.slot()), trim.patternPage()) : this;
    }
    public MenuState withSet(String id) {
        return new MenuState(MenuView.MAIN, gg.fotia.cosmetic.gui.config.SetMenuConfig.CATEGORY_ID, weaponType,
                0, weaponTypePage, legendaryId, external, ownership, new SetMenuState(id, page, ownership, "", filters.rarity()), MenuFilterState.empty());
    }
    public MenuState withSetFocus(String id) {
        return new MenuState(view, categoryId, weaponType, page, weaponTypePage, legendaryId, external, ownership,
                new SetMenuState(set.id(), set.overviewPage(), set.overviewOwnership(), id, set.overviewRarity()), filters);
    }
    public MenuState setOverviewState() {
        return new MenuState(MenuView.MAIN, gg.fotia.cosmetic.gui.config.SetMenuConfig.CATEGORY_ID, weaponType,
                set.overviewPage(), weaponTypePage, legendaryId, external, set.overviewOwnership(), SetMenuState.empty(), new MenuFilterState(set.overviewRarity(), null));
    }
    public boolean filtering() { return filters.draft() != null; }
    public MenuState withFilters(MenuFilterState value) {
        return new MenuState(view, categoryId, weaponType, page, weaponTypePage, legendaryId, external, ownership, set, value);
    }
    public MenuState withRarity(String rarity) { return withFilters(new MenuFilterState(rarity, filters.draft())); }
    public MenuState closeFilters() { return withFilters(new MenuFilterState(filters.rarity(), null)); }

}
