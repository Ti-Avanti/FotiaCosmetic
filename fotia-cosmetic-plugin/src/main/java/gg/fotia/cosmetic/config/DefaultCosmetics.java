package gg.fotia.cosmetic.config;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;

import java.util.Map;
import java.util.Optional;

public record DefaultCosmetics(Map<CosmeticSlot, CosmeticDefinition> slots) {
    private static final DefaultCosmetics EMPTY = new DefaultCosmetics(Map.of());

    public DefaultCosmetics {
        slots = Map.copyOf(slots);
    }

    public static DefaultCosmetics empty() {
        return EMPTY;
    }

    public Optional<CosmeticDefinition> find(CosmeticSlot slot) {
        return Optional.ofNullable(slots.get(slot));
    }
}
