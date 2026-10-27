package gg.fotia.cosmetic.gui;

import gg.fotia.cosmetic.gui.config.MenuButtonAction;
import gg.fotia.cosmetic.gui.config.MenuButtonDefinition;
import gg.fotia.cosmetic.gui.config.MenuItemTemplate;
import java.util.List;
import java.util.Optional;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MenuButtonRendererTest {
    @Test
    void unselectedTabIsStillClickableAndDisabledControlIsNot() {
        var context = new MenuButtonStateResolver.Context(MenuView.WEAPONS, false, false, false, true, false);
        var tab = MenuButtonStateResolver.resolve(MenuButtonAction.MAIN_MENU, context);
        assertFalse(tab.active());
        assertTrue(tab.clickable());
        assertEquals(new MenuAction.SelectSection(MenuView.MAIN), tab.action());
        var disabled = MenuButtonStateResolver.resolve(MenuButtonAction.NEXT, context);
        assertFalse(disabled.clickable());
        assertTrue(MenuButtonStateResolver.resolve(MenuButtonAction.CATEGORY_NEXT, context).clickable());
        assertFalse(MenuButtonStateResolver.resolve(MenuButtonAction.RESET, context).clickable());
    }

    @Test
    void differentTemplatesBindTheSameActionWithoutSharingDisabledClickTargets() {
        var items = mock(MenuItemFactory.class);
        var first = mock(MenuItemTemplate.class);
        var second = mock(MenuItemTemplate.class);
        var firstItem = mock(ItemStack.class);
        var secondItem = mock(ItemStack.class);
        when(items.build(any(), eq(first), isNull(), anyMap(), anyMap())).thenReturn(Optional.of(firstItem));
        when(items.build(any(), eq(second), isNull(), anyMap(), anyMap())).thenReturn(Optional.of(secondItem));
        var a = new MenuButtonDefinition.Appearance(first, first, false);
        var b = new MenuButtonDefinition.Appearance(second, second, false);
        var buttons = List.of(new MenuButtonDefinition('a', List.of(0, 1), MenuButtonAction.MAIN_MENU, a, a),
                new MenuButtonDefinition('b', List.of(2), MenuButtonAction.MAIN_MENU, b, b),
                new MenuButtonDefinition('c', List.of(3), MenuButtonAction.NEXT, b, b));
        var inventory = mock(Inventory.class);
        var holder = mock(CosmeticMenuHolder.class);
        new MenuButtonRenderer(items).render(inventory, holder, mock(Player.class), buttons,
                new MenuButtonStateResolver.Context(MenuView.WEAPONS, false, false, false, false, false));
        verify(inventory).setItem(0, firstItem);
        verify(inventory).setItem(1, firstItem);
        verify(inventory).setItem(2, secondItem);
        for (int slot : List.of(0, 1, 2)) verify(holder).action(slot, new MenuAction.SelectSection(MenuView.MAIN));
        verify(inventory).setItem(3, secondItem);
        verify(holder, never()).action(eq(3), any());
    }

    @Test
    void unavailableHiddenButtonHasNeitherItemNorClickAction() {
        var items = mock(MenuItemFactory.class);
        var template = mock(MenuItemTemplate.class);
        var appearance = new MenuButtonDefinition.Appearance(template, template, true);
        var inventory = mock(Inventory.class);
        var holder = mock(CosmeticMenuHolder.class);
        new MenuButtonRenderer(items).render(inventory, holder, mock(Player.class),
                List.of(new MenuButtonDefinition('a', List.of(1), MenuButtonAction.PREVIOUS, appearance, appearance)),
                new MenuButtonStateResolver.Context(MenuView.MAIN, false, false, false, false, false));
        verifyNoInteractions(items, inventory, holder);
    }
}
