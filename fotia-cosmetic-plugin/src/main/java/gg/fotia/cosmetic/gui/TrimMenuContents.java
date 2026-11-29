package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.ArmorTrimProfile;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.trim.ArmorTrimCatalog;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;

final class TrimMenuContents {
    private TrimMenuContents() {}

    static List<String> entries(ContentSnapshot c, PlayerCosmeticSnapshot profile, MenuState state) {
        if (state.set().trim().colors()) return c.armorTrims().colors().stream().map(ArmorTrimCatalog.Color::id).toList();
        long now = System.currentTimeMillis();
        return c.armorTrims().patterns().stream()
                .filter(pattern -> state.ownership().matches(profile.armorTrims().owns(pattern.id(), now)))
                .filter(pattern -> MenuRarity.matches(state, pattern.rarity())).map(ArmorTrimCatalog.Pattern::id).toList();
    }

    static void entry(ContentSnapshot c, Player p, MenuState state, ArmorTrimProfile profile,
                      CosmeticMenuHolder holder, int slot, String id) {
        var view = state.set().trim();
        if (view.colors()) {
            var color = c.armorTrims().color(id);
            var selected = profile.selections().get(view.slot());
            var pattern = c.armorTrims().pattern(view.pattern());
            if (pattern == null) return;
            var item = new ItemStack(color.icon());
            var lore = new ArrayList<Component>();
            lore.add(pattern.value().description());
            boolean wearing = profile.owns(view.pattern(), System.currentTimeMillis()) &&
                    new ArmorTrimProfile.Selection(view.pattern(), id).equals(selected);
            if (wearing) lore.add(c.locales().component(p, "skin-ownership.selected"));
            if (!profile.owns(view.pattern(), System.currentTimeMillis())) lore.add(c.locales().component(p, "skin-ownership.unowned"));
            if (id.equals(view.color())) lore.add(c.locales().component(p, "trim-menu.draft"));
            decorate(item, color.value().description(), lore, id.equals(view.color()) || wearing);
            holder.trimPage.color(slot, id, wearing, pattern, color);
            holder.getInventory().setItem(slot, item);
            holder.action(slot, new MenuAction.Trim(MenuAction.Trim.Kind.COLOR, id));
        } else {
            var pattern = c.armorTrims().pattern(id);
            var item = new ItemStack(pattern.icon());
            var lore = new ArrayList<Component>();
            boolean owned = profile.owns(id, System.currentTimeMillis());
            lore.add(c.locales().component(p, owned ? "skin-ownership.owned" : "skin-ownership.unowned"));
            boolean worn = false;
            if (owned) {
                for (var part : ArmorTrimProfile.SLOTS) {
                    var selected = profile.selections().get(part);
                    if (selected == null || !selected.pattern().equals(id)) continue;
                    var color = c.armorTrims().color(selected.material());
                    if (color == null) continue;
                    lore.add(line(c, p, "trim-menu.wearing", Map.of("slot", c.locales().component(p,
                            "category." + part.name().toLowerCase(Locale.ROOT)), "color", color.value().description())));
                    if (part == view.slot()) worn = true;
                }
                long expiry = profile.patterns().get(id);
                if (expiry > 0) lore.add(c.locales().component(p, "set-menu.remaining",
                        Map.of("seconds", Long.toString(Math.max(0, (expiry - System.currentTimeMillis()) / 1000)))));
            }
            lore.add(c.locales().component(p, "trim-menu.open-colors"));
            decorate(item, pattern.value().description(), lore, worn);
            holder.trimPage.pattern(slot, id, owned, worn);
            MenuRarity.append(c, p, pattern.rarity(), item);
            holder.getInventory().setItem(slot, item);
            holder.action(slot, new MenuAction.Trim(MenuAction.Trim.Kind.PATTERN, id));
        }
    }

    static void controls(ContentSnapshot c, Player p, PlayerCosmeticSnapshot profile, CosmeticMenuHolder holder,
                         TrimMenuLayout layout, MenuItemFactory items) {
        var state = holder.state();
        var trim = state.set().trim();
        for (var entry : c.setMenu().trimControls().buttons().entrySet()) {
            String key = entry.getKey();
            if (layout.slots(key).isEmpty()) continue;
            boolean active;
            MenuAction.Trim.Kind kind;
            List<Component> lore = new ArrayList<>();
            switch (key) {
                case "sets" -> { active = !state.trimming(); kind = MenuAction.Trim.Kind.SETS; }
                case "trims" -> { active = state.trimming(); kind = MenuAction.Trim.Kind.TRIMS; }
                case "apply" -> {
                    if (trim == null || !trim.colors() || trim.color().isEmpty() || !profile.armorTrims().owns(trim.pattern(), System.currentTimeMillis())) continue;
                    var pattern = c.armorTrims().pattern(trim.pattern());
                    var color = c.armorTrims().color(trim.color());
                    if (pattern == null || color == null) continue;
                    lore.add(line(c, p, "trim-menu.pair", Map.of("pattern", pattern.value().description(), "color", color.value().description())));
                    active = true; kind = MenuAction.Trim.Kind.APPLY;
                }
                default -> {
                    if (trim == null) continue;
                    var part = gg.fotia.cosmetic.api.model.CosmeticSlot.valueOf(key.toUpperCase(Locale.ROOT));
                    active = trim.slot() == part;
                    kind = MenuAction.Trim.Kind.SLOT;
                    var selected = profile.armorTrims().selections().get(part);
                    if (selected != null && profile.armorTrims().owns(selected.pattern(), System.currentTimeMillis())) {
                        var pattern = c.armorTrims().pattern(selected.pattern());
                        var color = c.armorTrims().color(selected.material());
                        if (pattern != null && color != null) lore.add(line(c, p, "trim-menu.pair", Map.of(
                                "pattern", pattern.value().description(), "color", color.value().description())));
                    }
                }
            }
            var template = active ? entry.getValue().selected() : entry.getValue().normal();
            var item = items.build(p, template, null, Map.of(), Map.of()).orElse(null);
            if (item == null) continue;
            if (!lore.isEmpty()) item.editMeta(meta -> {
                var lines = meta.lore() == null ? new ArrayList<Component>() : new ArrayList<>(meta.lore());
                lines.addAll(lore); meta.lore(lines);
            });
            for (int slot : layout.slots(key)) {
                holder.getInventory().setItem(slot, item);
                holder.action(slot, new MenuAction.Trim(kind, key));
            }
        }
    }

    static void feedback(ContentSnapshot c, Player p, TrimMenuState trim, boolean applied) {
        var variables = new HashMap<String,Component>();
        variables.put("slot", c.locales().component(p, "category." + trim.slot().name().toLowerCase(Locale.ROOT)));
        if (applied) {
            var pattern = c.armorTrims().pattern(trim.pattern());
            var color = c.armorTrims().color(trim.color());
            variables.put("pattern", pattern == null ? Component.text(trim.pattern()) : pattern.value().description());
            variables.put("color", color == null ? Component.text(trim.color()) : color.value().description());
        }
        p.sendMessage(c.locales().component(p, "prefix").append(line(c, p, applied ? "trim-menu.applied" : "trim-menu.cleared", variables)));
    }

    private static Component line(ContentSnapshot c, Player p, String key, Map<String,Component> values) {
        return c.locales().component(c.locales().localeOf(p), key, Map.of(), values);
    }

    private static void decorate(ItemStack item, Component name, List<Component> lore, boolean glow) {
        item.editMeta(meta -> {
            meta.displayName(name.decoration(TextDecoration.ITALIC, false));
            meta.lore(lore);
            if (glow) meta.setEnchantmentGlintOverride(true);
        });
    }
}
