package gg.fotia.cosmetic.render;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.config.ContentSnapshot;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.Map;

@FunctionalInterface
public interface EquipmentOverrideContributor {
    void contribute(
            Player player,
            PlayerCosmeticSnapshot profile,
            ContentSnapshot content,
            Map<EquipmentSlot, ItemStack> overrides
    );
}
