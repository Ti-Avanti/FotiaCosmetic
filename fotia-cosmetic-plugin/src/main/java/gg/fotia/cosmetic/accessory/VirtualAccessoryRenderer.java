package gg.fotia.cosmetic.accessory;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.player.Equipment;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.protocol.world.Location;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerAttachEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRelativeMoveAndRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class VirtualAccessoryRenderer {
    private static final CosmeticSlot[] ACCESSORY_SLOTS = {CosmeticSlot.BACK, CosmeticSlot.BALLOON};
    private static final double POSITION_EPSILON_SQUARED = 1.0E-6D;
    private static final float ROTATION_EPSILON = 0.5F;
    private final VirtualEntityIdAllocator ids = new VirtualEntityIdAllocator();
    private final Map<UUID, EnumMap<CosmeticSlot, VirtualInstance>> instances = new HashMap<>();

    public void reconcile(Player player, PlayerCosmeticSnapshot profile, ContentSnapshot content) {
        for (CosmeticSlot slot : ACCESSORY_SLOTS) {
            RenderMode mode = content.displayPolicy().mode(
                    content.settings().serverId(),
                    player.getWorld().getName(),
                    slot
            );
            String cosmeticId = profile.equippedCosmetics().get(slot);
            Optional<CosmeticDefinition> definition = content.catalog().find(cosmeticId);
            if (mode != RenderMode.VIRTUAL || definition.isEmpty()) {
                remove(player.getUniqueId(), slot);
                continue;
            }
            ensure(player, slot, definition.get(), content);
        }
    }

    public boolean tick(Player owner, ContentSnapshot content) {
        EnumMap<CosmeticSlot, VirtualInstance> ownerInstances = instances.get(owner.getUniqueId());
        if (ownerInstances == null) {
            return false;
        }
        boolean invalidInstanceRemoved = false;
        for (VirtualInstance instance : ownerInstances.values().toArray(VirtualInstance[]::new)) {
            if (!instance.worldId.equals(owner.getWorld().getUID())) {
                remove(owner.getUniqueId(), instance.slot);
                invalidInstanceRemoved = true;
                continue;
            }
            org.bukkit.Location position = AccessoryPosition.resolve(owner, instance.definition);
            boolean moved = instance.moved(position);
            boolean relativeMovement = moved && instance.canUseRelativeMovement(position);
            boolean refreshViewers = instance.viewers.isEmpty() || instance.viewerRefreshCountdown-- <= 0;
            Set<UUID> desired = null;
            if (refreshViewers) {
                int updateTicks = Math.max(1, content.settings().render().accessoryUpdateTicks());
                instance.viewerRefreshCountdown = Math.max(0, (20 + updateTicks - 1) / updateTicks - 1);
                desired = desiredViewers(owner, content);
                Iterator<UUID> previousViewers = instance.viewers.iterator();
                while (previousViewers.hasNext()) {
                    UUID previousViewer = previousViewers.next();
                    if (!desired.contains(previousViewer)) {
                        Player viewer = Bukkit.getPlayer(previousViewer);
                        if (viewer != null) {
                            destroy(viewer, instance);
                        }
                        previousViewers.remove();
                    }
                }
            }

            if (moved) {
                for (UUID viewerId : instance.viewers) {
                    Player viewer = Bukkit.getPlayer(viewerId);
                    if (viewer != null) {
                        move(viewer, instance, position, relativeMovement);
                    }
                }
            }

            if (desired != null) {
                for (UUID desiredViewer : desired) {
                    if (instance.viewers.add(desiredViewer)) {
                        Player viewer = Bukkit.getPlayer(desiredViewer);
                        if (viewer != null) {
                            spawn(viewer, owner, instance, position);
                        }
                    }
                }
            }
            instance.remember(position, moved, relativeMovement);
        }
        return invalidInstanceRemoved;
    }

    public void remove(UUID ownerId) {
        EnumMap<CosmeticSlot, VirtualInstance> removed = instances.remove(ownerId);
        if (removed != null) {
            removed.values().forEach(this::destroyAll);
        }
    }

    public void shutdown() {
        for (UUID ownerId : instances.keySet().toArray(UUID[]::new)) {
            remove(ownerId);
        }
    }

    private void ensure(
            Player player,
            CosmeticSlot slot,
            CosmeticDefinition definition,
            ContentSnapshot content
    ) {
        EnumMap<CosmeticSlot, VirtualInstance> ownerInstances = instances.computeIfAbsent(
                player.getUniqueId(),
                ignored -> new EnumMap<>(CosmeticSlot.class)
        );
        VirtualInstance current = ownerInstances.get(slot);
        if (current != null
                && current.definition.equals(definition)
                && current.worldId.equals(player.getWorld().getUID())) {
            return;
        }
        if (current != null) {
            destroyAll(current);
        }

        ItemStack item = content.itemFactory().build(definition.visualItem(), player)
                .orElseThrow(() -> new IllegalStateException("无法构建虚拟配饰物品：" + definition.id()));
        boolean anchor = slot == CosmeticSlot.BALLOON && definition.balloonLead();
        ownerInstances.put(slot, new VirtualInstance(
                slot,
                definition,
                player.getWorld().getUID(),
                ids.nextId(),
                UUID.randomUUID(),
                anchor ? ids.nextId() : null,
                anchor ? UUID.randomUUID() : null,
                SpigotConversionUtil.fromBukkitItemStack(item).copy()
        ));
    }

    private Set<UUID> desiredViewers(Player owner, ContentSnapshot content) {
        double maximumDistanceSquared = content.settings().render().viewDistance()
                * content.settings().render().viewDistance();
        boolean respectVisibility = content.settings().render().respectPlayerVisibility();
        org.bukkit.Location ownerLocation = owner.getLocation();
        HashSet<UUID> viewers = new HashSet<>();
        for (Player viewer : owner.getWorld().getPlayers()) {
            if (viewer.getLocation().distanceSquared(ownerLocation) > maximumDistanceSquared) {
                continue;
            }
            if (respectVisibility && viewer != owner && !viewer.canSee(owner)) {
                continue;
            }
            viewers.add(viewer.getUniqueId());
        }
        return viewers;
    }

    private void spawn(
            Player viewer,
            Player owner,
            VirtualInstance instance,
            org.bukkit.Location position
    ) {
        if (instance.anchorId != null) {
            send(viewer, spawnPacket(
                    instance.anchorId,
                    instance.anchorUuid,
                    EntityTypes.PUFFERFISH,
                    position
            ));
            send(viewer, new WrapperPlayServerEntityMetadata(instance.anchorId, copyMetadata()));
        }
        send(viewer, spawnPacket(
                instance.carrierId,
                instance.carrierUuid,
                EntityTypes.ARMOR_STAND,
                position
        ));
        send(viewer, new WrapperPlayServerEntityMetadata(instance.carrierId, copyMetadata()));
        send(viewer, new WrapperPlayServerEntityEquipment(
                instance.carrierId,
                List.of(new Equipment(EquipmentSlot.HELMET, instance.item.copy()))
        ));
        if (instance.anchorId != null) {
            send(viewer, new WrapperPlayServerAttachEntity(instance.anchorId, owner.getEntityId(), true));
        }
    }

    private WrapperPlayServerSpawnEntity spawnPacket(
            int entityId,
            UUID entityUuid,
            com.github.retrooper.packetevents.protocol.entity.type.EntityType type,
            org.bukkit.Location location
    ) {
        return new WrapperPlayServerSpawnEntity(
                entityId,
                entityUuid,
                type,
                protocolLocation(location),
                location.getYaw(),
                0,
                Vector3d.zero()
        );
    }

    private void move(
            Player viewer,
            VirtualInstance instance,
            org.bukkit.Location location,
            boolean relative
    ) {
        if (relative) {
            double deltaX = location.getX() - instance.lastX;
            double deltaY = location.getY() - instance.lastY;
            double deltaZ = location.getZ() - instance.lastZ;
            send(viewer, new WrapperPlayServerEntityRelativeMoveAndRotation(
                    instance.carrierId,
                    deltaX,
                    deltaY,
                    deltaZ,
                    location.getYaw(),
                    location.getPitch(),
                    false
            ));
            if (instance.anchorId != null) {
                send(viewer, new WrapperPlayServerEntityRelativeMoveAndRotation(
                        instance.anchorId,
                        deltaX,
                        deltaY,
                        deltaZ,
                        location.getYaw(),
                        location.getPitch(),
                        false
                ));
            }
            return;
        }
        Location protocolLocation = protocolLocation(location);
        send(viewer, new WrapperPlayServerEntityTeleport(instance.carrierId, protocolLocation, false));
        if (instance.anchorId != null) {
            send(viewer, new WrapperPlayServerEntityTeleport(instance.anchorId, protocolLocation, false));
        }
    }

    private Location protocolLocation(org.bukkit.Location location) {
        return new Location(
                location.getX(),
                location.getY(),
                location.getZ(),
                location.getYaw(),
                location.getPitch()
        );
    }

    private List<EntityData<?>> copyMetadata() {
        return List.of(
                new EntityData<>(0, EntityDataTypes.BYTE, (byte) 0x20),
                new EntityData<>(5, EntityDataTypes.BOOLEAN, true)
        );
    }

    private void remove(UUID ownerId, CosmeticSlot slot) {
        EnumMap<CosmeticSlot, VirtualInstance> ownerInstances = instances.get(ownerId);
        if (ownerInstances == null) {
            return;
        }
        VirtualInstance removed = ownerInstances.remove(slot);
        if (removed != null) {
            destroyAll(removed);
        }
        if (ownerInstances.isEmpty()) {
            instances.remove(ownerId);
        }
    }

    private void destroyAll(VirtualInstance instance) {
        for (UUID viewerId : instance.viewers) {
            Player viewer = Bukkit.getPlayer(viewerId);
            if (viewer != null) {
                destroy(viewer, instance);
            }
        }
        instance.viewers.clear();
    }

    private void destroy(Player viewer, VirtualInstance instance) {
        if (instance.anchorId == null) {
            send(viewer, new WrapperPlayServerDestroyEntities(instance.carrierId));
        } else {
            send(viewer, new WrapperPlayServerDestroyEntities(instance.carrierId, instance.anchorId));
        }
    }

    private void send(Player viewer, PacketWrapper<?> packet) {
        PacketEvents.getAPI().getPlayerManager().sendPacket(viewer, packet);
    }

    private static final class VirtualInstance {
        private final CosmeticSlot slot;
        private final CosmeticDefinition definition;
        private final UUID worldId;
        private final int carrierId;
        private final UUID carrierUuid;
        private final Integer anchorId;
        private final UUID anchorUuid;
        private final com.github.retrooper.packetevents.protocol.item.ItemStack item;
        private final Set<UUID> viewers = new HashSet<>();
        private int viewerRefreshCountdown;
        private boolean positioned;
        private double lastX;
        private double lastY;
        private double lastZ;
        private float lastYaw;
        private float lastPitch;
        private int relativeUpdatesSinceAbsoluteSync;

        private VirtualInstance(
                CosmeticSlot slot,
                CosmeticDefinition definition,
                UUID worldId,
                int carrierId,
                UUID carrierUuid,
                Integer anchorId,
                UUID anchorUuid,
                com.github.retrooper.packetevents.protocol.item.ItemStack item
        ) {
            this.slot = slot;
            this.definition = definition;
            this.worldId = worldId;
            this.carrierId = carrierId;
            this.carrierUuid = carrierUuid;
            this.anchorId = anchorId;
            this.anchorUuid = anchorUuid;
            this.item = item.copy();
        }

        private boolean moved(org.bukkit.Location position) {
            if (!positioned) {
                return true;
            }
            double x = position.getX() - lastX;
            double y = position.getY() - lastY;
            double z = position.getZ() - lastZ;
            if (x * x + y * y + z * z > POSITION_EPSILON_SQUARED) {
                return true;
            }
            return angularDistance(position.getYaw(), lastYaw) > ROTATION_EPSILON
                    || Math.abs(position.getPitch() - lastPitch) > ROTATION_EPSILON;
        }

        private boolean canUseRelativeMovement(org.bukkit.Location position) {
            return RelativeMovement.canEncode(
                    positioned,
                    relativeUpdatesSinceAbsoluteSync,
                    position.getX() - lastX,
                    position.getY() - lastY,
                    position.getZ() - lastZ
            );
        }

        private void remember(org.bukkit.Location position, boolean moved, boolean relativeMovement) {
            positioned = true;
            lastX = position.getX();
            lastY = position.getY();
            lastZ = position.getZ();
            lastYaw = position.getYaw();
            lastPitch = position.getPitch();
            if (moved) {
                relativeUpdatesSinceAbsoluteSync = relativeMovement
                        ? relativeUpdatesSinceAbsoluteSync + 1
                        : 0;
            }
        }

        private float angularDistance(float left, float right) {
            float difference = Math.abs(left - right) % 360.0F;
            return difference > 180.0F ? 360.0F - difference : difference;
        }
    }
}
