package gg.fotia.cosmetic.render;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import org.bukkit.inventory.EquipmentSlot;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class EquipmentSlots {
    private static final Map<CosmeticSlot, EquipmentSlot> COSMETIC_TO_BUKKIT;
    private static final List<EquipmentSlot> STANDARD = List.of(
            EquipmentSlot.HAND,
            EquipmentSlot.OFF_HAND,
            EquipmentSlot.FEET,
            EquipmentSlot.LEGS,
            EquipmentSlot.CHEST,
            EquipmentSlot.HEAD
    );

    static {
        EnumMap<CosmeticSlot, EquipmentSlot> values = new EnumMap<>(CosmeticSlot.class);
        values.put(CosmeticSlot.HEAD, EquipmentSlot.HEAD);
        values.put(CosmeticSlot.CHEST, EquipmentSlot.CHEST);
        values.put(CosmeticSlot.LEGS, EquipmentSlot.LEGS);
        values.put(CosmeticSlot.FEET, EquipmentSlot.FEET);
        values.put(CosmeticSlot.OFF_HAND, EquipmentSlot.OFF_HAND);
        COSMETIC_TO_BUKKIT = Map.copyOf(values);
    }

    private EquipmentSlots() {
    }

    public static EquipmentSlot bukkit(CosmeticSlot slot) {
        return COSMETIC_TO_BUKKIT.get(slot);
    }

    public static List<EquipmentSlot> standard() {
        return STANDARD;
    }

    public static boolean physicalCosmeticSlot(CosmeticSlot slot) {
        return COSMETIC_TO_BUKKIT.containsKey(slot);
    }
}
