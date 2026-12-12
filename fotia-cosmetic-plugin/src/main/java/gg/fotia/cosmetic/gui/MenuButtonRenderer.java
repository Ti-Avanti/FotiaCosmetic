package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.gui.config.MenuButtonAction;
import gg.fotia.cosmetic.gui.config.MenuButtonDefinition;
import java.util.List;
import java.util.Map;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

/** 按钮实例只负责自己的外观，点击仍交给已有菜单动作处理器。 */
final class MenuButtonRenderer {
    private final MenuItemFactory items;

    MenuButtonRenderer(MenuItemFactory items) { this.items = items; }

    void render(Inventory inventory, CosmeticMenuHolder holder, Player player,
                List<MenuButtonDefinition> buttons, MenuButtonStateResolver.Context context) {
        render(inventory, holder, player, buttons, context, Map.of());
    }

    void render(Inventory inventory, CosmeticMenuHolder holder, Player player,
                List<MenuButtonDefinition> buttons, MenuButtonStateResolver.Context context,
                Map<String, net.kyori.adventure.text.Component> variables) {
        for (MenuButtonDefinition button : buttons) {
            if ((button.action() == MenuButtonAction.EFFECTS_MENU || button.action() == MenuButtonAction.SPAWN_MENU)
                    && !context.effectsAvailable()) continue;
            if (button.action() == gg.fotia.cosmetic.gui.config.MenuButtonAction.OWNED_FILTER && !context.ownershipAvailable()) continue;
            if (button.action() == gg.fotia.cosmetic.gui.config.MenuButtonAction.QUALITY_FILTER && context.view() != MenuView.EFFECTS) continue;
            var state = MenuButtonStateResolver.resolve(button.action(), context);
            var appearance = context.view() == MenuView.EFFECTS ? button.effects() : context.view() == MenuView.MAIN ? button.main() : button.weapons();
            if (!state.clickable() && appearance.hideWhenDisabled()) continue;
            var template = state.active() ? appearance.active() : appearance.inactive();
            var item = items.build(player, template, null, Map.of(), variables).orElse(null);
            if (item != null && context.view() == MenuView.EFFECTS && button.action() == gg.fotia.cosmetic.gui.config.MenuButtonAction.OWNED_FILTER) {
                var hint = variables.get("filter_hint");
                if (hint != null && !net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(hint).isBlank()) item.editMeta(meta -> {
                    var lore = new java.util.ArrayList<>(meta.hasLore() ? meta.lore() : List.<net.kyori.adventure.text.Component>of());
                    if (!lore.contains(hint)) lore.add(hint); meta.lore(lore);
                });
            }
            for (int slot : button.slots()) {
                inventory.setItem(slot, item);
                if (state.clickable() && item != null) holder.action(slot, state.action());
            }
        }
    }
}
