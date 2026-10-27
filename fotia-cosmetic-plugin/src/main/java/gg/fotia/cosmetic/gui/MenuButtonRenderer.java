package gg.fotia.cosmetic.gui;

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
            if (button.action() == gg.fotia.cosmetic.gui.config.MenuButtonAction.EFFECTS_MENU && !context.effectsAvailable()) continue;
            if ((button.action() == gg.fotia.cosmetic.gui.config.MenuButtonAction.OWNED_FILTER
                    || button.action() == gg.fotia.cosmetic.gui.config.MenuButtonAction.QUALITY_FILTER) && context.view() != MenuView.EFFECTS) continue;
            var state = MenuButtonStateResolver.resolve(button.action(), context);
            var appearance = context.view() == MenuView.EFFECTS ? button.effects() : context.view() == MenuView.MAIN ? button.main() : button.weapons();
            if (!state.clickable() && appearance.hideWhenDisabled()) continue;
            var template = state.active() ? appearance.active() : appearance.inactive();
            var item = items.build(player, template, null, Map.of(), variables).orElse(null);
            for (int slot : button.slots()) {
                inventory.setItem(slot, item);
                if (state.clickable() && item != null) holder.action(slot, state.action());
            }
        }
    }
}
