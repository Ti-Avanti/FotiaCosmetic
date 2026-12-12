package gg.fotia.cosmetic.policy;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.api.model.WeaponType;
import org.bukkit.Material;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

public record PolicyLayer(
        Map<CosmeticSlot, RenderMode> slots,
        Map<WeaponType, RenderMode> weapons,
        Map<WeaponType, Set<Material>> weaponMaterials
) {
    public static final PolicyLayer EMPTY = new PolicyLayer(Map.of(), Map.of(), Map.of());

    public PolicyLayer {
        EnumMap<CosmeticSlot, RenderMode> slotCopy = new EnumMap<>(CosmeticSlot.class);
        slotCopy.putAll(slots);
        slotCopy.computeIfPresent(CosmeticSlot.BACK, (slot, mode) ->
                mode == RenderMode.HIDDEN ? RenderMode.HIDDEN : RenderMode.VIRTUAL);
        slots = Map.copyOf(slotCopy);
        EnumMap<WeaponType, RenderMode> weaponCopy = new EnumMap<>(WeaponType.class);
        weaponCopy.putAll(weapons);
        weapons = Map.copyOf(weaponCopy);
        EnumMap<WeaponType, Set<Material>> materials = new EnumMap<>(WeaponType.class);
        weaponMaterials.forEach((type, allowed) -> materials.put(type, Set.copyOf(allowed)));
        weaponMaterials = Map.copyOf(materials);
    }
}
