package gg.fotia.cosmetic.render;

import java.util.UUID;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;

class ArmorTrimCreativeTest {
    private final NamespacedKey key = new NamespacedKey("fotiacosmetic", "trim_projection");

    @Test void creativeCopyRestoresTheRememberedOriginalEvenAfterAnotherColorWasSelected() {
        var plugin = mock(Plugin.class);
        when(plugin.getName()).thenReturn("FotiaCosmetic");
        var projection = new ArmorTrimProjection(plugin, (player, slot) -> {});
        UUID player = UUID.randomUUID();
        var real = mock(ItemStack.class);
        var saved = mock(ItemStack.class);
        var restored = mock(ItemStack.class);
        when(real.clone()).thenReturn(saved);
        when(saved.clone()).thenReturn(restored);
        var first = projection.remember(player, real, appearance());
        projection.remember(player, real, appearance());
        var echo = creative(player, first.token());
        projection.creative(echo);
        verify(echo).setCursor(restored);
        var foreign = creative(UUID.randomUUID(), first.token());
        projection.creative(foreign);
        verify(foreign).setCancelled(true);
        projection.forget(player);
        var stale = creative(player, first.token());
        projection.creative(stale);
        verify(stale).setCancelled(true);
    }

    @Test void ordinaryCreativeSmithingItemsAreUntouched() {
        var plugin = mock(Plugin.class);
        when(plugin.getName()).thenReturn("FotiaCosmetic");
        var event = creative(UUID.randomUUID(), null);
        new ArmorTrimProjection(plugin, (player, slot) -> {}).creative(event);
        verify(event, never()).setCursor(any());
        verify(event, never()).setCancelled(anyBoolean());
    }

    private ItemStack appearance() {
        var item = mock(ItemStack.class);
        var projected = mock(ItemStack.class);
        when(item.clone()).thenReturn(projected);
        return item;
    }

    private InventoryCreativeEvent creative(UUID id, String token) {
        var event = mock(InventoryCreativeEvent.class);
        var player = mock(Player.class);
        var item = mock(ItemStack.class);
        var meta = mock(ItemMeta.class);
        var tags = mock(PersistentDataContainer.class);
        when(player.getUniqueId()).thenReturn(id);
        when(event.getWhoClicked()).thenReturn(player);
        when(event.getCursor()).thenReturn(item);
        when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(tags);
        when(tags.has(key, PersistentDataType.STRING)).thenReturn(token != null);
        when(tags.get(key, PersistentDataType.STRING)).thenReturn(token);
        return event;
    }
}
