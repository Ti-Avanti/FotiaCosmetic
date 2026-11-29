package gg.fotia.cosmetic.config;

import gg.fotia.cosmetic.catalog.CosmeticCatalog;
import gg.fotia.cosmetic.gui.config.MenuConfig;
import gg.fotia.cosmetic.gui.config.WeaponMenuConfig;
import gg.fotia.cosmetic.item.ItemFactory;
import gg.fotia.cosmetic.item.ItemSourceRegistry;
import gg.fotia.cosmetic.locale.LocaleManager;
import gg.fotia.cosmetic.policy.DisplayPolicy;

public record ContentSnapshot(
        PluginSettings settings,
        LocaleManager locales,
        ItemSourceRegistry itemSources,
        ItemFactory itemFactory,
        CosmeticCatalog catalog,
        DisplayPolicy displayPolicy,
        MenuConfig menu,
        WeaponMenuConfig weaponMenu,
        DefaultCosmetics defaultCosmetics,
        gg.fotia.cosmetic.gui.config.LegendaryMenuConfig legendaryMenu,
        gg.fotia.cosmetic.sets.CosmeticSetCatalog sets,
        gg.fotia.cosmetic.gui.config.SetMenuConfig setMenu,
        gg.fotia.cosmetic.rarity.RarityCatalog rarities,
        gg.fotia.cosmetic.gui.config.FilterMenuConfig filterMenu,
        gg.fotia.cosmetic.trim.ArmorTrimCatalog armorTrims
) {
    public ContentSnapshot(PluginSettings settings, LocaleManager locales, ItemSourceRegistry itemSources,
                           ItemFactory itemFactory, CosmeticCatalog catalog, DisplayPolicy displayPolicy,
                           MenuConfig menu, WeaponMenuConfig weaponMenu, DefaultCosmetics defaults,
                           gg.fotia.cosmetic.gui.config.LegendaryMenuConfig legendaryMenu,
                           gg.fotia.cosmetic.sets.CosmeticSetCatalog sets, gg.fotia.cosmetic.gui.config.SetMenuConfig setMenu) {
        this(settings, locales, itemSources, itemFactory, catalog, displayPolicy, menu, weaponMenu, defaults,
                legendaryMenu, sets, setMenu, gg.fotia.cosmetic.rarity.RarityCatalog.empty(), null, gg.fotia.cosmetic.trim.ArmorTrimCatalog.DISABLED);
    }

    public ContentSnapshot(PluginSettings settings, LocaleManager locales, ItemSourceRegistry itemSources,
                           ItemFactory itemFactory, CosmeticCatalog catalog, DisplayPolicy displayPolicy,
                           MenuConfig menu, WeaponMenuConfig weaponMenu, DefaultCosmetics defaults,
                           gg.fotia.cosmetic.gui.config.LegendaryMenuConfig legendaryMenu, gg.fotia.cosmetic.sets.CosmeticSetCatalog sets,
                           gg.fotia.cosmetic.gui.config.SetMenuConfig setMenu, gg.fotia.cosmetic.rarity.RarityCatalog rarities,
                           gg.fotia.cosmetic.gui.config.FilterMenuConfig filterMenu) {
        this(settings, locales, itemSources, itemFactory, catalog, displayPolicy, menu, weaponMenu, defaults,
                legendaryMenu, sets, setMenu, rarities, filterMenu, gg.fotia.cosmetic.trim.ArmorTrimCatalog.DISABLED);
    }

    public ContentSnapshot {
        rarities = rarities == null ? gg.fotia.cosmetic.rarity.RarityCatalog.empty() : rarities;
        java.util.Objects.requireNonNull(defaultCosmetics, "defaultCosmetics");
        java.util.Objects.requireNonNull(legendaryMenu, "legendaryMenu");
        sets = sets == null ? gg.fotia.cosmetic.sets.CosmeticSetCatalog.empty() : sets;
        setMenu = setMenu == null ? gg.fotia.cosmetic.gui.config.SetMenuConfig.disabled() : setMenu;
    }

    public ContentSnapshot(PluginSettings settings, LocaleManager locales, ItemSourceRegistry itemSources,
                           ItemFactory itemFactory, CosmeticCatalog catalog, DisplayPolicy displayPolicy,
                           MenuConfig menu, WeaponMenuConfig weaponMenu, DefaultCosmetics defaults,
                           gg.fotia.cosmetic.gui.config.LegendaryMenuConfig legendaryMenu) {
        this(settings, locales, itemSources, itemFactory, catalog, displayPolicy, menu, weaponMenu, defaults,
                legendaryMenu, null, null);
    }

    public ContentSnapshot(
            PluginSettings settings, LocaleManager locales, ItemSourceRegistry itemSources,
            ItemFactory itemFactory, CosmeticCatalog catalog, DisplayPolicy displayPolicy,
            MenuConfig menu, WeaponMenuConfig weaponMenu
    ) {
        this(settings, locales, itemSources, itemFactory, catalog, displayPolicy, menu, weaponMenu,
                DefaultCosmetics.empty(), gg.fotia.cosmetic.gui.config.LegendaryMenuConfig.empty());
    }

    public ContentSnapshot(PluginSettings settings, LocaleManager locales, ItemSourceRegistry itemSources,
                           ItemFactory itemFactory, CosmeticCatalog catalog, DisplayPolicy displayPolicy,
                           MenuConfig menu, WeaponMenuConfig weaponMenu, DefaultCosmetics defaults) {
        this(settings, locales, itemSources, itemFactory, catalog, displayPolicy, menu, weaponMenu, defaults,
                gg.fotia.cosmetic.gui.config.LegendaryMenuConfig.empty());
    }
}
