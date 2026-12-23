package gg.fotia.cosmetic.accessory;

import org.bukkit.Location;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BalloonMotionTest {
    @Test
    void sharpTurnsSkipInterpolationOncePerTickAndIgnoreYawWraparound() {
        var motion = new BalloonMotion();
        assertFalse(motion.snapTurn(175F, -175F, 12));
        assertFalse(motion.snapTurn(0F, 89F, 12));
        assertTrue(motion.snapTurn(175F, 0F, 12));
        assertFalse(motion.snapTurn(0F, 175F, 12));
        assertTrue(motion.snapTurn(0F, 90F, 13));
        assertTrue(motion.snapTurn(90F, -90F, 14));
    }

    @Test
    void predictsOnlyRecentTravelWithoutMutatingFeetOrAccumulatingOffsets() {
        var motion = new BalloonMotion();
        var start = new Location(null, 0, 65, 0);
        assertEquals(start, motion.project(start, 10, 3));
        var step = new Location(null, 0.4, 65, 0);
        assertEquals(1, motion.project(step, 12, 3).getX(), 1e-9);
        assertEquals(1, motion.project(step, 12, 3).getX(), 1e-9);
        assertEquals(0.4, step.getX());
        assertEquals(step, motion.project(step, 14, 3));
    }

    @Test
    void ignoresTeleportsStaleSamplesAndAbruptChangesAndCapsTheCorrection() {
        var motion = new BalloonMotion();
        var start = new Location(null, 0, 64, 0);
        motion.project(start, 1, 3);
        var far = new Location(null, 100, 80, 10);
        assertEquals(far, motion.project(far, 2, 3));
        var closer = far.clone().add(0.45, 0, 0);
        assertEquals(1, motion.project(closer, 3, 4).toVector().distance(closer.toVector()), 1e-9);
        motion.reset();
        assertEquals(far, motion.project(far, 4, 3));
        assertEquals(closer, motion.project(closer, 20, 3));
        assertEquals(far, motion.project(far, 21, 0));
    }
}
