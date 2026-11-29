package gg.fotia.cosmetic.accessory;

import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.world.Location;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import java.util.List;
import java.util.UUID;

final class VirtualAccessorySpawnPackets {
    private static final int ARMOR_STAND_FLAGS_INDEX = 15;
    private static final byte ARMOR_STAND_MARKER = 0x10;

    private VirtualAccessorySpawnPackets() {}

    static List<PacketWrapper<?>> create(int entityId, UUID uuid, EntityType type, Location position) {
        var spawn = new WrapperPlayServerSpawnEntity(entityId, uuid, type, position, position.getYaw(), 0, Vector3d.zero());
        var invisible = new EntityData<>(0, EntityDataTypes.BYTE, (byte) 0x20);
        var noGravity = new EntityData<>(5, EntityDataTypes.BOOLEAN, true);
        // 原版 marker 盔甲架仍渲染头部装备，准星会穿过它选中后面的玩家。
        List<EntityData<?>> data = type == EntityTypes.ARMOR_STAND
                ? List.of(invisible, noGravity, new EntityData<>(ARMOR_STAND_FLAGS_INDEX, EntityDataTypes.BYTE, ARMOR_STAND_MARKER))
                : List.of(invisible, noGravity);
        return List.of(spawn, new WrapperPlayServerEntityMetadata(entityId, data));
    }
}
