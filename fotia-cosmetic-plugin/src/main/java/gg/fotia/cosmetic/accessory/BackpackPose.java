package gg.fotia.cosmetic.accessory;

import org.bukkit.entity.Player;

/** 两种视角的模型均使用躯干旋转。远端盔甲架还需与原版玩家包一致的头部约束参考角。 */
record BackpackPose(double x, double y, double z, float bodyYaw, float wearerYaw, byte observerLook) {
    private static final float DEGREE_PER_STEP = 360F / 256F;
    BackpackPose {
        bodyYaw = positiveAngle(bodyYaw);
        wearerYaw = positiveAngle(wearerYaw);
    }

    static BackpackPose of(Player owner, WearerBodyRotation wearer) {
        byte observerLook = (byte) Math.floor(owner.getYaw() / DEGREE_PER_STEP);
        return new BackpackPose(owner.getX(), owner.getY(), owner.getZ(), owner.getBodyYaw(), wearer.yaw(owner), observerLook);
    }

    float yaw(boolean self) {
        return self ? wearerYaw : bodyYaw;
    }

    float rotationPacketYaw(boolean self) {
        return rotationByte(yaw(self)) * DEGREE_PER_STEP;
    }

    float headReference(boolean self) {
        return self ? rotationPacketYaw(true) : observerLook * DEGREE_PER_STEP;
    }

    BackpackPose withObserverLook(byte look) {
        return new BackpackPose(x, y, z, bodyYaw, wearerYaw, look);
    }

    boolean changedSince(BackpackPose last) {
        double dx = x - last.x;
        double dy = y - last.y;
        double dz = z - last.z;
        return dx * dx + dy * dy + dz * dz > 0.25D * 0.25D
                || rotationByte(bodyYaw) != rotationByte(last.bodyYaw)
                || rotationByte(wearerYaw) != rotationByte(last.wearerYaw);
    }

    private static byte rotationByte(float yaw) {
        return (byte) Math.round(yaw / DEGREE_PER_STEP);
    }

    private static float positiveAngle(float yaw) {
        float angle = yaw % 360F;
        return angle < 0F ? angle + 360F : angle;
    }
}
