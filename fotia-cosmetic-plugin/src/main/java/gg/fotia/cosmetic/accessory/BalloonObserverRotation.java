package gg.fotia.cosmetic.accessory;

import org.bukkit.Location;

/** 旁观者按玩家转向包的最短弧插值。连续急转时，直接套用服务端躯干角可能选错转向。 */
final class BalloonObserverRotation {
    private static final float ANGLE_STEP = 360F / 256F;
    private static final int INTERPOLATION_TICKS = 3;
    private double x, z;
    private int turnTick;
    private float from, target = Float.NaN, body, serverBody, projected;

    float yaw(int tick, double nextX, double nextZ, float bodyYaw, float look) {
        // 行走、传送、挥手时沿用实际躯干朝向。原地转头时才需要还原远端转动路径。
        boolean aligned = tick - turnTick >= INTERPOLATION_TICKS && bodyYaw != serverBody
                && target == encoded(look) && Math.abs(Location.normalizeYaw(look - bodyYaw)) < 0.01F;
        serverBody = bodyYaw;
        if (x != nextX || z != nextZ || Float.isNaN(target) || aligned) {
            x = nextX;
            z = nextZ;
            body = projected = bodyYaw;
            from = target = encoded(look);
            turnTick = tick - INTERPOLATION_TICKS;
        } else {
            turn(tick, look);
        }
        return projected;
    }

    // 移动事件保留两次气球刷新之间的转向，后一个包到达时只推进已完成的插值。
    void turn(int tick, float look) {
        float next = encoded(look);
        if (Float.isNaN(target) || target == next) return;
        float fraction = Math.clamp((tick - turnTick) / (float) INTERPOLATION_TICKS, 0F, 1F);
        float travelled = Location.normalizeYaw(target - from) * fraction;
        body = follow(body, from, travelled);
        from = Location.normalizeYaw(from + travelled);
        target = next;
        turnTick = tick;
        projected = follow(body, from, Location.normalizeYaw(target - from));
    }

    private static float encoded(float look) {
        return (byte) Math.floor(look / ANGLE_STEP) * ANGLE_STEP;
    }

    private static float follow(float body, float look, float arc) {
        float delta = Location.normalizeYaw(look - body) + arc;
        return Location.normalizeYaw(body + delta - Math.clamp(delta, -50F, 50F));
    }
}
