package gg.fotia.cosmetic.item;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

public interface ItemSource {
    boolean valid(String id);

    Optional<ItemStack> build(String id, @Nullable Player player);

    default boolean cacheable() {
        return false;
    }

    default ItemStack prepareServerCarrier(String id, ItemStack rendered) {
        return rendered.clone();
    }

    /** 只生成发给客户端的副本，不修改背包中的真实物品。 */
    default ItemStack forClient(ItemStack item, @Nullable Player viewer) {
        return item.clone();
    }
}
