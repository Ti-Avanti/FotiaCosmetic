package gg.fotia.cosmetic.policy;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.api.model.WeaponType;

import java.util.EnumMap;
import java.util.Map;

public record PolicyLayer(
        Map<CosmeticSlot, RenderMode> slots,
        Map<WeaponType, RenderMode> weapons
) {
    public static final PolicyLayer EMPTY = new PolicyLayer(Map.of(), Map.of());

    public PolicyLayer {
        EnumMap<CosmeticSlot, RenderMode> slotCopy = new EnumMap<>(CosmeticSlot.class);
        slotCopy.putAll(slots);
        slots = Map.copyOf(slotCopy);
        EnumMap<WeaponType, RenderMode> weaponCopy = new EnumMap<>(WeaponType.class);
        weaponCopy.putAll(weapons);
        weapons = Map.copyOf(weaponCopy);
    }
}
