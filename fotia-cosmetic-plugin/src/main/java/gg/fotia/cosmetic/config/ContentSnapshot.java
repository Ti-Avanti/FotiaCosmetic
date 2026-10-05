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
        gg.fotia.cosmetic.gui.config.LegendaryMenuConfig legendaryMenu
) {
    public ContentSnapshot {
        java.util.Objects.requireNonNull(defaultCosmetics, "defaultCosmetics");
        java.util.Objects.requireNonNull(legendaryMenu, "legendaryMenu");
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
