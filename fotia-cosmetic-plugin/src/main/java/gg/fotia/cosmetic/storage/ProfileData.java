package gg.fotia.cosmetic.storage;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.WeaponType;

import gg.fotia.cosmetic.api.model.ArmorTrimProfile;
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
        Map<String, Long> externalOwnership,
        long revision,
        ArmorTrimProfile armorTrims,
        Map<String, Long> upgrades
) {
    public ProfileData(UUID playerId, Map<String, Long> owned, Map<CosmeticSlot, String> equipped,
            Map<WeaponType, String> weapons, Map<String, String> items, Map<String, Long> external,
            long revision, ArmorTrimProfile armorTrims) {
        this(playerId, owned, equipped, weapons, items, external, revision, armorTrims, Map.of());
    }

    public ProfileData(UUID playerId, Map<String, Long> owned, Map<CosmeticSlot, String> equipped,
            Map<WeaponType, String> weapons, Map<String, String> items, Map<String, Long> external) {
        this(playerId, owned, equipped, weapons, items, external, 0L);
    }

    public ProfileData(UUID playerId, Map<String, Long> owned, Map<CosmeticSlot, String> equipped,
            Map<WeaponType, String> weapons, Map<String, String> items, Map<String, Long> external, long revision) {
        this(playerId, owned, equipped, weapons, items, external, revision, ArmorTrimProfile.EMPTY);
    }

    public ProfileData withRevision(long value) {
        return new ProfileData(playerId, ownershipExpirations, equippedCosmetics, selectedWeaponSkins, selectedItemWeaponSkins, externalOwnership, value, armorTrims, upgrades);
    }

    public ProfileData(UUID playerId, Map<String, Long> ownershipExpirations, Map<CosmeticSlot, String> equippedCosmetics,
            Map<WeaponType, String> selectedWeaponSkins, Map<String, String> itemSkins) {
        this(playerId, ownershipExpirations, equippedCosmetics, selectedWeaponSkins, itemSkins, Map.of());
    }
    public ProfileData(UUID playerId, Map<String, Long> ownershipExpirations, Map<CosmeticSlot, String> equippedCosmetics,
            Map<WeaponType, String> selectedWeaponSkins) {
        this(playerId, ownershipExpirations, equippedCosmetics, selectedWeaponSkins, Map.of());
    }
    public ProfileData {
        upgrades = Map.copyOf(upgrades);
        Objects.requireNonNull(playerId, "playerId");
        if (revision < 0) throw new IllegalArgumentException("revision 不能小于 0");
        long now = System.currentTimeMillis();
        Map<String, Long> activeOwnership = new HashMap<>();
        ownershipExpirations.forEach((cosmeticId, expiresAt) -> {
            Objects.requireNonNull(cosmeticId, "cosmeticId");
            Objects.requireNonNull(expiresAt, "expiresAt");
            if (expiresAt == 0L || expiresAt > now) {
                activeOwnership.put(cosmeticId, expiresAt);
            }
        });
        // 保留原始到期记录供到期处理器撤销；公开快照仅包含有效拥有记录。
        ownershipExpirations = Map.copyOf(ownershipExpirations);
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
        var ownership = effectiveOwnership();
        ownership.forEach((cosmeticId, expiresAt) -> {
            if (expiresAt > 0L) {
                expirations.put(cosmeticId, Instant.ofEpochMilli(expiresAt));
            }
        });
        return new PlayerCosmeticSnapshot(
                playerId,
                ownership.keySet(),
                expirations,
                equippedCosmetics,
                selectedWeaponSkins,
                selectedItemWeaponSkins,
                armorTrims,
                upgrades.keySet()
        );
    }
}
