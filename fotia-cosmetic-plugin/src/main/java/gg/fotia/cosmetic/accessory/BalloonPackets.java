package gg.fotia.cosmetic.accessory;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.player.Equipment;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerAttachEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.UUID;

/** 同一视角的所有观察者共用一份相对位移基准。模型和绳端始终一起更新。 */
final class BalloonPackets {
    private final Part carrier;
    private final Part anchor;

    BalloonPackets(VirtualEntityIdAllocator ids, boolean lead) {
        carrier = new Part(ids.nextId());
        anchor = lead ? new Part(ids.nextId()) : null;
    }

    void advance(AccessoryPosition pose) {
        carrier.advance(pose.carrier());
        if (anchor != null) anchor.advance(pose.anchor());
    }

    float yaw() {
        return carrier.yaw;
    }

    boolean moved() {
        return carrier.movement.sent() || (anchor != null && anchor.movement.sent());
    }

    void move(Player viewer) {
        carrier.move(viewer);
        if (anchor != null) anchor.move(viewer);
    }

    void spawn(Player viewer, int ownerEntityId, ItemStack item) {
        if (anchor != null) anchor.spawn(viewer, EntityTypes.PUFFERFISH);
        carrier.spawn(viewer, EntityTypes.ARMOR_STAND);
        send(viewer, new WrapperPlayServerEntityEquipment(carrier.id, List.of(new Equipment(EquipmentSlot.HELMET, item.copy()))));
        if (anchor != null) send(viewer, new WrapperPlayServerAttachEntity(anchor.id, ownerEntityId, true));
    }

    void destroy(Player viewer) {
        if (viewer == null) return;
        send(viewer, anchor == null ? new WrapperPlayServerDestroyEntities(carrier.id)
                : new WrapperPlayServerDestroyEntities(carrier.id, anchor.id));
    }

    private static void send(Player viewer, PacketWrapper<?> packet) {
        PacketEvents.getAPI().getPlayerManager().sendPacket(viewer, packet);
    }

    private static final class Part {
        final int id;
        final UUID uuid = UUID.randomUUID();
        final VirtualPositionTracker position = new VirtualPositionTracker();
        VirtualPositionTracker.Movement movement;
        float yaw;

        Part(int id) {
            this.id = id;
        }

        void advance(Location to) {
            yaw = to.getYaw();
            movement = position.advance(to.getX(), to.getY(), to.getZ(), yaw, 0F);
        }

        void move(Player viewer) {
            if (movement.sent()) send(viewer, VirtualMovementPacketFactory.create(id, movement));
        }

        void spawn(Player viewer, EntityType type) {
            var at = new com.github.retrooper.packetevents.protocol.world.Location(
                    position.x(), position.y(), position.z(), yaw, 0F);
            for (var packet : VirtualAccessorySpawnPackets.create(id, uuid, type, at)) send(viewer, packet);
        }
    }
}
