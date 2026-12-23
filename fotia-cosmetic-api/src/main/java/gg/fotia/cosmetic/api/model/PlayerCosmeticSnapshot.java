package gg.fotia.cosmetic.api.model;

import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public record PlayerCosmeticSnapshot(
        UUID playerId,
        Set<String> ownedCosmetics,
        Map<String, Instant> cosmeticExpirations,
        Map<CosmeticSlot, String> equippedCosmetics,
        Map<WeaponType, String> selectedWeaponSkins,
        Map<String, String> selectedItemWeaponSkins,
        ArmorTrimProfile armorTrims,
        Set<String> upgradedCosmetics
) {
    public PlayerCosmeticSnapshot(UUID playerId, Set<String> ownedCosmetics, Map<String, Instant> cosmeticExpirations,
            Map<CosmeticSlot, String> equippedCosmetics, Map<WeaponType, String> selectedWeaponSkins,
            Map<String, String> selectedItemWeaponSkins, ArmorTrimProfile armorTrims) {
        this(playerId, ownedCosmetics, cosmeticExpirations, equippedCosmetics, selectedWeaponSkins,
                selectedItemWeaponSkins, armorTrims, Set.of());
    }

    public PlayerCosmeticSnapshot(UUID playerId, Set<String> ownedCosmetics, Map<String, Instant> cosmeticExpirations,
            Map<CosmeticSlot, String> equippedCosmetics, Map<WeaponType, String> selectedWeaponSkins) {
        this(playerId, ownedCosmetics, cosmeticExpirations, equippedCosmetics, selectedWeaponSkins, Map.of());
    }
    public PlayerCosmeticSnapshot(UUID playerId, Set<String> ownedCosmetics, Map<String, Instant> cosmeticExpirations,
            Map<CosmeticSlot, String> equippedCosmetics, Map<WeaponType, String> selectedWeaponSkins,
            Map<String, String> selectedItemWeaponSkins) {
        this(playerId, ownedCosmetics, cosmeticExpirations, equippedCosmetics, selectedWeaponSkins,
                selectedItemWeaponSkins, ArmorTrimProfile.EMPTY);
    }

    public PlayerCosmeticSnapshot {
        upgradedCosmetics = Set.copyOf(upgradedCosmetics);
        Objects.requireNonNull(armorTrims, "armorTrims");
        Objects.requireNonNull(playerId, "playerId");
        ownedCosmetics = Set.copyOf(ownedCosmetics);
        cosmeticExpirations = Map.copyOf(cosmeticExpirations);
        if (!ownedCosmetics.containsAll(cosmeticExpirations.keySet())) {
            throw new IllegalArgumentException("到期时间只能属于玩家已拥有的时装");
        }
        EnumMap<CosmeticSlot, String> equippedCopy = new EnumMap<>(CosmeticSlot.class);
        equippedCopy.putAll(equippedCosmetics);
        equippedCosmetics = Map.copyOf(equippedCopy);
        EnumMap<WeaponType, String> weaponCopy = new EnumMap<>(WeaponType.class);
        weaponCopy.putAll(selectedWeaponSkins);
        selectedWeaponSkins = Map.copyOf(weaponCopy);
        // 键为完整 target，例如 weapon:sword:emerald_sword，各传奇武器可分别选择。
        selectedItemWeaponSkins = Map.copyOf(selectedItemWeaponSkins);
    }

    public Optional<Instant> expiresAt(String cosmeticId) {
        return Optional.ofNullable(cosmeticExpirations.get(cosmeticId));
    }

    public String weaponSkin(WeaponTarget target) {
        return target.itemScoped() ? selectedItemWeaponSkins.get(target.key()) : selectedWeaponSkins.get(target.weaponType());
    }
}
