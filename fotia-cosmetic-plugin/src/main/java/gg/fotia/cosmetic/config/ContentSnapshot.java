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
        WeaponMenuConfig weaponMenu
) {
}
