package gg.fotia.cosmetic.profile;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.storage.ProfileData;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public final class PlayerProfile {
    private final UUID playerId;
    private final Map<String, Long> ownershipExpirations = new HashMap<>();
    private final EnumMap<CosmeticSlot, String> equipped = new EnumMap<>(CosmeticSlot.class);
    private final EnumMap<WeaponType, String> weaponSkins = new EnumMap<>(WeaponType.class);
    private final Map<String, String> itemWeaponSkins = new HashMap<>();
    private gg.fotia.cosmetic.api.model.ArmorTrimProfile armorTrims;
    public gg.fotia.cosmetic.api.model.ArmorTrimProfile armorTrims() { return armorTrims; }
    void armorTrims(gg.fotia.cosmetic.api.model.ArmorTrimProfile value) { armorTrims = value; }
    private ProfileData savedData;
    private long revision;
    private final Map<String, Long> externalOwnership = new HashMap<>();
    private final Map<String, Long> upgrades = new HashMap<>();

    void upgrade(String id, long now) {
        upgrades.putIfAbsent(id, now);
    }

    boolean upgraded(String id) { return upgrades.containsKey(id); }

    public PlayerProfile(ProfileData data) {
        this.playerId = data.playerId();
        replace(data);
        saved(data);
    }

    public UUID playerId() {
        return playerId;
    }

    public boolean owns(String cosmeticId) {
        Long expiresAt = ownershipExpirations.get(cosmeticId);
        return expiresAt != null && (expiresAt == 0L || expiresAt > System.currentTimeMillis())
                || externalOwnership.containsKey(cosmeticId) && (externalOwnership.get(cosmeticId) == 0L || externalOwnership.get(cosmeticId) > System.currentTimeMillis());
    }

    public boolean grant(String cosmeticId, long expiresAt) {
        if (expiresAt < 0L) {
            throw new IllegalArgumentException("expiresAt 不能小于 0");
        }
        if (!canGrant(cosmeticId, expiresAt)) {
            return false;
        }
        ownershipExpirations.put(cosmeticId, expiresAt);
        return true;
    }

    public boolean canGrant(String cosmeticId, long expiresAt) {
        if (expiresAt < 0L) {
            return false;
        }
        Long previous = ownershipExpirations.get(cosmeticId);
        long now = System.currentTimeMillis();
        if (previous != null && (previous == 0L || previous > now)) {
            if (previous == 0L || (expiresAt != 0L && previous >= expiresAt)) {
                return false;
            }
        }
        return true;
    }

    public boolean revoke(String cosmeticId) {
        boolean changed = ownershipExpirations.remove(cosmeticId) != null;
        if (owns(cosmeticId)) return changed;
        equipped.values().removeIf(cosmeticId::equals);
        weaponSkins.values().removeIf(cosmeticId::equals);
        itemWeaponSkins.values().removeIf(cosmeticId::equals);
        return changed;
    }

    public List<String> expiredCosmetics(long now) {
        List<String> expired = new ArrayList<>();
        ownershipExpirations.forEach((cosmeticId, expiresAt) -> {
            if (expiresAt > 0L && expiresAt <= now && !owns(cosmeticId)) {
                expired.add(cosmeticId);
            }
        });
        return List.copyOf(expired);
    }

    boolean hasExpiredRewards(long now) {
        for (long expiry : externalOwnership.values()) {
            if (expiry > 0 && expiry <= now) return true;
        }
        return false;
    }

    public long expirationEpochMillis(String cosmeticId) {
        return data().effectiveOwnership().getOrDefault(cosmeticId, 0L);
    }

    public String equipped(CosmeticSlot slot) {
        return equipped.get(slot);
    }

    public void equip(CosmeticSlot slot, String cosmeticId) {
        equipped.put(slot, cosmeticId);
    }

    public String unequip(CosmeticSlot slot) {
        return equipped.remove(slot);
    }

    public Map<CosmeticSlot, String> equippedCosmetics() {
        return Map.copyOf(equipped);
    }

    public String weaponSkin(WeaponType weaponType) {
        return weaponSkins.get(weaponType);
    }

    public void selectWeaponSkin(WeaponType weaponType, String cosmeticId) {
        weaponSkins.put(weaponType, cosmeticId);
    }

    public String clearWeaponSkin(WeaponType weaponType) {
        return weaponSkins.remove(weaponType);
    }

    public Map<WeaponType, String> selectedWeaponSkins() {
        return Map.copyOf(weaponSkins);
    }

    public String weaponSkin(gg.fotia.cosmetic.api.model.WeaponTarget target) {
        return target.itemScoped() ? itemWeaponSkins.get(target.key()) : weaponSkin(target.weaponType());
    }

    public void selectWeaponSkin(gg.fotia.cosmetic.api.model.WeaponTarget target, String cosmeticId) {
        if (target.itemScoped()) itemWeaponSkins.put(target.key(), cosmeticId); else selectWeaponSkin(target.weaponType(), cosmeticId);
    }

    public String clearWeaponSkin(gg.fotia.cosmetic.api.model.WeaponTarget target) {
        return target.itemScoped() ? itemWeaponSkins.remove(target.key()) : clearWeaponSkin(target.weaponType());
    }

    public Map<String, String> selectedItemWeaponSkins() { return Map.copyOf(itemWeaponSkins); }

    public void externalOwnership(Map<String, Long> values) {
        externalOwnership.clear(); externalOwnership.putAll(values);
        equipped.values().removeIf(id -> !owns(id));
        weaponSkins.values().removeIf(id -> !owns(id));
        itemWeaponSkins.values().removeIf(id -> !owns(id));
    }

    public ProfileData data() {
        return new ProfileData(playerId, ownershipExpirations, equipped, weaponSkins, itemWeaponSkins, externalOwnership, revision, armorTrims, upgrades);
    }

    public long revision() { return revision; }

    public boolean dirty() {
        return savedData == null || !matches(savedData);
    }

    public void saved(ProfileData data) {
        // 旧保存回调不能把保存期间发生的新修改标记为已落库。
        if (matches(data)) {
            savedData = data;
        }
    }

    private boolean matches(ProfileData data) {
        return playerId.equals(data.playerId())
                && ownershipExpirations.equals(data.ownershipExpirations())
                && equipped.equals(data.equippedCosmetics())
                && weaponSkins.equals(data.selectedWeaponSkins())
                && itemWeaponSkins.equals(data.selectedItemWeaponSkins())
                && externalOwnership.equals(data.externalOwnership()) && armorTrims.equals(data.armorTrims())
                && upgrades.equals(data.upgrades());
    }

    public PlayerCosmeticSnapshot snapshot() {
        return data().snapshot();
    }

    public void replace(ProfileData data) {
        if (!playerId.equals(data.playerId())) {
            throw new IllegalArgumentException("不能用其他玩家的资料替换当前资料");
        }
        revision = data.revision();
        armorTrims = data.armorTrims();
        upgrades.clear();
        upgrades.putAll(data.upgrades());
        externalOwnership.clear();
        externalOwnership.putAll(data.externalOwnership());
        ownershipExpirations.clear();
        ownershipExpirations.putAll(data.ownershipExpirations());
        equipped.clear();
        equipped.putAll(data.equippedCosmetics());
        weaponSkins.clear();
        weaponSkins.putAll(data.selectedWeaponSkins());
        itemWeaponSkins.clear();
        itemWeaponSkins.putAll(data.selectedItemWeaponSkins());
    }
}
