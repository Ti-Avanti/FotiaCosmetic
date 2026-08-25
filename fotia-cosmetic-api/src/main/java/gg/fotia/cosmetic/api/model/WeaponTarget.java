package gg.fotia.cosmetic.api.model;

import java.util.Objects;

public record WeaponTarget(WeaponType weaponType) implements CosmeticTarget {
    public WeaponTarget {
        Objects.requireNonNull(weaponType, "weaponType");
    }

    @Override
    public String key() {
        return "weapon:" + weaponType.name().toLowerCase();
    }
}
