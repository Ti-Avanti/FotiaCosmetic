package gg.fotia.cosmetic.gui;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.Inventory;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CosmeticMenuHolderTest {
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
