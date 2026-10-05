package gg.fotia.cosmetic.command;

import gg.fotia.cosmetic.api.model.CosmeticTarget;
import gg.fotia.cosmetic.api.model.SlotTarget;
import gg.fotia.cosmetic.api.model.WeaponTarget;
import gg.fotia.cosmetic.catalog.CosmeticTargets;

import java.util.Locale;
import java.util.Objects;

public record CommandCosmeticTarget(CosmeticTarget target) {
    public CommandCosmeticTarget {
        Objects.requireNonNull(target, "target");
    }

    public static CommandCosmeticTarget parse(String category, String type) {
        if (category == null) {
            throw new IllegalArgumentException("指令分类不能为空");
        }
        CosmeticTarget target = switch (category.toLowerCase(Locale.ROOT)) {
            case "slot" -> new SlotTarget(CosmeticTargets.parseSlot(type));
            case "weapon" -> WeaponTarget.fromKey("weapon:" + type);
            default -> throw new IllegalArgumentException("指令分类必须是 slot 或 weapon");
        };
        return new CommandCosmeticTarget(target);
    }

    public boolean matches(CosmeticTarget actualTarget) {
        if (target instanceof WeaponTarget requested && !requested.itemScoped() && actualTarget instanceof WeaponTarget actual)
            return requested.weaponType() == actual.weaponType();
        return target.equals(actualTarget);
    }

    public String externalForm() {
        if (target instanceof SlotTarget slotTarget) {
            return "slot:" + slotTarget.slot().name().toLowerCase(Locale.ROOT);
        }
        WeaponTarget weaponTarget = (WeaponTarget) target;
        return weaponTarget.key();
    }
}
