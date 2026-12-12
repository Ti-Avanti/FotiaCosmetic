package gg.fotia.cosmetic.accessory;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.player.Equipment;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerAttachEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.render.CosmeticSelectionResolver;
import gg.fotia.cosmetic.render.ViewerResolver;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class VirtualAccessoryRenderer {
    private final VirtualEntityIdAllocator ids = new VirtualEntityIdAllocator();
    private final MountedBackRenderer backs;
    private final ViewerResolver viewerResolver;
    private final Map<UUID, Balloon> balloons = new HashMap<>();

    public VirtualAccessoryRenderer(ViewerResolver viewerResolver) {
        this.viewerResolver = viewerResolver;
        this.backs = new MountedBackRenderer(viewerResolver);
    }

    MountedBackRenderer backs() {
        return backs;
    }

    public void start() {
        backs.start();
    }

    public void reconcile(Player owner, PlayerCosmeticSnapshot profile, ContentSnapshot content) {
        backs.reconcile(owner, profile, content);
        var mode = content.displayPolicy().mode(content.settings().serverId(), owner.getWorld().getName(), CosmeticSlot.BALLOON);
        var definition = CosmeticSelectionResolver.resolve(profile, CosmeticSlot.BALLOON, content).orElse(null);
        if (mode != RenderMode.VIRTUAL || definition == null) {
            removeBalloon(owner.getUniqueId());
            return;
        }
        var current = balloons.get(owner.getUniqueId());
        if (current != null && current.matches(owner) && current.definition.equals(definition)) return;
        var item = content.itemFactory().build(definition.visualItem(), owner)
                .orElseThrow(() -> new IllegalStateException("无法构建虚拟气球物品：" + definition.id()));
        removeBalloon(owner.getUniqueId());
        balloons.put(owner.getUniqueId(), new Balloon(owner, definition, SpigotConversionUtil.fromBukkitItemStack(item).copy(), ids));
    }

    public boolean tick(Player owner, ContentSnapshot content) {
        Balloon balloon = balloons.get(owner.getUniqueId());
        if (balloon == null) return false;
        if (!balloon.matches(owner)) {
            removeBalloon(owner.getUniqueId());
            return true;
        }
        var target = AccessoryPosition.resolve(owner, balloon.definition);
        var movement = balloon.carrier.advance(target);
        var anchorTarget = balloon.anchor != null ? AccessoryPosition.resolveBalloonLead(owner, balloon.definition) : null;
        var anchorMovement = anchorTarget != null ? balloon.anchor.advance(anchorTarget) : null;
        Set<UUID> desired = null;
        if (--balloon.viewerCountdown <= 0) {
            int interval = Math.max(1, content.settings().render().accessoryUpdateTicks());
            balloon.viewerCountdown = Math.max(1, (20 + interval - 1) / interval);
            desired = viewerResolver.resolve(owner, content).ids();
            var previous = balloon.viewers.iterator();
            while (previous.hasNext()) {
                UUID id = previous.next();
                if (!desired.contains(id)) {
                    previous.remove();
                    balloon.destroy(Bukkit.getPlayer(id));
                }
            }
        }
        if (movement.sent() || (anchorMovement != null && anchorMovement.sent())) {
            for (UUID id : balloon.viewers) {
                Player viewer = Bukkit.getPlayer(id);
                if (viewer == null) continue;
                if (movement.sent()) send(viewer, VirtualMovementPacketFactory.create(balloon.carrier.id, movement));
                if (anchorMovement != null && anchorMovement.sent()) send(viewer, VirtualMovementPacketFactory.create(balloon.anchor.id, anchorMovement));
            }
        }
        if (desired != null) {
            for (UUID id : desired) {
                Player viewer = Bukkit.getPlayer(id);
                if (viewer != null && balloon.viewers.add(id)) balloon.spawn(viewer, owner, target, anchorTarget);
            }
        }
        return false;
    }

    public void remove(UUID ownerId) {
        backs.remove(ownerId);
        removeBalloon(ownerId);
    }

    private void removeBalloon(UUID ownerId) {
        var balloon = balloons.remove(ownerId);
        if (balloon != null) {
            for (UUID id : balloon.viewers) balloon.destroy(Bukkit.getPlayer(id));
        }
    }

    public void forgetViewer(Player viewer) {
        backs.forgetViewer(viewer);
        for (var balloon : balloons.values()) {
            if (balloon.viewers.remove(viewer.getUniqueId())) {
                balloon.destroy(viewer);
                balloon.viewerCountdown = 0;
            }
        }
    }

    public void shutdown() {
        backs.close();
        for (UUID id : Set.copyOf(balloons.keySet())) removeBalloon(id);
    }

    private static void send(Player viewer, PacketWrapper<?> packet) {
        PacketEvents.getAPI().getPlayerManager().sendPacket(viewer, packet);
    }

    private static final class Balloon {
        final CosmeticDefinition definition;
        final UUID world;
        final int vehicle;
        final Part carrier, anchor;
        final ItemStack item;
        final Set<UUID> viewers = new HashSet<>();
        int viewerCountdown;

        Balloon(Player owner, CosmeticDefinition definition, ItemStack item, VirtualEntityIdAllocator ids) {
            this.definition = definition;
            this.world = owner.getWorld().getUID();
            this.vehicle = owner.getEntityId();
            this.carrier = new Part(ids.nextId());
            this.anchor = definition.balloonLead() ? new Part(ids.nextId()) : null;
            this.item = item;
        }

        boolean matches(Player owner) {
            return vehicle == owner.getEntityId() && world.equals(owner.getWorld().getUID());
        }

        void spawn(Player viewer, Player player, Location target, Location anchorTarget) {
            if (anchor != null) anchor.spawn(viewer, EntityTypes.PUFFERFISH, anchorTarget);
            carrier.spawn(viewer, EntityTypes.ARMOR_STAND, target);
            send(viewer, new WrapperPlayServerEntityEquipment(carrier.id, List.of(new Equipment(EquipmentSlot.HELMET, item.copy()))));
            if (anchor != null) send(viewer, new WrapperPlayServerAttachEntity(anchor.id, player.getEntityId(), true));
        }

        void destroy(Player viewer) {
            if (viewer == null) return;
            send(viewer, anchor == null ? new WrapperPlayServerDestroyEntities(carrier.id)
                    : new WrapperPlayServerDestroyEntities(carrier.id, anchor.id));
        }
    }

    private static final class Part {
        final int id;
        final UUID uuid = UUID.randomUUID();
        final VirtualPositionTracker position = new VirtualPositionTracker();

        Part(int id) {
            this.id = id;
        }

        VirtualPositionTracker.Movement advance(Location to) {
            return position.advance(to.getX(), to.getY(), to.getZ(), to.getYaw(), to.getPitch());
        }

        void spawn(Player viewer, EntityType type, Location target) {
            var at = new com.github.retrooper.packetevents.protocol.world.Location(
                    position.x(), position.y(), position.z(), target.getYaw(), target.getPitch());
            for (var packet : VirtualAccessorySpawnPackets.create(id, uuid, type, at)) send(viewer, packet);
        }
    }
}
