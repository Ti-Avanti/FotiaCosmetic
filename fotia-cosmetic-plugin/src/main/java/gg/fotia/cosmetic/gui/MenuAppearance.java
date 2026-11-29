package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.WeaponTarget;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** 只生成展示副本；缺少模型时使用配置中的原版图标。 */
final class MenuAppearance {
    private final Supplier<ContentSnapshot> content;
    private final LegendaryWeaponIntegration integration;
    private final MenuItemFactory items;
    MenuAppearance(Supplier<ContentSnapshot> content, LegendaryWeaponIntegration integration) {
        this.content = content; this.integration = integration; items = new MenuItemFactory(content);
    }
    ItemStack category(Player player, CosmeticMenuData.Category category, boolean selected) {
        var c = content.get();
        ItemStack base = null;
        if (category.target() instanceof WeaponTarget target && target.itemScoped()) {
            var config = c.legendaryMenu().weapons().get(target.itemId());
            if (config != null && config.providerIcon()) base = integration.icon(player, target.itemId()).orElse(null);
        }
        var template = selected ? category.selected() : category.unselected();
        Map<String,String> text = categoryText(c,player,category);
        ItemStack result = items.build(player, template, base, text, Map.of()).orElseGet(() -> new ItemStack(Material.PAPER));
        if (selected && template.glow() == null) result.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
        return result;
    }
    static Map<String,String> categoryText(ContentSnapshot c,Player p,CosmeticMenuData.Category group) {
        return group.target() instanceof WeaponTarget target
                ? Map.of("weapon",c.locales().raw(c.locales().localeOf(p),"weapon."+target.weaponType().name().toLowerCase(Locale.ROOT))) : Map.of();
    }
    ItemStack cosmetic(Player player, CosmeticDefinition definition) {
        var c = content.get();
        return c.itemFactory().build(definition.icon(), player).orElseGet(() -> {
            if (definition.target() instanceof WeaponTarget target && target.itemScoped()) {
                var config = c.legendaryMenu().weapons().get(target.itemId());
                if (config != null) return items.build(player, config.icon(), null, Map.of(), Map.of())
                        .orElseGet(() -> new ItemStack(Material.PAPER));
            }
            return new ItemStack(Material.PAPER);
        });
    }

    ItemStack legendaryWeapon(Player player, CosmeticMenuData.Category category, PlayerCosmeticSnapshot profile) {
        var c = content.get();
        ItemStack item = category(player, category, false);
        var skins = c.catalog().forTarget(category.target());
        long owned = skins.stream().filter(skin -> profile.ownedCosmetics().contains(skin.id())).count();
        item.editMeta(meta -> {
            var lore = meta.lore() == null ? new java.util.ArrayList<Component>() : new java.util.ArrayList<>(meta.lore());
            lore.add(c.locales().component(locale(player), "skin-ownership.collection",
                    Map.of("owned", Long.toString(owned), "total", Integer.toString(skins.size())), Map.of()));
            lore.add(c.locales().component(locale(player), "skin-ownership.open", Map.of(), Map.of()));
            meta.lore(lore);
        });
        return item;
    }

    ItemStack legendarySkin(Player player, CosmeticDefinition definition, boolean owned, boolean selected) {
        var c = content.get();
        ItemStack item = cosmetic(player, definition);
        item.editMeta(meta -> {
            meta.displayName(name(player, definition));
            meta.setEnchantmentGlintOverride(selected);
            var lore = meta.lore() == null ? new java.util.ArrayList<Component>() : new java.util.ArrayList<>(meta.lore());
            lore.add(ownership(player, owned, selected));
            if (owned && !selected)
                lore.add(c.locales().component(locale(player), "cosmetic.available.action", Map.of(), Map.of()));
            if (!c.itemFactory().available(definition.visualItem()))
                lore.add(c.locales().component(locale(player), "gui.preview-unavailable", Map.of(), Map.of()));
            meta.lore(lore);
        });
        return item;
    }

    Component ownership(Player player, boolean owned, boolean selected) {
        String status = !owned ? "unowned" : selected ? "selected" : "owned";
        return content.get().locales().component(locale(player), "skin-ownership." + status, Map.of(), Map.of());
    }
    Component name(Player player, CosmeticDefinition definition) {
        var c = content.get();
        return definition.icon().text().name(locale(player), c.settings().defaultLocale())
                .map(c.locales()::parse).orElse(Component.text(definition.id()));
    }
    String locale(Player player) {
        return gg.fotia.translator.bridge.PaperTranslatorBridge.locale(player, content.get().settings().defaultLocale());
    }
}
