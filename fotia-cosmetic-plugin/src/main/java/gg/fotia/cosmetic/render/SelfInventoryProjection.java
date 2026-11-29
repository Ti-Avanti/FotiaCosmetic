package gg.fotia.cosmetic.render;

import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

final class SelfInventoryProjection {
    private static final int PLAYER_WINDOW = 0;
    private static final int DIRECT_INVENTORY_WINDOW = -2;
    private static final int[] PLAYER_EQUIPMENT_SLOTS = {5, 6, 7, 8, 45};

    private SelfInventoryProjection() {
    }

    static boolean hasProjection(Map<EquipmentSlot, ?> overrides) {
        return overrides.containsKey(EquipmentSlot.HELMET) || overrides.containsKey(EquipmentSlot.CHEST_PLATE)
                || overrides.containsKey(EquipmentSlot.LEGGINGS) || overrides.containsKey(EquipmentSlot.BOOTS)
                || overrides.containsKey(EquipmentSlot.OFF_HAND);
    }

    static <T> Optional<T> projectedInventoryItem(int slot, Map<EquipmentSlot, T> overrides) {
        return projectedItem(DIRECT_INVENTORY_WINDOW, slot, overrides);
    }

    static <T> Optional<T> projectedItem(
            int windowId,
            int slot,
            Map<EquipmentSlot, T> overrides
    ) {
        EquipmentSlot equipmentSlot = equipmentSlot(windowId, slot);
        return equipmentSlot == null ? Optional.empty() : Optional.ofNullable(overrides.get(equipmentSlot));
    }

    static <T> List<T> projectedItems(
            int windowId,
            List<T> items,
            Map<EquipmentSlot, T> overrides,
            UnaryOperator<T> copyOverride
    ) {
        return projectedItems(windowId, items, overrides, copyOverride, item -> false);
    }

    static <T> List<T> projectedItems(
            int windowId, List<T> items, Map<EquipmentSlot, T> overrides,
            UnaryOperator<T> copyOverride, Predicate<T> preserve
    ) {
        if (windowId != PLAYER_WINDOW || overrides.isEmpty()) {
            return items;
        }
        ArrayList<T> projected = null;
        for (int slot : PLAYER_EQUIPMENT_SLOTS) {
            if (slot >= items.size()) {
                continue;
            }
            T override = projectedItem(PLAYER_WINDOW, slot, overrides).orElse(null);
            if (override == null || preserve.test(items.get(slot))) {
                continue;
            }
            if (projected == null) {
                projected = new ArrayList<>(items);
            }
            projected.set(slot, copyOverride.apply(override));
        }
        return projected == null ? items : List.copyOf(projected);
    }

    private static EquipmentSlot equipmentSlot(int windowId, int slot) {
        if (windowId == PLAYER_WINDOW) {
            return switch (slot) {
                case 5 -> EquipmentSlot.HELMET;
                case 6 -> EquipmentSlot.CHEST_PLATE;
                case 7 -> EquipmentSlot.LEGGINGS;
                case 8 -> EquipmentSlot.BOOTS;
                case 45 -> EquipmentSlot.OFF_HAND;
                default -> null;
            };
        }
        if (windowId == DIRECT_INVENTORY_WINDOW) {
            return switch (slot) {
                case 39 -> EquipmentSlot.HELMET;
                case 38 -> EquipmentSlot.CHEST_PLATE;
                case 37 -> EquipmentSlot.LEGGINGS;
                case 36 -> EquipmentSlot.BOOTS;
                case 40 -> EquipmentSlot.OFF_HAND;
                default -> null;
            };
        }
        return null;
    }
}
