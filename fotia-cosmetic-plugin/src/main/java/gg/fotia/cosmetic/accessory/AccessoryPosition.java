package gg.fotia.cosmetic.accessory;

import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.catalog.Vector3d;
import org.bukkit.Location;
import org.bukkit.entity.Player;

public final class AccessoryPosition {
    private AccessoryPosition() {
    }

    public static Location resolve(Player player, CosmeticDefinition definition) {
        return resolve(player, definition.transform().offset());
    }

    public static Location resolveBalloonLead(Player player, CosmeticDefinition definition) {
        Vector3d visual = definition.transform().offset();
        Vector3d lead = definition.balloonLeadOffset();
        return resolve(player, new Vector3d(
                visual.x() + lead.x(),
                visual.y() + lead.y(),
                visual.z() + lead.z()
        ));
    }

    public static Location resolveMountedBack(Player player) {
        Location location = player.getLocation().clone().add(0.0D, player.getHeight(), 0.0D);
        location.setPitch(0.0F);
        return location;
    }

    private static Location resolve(Player player, Vector3d offset) {
        double radians = Math.toRadians(-player.getLocation().getYaw());
        double cosine = Math.cos(radians);
        double sine = Math.sin(radians);
        double x = offset.x() * cosine - offset.z() * sine;
        double z = offset.x() * sine + offset.z() * cosine;
        Location location = player.getLocation().clone().add(x, offset.y(), z);
        location.setYaw(player.getLocation().getYaw());
        location.setPitch(0.0F);
        return location;
    }
}
