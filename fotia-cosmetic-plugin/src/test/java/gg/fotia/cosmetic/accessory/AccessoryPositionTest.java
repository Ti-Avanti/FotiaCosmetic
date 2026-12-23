package gg.fotia.cosmetic.accessory;

import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.catalog.Vector3d;
import gg.fotia.cosmetic.catalog.VisualTransform;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.MainHand;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AccessoryPositionTest {
    private static CosmeticDefinition balloon() {
        CosmeticDefinition item = mock(CosmeticDefinition.class);
        when(item.transform()).thenReturn(new VisualTransform(new Vector3d(0.8, 2.8, 0.8)));
        when(item.balloonLead()).thenReturn(true);
        when(item.balloonLeadOffset()).thenReturn(new Vector3d(-0.2, 0.35, 0.1));
        return item;
    }

    private static void assertPosition(Location actual, double x, double y, double z, float yaw) {
        assertEquals(x, actual.getX(), 1.0E-9D);
        assertEquals(y, actual.getY(), 1.0E-9D);
        assertEquals(z, actual.getZ(), 1.0E-9D);
        assertEquals(yaw, actual.getYaw());
        assertEquals(0F, actual.getPitch());
    }

    @Test
    void turningTheHeadCannotMoveTheBalloonAndBothEndsUseTheSamePose() {
        Player owner = mock(Player.class);
        when(owner.getLocation()).thenReturn(new Location(null, 10, 64, 20, -12, 80),
                new Location(null, 10, 64, 20, 36, -90));
        when(owner.getBodyYaw()).thenReturn(0F);
        var item = balloon();
        var first = AccessoryPosition.balloon(owner, item);
        verify(owner).getLocation();
        verify(owner).getBodyYaw();
        assertPosition(first.carrier(), 9.2, 66.8, 19.2, 0);
        assertPosition(first.anchor(), 9.4, 67.15, 19.1, 0);
        assertEquals(first, AccessoryPosition.balloon(owner, item));
    }

    @Test
    void offsetsStayBehindTheSameShoulderThroughAFullTurnAndMovement() {
        Player owner = mock(Player.class);
        var item = balloon();
        for (float yaw = -360; yaw <= 360; yaw += 15) {
            var feet = new Location(null, yaw / 10, 64, -17, 0, 0);
            when(owner.getLocation()).thenReturn(feet);
            when(owner.getBodyYaw()).thenReturn(yaw);
            var pose = AccessoryPosition.balloon(owner, item);
            var facing = feet.clone();
            facing.setYaw(yaw);
            var forward = facing.getDirection();
            var right = forward.clone().crossProduct(new org.bukkit.util.Vector(0, 1, 0));
            var carrier = pose.carrier().toVector().subtract(feet.toVector());
            var anchor = pose.anchor().toVector().subtract(feet.toVector());
            assertEquals(0.8, right.dot(carrier), 1.0E-9);
            assertEquals(-0.8, forward.dot(carrier), 1.0E-9);
            assertEquals(0.6, right.dot(anchor), 1.0E-9);
            assertEquals(-0.9, forward.dot(anchor), 1.0E-9);
        }
    }

    @Test
    void leftHandMirrorsBothOffsetsAndAnUnleashedBalloonHasNoAnchor() {
        var owner = mock(Player.class);
        when(owner.getLocation()).thenReturn(new Location(null, 0, 0, 0));
        when(owner.getBodyYaw()).thenReturn(90F);
        when(owner.getMainHand()).thenReturn(MainHand.LEFT);
        var item = balloon();
        var pose = AccessoryPosition.balloon(owner, item);
        assertPosition(pose.carrier(), 0.8, 2.8, 0.8, 90);
        assertPosition(pose.anchor(), 0.9, 3.15, 0.6, 90);
        when(item.balloonLead()).thenReturn(false);
        assertNull(AccessoryPosition.balloon(owner, item).anchor());
    }

    @Test
    void appliesTheConfiguredBalloonLeadOffsetFromTheArmorStandOrigin() {
        Player player = mock(Player.class);
        when(player.getLocation()).thenReturn(new Location(null, 10.0D, 64.0D, 20.0D, 0.0F, 0.0F));
        CosmeticDefinition definition = mock(CosmeticDefinition.class);
        when(definition.transform()).thenReturn(new VisualTransform(new Vector3d(0.8D, 2.8D, 0.8D)));
        when(definition.balloonLeadOffset()).thenReturn(new Vector3d(0.0D, 1.4D, 0.0D));

        Location carrier = AccessoryPosition.resolve(player, definition);
        Location leadAnchor = AccessoryPosition.resolveBalloonLead(player, definition);

        assertEquals(carrier.getX(), leadAnchor.getX(), 1.0E-9D);
        assertEquals(carrier.getY() + 1.4D, leadAnchor.getY(), 1.0E-9D);
        assertEquals(carrier.getZ(), leadAnchor.getZ(), 1.0E-9D);
    }
}
