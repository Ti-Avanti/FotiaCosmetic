package gg.fotia.cosmetic.api.model;

import java.util.Objects;

public record SlotTarget(CosmeticSlot slot) implements CosmeticTarget {
    public SlotTarget {
        Objects.requireNonNull(slot, "slot");
    }

    @Override
    public String key() {
        return "slot:" + slot.name().toLowerCase();
    }
}
