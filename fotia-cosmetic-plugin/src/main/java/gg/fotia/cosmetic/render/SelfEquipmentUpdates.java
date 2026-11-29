package gg.fotia.cosmetic.render;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPlayerInventory;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.util.function.BiFunction;

/** 单独同步盔甲和副手。创造界面的鼠标物品由客户端持有，全量窗口包会将它清空。 */
final class SelfEquipmentUpdates {
    private SelfEquipmentUpdates() {}

    static void send(Player player) { send(player, (item, viewer) -> item); }

    static void send(Player player, BiFunction<ItemStack,Player,ItemStack> forClient) {
        for (int index = 36; index <= 40; index++) sendSlot(player, index, forClient);
    }

    static void sendSlot(Player player, int index, BiFunction<ItemStack,Player,ItemStack> forClient) {
        var real = player.getInventory().getItem(index);
        var item = real == null ? ItemStack.empty() : forClient.apply(real, player);
        var stack = SpigotConversionUtil.fromBukkitItemStack(item);
        PacketEvents.getAPI().getPlayerManager().sendPacket(player, new WrapperPlayServerSetPlayerInventory(index, stack));
    }
}
