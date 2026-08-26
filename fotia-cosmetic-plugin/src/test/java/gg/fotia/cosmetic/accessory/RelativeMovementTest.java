package gg.fotia.cosmetic.accessory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RelativeMovementTest {
    @Test
    void usesRelativePacketForRepresentableDelta() {
        assertTrue(RelativeMovement.canEncode(true, 0, 0.25D, -0.5D, 7.999D));
        assertTrue(RelativeMovement.canEncode(true, 99, -8.0D, 0.0D, 0.0D));
    }

    @Test
    void fallsBackForFirstSyncLargeDeltaOrPeriodicResync() {
        assertFalse(RelativeMovement.canEncode(false, 0, 0.25D, 0.0D, 0.0D));
        assertFalse(RelativeMovement.canEncode(true, 0, 8.0D, 0.0D, 0.0D));
        assertFalse(RelativeMovement.canEncode(true, 0, -8.001D, 0.0D, 0.0D));
        assertFalse(RelativeMovement.canEncode(true, 100, 0.25D, 0.0D, 0.0D));
        assertFalse(RelativeMovement.canEncode(true, 0, Double.NaN, 0.0D, 0.0D));
    }
}
