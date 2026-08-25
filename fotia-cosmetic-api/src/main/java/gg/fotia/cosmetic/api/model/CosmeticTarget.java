package gg.fotia.cosmetic.api.model;

public sealed interface CosmeticTarget permits SlotTarget, WeaponTarget {
    String key();
}
