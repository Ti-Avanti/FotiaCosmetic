package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.gui.config.MenuConfig;
import java.util.Map;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** 三个一级分类使用同一布局，第二行和内容区独立翻页。 */
final class CosmeticMenuRenderer {
    private final MenuItemFactory items;
    private final MenuAppearance appearance;
    CosmeticMenuRenderer(Supplier<ContentSnapshot> content, LegendaryWeaponIntegration integration) {
        items = new MenuItemFactory(content);
        appearance = new MenuAppearance(content, integration);
    }

    Inventory render(Player player, ContentSnapshot c, MenuState requested, PlayerCosmeticSnapshot profile) {
        var menu = c.menu();
        var nav = menu.navigation();
        var categories = CosmeticMenuData.categories(c, requested.view());
        var entries = CosmeticMenuData.entries(c, profile, requested);
        int count = requested.legendaryOverview() ? categories.size() : entries.size();
        int categoryPage = CosmeticMenuData.page(requested.weaponTypePage(), categories.size(), nav.categorySlots().size());
        int page = CosmeticMenuData.page(requested.page(), count, menu.contentSlots().size());
        MenuState state = requested.withPage(page).withCategoryPage(categoryPage);
        var holder = new CosmeticMenuHolder(player.getUniqueId(), state);
        var title = c.locales().component(appearance.locale(player), menu.titleKey(),
                Map.of("page", Integer.toString(page + 1), "pages", Integer.toString(CosmeticMenuData.pages(count, menu.contentSlots().size()))), Map.of());
        var inventory = Bukkit.createInventory(holder, menu.size(), title);
        holder.inventory(inventory);
        ItemStack filler = items.build(player, menu.filler().item(), null, Map.of(), Map.of()).orElse(null);
        for (int slot : menu.filler().slots()) inventory.setItem(slot, filler);
        section(inventory, holder, player, nav.main(), MenuView.MAIN);
        section(inventory, holder, player, menu.weaponMenu(), MenuView.WEAPONS);
        section(inventory, holder, player, nav.legendary(), MenuView.LEGENDARY);
        int categoryStart = categoryPage * nav.categorySlots().size();
        for (int index = 0; index < nav.categorySlots().size() && categoryStart + index < categories.size(); index++) {
            var category = categories.get(categoryStart + index);
            int slot = nav.categorySlots().get(index);
            inventory.setItem(slot, appearance.category(player, category, category.id().equals(state.selectedCategory())));
            MenuAction action = switch (state.view()) {
                case MAIN -> new MenuAction.SelectCategory(category.id());
                case WEAPONS -> new MenuAction.SelectWeapon(((gg.fotia.cosmetic.api.model.WeaponTarget) category.target()).weaponType());
                case LEGENDARY -> new MenuAction.SelectLegendary(category.id());
            };
            holder.action(slot, action);
        }
        control(inventory, holder, player, nav.previous(), categoryPage > 0, new MenuAction.PreviousWeaponTypePage());
        control(inventory, holder, player, nav.next(), categoryStart + nav.categorySlots().size() < categories.size(), new MenuAction.NextWeaponTypePage());
        var target = state.target(c);
        String selected = CosmeticMenuData.selected(profile, target);
        var templates = state.view() == MenuView.MAIN ? menu.cosmeticStates() : c.weaponMenu().cosmeticStates();
        int start = page * menu.contentSlots().size();
        for (int index = 0; index < menu.contentSlots().size() && start + index < count; index++) {
            int slot = menu.contentSlots().get(index);
            if (state.legendaryOverview()) {
                var weapon = categories.get(start + index);
                inventory.setItem(slot, appearance.legendaryWeapon(player, weapon, profile));
                holder.action(slot, new MenuAction.SelectLegendary(weapon.id()));
                continue;
            }
            var definition = entries.get(start + index);
            boolean owned = profile.ownedCosmetics().contains(definition.id());
            boolean equipped = definition.id().equals(selected);
            boolean hidden = CosmeticMenuData.hidden(c, player, target);
            String status = hidden ? "hidden" : equipped ? "equipped" : owned ? "available" : "locked";
            ItemStack item = state.view() == MenuView.LEGENDARY
                    ? appearance.legendarySkin(player, definition, owned, equipped)
                    : items.build(player, templates.get(status), appearance.cosmetic(player, definition),
                    Map.of("cosmetic", definition.id()), Map.of("name", appearance.name(player, definition))).orElse(null);
            inventory.setItem(slot, item);
            holder.action(slot, new MenuAction.SelectCosmetic(definition.id()));
        }
        control(inventory, holder, player, menu.controls().previous(), page > 0, new MenuAction.PreviousPage());
        control(inventory, holder, player, menu.controls().next(), start + menu.contentSlots().size() < count, new MenuAction.NextPage());
        control(inventory, holder, player, state.view() == MenuView.MAIN ? menu.controls().unequip() : nav.reset(),
                selected != null, new MenuAction.Unequip());
        button(inventory, holder, player, nav.back(), new MenuAction.Back());
        button(inventory, holder, player, menu.controls().close(), new MenuAction.Close());
        return inventory;
    }

    private void section(Inventory inventory, CosmeticMenuHolder holder, Player player, MenuConfig.Tab control, MenuView view) {
        var template = holder.state().view() == view ? control.selected() : control.unselected();
        ItemStack item = items.build(player, template, null, Map.of(), Map.of()).orElse(null);
        for (int slot : control.slots()) {
            inventory.setItem(slot, item);
            holder.action(slot, new MenuAction.SelectSection(view));
        }
    }
    private void button(Inventory inventory, CosmeticMenuHolder holder, Player player, MenuConfig.Button control, MenuAction action) {
        ItemStack item = items.build(player, control.item(), null, Map.of(), Map.of()).orElse(null);
        for (int slot : control.slots()) {
            inventory.setItem(slot, item);
            holder.action(slot, action);
        }
    }
    private void control(Inventory inventory, CosmeticMenuHolder holder, Player player, MenuConfig.Control control, boolean enabled, MenuAction action) {
        if (!control.visible(enabled)) {
            for (int slot : control.slots()) inventory.setItem(slot, null);
            return;
        }
        ItemStack item = items.build(player, enabled ? control.enabled() : control.disabled(), null, Map.of(), Map.of()).orElse(null);
        for (int slot : control.slots()) {
            inventory.setItem(slot, item);
            if (enabled) holder.action(slot, action);
        }
    }
}
