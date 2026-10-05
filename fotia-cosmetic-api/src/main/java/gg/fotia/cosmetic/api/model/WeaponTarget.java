package gg.fotia.cosmetic.api.model;

import java.util.Objects;

public record WeaponTarget(WeaponType weaponType, String itemId) implements CosmeticTarget {
    public WeaponTarget(WeaponType weaponType) { this(weaponType, ""); }
    public WeaponTarget {
        Objects.requireNonNull(weaponType, "weaponType");
        itemId = itemId == null ? "" : itemId.toLowerCase(java.util.Locale.ROOT);
        if (!itemId.isEmpty() && !itemId.matches("[a-z0-9_.-]{1,40}")) throw new IllegalArgumentException("无效的自定义武器 id：" + itemId);
    }

    public boolean itemScoped() { return !itemId.isEmpty(); }

    public static WeaponTarget fromKey(String key) {
        String[] parts = key.toLowerCase(java.util.Locale.ROOT).split(":", -1);
        if (parts.length < 2 || parts.length > 3 || !parts[0].equals("weapon") || parts.length == 3 && parts[2].isEmpty())
            throw new IllegalArgumentException("武器 target 必须是 weapon:<类型>[:<自定义物品id>]");
        return new WeaponTarget(WeaponType.valueOf(parts[1].toUpperCase(java.util.Locale.ROOT)), parts.length == 3 ? parts[2] : "");
    }

    @Override
    public String key() {
        return "weapon:" + weaponType.name().toLowerCase(java.util.Locale.ROOT) + (itemScoped() ? ":" + itemId : "");
    }
}
