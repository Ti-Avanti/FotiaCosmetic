package gg.fotia.cosmetic.accessory;

final class BackOrientationTracker {
    private static final double ROTATION_EPSILON = 0.5D;
    private float lastYaw = Float.NaN;

    boolean shouldSynchronize(float yaw, boolean force) {
        boolean changed = Float.isNaN(lastYaw)
                || Math.abs(Math.IEEEremainder(yaw - lastYaw, 360.0D)) > ROTATION_EPSILON;
        if (changed) {
            lastYaw = yaw;
        }
        return force || changed;
    }
}
