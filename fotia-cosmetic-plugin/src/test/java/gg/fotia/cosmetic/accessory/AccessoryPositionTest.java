package gg.fotia.cosmetic.accessory;

import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.catalog.Vector3d;
import gg.fotia.cosmetic.catalog.VisualTransform;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AccessoryPositionTest {
    @Test
    void usesThePlayersCurrentHeightForTheMountedBackCarrier() {
        Player player = mock(Player.class);
        when(player.getLocation()).thenReturn(new Location(null, 10.0D, 64.0D, 20.0D, 90.0F, 25.0F));
        when(player.getHeight()).thenReturn(1.5D);

        Location carrier = AccessoryPosition.resolveMountedBack(player);

        assertEquals(10.0D, carrier.getX(), 1.0E-9D);
        assertEquals(65.5D, carrier.getY(), 1.0E-9D);
        assertEquals(20.0D, carrier.getZ(), 1.0E-9D);
        assertEquals(90.0F, carrier.getYaw());
        assertEquals(0.0F, carrier.getPitch());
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
