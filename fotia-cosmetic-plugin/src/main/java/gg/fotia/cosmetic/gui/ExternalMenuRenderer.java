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
    Inventory render(Player player, ContentSnapshot content, MenuState requested) {
        var model = external.model(player, requested);
        var menu = content.menu(); var categorySlots = menu.external().categorySlots();
        int size = menu.contentSlots().size(), count = model.entries().size();
        int page = CosmeticMenuData.page(model.state().page(), count, size);
        int categorySize = categorySlots.size();
        int categoryPage = CosmeticMenuData.page(model.state().weaponTypePage(), model.categories().size(), categorySize);
        var state = model.state().withPage(page).withCategoryPage(categoryPage);
        var holder = new CosmeticMenuHolder(player.getUniqueId(), state);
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
            var entry = model.entries().get(page * size + index);
            int slot = menu.contentSlots().get(index);
            var icon = entry.icon();
            if (entry.equipped() && menu.external().equippedGlow()) icon.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
            inventory.setItem(slot, icon); holder.action(slot, new MenuAction.SelectExternal(entry.id()));
        }
        var allQuality = content.locales().component(appearance.locale(player), "external-menu.all-qualities", Map.of(), Map.of());
        var filter = content.locales().component(appearance.locale(player),
                state.external().ownedOnly() ? "external-menu.owned" : "external-menu.all", Map.of(), Map.of());
        if (count == 0) {
            var template = model.ready() ? menu.external().empty() : menu.external().unavailable();
            if (template != null) inventory.setItem(menu.contentSlots().getFirst(),
                    items.build(player, template, null, Map.of(), Map.of()).orElse(null));
        }
        var controls = menu.buttons().stream().filter(button -> menu.external().showUnowned()
                || button.action() != gg.fotia.cosmetic.gui.config.MenuButtonAction.OWNED_FILTER).toList();
        buttons.render(inventory, holder, player, controls, new MenuButtonStateResolver.Context(
                MenuView.EFFECTS, page > 0, (page + 1) * size < count, categoryPage > 0,
                (categoryPage + 1) * categorySize < model.categories().size(), !model.selected().isEmpty(),
                external.available(), state.external().ownedOnly(), !state.external().quality().isEmpty()),
                Map.of("filter", filter, "quality", model.qualities().getOrDefault(state.external().quality(), allQuality)));
        external.remember(player, state);
        return inventory;
    }
}
