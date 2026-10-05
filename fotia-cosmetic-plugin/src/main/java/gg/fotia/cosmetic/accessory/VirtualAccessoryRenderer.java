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
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.render.ViewerResolver;
import gg.fotia.cosmetic.render.CosmeticSelectionResolver;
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
    private final VirtualEntityIdAllocator ids = new VirtualEntityIdAllocator();
    private final VirtualPassengerAdapter passengers = new VirtualPassengerAdapter();
    private final Map<UUID, EnumMap<CosmeticSlot, VirtualInstance>> instances = new HashMap<>();
    private final ViewerResolver viewerResolver;

    public VirtualAccessoryRenderer(ViewerResolver viewerResolver) {
        this.viewerResolver = viewerResolver;
    }

    public void start() {
        passengers.start();
    }

    public void reconcile(Player player, PlayerCosmeticSnapshot profile, ContentSnapshot content) {
        for (CosmeticSlot slot : ACCESSORY_SLOTS) {
            RenderMode mode = content.displayPolicy().mode(
                    content.settings().serverId(),
                    player.getWorld().getName(),
                    slot
            );
            Optional<CosmeticDefinition> definition = CosmeticSelectionResolver.resolve(profile, slot, content);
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
            boolean passengerBack = instance.passengerBack();
            org.bukkit.Location carrierTarget = passengerBack
                    ? AccessoryPosition.resolveMountedBack(owner)
                    : AccessoryPosition.resolve(owner, instance.definition);
            VirtualPositionTracker.Movement carrierMovement = passengerBack
                    ? null
                    : advance(instance.carrierPosition, carrierTarget);
            boolean refreshViewers = instance.viewers.isEmpty() || instance.viewerRefreshCountdown-- <= 0;
            boolean backOrientationDue = passengerBack
                    && instance.backOrientation.shouldSynchronize(carrierTarget.getYaw(), refreshViewers);
            org.bukkit.Location anchorTarget = instance.anchorId == null
                    ? null
                    : AccessoryPosition.resolveBalloonLead(owner, instance.definition);
            VirtualPositionTracker.Movement anchorMovement = anchorTarget == null
                    ? null
                    : advance(instance.anchorPosition, anchorTarget);
            Set<UUID> desired = null;
            if (refreshViewers) {
                int updateTicks = Math.max(1, content.settings().render().accessoryUpdateTicks());
                instance.viewerRefreshCountdown = Math.max(0, (20 + updateTicks - 1) / updateTicks - 1);
                desired = desiredViewers(owner, content);
                List<UUID> removedViewers = new ArrayList<>();
                Iterator<UUID> previousViewers = instance.viewers.iterator();
                while (previousViewers.hasNext()) {
                    UUID previousViewer = previousViewers.next();
                    if (!desired.contains(previousViewer)) {
                        previousViewers.remove();
                        removedViewers.add(previousViewer);
                    }
                }
                if (!removedViewers.isEmpty()) {
                    if (passengerBack) {
                        passengers.publish(instance.ownerEntityId, instance.carrierId, instance.viewers);
                    }
                    for (UUID removedViewer : removedViewers) {
                        Player viewer = Bukkit.getPlayer(removedViewer);
                        if (viewer != null) {
                            if (passengerBack) {
                                passengers.synchronize(viewer, owner);
                            }
                            destroy(viewer, instance);
                        }
                    }
                }
            }

            boolean carrierMoved = carrierMovement != null && carrierMovement.sent();
            if (carrierMoved || backOrientationDue || (anchorMovement != null && anchorMovement.sent())) {
                for (UUID viewerId : instance.viewers) {
                    Player viewer = Bukkit.getPlayer(viewerId);
                    if (viewer != null) {
                        if (carrierMoved) {
                            move(viewer, instance.carrierId, carrierMovement);
                        } else if (backOrientationDue) {
                            orientBack(viewer, instance.carrierId, carrierTarget);
                        }
                        if (instance.anchorId != null) {
                            move(viewer, instance.anchorId, anchorMovement);
                        }
                    }
                }
            }

            if (desired != null) {
                List<UUID> addedViewers = new ArrayList<>();
                for (UUID desiredViewer : desired) {
                    if (instance.viewers.add(desiredViewer)) {
                        addedViewers.add(desiredViewer);
                    }
                }
                if (!addedViewers.isEmpty()) {
                    if (passengerBack) {
                        passengers.publish(instance.ownerEntityId, instance.carrierId, instance.viewers);
                    }
                    for (UUID addedViewer : addedViewers) {
                        Player viewer = Bukkit.getPlayer(addedViewer);
                        if (viewer != null) {
                            spawn(
                                    viewer,
                                    owner,
                                    instance,
                                    passengerBack
                                            ? carrierTarget
                                            : trackedLocation(carrierTarget, instance.carrierPosition),
                                    anchorTarget == null
                                            ? null
                                            : trackedLocation(anchorTarget, instance.anchorPosition)
                            );
                        }
                    }
                }
            }
        }
        return invalidInstanceRemoved;
    }

    public void remove(UUID ownerId) {
        EnumMap<CosmeticSlot, VirtualInstance> removed = instances.remove(ownerId);
        if (removed != null) {
            removed.values().forEach(this::destroyAll);
        }
    }

    public void resynchronizeBack(Player owner) {
        EnumMap<CosmeticSlot, VirtualInstance> ownerInstances = instances.get(owner.getUniqueId());
        if (ownerInstances == null) {
            return;
        }
        VirtualInstance back = ownerInstances.get(CosmeticSlot.BACK);
        if (back == null || !back.worldId.equals(owner.getWorld().getUID())) {
            return;
        }
        passengers.publish(back.ownerEntityId, back.carrierId, back.viewers);
        org.bukkit.Location carrierTarget = AccessoryPosition.resolveMountedBack(owner);
        for (UUID viewerId : back.viewers) {
            Player viewer = Bukkit.getPlayer(viewerId);
            if (viewer != null && viewer.getWorld().equals(owner.getWorld())) {
                passengers.synchronize(viewer, owner);
                orientBack(viewer, back.carrierId, carrierTarget);
            }
        }
    }

    public void shutdown() {
        for (UUID ownerId : instances.keySet().toArray(UUID[]::new)) {
            remove(ownerId);
        }
        passengers.close();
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
                player.getUniqueId(),
                player.getEntityId(),
                ids.nextId(),
                UUID.randomUUID(),
                anchor ? ids.nextId() : null,
                anchor ? UUID.randomUUID() : null,
                SpigotConversionUtil.fromBukkitItemStack(item).copy()
        ));
    }

    private Set<UUID> desiredViewers(Player owner, ContentSnapshot content) {
        return viewerResolver.resolve(owner, content).ids();
    }

    private void spawn(
            Player viewer,
            Player owner,
            VirtualInstance instance,
            org.bukkit.Location carrierPosition,
            org.bukkit.Location anchorPosition
    ) {
        if (instance.anchorId != null) {
            send(viewer, spawnPacket(
                    instance.anchorId,
                    instance.anchorUuid,
                    EntityTypes.PUFFERFISH,
                    anchorPosition
            ));
            send(viewer, new WrapperPlayServerEntityMetadata(instance.anchorId, copyMetadata()));
        }
        send(viewer, spawnPacket(
                instance.carrierId,
                instance.carrierUuid,
                EntityTypes.ARMOR_STAND,
                carrierPosition
        ));
        send(viewer, new WrapperPlayServerEntityMetadata(instance.carrierId, copyMetadata()));
        send(viewer, new WrapperPlayServerEntityEquipment(
                instance.carrierId,
                List.of(new Equipment(EquipmentSlot.HELMET, instance.item.copy()))
        ));
        if (instance.passengerBack()) {
            passengers.synchronize(viewer, owner);
            orientBack(viewer, instance.carrierId, carrierPosition);
        } else if (instance.anchorId != null) {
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

    private void move(Player viewer, int entityId, VirtualPositionTracker.Movement movement) {
        if (!movement.sent()) {
            return;
        }
        send(viewer, VirtualMovementPacketFactory.create(entityId, movement));
    }

    private void orientBack(Player viewer, int entityId, org.bukkit.Location location) {
        Vector3d position = new Vector3d(location.getX(), location.getY(), location.getZ());
        for (PacketWrapper<?> packet : BackOrientationPacketFactory.create(
                entityId,
                position,
                location.getYaw()
        )) {
            send(viewer, packet);
        }
    }

    private VirtualPositionTracker.Movement advance(
            VirtualPositionTracker tracker,
            org.bukkit.Location target
    ) {
        return tracker.advance(
                target.getX(),
                target.getY(),
                target.getZ(),
                target.getYaw(),
                target.getPitch()
        );
    }

    private org.bukkit.Location trackedLocation(
            org.bukkit.Location target,
            VirtualPositionTracker tracker
    ) {
        org.bukkit.Location tracked = target.clone();
        tracked.setX(tracker.x());
        tracked.setY(tracker.y());
        tracked.setZ(tracker.z());
        return tracked;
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
        Set<UUID> previousViewers = Set.copyOf(instance.viewers);
        instance.viewers.clear();
        Player owner = Bukkit.getPlayer(instance.ownerId);
        if (instance.passengerBack()) {
            passengers.publish(instance.ownerEntityId, instance.carrierId, instance.viewers);
        }
        for (UUID viewerId : previousViewers) {
            Player viewer = Bukkit.getPlayer(viewerId);
            if (viewer != null) {
                if (instance.passengerBack() && owner != null) {
                    passengers.synchronize(viewer, owner);
                }
                destroy(viewer, instance);
            }
        }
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
        private final UUID ownerId;
        private final int ownerEntityId;
        private final int carrierId;
        private final UUID carrierUuid;
        private final Integer anchorId;
        private final UUID anchorUuid;
        private final com.github.retrooper.packetevents.protocol.item.ItemStack item;
        private final Set<UUID> viewers = new HashSet<>();
        private final VirtualPositionTracker carrierPosition = new VirtualPositionTracker();
        private final VirtualPositionTracker anchorPosition;
        private final BackOrientationTracker backOrientation = new BackOrientationTracker();
        private int viewerRefreshCountdown;

        private VirtualInstance(
                CosmeticSlot slot,
                CosmeticDefinition definition,
                UUID worldId,
                UUID ownerId,
                int ownerEntityId,
                int carrierId,
                UUID carrierUuid,
                Integer anchorId,
                UUID anchorUuid,
                com.github.retrooper.packetevents.protocol.item.ItemStack item
        ) {
            this.slot = slot;
            this.definition = definition;
            this.worldId = worldId;
            this.ownerId = ownerId;
            this.ownerEntityId = ownerEntityId;
            this.carrierId = carrierId;
            this.carrierUuid = carrierUuid;
            this.anchorId = anchorId;
            this.anchorUuid = anchorUuid;
            this.item = item.copy();
            this.anchorPosition = anchorId == null ? null : new VirtualPositionTracker();
        }

        private boolean passengerBack() {
            return slot == CosmeticSlot.BACK;
        }
    }
}
