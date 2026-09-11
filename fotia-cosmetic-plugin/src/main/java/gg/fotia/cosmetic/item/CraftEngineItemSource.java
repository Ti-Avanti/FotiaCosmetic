package gg.fotia.cosmetic.item;

import net.momirealms.craftengine.bukkit.api.CraftEngineItems;
import net.momirealms.craftengine.bukkit.item.BukkitItemManager;
import net.momirealms.craftengine.bukkit.plugin.network.BukkitNetworkManager;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

public final class CraftEngineItemSource implements ItemSource {
    @Override
    public boolean valid(String id) {
        try {
            Key key = Key.of(id);
            if (CraftEngineItems.loadedItems().isEmpty()) {
                return true;
            }
            return CraftEngineItems.byId(key) != null;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    @Override
    public Optional<ItemStack> build(String id, @Nullable Player player) {
        try {
            var customItem = CraftEngineItems.byId(Key.of(id));
            if (customItem == null) {
                return Optional.empty();
            }
            ItemStack serverStack = customItem.buildBukkitItem();
            var craftEnginePlayer = player == null
                    ? null
                    : BukkitNetworkManager.instance().getOnlineUser(player.getUniqueId());
            return BukkitItemManager.instance().s2c(serverStack, craftEnginePlayer)
                    .or(() -> Optional.of(serverStack));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    @Override
    public ItemStack prepareServerCarrier(String id, ItemStack rendered) {
        var carrier = BukkitItemManager.instance().wrap(rendered.clone());
        carrier.customId(Key.of(id));
        return carrier.getBukkitItem();
    }
}
