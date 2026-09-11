package gg.fotia.cosmetic.accessory;

final class RelativeMovement {
    private static final double MINIMUM_DELTA = -8.0D;
    private static final double MAXIMUM_DELTA = 8.0D;
    private static final int MAXIMUM_UPDATES_BEFORE_RESYNC = 100;

    private RelativeMovement() {
    }

    static boolean canEncode(
            boolean positioned,
            int updatesSinceAbsoluteSync,
            double deltaX,
            double deltaY,
            double deltaZ
    ) {
        return positioned
                && updatesSinceAbsoluteSync < MAXIMUM_UPDATES_BEFORE_RESYNC
                && encodable(deltaX)
                && encodable(deltaY)
                && encodable(deltaZ);
    }

    static double quantize(double delta) {
        return (short) (int) (delta * 4096.0D) / 4096.0D;
    }

    private static boolean encodable(double delta) {
        return Double.isFinite(delta) && delta >= MINIMUM_DELTA && delta < MAXIMUM_DELTA;
    }
}
