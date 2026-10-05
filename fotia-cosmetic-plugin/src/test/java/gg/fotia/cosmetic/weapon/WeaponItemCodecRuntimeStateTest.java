package gg.fotia.cosmetic.weapon;

import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WeaponItemCodecRuntimeStateTest {
    @Test
    void preservesRuntimeDamageAndUnbreakableStateWhenRestoring() {
        ItemStack visible = mock(ItemStack.class);
        ItemStack original = mock(ItemStack.class);
        Damageable visibleMeta = mock(Damageable.class);
        Damageable originalMeta = mock(Damageable.class);
        var sourceData = mock(org.bukkit.persistence.PersistentDataContainer.class);
        var restoredData = mock(org.bukkit.persistence.PersistentDataContainer.class);
        when(visibleMeta.clone()).thenReturn(visibleMeta);
        when(visibleMeta.getPersistentDataContainer()).thenReturn(sourceData);
        when(originalMeta.getPersistentDataContainer()).thenReturn(restoredData);
        when(sourceData.getKeys()).thenReturn(java.util.Set.of());
        when(restoredData.getKeys()).thenReturn(java.util.Set.of());
        when(visible.getItemMeta()).thenReturn(visibleMeta);
        when(original.getItemMeta()).thenReturn(originalMeta);
        when(visible.getAmount()).thenReturn(1);
        when(visible.getEnchantments()).thenReturn(Map.of());
        when(original.getEnchantments()).thenReturn(Map.of());
        when(visibleMeta.getDamage()).thenReturn(47);
        when(visibleMeta.isUnbreakable()).thenReturn(true);

        WeaponItemCodec codec = new WeaponItemCodec(null);

        assertSame(original, codec.preserveRuntimeState(visible, original));
        verify(original).setAmount(1);
        verify(originalMeta).setDamage(47);
        verify(originalMeta).setUnbreakable(true);
        verify(original).setItemMeta(originalMeta);
    }
}
