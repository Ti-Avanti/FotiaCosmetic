package gg.fotia.cosmetic.accessory;

import com.github.retrooper.packetevents.protocol.entity.EntityPositionData;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityPositionSync;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRelativeMoveAndRotation;

final class VirtualMovementPacketFactory {
    private VirtualMovementPacketFactory() {
    }

    static PacketWrapper<?> create(int entityId, VirtualPositionTracker.Movement movement) {
        if (movement.type() == VirtualPositionTracker.MovementType.RELATIVE) {
            return new WrapperPlayServerEntityRelativeMoveAndRotation(
                    entityId,
                    movement.x(),
                    movement.y(),
                    movement.z(),
                    movement.yaw(),
                    movement.pitch(),
                    false
            );
        }
        if (movement.type() != VirtualPositionTracker.MovementType.ABSOLUTE) {
            throw new IllegalArgumentException("Cannot create a packet for an unsent movement");
        }
        return new WrapperPlayServerEntityPositionSync(
                entityId,
                new EntityPositionData(
                        new Vector3d(movement.x(), movement.y(), movement.z()),
                        Vector3d.zero(),
                        movement.yaw(),
                        movement.pitch()
                ),
                false
        );
    }
}
