package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.config.ContentSnapshot;
import java.util.Map;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** 各一级分类使用同一布局，第二行和内容区独立翻页。 */
final class CosmeticMenuRenderer {
    private final MenuItemFactory items;
    private final MenuAppearance appearance;
    private final MenuButtonRenderer buttons;
    private final ExternalMenuSupport external;
    private final ExternalMenuRenderer externalRenderer;
    CosmeticMenuRenderer(Supplier<ContentSnapshot> content, LegendaryWeaponIntegration integration, ExternalMenuSupport external) {
        this.external = external;
        this.externalRenderer = new ExternalMenuRenderer(content, integration, external);
        items = new MenuItemFactory(content);
        appearance = new MenuAppearance(content, integration);
        buttons = new MenuButtonRenderer(items);
    }

    Inventory renderEffects(Player player, ContentSnapshot content, MenuState state, ExternalMenuSupport.Model model) {
        return externalRenderer.render(player, content, state, model);
    }

    Inventory render(Player player, ContentSnapshot c, MenuState requested, PlayerCosmeticSnapshot profile) {
        if (requested.view() == MenuView.EFFECTS) return renderEffects(player, c, requested, external.model(player, requested));
        requested = requested.closeFilters();
        var menu = SetMenuData.layout(c, requested);
        var nav = menu.navigation();
        var categories = CosmeticMenuData.categories(c, requested.view());
        var listing = CosmeticMenuData.listing(c, profile, requested);
        var trimLayout = c.armorTrims() != null && c.armorTrims().enabled() && c.setMenu().trimControls() != null
                && requested.sets() ? new TrimMenuLayout(menu, c.setMenu().trimControls(), requested.trimming()) : null;
        var slots = trimLayout == null ? menu.contentSlots() : trimLayout.entries;
        var trims = requested.trimming() ? TrimMenuContents.entries(c, profile, requested) : java.util.List.<String>of();
        int count = requested.trimming() ? trims.size() : listing.count();
        int categoryPage = CosmeticMenuData.page(requested.weaponTypePage(), categories.size(), nav.categorySlots().size());
        int page = CosmeticMenuData.page(requested.page(), count, slots.size());
        MenuState state = requested.withPage(page).withCategoryPage(categoryPage);
        var holder = new CosmeticMenuHolder(player.getUniqueId(), state);
        var title = c.locales().component(appearance.locale(player), menu.titleKey(),
                Map.of("page", Integer.toString(page + 1), "pages", Integer.toString(CosmeticMenuData.pages(count, slots.size()))),
                Map.of("set", state.insideSet() ? c.sets().find(state.set().id()).map(d -> SetMenuAppearance.name(c, player, d)).orElse(net.kyori.adventure.text.Component.empty()) : net.kyori.adventure.text.Component.empty()));
        var inventory = Bukkit.createInventory(holder, menu.size(), title);
        holder.inventory(inventory);
        holder.profile(profile);
        if (state.trimming()) holder.trimPage = new WardrobeTrims(state, profile.armorTrims(), count, slots.size());
        holder.renderedTitle(title);
        ItemStack filler = items.build(player, menu.filler().item(), null, Map.of(), Map.of()).orElse(null);
        for (int slot : menu.filler().slots()) inventory.setItem(slot, filler);
        int categoryStart = categoryPage * nav.categorySlots().size();
        for (int index = 0; index < nav.categorySlots().size() && categoryStart + index < categories.size(); index++) {
            var category = categories.get(categoryStart + index);
            int slot = nav.categorySlots().get(index);
            inventory.setItem(slot, appearance.category(player, category, category.id().equals(state.selectedCategory())));
            MenuAction action = switch (state.view()) {
                case MAIN -> new MenuAction.SelectCategory(category.id());
                case WEAPONS -> new MenuAction.SelectWeapon(((gg.fotia.cosmetic.api.model.WeaponTarget) category.target()).weaponType());
                case LEGENDARY -> new MenuAction.SelectLegendary(category.id());
                case EFFECTS -> new MenuAction.SelectExternalCategory(category.id());
            };
            holder.action(slot, action);
        }
        var target = state.target(c);
        String selected = CosmeticMenuData.selected(profile, target);
        var templates = state.view() == MenuView.MAIN ? menu.cosmeticStates() : c.weaponMenu().cosmeticStates();
        if (state.sets() && count == 0 && !slots.isEmpty()) {
            var empty = items.build(player,c.setMenu().unselected(),null,Map.of(),Map.of())
                    .orElseGet(() -> new org.bukkit.inventory.ItemStack(org.bukkit.Material.CHEST));
            empty.editMeta(meta -> {
                meta.displayName(c.locales().component(appearance.locale(player),state.trimming() ? (state.set().trim().colors() ? "trim-menu.empty-colors" : "trim-menu.empty") : "set-menu.empty",Map.of(),Map.of()));
                meta.lore(null);
            });
            holder.informationSlot = slots.getFirst();
            inventory.setItem(holder.informationSlot,empty);
        }
        int start = page * slots.size();
        for (int index = 0; index < slots.size() && start + index < count; index++) {
            int slot = slots.get(index);
            if (state.trimming()) {
                TrimMenuContents.entry(c, player, state, profile.armorTrims(), holder, slot, trims.get(start + index));
                continue;
            }
            if (state.setOverview()) {
                var set = listing.covers().get(start + index);
                var cover = SetMenuAppearance.cover(c, player, profile, set, items);
                MenuRarity.append(c, player, set.rarity(), cover);
                inventory.setItem(slot, cover);
                holder.action(slot, new MenuAction.SelectSet(set.id()));
                continue;
            }
            if (state.legendaryOverview()) {
                var weapon = categories.get(start + index);
                inventory.setItem(slot, appearance.legendaryWeapon(player, weapon, profile));
                holder.action(slot, new MenuAction.SelectLegendary(weapon.id()));
                continue;
            }
            var definition = listing.items().get(start + index);
            boolean owned = SetMenuData.owned(profile, definition.id());
            boolean equipped = owned && definition.id().equals(CosmeticMenuData.selected(profile, definition.target()));
            boolean hidden = CosmeticMenuData.hidden(c, player, definition.target());
            String status = hidden ? "hidden" : equipped ? "equipped" : owned ? "available" : "locked";
            ItemStack item = state.view() == MenuView.LEGENDARY
                    ? appearance.legendarySkin(player, definition, owned, equipped)
                    : items.build(player, templates.get(status), appearance.cosmetic(player, definition),
                    Map.of("cosmetic", definition.id()), Map.of("name", appearance.name(player, definition))).orElse(null);
            MenuUpgrade.append(c, player, profile, definition, item);
            MenuRarity.append(c, player, definition.rarity(), item);
            if (state.setDetail()) SetMenuAppearance.appendTime(c, player, profile, definition.id(), item);
            inventory.setItem(slot, item);
            holder.action(slot, new MenuAction.SelectCosmetic(definition.id()));
        }
        buttons.render(inventory, holder, player, menu.buttons(), new MenuButtonStateResolver.Context(
                state.view(), page > 0, start + slots.size() < count,
                categoryPage > 0, categoryStart + nav.categorySlots().size() < categories.size(), state.trimming() ? profile.armorTrims().selections().containsKey(state.set().trim().slot()) : selected != null && (!state.sets() || selected.equals(state.set().focused())),
                external.available(), state.ownership() != OwnershipFilter.ALL, false,
                !state.legendaryOverview(), !CosmeticMenuData.showUnowned(c, state), false),
                MenuFilterText.variables(c, player, state));
        if (c.filterMenu() != null && !state.legendaryOverview()) for (var button : menu.buttons()) {
            if (button.action() == gg.fotia.cosmetic.gui.config.MenuButtonAction.OWNED_FILTER) {
                for (int slot : button.slots()) {
                    var item = items.build(player, c.filterMenu().entry(), inventory.getItem(slot),
                            Map.of(), MenuFilterText.variables(c, player, state)).orElse(inventory.getItem(slot));
                    MenuFilterText.appendClickHints(c, player, state, item);
                    inventory.setItem(slot, item);
                }
            }
        }
        if (state.trimming() && state.set().trim().colors()) {
            for (var button : menu.buttons()) if (button.action() == gg.fotia.cosmetic.gui.config.MenuButtonAction.OWNED_FILTER)
                for (int slot : button.slots()) { inventory.setItem(slot, null); holder.action(slot, null); }
        }
        if (trimLayout != null) TrimMenuContents.controls(c, player, profile, holder, trimLayout, items);
        return inventory;
    }
}
