package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.config.ContentSnapshot;
import java.util.Map;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

/** 外部分类沿用统一布局、物品工厂和按钮分发。 */
final class ExternalMenuRenderer {
    private final MenuItemFactory items;
    private final MenuAppearance appearance;
    private final MenuButtonRenderer buttons;
    private final ExternalMenuSupport external;
    ExternalMenuRenderer(Supplier<ContentSnapshot> content, LegendaryWeaponIntegration legendary, ExternalMenuSupport external) {
        items = new MenuItemFactory(content); appearance = new MenuAppearance(content, legendary);
        buttons = new MenuButtonRenderer(items); this.external = external;
    }
    Inventory render(Player player, ContentSnapshot content, MenuState requested, ExternalMenuSupport.Model model) {
        var menu = content.menu(); var categorySlots = menu.external().categorySlots();
        int size = menu.contentSlots().size(), count = model.entries().size();
        int page = CosmeticMenuData.page(model.state().page(), count, size);
        int categorySize = categorySlots.size();
        int categoryPage = CosmeticMenuData.page(requested.weaponTypePage(), model.categories().size(), categorySize);
        var state = model.state().withPage(page).withCategoryPage(categoryPage);
        var holder = new CosmeticMenuHolder(player.getUniqueId(), state);
        holder.effects = new WardrobeEffects(state, model.entries(), size, menu.external().equippedGlow());
        var title = content.locales().component(appearance.locale(player), menu.titleKey(),
                Map.of("page", Integer.toString(page + 1), "pages", Integer.toString(CosmeticMenuData.pages(count, size))), Map.of());
        var inventory = Bukkit.createInventory(holder, menu.size(), title); holder.inventory(inventory);
        holder.renderedTitle(title);
        var filler = items.build(player, menu.filler().item(), null, Map.of(), Map.of()).orElse(null);
        for (int slot : menu.filler().slots()) inventory.setItem(slot, filler);
        for (int index = 0; index < categorySize && categoryPage * categorySize + index < model.categories().size(); index++) {
            var category = model.categories().get(categoryPage * categorySize + index);
            int slot = categorySlots.get(index);
            inventory.setItem(slot, appearance.category(player, category, category.id().equals(state.selectedCategory())));
            holder.action(slot, new MenuAction.SelectExternalCategory(category.id()));
        }
        for (int index = 0; index < size && page * size + index < count; index++) {
            int position = page * size + index;
            int slot = menu.contentSlots().get(index);
            inventory.setItem(slot, holder.effects.icon(position));
            holder.action(slot, new MenuAction.SelectExternal(holder.effects.id(position)));
        }
        var allQuality = content.locales().component(appearance.locale(player), "external-menu.all-qualities", Map.of(), Map.of());
        var variables = new java.util.HashMap<>(OwnershipFilterText.variables(content, player, state.external().filter(), model.ownershipLocked()));
        if (model.upgrades()) variables.put("filter_hint", content.locales().component(appearance.locale(player),
                "filter-controls.ownership-upgraded", Map.of(), Map.of()));
        variables.put("quality", model.qualities().getOrDefault(state.external().quality(), allQuality));
        if (count == 0) {
            var template = model.ready() ? menu.external().empty() : menu.external().unavailable();
            if (template != null) inventory.setItem(menu.contentSlots().getFirst(),
                    items.build(player, template, null, Map.of(), Map.of()).orElse(null));
        }
        buttons.render(inventory, holder, player, menu.buttons(), new MenuButtonStateResolver.Context(
                MenuView.EFFECTS, page > 0, (page + 1) * size < count, categoryPage > 0,
                (categoryPage + 1) * categorySize < model.categories().size(), !model.selected().isEmpty(),
                external.available(), state.external().filter() != OwnershipFilter.ALL, !state.external().quality().isEmpty(),
                true, model.ownershipLocked() && !model.upgrades(), menu.external().usesSpawnTab(state.selectedCategory())), variables);
        external.remember(player, state);
        return inventory;
    }
}
