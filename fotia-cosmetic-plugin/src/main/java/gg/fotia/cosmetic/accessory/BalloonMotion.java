package gg.fotia.cosmetic.accessory;

import org.bukkit.Location;

/** 佩戴者本机的玩家没有远端实体插值。仅对该玩家看到的气球补偿近期位移。 */
final class BalloonMotion {
    private static final double MAX_SHIFT = 1.0;
    private int lastTick;
    private int lastSnapTick = Integer.MIN_VALUE;
    private double x, y, z, shiftX, shiftY, shiftZ;
    private boolean initialized;

    // 视线越过旧肩线时跳过直线插值。新位置仍用身体朝向计算，每 tick 至多纠正一次。
    boolean snapTurn(float previousYaw, float look, int tick) {
        if (tick == lastSnapTick || Math.abs(Location.normalizeYaw(look - previousYaw)) < 90F) return false;
        lastSnapTick = tick;
        return true;
    }

    Location project(Location feet, int tick, int compensationTicks) {
        int elapsed = tick - lastTick;
        if (initialized && elapsed == 0 && x == feet.getX() && y == feet.getY() && z == feet.getZ())
            return shifted(feet);

        shiftX = shiftY = shiftZ = 0;
        if (initialized && elapsed > 0 && elapsed <= 5) {
            double dx = (feet.getX() - x) / elapsed;
            double dy = (feet.getY() - y) / elapsed;
            double dz = (feet.getZ() - z) / elapsed;
            double speed = Math.sqrt(dx * dx + dy * dy + dz * dz);
            // 远距离跳变、击退及快速坠落不外推，避免绳端甩过玩家。
            if (speed > 0 && speed <= 0.6) {
                double scale = Math.min(compensationTicks, MAX_SHIFT / speed);
                shiftX = dx * scale;
                shiftY = Math.clamp(dy * scale, -0.6, 0.6);
                shiftZ = dz * scale;
            }
        }
        initialized = true;
        lastTick = tick;
        x = feet.getX();
        y = feet.getY();
        z = feet.getZ();
        return shifted(feet);
    }

    private Location shifted(Location feet) {
        return feet.clone().add(shiftX, shiftY, shiftZ);
    }

    void reset() {
        initialized = false;
    }
}
