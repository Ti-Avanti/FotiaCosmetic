package gg.fotia.cosmetic.render;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.protocol.player.User;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SelfInventoryPacketListenerTest {
    @Test
    void schedulesCorrectionForClientPredictionEvenWhenBukkitHasNoRealItem() {
        var refreshed = new ArrayList<UUID>();
        var projection = projection(EquipmentSlot.HELMET);
        var listener = new SelfInventoryPacketListener(user -> projection, refreshed::add);
        PacketReceiveEvent event = mock(PacketReceiveEvent.class);
        User user = mock(User.class);
        UUID id = UUID.randomUUID();
        when(user.getUUID()).thenReturn(id);
        when(event.getUser()).thenReturn(user);
        when(event.getPacketType()).thenReturn(PacketType.Play.Client.CLICK_WINDOW);

        listener.onPacketReceive(event);

        assertEquals(java.util.List.of(id), refreshed);
        verify(event, never()).setCancelled(anyBoolean());
    }

    @Test
    void ordinaryPlayersAreSkippedButMainHandSkinsStillRepairObserverEquipment() {
        var refreshed = new ArrayList<UUID>();
        PacketReceiveEvent event = mock(PacketReceiveEvent.class);
        User user = mock(User.class);
        when(user.getUUID()).thenReturn(UUID.randomUUID());
        when(event.getUser()).thenReturn(user);
        when(event.getPacketType()).thenReturn(PacketType.Play.Client.CLICK_WINDOW);
        new SelfInventoryPacketListener(ignored -> Map.of(), refreshed::add).onPacketReceive(event);
        assertTrue(refreshed.isEmpty());
        new SelfInventoryPacketListener(ignored -> projection(EquipmentSlot.MAIN_HAND), refreshed::add)
                .onPacketReceive(event);
        assertEquals(java.util.List.of(user.getUUID()), refreshed);
        assertFalse(SelfInventoryProjection.hasProjection(projection(EquipmentSlot.MAIN_HAND)));
    }

    @SuppressWarnings("unchecked")
    private Map<EquipmentSlot, ItemStack> projection(EquipmentSlot slot) {
        Map<EquipmentSlot, ItemStack> projection = mock(Map.class);
        when(projection.containsKey(slot)).thenReturn(true);
        return projection;
    }
}
