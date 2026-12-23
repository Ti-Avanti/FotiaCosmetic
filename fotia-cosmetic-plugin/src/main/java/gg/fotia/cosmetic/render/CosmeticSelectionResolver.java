package gg.fotia.cosmetic.render;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.api.model.SlotTarget;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;

import java.util.Optional;

/** 只解析显示用时装，不改动玩家拥有列表、选择或持久化资料。 */
public final class CosmeticSelectionResolver {
    private CosmeticSelectionResolver() {
    }

    public static Optional<CosmeticDefinition> resolve(
            PlayerCosmeticSnapshot profile,
            CosmeticSlot slot,
            ContentSnapshot content
    ) {
        return selected(profile, slot, content)
                .or(() -> content.defaultCosmetics().find(slot)
                        .filter(d -> !profile.upgradedCosmetics().contains(d.id()) || profile.ownedCosmetics().contains(d.id()))
                        .map(d -> CosmeticDefinition.appearance(d, profile)));
    }

    public static String followingSelection(
            PlayerCosmeticSnapshot profile, CosmeticSlot slot, ContentSnapshot content,
            String worldName, String fallback
    ) {
        return selected(profile, slot, content).map(CosmeticDefinition::id).orElseGet(() -> {
            if (content.displayPolicy().mode(content.settings().serverId(), worldName, slot) == RenderMode.HIDDEN) {
                return fallback;
            }
            return content.defaultCosmetics().find(slot).map(CosmeticDefinition::id).orElse(fallback);
        });
    }

    private static Optional<CosmeticDefinition> selected(
            PlayerCosmeticSnapshot profile, CosmeticSlot slot, ContentSnapshot content
    ) {
        return content.catalog().find(profile.equippedCosmetics().get(slot))
                .map(d -> CosmeticDefinition.appearance(d, profile))
                .filter(definition -> definition.target() instanceof SlotTarget target && target.slot() == slot);
    }
}
