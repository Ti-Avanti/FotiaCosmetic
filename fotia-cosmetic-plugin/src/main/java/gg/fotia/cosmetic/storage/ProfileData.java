package gg.fotia.cosmetic.storage;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.WeaponType;

import java.time.Instant;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public record ProfileData(
        UUID playerId,
        Map<String, Long> ownershipExpirations,
        Map<CosmeticSlot, String> equippedCosmetics,
        Map<WeaponType, String> selectedWeaponSkins,
        Map<String, String> selectedItemWeaponSkins,
        Map<String, Long> externalOwnership
) {
    public ProfileData(UUID playerId, Map<String, Long> ownershipExpirations, Map<CosmeticSlot, String> equippedCosmetics,
            Map<WeaponType, String> selectedWeaponSkins, Map<String, String> itemSkins) {
        this(playerId, ownershipExpirations, equippedCosmetics, selectedWeaponSkins, itemSkins, Map.of());
    }
    public ProfileData(UUID playerId, Map<String, Long> ownershipExpirations, Map<CosmeticSlot, String> equippedCosmetics,
            Map<WeaponType, String> selectedWeaponSkins) {
        this(playerId, ownershipExpirations, equippedCosmetics, selectedWeaponSkins, Map.of());
    }
    public ProfileData {
        Objects.requireNonNull(playerId, "playerId");
        long now = System.currentTimeMillis();
        Map<String, Long> activeOwnership = new HashMap<>();
        ownershipExpirations.forEach((cosmeticId, expiresAt) -> {
            Objects.requireNonNull(cosmeticId, "cosmeticId");
            Objects.requireNonNull(expiresAt, "expiresAt");
            if (expiresAt == 0L || expiresAt > now) {
                activeOwnership.put(cosmeticId, expiresAt);
            }
        });
        ownershipExpirations = Map.copyOf(activeOwnership);
        externalOwnership = Map.copyOf(externalOwnership);
        externalOwnership.forEach((id, expiry) -> { if (expiry == 0 || expiry > now) activeOwnership.merge(id, expiry, (a,b) -> a == 0 || b == 0 ? 0L : Math.max(a,b)); });

        EnumMap<CosmeticSlot, String> equippedCopy = new EnumMap<>(CosmeticSlot.class);
        equippedCosmetics.forEach((slot, cosmeticId) -> {
            if (activeOwnership.containsKey(cosmeticId)) {
                equippedCopy.put(slot, cosmeticId);
            }
        });
        equippedCosmetics = Map.copyOf(equippedCopy);

        EnumMap<WeaponType, String> weaponCopy = new EnumMap<>(WeaponType.class);
        selectedWeaponSkins.forEach((weaponType, cosmeticId) -> {
            if (activeOwnership.containsKey(cosmeticId)) {
                weaponCopy.put(weaponType, cosmeticId);
            }
        });
        selectedWeaponSkins = Map.copyOf(weaponCopy);
        Map<String, String> itemWeapons = new HashMap<>();
        selectedItemWeaponSkins.forEach((target, cosmeticId) -> {
            if (activeOwnership.containsKey(cosmeticId)) {
                var parsed = gg.fotia.cosmetic.api.model.WeaponTarget.fromKey(target);
                if (!parsed.itemScoped()) throw new IllegalArgumentException("自定义武器选择缺少物品 id：" + target);
                itemWeapons.put(parsed.key(), cosmeticId);
            }
        });
        selectedItemWeaponSkins = Map.copyOf(itemWeapons);
    }

    public static ProfileData empty(UUID playerId) {
        return new ProfileData(playerId, Map.of(), Map.of(), Map.of());
    }

    public Set<String> ownedCosmetics() {
        return effectiveOwnership().keySet();
    }

    public Map<String, Long> effectiveOwnership() {
        Map<String, Long> result = new HashMap<>();
        long now = System.currentTimeMillis();
        ownershipExpirations.forEach((id, expiry) -> { if (expiry == 0 || expiry > now) result.put(id, expiry); });
        externalOwnership.forEach((id, expiry) -> { if (expiry == 0 || expiry > now) result.merge(id, expiry, (a,b) -> a == 0 || b == 0 ? 0L : Math.max(a,b)); });
        return Map.copyOf(result);
    }

    public PlayerCosmeticSnapshot snapshot() {
        Map<String, Instant> expirations = new HashMap<>();
        effectiveOwnership().forEach((cosmeticId, expiresAt) -> {
            if (expiresAt > 0L) {
                expirations.put(cosmeticId, Instant.ofEpochMilli(expiresAt));
            }
        });
        return new PlayerCosmeticSnapshot(
                playerId,
                ownedCosmetics(),
                expirations,
                equippedCosmetics,
                selectedWeaponSkins,
                selectedItemWeaponSkins
        );
    }
}
