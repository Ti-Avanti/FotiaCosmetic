package gg.fotia.cosmetic.accessory;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.netty.channel.ChannelHelper;
import com.github.retrooper.packetevents.protocol.attribute.Attributes;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.player.Equipment;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.*;
import org.bukkit.Location;
import org.bukkit.entity.Marker;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 所有观察者看到同一盔甲架；只给佩戴者生成第一人称模型所需的零半径云。 */
final class BackpackPackets {
    private final EntityRef stand;
    private final List<EntityRef> clouds;
    private final ItemStack item;
    private final ItemStack firstPerson;
    final BackpackPosePackets poses;

    BackpackPackets(Location origin, ItemStack item, ItemStack firstPerson, int height) {
        this.stand = EntityRef.reserve(origin);
        this.poses = new BackpackPosePackets(stand.id, firstPerson != null);
        this.item = item;
        this.firstPerson = firstPerson;
        var layers = new ArrayList<EntityRef>(height);
        for (int i = 0; i < height; i++) layers.add(EntityRef.reserve(origin));
        this.clouds = List.copyOf(layers);
    }

    int standId() {
        return stand.id;
    }

    boolean ownerChain(boolean owner) {
        return owner && firstPerson != null;
    }

    List<PacketWrapper<?>> spawn(BackpackPose at, boolean owner, double scale, boolean bright) {
        var packets = new ArrayList<PacketWrapper<?>>();
        if (ownerChain(owner)) poses.resetWearer();
        float yaw = ownerChain(owner) ? 0F : at.yaw(owner);
        packets.add(stand.spawn(EntityTypes.ARMOR_STAND, at, yaw));
        packets.add(new WrapperPlayServerEntityMetadata(stand.id, List.of(
                new EntityData<>(0, EntityDataTypes.BYTE, (byte) (bright ? 0x21 : 0x20)),
                new EntityData<>(15, EntityDataTypes.BYTE, (byte) 0x10))));
        packets.add(scale(scale));
        if (ownerChain(owner)) {
            for (EntityRef cloud : clouds) {
                packets.add(cloud.spawn(EntityTypes.AREA_EFFECT_CLOUD, at, yaw));
                packets.add(new WrapperPlayServerEntityMetadata(cloud.id, List.of(
                        new EntityData<>(0, EntityDataTypes.BYTE, (byte) 0x20),
                        new EntityData<>(8, EntityDataTypes.FLOAT, 0F))));
            }
        }
        var helmet = ownerChain(owner) ? firstPerson : item;
        packets.add(new WrapperPlayServerEntityEquipment(stand.id,
                List.of(new Equipment(EquipmentSlot.HELMET, helmet.copy()))));
        return packets;
    }

    WrapperPlayServerUpdateAttributes scale(double value) {
        return new WrapperPlayServerUpdateAttributes(stand.id, List.of(
                new WrapperPlayServerUpdateAttributes.Property(Attributes.SCALE, value, List.of())));
    }

    void mount(List<PacketWrapper<?>> packets, int vehicle, boolean owner, int[] passengers, boolean clearChildren) {
        if (ownerChain(owner)) {
            for (EntityRef cloud : clouds) {
                packets.add(new WrapperPlayServerSetPassengers(vehicle, new int[]{cloud.id}));
                vehicle = cloud.id;
            }
        }
        packets.add(new WrapperPlayServerSetPassengers(vehicle, new int[]{stand.id}));
        if (passengers.length != 0 || clearChildren) {
            packets.add(new WrapperPlayServerSetPassengers(stand.id, passengers));
        }
    }

    WrapperPlayServerDestroyEntities destroy(boolean owner) {
        int[] entities = new int[1 + (ownerChain(owner) ? clouds.size() : 0)];
        entities[0] = stand.id;
        for (int i = 1; i < entities.length; i++) entities[i] = clouds.get(i - 1).id;
        return new WrapperPlayServerDestroyEntities(entities);
    }

    static void send(Player viewer, List<PacketWrapper<?>> packets, Runnable afterWrite) {
        var user = PacketEvents.getAPI().getPlayerManager().getUser(viewer);
        if (user == null || packets.isEmpty()) return;
        var channel = user.getChannel();
        // 在同一网络任务内写完整包组。原版只在收到结束分隔包时应用生成、装备和挂载。
        ChannelHelper.runInEventLoop(channel, () -> {
            if (!ChannelHelper.isOpen(channel)) return;
            user.writePacketSilently(new WrapperPlayServerBundle());
            try {
                for (var packet : packets) {
                    if (packet instanceof WrapperPlayServerSetPassengers) user.writePacketSilently(packet);
                    else user.writePacket(packet);
                }
            } finally {
                user.writePacketSilently(new WrapperPlayServerBundle());
                user.flushPackets();
            }
            if (afterWrite != null) afterWrite.run();
        });
    }

    private record EntityRef(int id, UUID uuid) {
        static EntityRef reserve(Location origin) {
            // 从世界的分配器预留编号。未生成的 Marker 不加入世界或参与 tick。
            var reservation = origin.getWorld().createEntity(origin, Marker.class);
            return new EntityRef(reservation.getEntityId(), reservation.getUniqueId());
        }

        WrapperPlayServerSpawnEntity spawn(EntityType type, BackpackPose pose, float yaw) {
            var at = new com.github.retrooper.packetevents.protocol.world.Location(pose.x(), pose.y(),
                    pose.z(), yaw, 0F);
            return new WrapperPlayServerSpawnEntity(id, uuid, type, at, at.getYaw(), 0, Vector3d.zero());
        }
    }
}
