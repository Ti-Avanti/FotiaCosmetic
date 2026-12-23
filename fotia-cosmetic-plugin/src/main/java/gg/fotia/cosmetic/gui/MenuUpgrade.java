package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.upgrade.UpgradePlan;
import java.util.ArrayList;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** 各类时装菜单共用进阶筛选和单件提示。 */
final class MenuUpgrade {
    private MenuUpgrade() {}

    static boolean enabled(ContentSnapshot c) {
        return c.filterMenu() != null && c.filterMenu().upgradedFilter() && c.catalog().hasUpgrades();
    }

    static boolean supportsFilter(ContentSnapshot c, MenuState state) {
        return state.view() != MenuView.EFFECTS && !state.trimming() && !state.legendaryOverview() && enabled(c);
    }

    static boolean hint(ContentSnapshot c, PlayerCosmeticSnapshot profile, CosmeticDefinition item) {
        return c.filterMenu() != null && c.filterMenu().showUpgradeHint() && UpgradePlan.eligible(item)
                && !profile.upgradedCosmetics().contains(item.id()) && SetMenuData.owned(profile, item.id());
    }

    static void append(ContentSnapshot c, Player viewer, PlayerCosmeticSnapshot profile,
                       CosmeticDefinition definition, ItemStack item) {
        if (item == null || !hint(c, profile, definition)) return;
        var line = c.locales().component(viewer, "upgrade.available-lore");
        item.editMeta(meta -> {
            var existing = meta.lore();
            var lore = existing == null ? new ArrayList<Component>() : new ArrayList<>(existing);
            if (!lore.contains(line)) lore.add(line);
            meta.lore(lore);
        });
    }
}
