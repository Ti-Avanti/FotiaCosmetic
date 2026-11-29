package gg.fotia.cosmetic.render;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerDigging;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPlayerInventory;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerWindowItems;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/** 自身背包的显示投影及客户端预测纠正；不修改或拦截真实装备操作。 */
final class SelfInventoryPacketListener extends PacketListenerAbstract {
    private final Function<User, Map<EquipmentSlot, ItemStack>> snapshots;
    private final Consumer<UUID> refresh;

    SelfInventoryPacketListener(Function<User, Map<EquipmentSlot, ItemStack>> snapshots, Consumer<UUID> refresh) {
        super(PacketListenerPriority.HIGHEST);
        this.snapshots = snapshots;
        this.refresh = refresh;
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        var type = event.getPacketType();
        boolean inventoryAction = type == PacketType.Play.Client.CLICK_WINDOW
                || type == PacketType.Play.Client.CLOSE_WINDOW
                || type == PacketType.Play.Client.CREATIVE_INVENTORY_ACTION;
        if (type == PacketType.Play.Client.PLAYER_DIGGING) {
            inventoryAction = switch (new WrapperPlayClientPlayerDigging(event).getAction()) {
                case DROP_ITEM, DROP_ITEM_STACK, SWAP_ITEM_WITH_OFFHAND -> true;
                default -> false;
            };
        }
        if (!inventoryAction || event.getUser().getUUID() == null) return;
        if (!snapshots.apply(event.getUser()).isEmpty()) {
            // 空槽操作也要纠正显示；主手武器虽不投影背包，旁观端仍可能需要修复换手外观。
            refresh.accept(event.getUser().getUUID());
        }
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        var type = event.getPacketType();
        if (type != PacketType.Play.Server.SET_SLOT && type != PacketType.Play.Server.WINDOW_ITEMS
                && type != PacketType.Play.Server.SET_PLAYER_INVENTORY) return;
        var overrides = snapshots.apply(event.getUser());
        if (!SelfInventoryProjection.hasProjection(overrides)) return;
        if (type == PacketType.Play.Server.SET_SLOT) {
            var packet = new WrapperPlayServerSetSlot(event);
            if (FotiaVisionEquipmentMask.isMask(packet.getItem())) return;
            SelfInventoryProjection.projectedItem(packet.getWindowId(), packet.getSlot(), overrides).ifPresent(item -> {
                packet.setItem(item.copy());
                event.markForReEncode(true);
            });
        } else if (type == PacketType.Play.Server.SET_PLAYER_INVENTORY) {
            var packet = new WrapperPlayServerSetPlayerInventory(event);
            if (FotiaVisionEquipmentMask.isMask(packet.getStack())) return;
            SelfInventoryProjection.projectedInventoryItem(packet.getSlot(), overrides).ifPresent(item -> {
                packet.setStack(item.copy());
                event.markForReEncode(true);
            });
        } else {
            var packet = new WrapperPlayServerWindowItems(event);
            var current = packet.getItems();
            var projected = SelfInventoryProjection.projectedItems(packet.getWindowId(), current, overrides, ItemStack::copy, FotiaVisionEquipmentMask::isMask);
            if (current != projected) {
                packet.setItems(projected);
                event.markForReEncode(true);
            }
        }
    }
}
