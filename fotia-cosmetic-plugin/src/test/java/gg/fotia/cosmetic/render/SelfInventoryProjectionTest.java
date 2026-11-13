package gg.fotia.cosmetic.render;

import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
class SelfInventoryProjectionTest {
    @Test
    void coversDirectInventoryUpdatesWithoutOverwritingStorageOrOtherContainers() {
        Object helmet = new Object(), offhand = new Object();
        var overrides = Map.of(EquipmentSlot.HELMET, helmet, EquipmentSlot.OFF_HAND, offhand);
        assertSame(helmet, SelfInventoryProjection.projectedInventoryItem(39, overrides).orElseThrow());
        assertSame(offhand, SelfInventoryProjection.projectedInventoryItem(40, overrides).orElseThrow());
        assertTrue(SelfInventoryProjection.projectedInventoryItem(5, overrides).isEmpty());
        assertTrue(SelfInventoryProjection.projectedItem(1, 5, overrides).isEmpty());
    }

    @Test
    void keepsVirtualHelmetInThePlayerInventoryAfterTheHelmetSlotSynchronizes() {
        Object virtualHelmet = new Object();
        Map<EquipmentSlot, Object> overrides = new EnumMap<>(EquipmentSlot.class);
        overrides.put(EquipmentSlot.HELMET, virtualHelmet);

        assertSame(virtualHelmet, SelfInventoryProjection.projectedItem(0, 5, overrides).orElseThrow());

        List<Object> vanillaItems = new ArrayList<>();
        for (int slot = 0; slot < 46; slot++) {
            vanillaItems.add(new Object());
        }
        List<Object> projected = SelfInventoryProjection.projectedItems(
                0,
                vanillaItems,
                overrides,
                item -> item
        );

        assertSame(virtualHelmet, projected.get(5));
        assertTrue(projected.stream().skip(6).allMatch(item -> item != virtualHelmet));
    }
}
