package gg.fotia.cosmetic.api;

import java.util.Optional;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** 可选的真实武器图标和对局限制；仅在服务器主线程调用，不得发放物品。 */
public interface LegendaryWeaponProvider {
    Optional<ItemStack> icon(Player viewer, String itemId);
    default boolean canSelect(Player player) { return true; }
}
