package gg.fotia.cosmetic.accessory;

import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityHeadLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import org.bukkit.Location;

import java.util.List;

final class BackpackPosePackets {
    private final int standId;
    private final boolean wearerClouds;
    private float lastWearerJoint = Float.NaN;

    BackpackPosePackets(int standId, boolean wearerClouds) {
        this.standId = standId;
        this.wearerClouds = wearerClouds;
    }

    void resetWearer() {
        lastWearerJoint = Float.NaN;
    }

    void updatePose(List<PacketWrapper<?>> packets, BackpackPose pose, boolean self, boolean move, boolean lookChanged) {
        if (move) {
            boolean cloudMounted = self && wearerClouds;
            packets.add(new WrapperPlayServerEntityTeleport(standId,
                    new Vector3d(pose.x(), pose.y() + 2, pose.z()), cloudMounted ? 0F : pose.yaw(self), 0F, false));
            if (cloudMounted) {
                // 云不传递玩家躯干朝向。将已平滑的躯干角度直接应用于显示物品的盔甲架头部，
                // 避免原版对额外的实体转向包再次插值，导致横移时翅膀滞后。
                var joint = wearerJoint(pose.wearerYaw());
                if (joint != null) packets.add(joint);
                return;
            }
        }
        if (move || (!self && lookChanged)) {
            // 普通挂载的模型从原版玩家继承肩线。远端看向包必须和玩家用相同的协议角度，
            // 否则客户端会在头转过 50 度时再次修正骑乘者躯干，导致翅膀额外转动。
            packets.add(new WrapperPlayServerEntityHeadLook(standId, pose.headReference(self)));
        }
    }

    WrapperPlayServerEntityMetadata wearerJoint(float yaw) {
        if (Math.abs(Location.normalizeYaw(yaw - lastWearerJoint)) < 0.1F) return null;
        lastWearerJoint = yaw;
        return new WrapperPlayServerEntityMetadata(standId, List.of(
                new EntityData<>(16, EntityDataTypes.ROTATION, new Vector3f(0F, yaw, 0F))));
    }
}
