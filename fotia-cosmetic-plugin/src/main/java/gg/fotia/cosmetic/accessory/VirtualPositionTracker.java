package gg.fotia.cosmetic.accessory;

final class VirtualPositionTracker {
    private static final double POSITION_EPSILON_SQUARED = 1.0E-6D;
    private static final float ROTATION_EPSILON = 0.5F;

    private boolean positioned;
    private double x;
    private double y;
    private double z;
    private float yaw;
    private float pitch;
    private int relativeUpdatesSinceAbsoluteSync;

    Movement advance(double targetX, double targetY, double targetZ, float targetYaw, float targetPitch) {
        if (!positioned) {
            rememberAbsolute(targetX, targetY, targetZ, targetYaw, targetPitch);
            return Movement.absolute(targetX, targetY, targetZ, targetYaw, targetPitch);
        }

        double deltaX = targetX - x;
        double deltaY = targetY - y;
        double deltaZ = targetZ - z;
        boolean positionChanged = deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ
                > POSITION_EPSILON_SQUARED;
        boolean rotationChanged = angularDistance(targetYaw, yaw) > ROTATION_EPSILON
                || Math.abs(targetPitch - pitch) > ROTATION_EPSILON;
        if (!positionChanged && !rotationChanged) {
            return Movement.none();
        }

        if (RelativeMovement.canEncode(
                true,
                relativeUpdatesSinceAbsoluteSync,
                deltaX,
                deltaY,
                deltaZ
        )) {
            double encodedX = RelativeMovement.quantize(deltaX);
            double encodedY = RelativeMovement.quantize(deltaY);
            double encodedZ = RelativeMovement.quantize(deltaZ);
            if (encodedX == 0.0D && encodedY == 0.0D && encodedZ == 0.0D && !rotationChanged) {
                return Movement.none();
            }
            x += encodedX;
            y += encodedY;
            z += encodedZ;
            yaw = targetYaw;
            pitch = targetPitch;
            relativeUpdatesSinceAbsoluteSync++;
            return Movement.relative(encodedX, encodedY, encodedZ, targetYaw, targetPitch);
        }

        rememberAbsolute(targetX, targetY, targetZ, targetYaw, targetPitch);
        return Movement.absolute(targetX, targetY, targetZ, targetYaw, targetPitch);
    }

    double x() {
        return x;
    }

    double y() {
        return y;
    }

    double z() {
        return z;
    }

    private void rememberAbsolute(double targetX, double targetY, double targetZ, float targetYaw, float targetPitch) {
        positioned = true;
        x = targetX;
        y = targetY;
        z = targetZ;
        yaw = targetYaw;
        pitch = targetPitch;
        relativeUpdatesSinceAbsoluteSync = 0;
    }

    private float angularDistance(float left, float right) {
        float difference = Math.abs(left - right) % 360.0F;
        return difference > 180.0F ? 360.0F - difference : difference;
    }

    enum MovementType {
        NONE,
        RELATIVE,
        ABSOLUTE
    }

    record Movement(MovementType type, double x, double y, double z, float yaw, float pitch) {
        private static Movement none() {
            return new Movement(MovementType.NONE, 0.0D, 0.0D, 0.0D, 0.0F, 0.0F);
        }

        private static Movement relative(double x, double y, double z, float yaw, float pitch) {
            return new Movement(MovementType.RELATIVE, x, y, z, yaw, pitch);
        }

        private static Movement absolute(double x, double y, double z, float yaw, float pitch) {
            return new Movement(MovementType.ABSOLUTE, x, y, z, yaw, pitch);
        }

        boolean sent() {
            return type != MovementType.NONE;
        }
    }
}
