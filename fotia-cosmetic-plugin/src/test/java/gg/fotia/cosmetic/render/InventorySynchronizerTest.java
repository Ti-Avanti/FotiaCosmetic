package gg.fotia.cosmetic.render;

import java.util.ArrayList;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class InventorySynchronizerTest {
    @Test
    void repairsTheWearerAndObserversOnceAfterAWholeBurstOfInventoryChanges() {
        var tasks = new ArrayList<Runnable>();
        var observers = new ArrayList<Player>();
        var synchronizer = new InventorySynchronizer(tasks::add, observers::add);
        Player player = player();
        for (int i = 0; i < 100; i++) synchronizer.refresh(player);
        assertEquals(1, tasks.size());
        assertEquals(0, observers.size());
        verify(player, never()).updateInventory();
        tasks.removeFirst().run();
        verify(player).updateInventory();
        assertEquals(java.util.List.of(player), observers);
    }

    @Test
    void doesNotBroadcastEquipmentForAPlayerWhoDisconnectedBeforeTheFlush() {
        var tasks = new ArrayList<Runnable>();
        var observers = new ArrayList<Player>();
        var synchronizer = new InventorySynchronizer(tasks::add, observers::add);
        Player player = player();
        synchronizer.refresh(player);
        when(player.isOnline()).thenReturn(false);
        tasks.removeFirst().run();
        assertEquals(0, observers.size());
        verify(player, never()).updateInventory();
    }

    @Test
    void coalescesRapidClicksAndAllowsTheNextTickToRefreshAgain() {
        var tasks = new ArrayList<Runnable>();
        var synchronizer = new InventorySynchronizer(tasks::add);
        Player player = player();
        for (int i = 0; i < 100; i++) synchronizer.refresh(player);
        assertEquals(1, tasks.size());
        verify(player, never()).updateInventory();
        tasks.removeFirst().run();
        verify(player).updateInventory();
        synchronizer.refresh(player);
        assertEquals(1, tasks.size());
        tasks.removeFirst().run();
        verify(player, times(2)).updateInventory();
    }

    @Test
    void creativeCorrectionUpdatesOnlyEquipmentAndPreservesTheLocalCursor() {
        var tasks = new ArrayList<Runnable>();
        var viewers = new ArrayList<Player>();
        var corrected = new ArrayList<Player>();
        var sync = new InventorySynchronizer(tasks::add, viewers::add, corrected::add);
        var player = player();
        when(player.getGameMode()).thenReturn(org.bukkit.GameMode.CREATIVE);
        sync.refresh(player);
        tasks.removeFirst().run();
        verify(player, never()).updateInventory();
        assertEquals(java.util.List.of(player), corrected);
        assertEquals(java.util.List.of(player), viewers);
    }

    @Test
    void skipsDisconnectedPlayersWithoutPreventingAnotherPlayersRefresh() {
        var tasks = new ArrayList<Runnable>();
        var synchronizer = new InventorySynchronizer(tasks::add);
        Player offline = player(), online = player();
        synchronizer.refresh(offline);
        synchronizer.refresh(online);
        when(offline.isOnline()).thenReturn(false);
        tasks.forEach(Runnable::run);
        verify(offline, never()).updateInventory();
        verify(online).updateInventory();
    }

    private Player player() {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.isOnline()).thenReturn(true);
        return player;
    }
}
