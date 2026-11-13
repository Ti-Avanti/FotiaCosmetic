package gg.fotia.cosmetic.render;

import gg.fotia.cosmetic.config.ContentSnapshot;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import java.util.function.Supplier;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ActualEquipmentProtectionListenerTest {
    @Test
    void protectsAnActualOffhandWhenFIsPressedOverAnotherInventorySlot() {
        ActualEquipmentManager equipment = mock(ActualEquipmentManager.class);
        var listener = new ActualEquipmentProtectionListener(equipment, () -> null, new InventorySynchronizer(Runnable::run));
        Player player = mock(Player.class);
        var inventory = mock(org.bukkit.inventory.PlayerInventory.class);
        ItemStack cosmetic = mock(ItemStack.class);
        when(player.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
        when(player.isOnline()).thenReturn(true);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInOffHand()).thenReturn(cosmetic);
        when(equipment.tagged(cosmetic)).thenReturn(true);
        var event = mock(InventoryClickEvent.class);
        when(event.getWhoClicked()).thenReturn(player);
        when(event.getHotbarButton()).thenReturn(-1);
        when(event.getClick()).thenReturn(org.bukkit.event.inventory.ClickType.SWAP_OFFHAND);

        listener.onInventoryClick(event);

        verify(event).setCancelled(true);
        verify(player).updateInventory();
    }

    @Test
    void resynchronizesTheClientAfterCancellingAClickOnActualEquipment() {
        ActualEquipmentManager equipment = mock(ActualEquipmentManager.class);
        InventorySynchronizer synchronizer = new InventorySynchronizer(Runnable::run);
        @SuppressWarnings("unchecked")
        Supplier<ContentSnapshot> content = mock(Supplier.class);
        ActualEquipmentProtectionListener listener = new ActualEquipmentProtectionListener(
                equipment,
                content,
                synchronizer
        );
        InventoryClickEvent event = mock(InventoryClickEvent.class);
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
        when(player.isOnline()).thenReturn(true);
        ItemStack item = mock(ItemStack.class);
        when(event.getWhoClicked()).thenReturn(player);
        when(event.getCurrentItem()).thenReturn(item);
        when(equipment.tagged(item)).thenReturn(true);

        listener.onInventoryClick(event);

        verify(event).setCancelled(true);
        verify(player).updateInventory();
    }
}
