package gg.fotia.cosmetic.item;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

public final class VanillaItemSource implements ItemSource {
    @Override
    public boolean cacheable() {
        return true;
    }

    @Override
    public boolean valid(String id) {
        Material material = Material.matchMaterial(id);
        return material != null && material.isItem() && !material.isAir();
    }

    @Override
    public Optional<ItemStack> build(String id, @Nullable Player player) {
        Material material = Material.matchMaterial(id);
        if (material == null || !material.isItem() || material.isAir()) {
            return Optional.empty();
        }
        return Optional.of(ItemStack.of(material));
    }
}
