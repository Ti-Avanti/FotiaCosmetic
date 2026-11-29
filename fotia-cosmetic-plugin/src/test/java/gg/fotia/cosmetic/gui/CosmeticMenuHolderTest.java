package gg.fotia.cosmetic.gui;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.Inventory;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CosmeticMenuHolderTest {
    @Test void effectWindowUsesFilteredOrderAndRejectsClicksAfterTheListChanges() {
        var menus = mock(CosmeticMenuService.class);
        var bridge = new WardrobePanelItems(menus);
        var player = mock(org.bukkit.entity.Player.class);
        var view = mock(org.bukkit.inventory.InventoryView.class);
        var inventory = mock(Inventory.class);
        var state = MenuState.main("head").withExternal(new ExternalMenuState("kill", OwnershipFilter.ALL, ""));
        var holder = new CosmeticMenuHolder(UUID.randomUUID(), state);
        when(inventory.getHolder()).thenReturn(holder);
        when(player.getOpenInventory()).thenReturn(view);
        when(view.getTopInventory()).thenReturn(inventory);
        var icon = mock(org.bukkit.inventory.ItemStack.class);
        when(icon.clone()).thenReturn(icon);
        var entries = java.util.stream.IntStream.range(0, 70).mapToObj(i ->
                new gg.fotia.cosmetic.api.menu.ExternalMenuEntry("effect-" + i, icon, false, false, "", null)).toList();
        holder.effects = new WardrobeEffects(state.withPage(2), entries, 27, false);
        var fields = bridge.fields(inventory, -1);
        assertEquals("3", fields.get("page"));
        assertEquals("3", fields.get("pages"));
        assertEquals("70", fields.get("entries"));
        assertEquals("27", fields.get("panel_capacity"));
        var last = bridge.entries(inventory, 63, 9);
        assertEquals(7, last.size());
        assertEquals("effect-69", last.getLast().id());
        var click = org.bukkit.event.inventory.ClickType.RIGHT;
        bridge.clickEntry(player, inventory, 69, last.getLast().id(), click);
        verify(menus).handle(player, holder, new MenuAction.SelectExternal("effect-69"), click);
        holder.effects = new WardrobeEffects(state, entries.subList(20, 32), 27, false);
        assertEquals("12", bridge.fields(inventory, -1).get("entries"));
        bridge.clickEntry(player, inventory, 0, "effect-0", click);
        bridge.clickEntry(player, inventory, 69, "effect-69", click);
        verifyNoMoreInteractions(menus);
    }

    @Test void refreshingKeepsWindowAndReplacesStateAndActionsTogether() {
        var id = UUID.randomUUID(); var state = MenuState.main("head");
        var original = new CosmeticMenuHolder(id, state); var inventory = mock(Inventory.class);
        original.inventory(inventory); original.action(18, new MenuAction.SelectCosmetic("old"));
        var next = new CosmeticMenuHolder(id, state.withRarity("epic")); next.inventory(mock(Inventory.class));
        next.renderedTitle(Component.text("Page 1/1")); next.action(19, new MenuAction.SelectCosmetic("new"));
        original.refreshFrom(next);
        assertSame(inventory, original.getInventory()); assertEquals("epic", original.state().filters().rarity());
        assertNull(original.action(18)); assertEquals(new MenuAction.SelectCosmetic("new"), original.action(19));
        assertEquals(next.renderedTitle(), original.renderedTitle());
    }
}
