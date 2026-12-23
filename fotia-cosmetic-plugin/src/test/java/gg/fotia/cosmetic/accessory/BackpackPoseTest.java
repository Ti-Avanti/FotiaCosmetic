package gg.fotia.cosmetic.accessory;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BackpackPoseTest {
    @Test
    void removingEitherAccessoryKeepsTheOtherBodyTrackerAlive() {
        var tracker = new WearerBodyRotation();
        var player = mock(Player.class);
        when(player.getLocation()).thenReturn(new Location(null, 0, 64, 0));
        tracker.wearing(player);
        tracker.wearingBalloon(player);
        tracker.removed(player.getUniqueId());
        tracker.tick();
        clearInvocations(player);
        tracker.tick();
        verify(player).getX();
        tracker.wearing(player);
        tracker.balloonRemoved(player.getUniqueId());
        tracker.tick();
        clearInvocations(player);
        tracker.tick();
        verify(player).getX();
        tracker.removed(player.getUniqueId());
        tracker.tick();
        clearInvocations(player);
        tracker.tick();
        verifyNoInteractions(player);
    }

    @Test
    void idlePlayerWithoutBackpackNeedsNoOngoingTickSampling() {
        var tracker = new WearerBodyRotation();
        var owner = mock(Player.class);
        tracker.newPlayerModel(owner, new Location(null, 0, 0, 0));
        tracker.tick();
        clearInvocations(owner);
        for (int tick = 0; tick < 100; tick++) tracker.tick();
        verifyNoInteractions(owner);

        tracker.move(owner, new Location(null, 0.2, 0, 0));
        assertEquals(-27F, tracker.yaw(owner), 0.01F);
        tracker.wearing(owner);
        tracker.tick();
        verify(owner).getX();
        tracker.removed(owner.getUniqueId());
        tracker.tick();
        clearInvocations(owner);
        tracker.tick();
        verifyNoInteractions(owner);
    }

    @Test
    void lookingAroundWhileStandingStillCannotRotateTheBackpack() {
        Player owner = mock(Player.class);
        var wearer = new WearerBodyRotation();
        when(owner.getBodyYaw()).thenReturn(12F);
        when(owner.getYaw()).thenReturn(12F);
        var before = BackpackPose.of(owner, wearer);
        when(owner.getYaw()).thenReturn(60F);
        when(owner.getPitch()).thenReturn(-80F);
        var after = BackpackPose.of(owner, wearer);
        assertEquals(12F, after.bodyYaw());
        assertFalse(after.changedSince(before));
        assertEquals(before.headReference(true), after.headReference(true));
        assertEquals(59.0625F, after.headReference(false));
        when(owner.getBodyYaw()).thenReturn(15F);
        assertTrue(BackpackPose.of(owner, wearer).changedSince(before));
    }

    @Test
    void freshLocalTorsoCanDifferFromTheSpawnRotationAndStaysStillWithinItsHeadRange() {
        Player owner = mock(Player.class);
        when(owner.getBodyYaw()).thenReturn(130F);
        when(owner.getYaw()).thenReturn(130F);
        var tracker = new WearerBodyRotation();
        tracker.newPlayerModel(owner, new Location(null, 0, 0, 0));
        tracker.wearing(owner);
        tracker.tick();
        assertEquals(80F, tracker.yaw(owner));
        when(owner.getYaw()).thenReturn(44F);
        when(owner.getBodyYaw()).thenReturn(80F);
        tracker.tick();
        assertEquals(80F, tracker.yaw(owner));
    }

    @Test
    void strafingRotatesTheLocalTorsoEvenWhenTheServerBodyAndLookAreUnchanged() {
        var tracker = new WearerBodyRotation();
        var owner = mock(Player.class);
        tracker.newPlayerModel(owner, new Location(null, 0, 64, 0));
        tracker.wearing(owner);
        when(owner.getX()).thenReturn(0.2D);
        tracker.tick();
        assertEquals(-27F, tracker.yaw(owner), 0.01F);
        when(owner.getX()).thenReturn(0.4D);
        tracker.tick();
        assertEquals(-45.9F, tracker.yaw(owner), 0.01F);
        when(owner.getX()).thenReturn(0.6D);
        tracker.tick();
        assertEquals(-50F, tracker.yaw(owner), 0.01F);
        assertEquals(0F, owner.getBodyYaw());
    }

    @Test
    void consecutiveClientStepsAreAppliedBeforeTheServerTickEnds() {
        var tracker = new WearerBodyRotation();
        var player = mock(Player.class);
        tracker.newPlayerModel(player, new Location(null, 0, 64, 0));
        tracker.move(player, new Location(null, 0.2, 64, 0, 0, -60));
        tracker.move(player, new Location(null, 0.4, 64, 0, 0, -60));
        assertEquals(-45.9F, tracker.yaw(player), 0.01F);
        when(player.getX()).thenReturn(0.4D);
        tracker.tick();
        assertEquals(-45.9F, tracker.yaw(player), 0.01F);
    }

    @Test
    void onlyNewWireAnglesOrAccumulatedDisplacementRequireAnUpdate() {
        var start = new BackpackPose(0, 64, 0, -10F, 0, (byte) 0);
        assertFalse(new BackpackPose(0.25, 64, 0, 350F, 0, (byte) 0).changedSince(start));
        assertFalse(new BackpackPose(0, 64, 0, 350.05F, 0, (byte) 0).changedSince(start));
        assertTrue(new BackpackPose(0.26, 64, 0, 350F, 0, (byte) 0).changedSince(start));
        assertTrue(new BackpackPose(0, 64, 0, -8F, 0, (byte) 0).changedSince(start));
        assertTrue(new BackpackPose(0, 64, 0, 350F, 3F, (byte) 0).changedSince(start));
    }
}
