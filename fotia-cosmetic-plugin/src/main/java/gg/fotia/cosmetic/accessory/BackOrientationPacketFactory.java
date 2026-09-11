package gg.fotia.cosmetic.accessory;

import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityHeadLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;

import java.util.List;

final class BackOrientationPacketFactory {
    private BackOrientationPacketFactory() {
    }

    static List<PacketWrapper<?>> create(int entityId, Vector3d position, float yaw) {
        return List.of(
                new WrapperPlayServerEntityTeleport(entityId, position, yaw, 0.0F, false),
                new WrapperPlayServerEntityHeadLook(entityId, yaw)
        );
    }
}
