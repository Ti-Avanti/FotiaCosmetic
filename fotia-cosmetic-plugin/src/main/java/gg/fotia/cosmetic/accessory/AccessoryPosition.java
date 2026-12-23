package gg.fotia.cosmetic.accessory;

import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.catalog.Vector3d;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.MainHand;

/** 每次更新只读取一次身体朝向，模型与绳端使用同一组局部坐标轴。 */
public record AccessoryPosition(Location carrier, Location anchor) {
    public static Location resolve(Player player, CosmeticDefinition definition) {
        return calculate(player, definition, false).carrier();
    }

    public static Location resolveBalloonLead(Player player, CosmeticDefinition definition) {
        return calculate(player, definition, true).anchor();
    }

    static AccessoryPosition balloon(Player player, CosmeticDefinition definition) {
        return calculate(player, definition, definition.balloonLead());
    }

    static AccessoryPosition observed(Player player, CosmeticDefinition definition, BalloonObserverRotation rotation) {
        if (rotation == null) return balloon(player, definition);
        var feet = player.getLocation();
        float yaw = rotation.yaw(Bukkit.getCurrentTick(), feet.getX(), feet.getZ(), player.getBodyYaw(), feet.getYaw());
        return calculate(player, definition, definition.balloonLead(), feet, yaw);
    }

    private static AccessoryPosition calculate(Player player, CosmeticDefinition definition, boolean lead) {
        return calculate(player, definition, lead, player.getLocation(), player.getBodyYaw());
    }

    static AccessoryPosition calculate(Player player, CosmeticDefinition definition, boolean lead, Location feet, float yaw) {
        double radians = Math.toRadians(yaw);
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        boolean leftHanded = player.getMainHand() == MainHand.LEFT;
        Location carrier = offset(feet, definition.transform().offset(), yaw, cos, sin, leftHanded);
        Location anchor = lead
                ? offset(carrier, definition.balloonLeadOffset(), yaw, cos, sin, leftHanded) : null;
        return new AccessoryPosition(carrier, anchor);
    }

    private static Location offset(Location origin, Vector3d local, float yaw, double cos, double sin, boolean leftHanded) {
        // Minecraft 的正前方为 (-sin(yaw), 0, cos(yaw))。绳子从主手引出，左右手镜像。
        double right = leftHanded ? -local.x() : local.x();
        double back = local.z();
        return new Location(origin.getWorld(),
                origin.getX() - right * cos + back * sin,
                origin.getY() + local.y(),
                origin.getZ() - right * sin - back * cos, yaw, 0F);
    }
}
