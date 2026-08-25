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
        Map<WeaponType, String> selectedWeaponSkins
) {
    public PlayerCosmeticSnapshot {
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
    }

    public Optional<Instant> expiresAt(String cosmeticId) {
        return Optional.ofNullable(cosmeticExpirations.get(cosmeticId));
    }
}
