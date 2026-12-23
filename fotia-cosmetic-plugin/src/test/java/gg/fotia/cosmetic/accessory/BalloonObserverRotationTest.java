package gg.fotia.cosmetic.accessory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BalloonObserverRotationTest {
    @Test
    void followsTheRemoteTurnAcrossTheYawBoundaryWithoutSwappingShoulders() {
        var rotation = new BalloonObserverRotation();
        assertEquals(0F, rotation.yaw(0, 0, 0, 0, 0));
        assertEquals(124.375F, rotation.yaw(10, 0, 0, 125, 175));
        assertEquals(-61.25F, rotation.yaw(20, 0, 0, 40, 350));
        assertEquals(-61.25F, rotation.yaw(21, 0, 0, 40, -10));
        assertEquals(-61.25F, rotation.yaw(30, 0, 0, 40, -25));
    }

    @Test
    void preservesIntermediateTurnsBetweenTwoBalloonUpdates() {
        var rotation = new BalloonObserverRotation();
        rotation.yaw(0, 0, 0, 0, 0);
        rotation.turn(2, 90);
        rotation.turn(4, 0);
        assertEquals(10F, rotation.yaw(4, 0, 0, 0, 0));
        assertEquals(10F, rotation.yaw(5, 0, 0, 0, 0));
    }

    @Test
    void turningBackBeforeInterpolationFinishesDoesNotForceAFullRotation() {
        var rotation = new BalloonObserverRotation();
        rotation.yaw(0, 0, 0, 0, 0);
        assertEquals(40F, rotation.yaw(2, 0, 0, 40, 90));
        assertEquals(0F, rotation.yaw(3, 0, 0, 40, 0));
        assertEquals(25F, rotation.yaw(4, 0.2, 0, 25, 0));
        assertEquals(0F, rotation.yaw(5, 0.2, 0, 0, 0));
    }
}
