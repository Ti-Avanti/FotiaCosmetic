package gg.fotia.cosmetic.catalog;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.CosmeticTarget;
import gg.fotia.cosmetic.api.model.SlotTarget;
import gg.fotia.cosmetic.api.model.WeaponTarget;
import gg.fotia.cosmetic.api.model.WeaponType;

import java.util.Locale;

public final class CosmeticTargets {
    private CosmeticTargets() {
    }

    public static CosmeticTarget parse(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("target 不能为空");
        }
        String[] parts = raw.toLowerCase(Locale.ROOT).split(":", 2);
        if (parts.length != 2) {
            throw new IllegalArgumentException("target 必须使用 slot:<部位> 或 weapon:<类型>");
        }
        return switch (parts[0]) {
            case "slot" -> new SlotTarget(parseSlot(parts[1]));
            case "weapon" -> new WeaponTarget(parseWeapon(parts[1]));
            default -> throw new IllegalArgumentException("未知 target 类型：" + parts[0]);
        };
    }

    public static CosmeticSlot parseSlot(String raw) {
        String normalized = switch (raw.toLowerCase(Locale.ROOT)) {
            case "helmet" -> "head";
            case "chestplate" -> "chest";
            case "leggings" -> "legs";
            case "boots" -> "feet";
            case "offhand" -> "off_hand";
            default -> raw;
        };
        try {
            return CosmeticSlot.valueOf(normalized.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("未知时装部位：" + raw, exception);
        }
    }

    public static WeaponType parseWeapon(String raw) {
        try {
            return WeaponType.valueOf(raw.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("未知武器类型：" + raw, exception);
        }
    }
}
