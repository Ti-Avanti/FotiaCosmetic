package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.sets.CosmeticSetDefinition;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

final class SetMenuAppearance {
    private SetMenuAppearance() { }
    static Component name(ContentSnapshot c, Player p, CosmeticSetDefinition set) {
        return set.text().name(c.locales().localeOf(p), c.settings().defaultLocale())
                .map(c.locales()::parse).orElse(Component.text(set.id()));
    }
    static ItemStack cover(ContentSnapshot c, Player p, PlayerCosmeticSnapshot profile,
                           CosmeticSetDefinition set, MenuItemFactory items) {
        var base = c.itemFactory().build(set.icon(), p).orElseGet(() -> new ItemStack(Material.PAPER));
        base.editMeta(meta -> meta.displayName(name(c, p, set)));
        var template = set.hasChildren() ? c.setMenu().childrenCover() : c.setMenu().cover();
        return items.build(p, template, base, SetMenuData.progress(c, profile, set.id()),
                Map.of("name", name(c, p, set))).orElse(base);
    }
    static Component remaining(ContentSnapshot c, Player p, PlayerCosmeticSnapshot profile, String id) {
        return profile.expiresAt(id).map(expiry -> c.locales().component(p, "set-menu.remaining",
                Map.of("seconds", Long.toString(Math.max(0, Duration.between(Instant.now(), expiry).toSeconds())))))
                .orElse(Component.empty());
    }
    static void appendTime(ContentSnapshot c, Player p, PlayerCosmeticSnapshot profile, String id, ItemStack item) {
        if (item == null || !SetMenuData.owned(profile, id) || profile.expiresAt(id).isEmpty()) return;
        item.editMeta(meta -> {
            var lore = meta.lore() == null ? new java.util.ArrayList<Component>() : new java.util.ArrayList<>(meta.lore());
            lore.add(remaining(c, p, profile, id)); meta.lore(lore);
        });
    }
}
