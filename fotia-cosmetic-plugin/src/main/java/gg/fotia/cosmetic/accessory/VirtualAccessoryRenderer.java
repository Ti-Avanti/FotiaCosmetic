package gg.fotia.cosmetic.accessory;

import com.github.retrooper.packetevents.protocol.item.ItemStack;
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
        int compensation = content.settings().render().balloonWearerCompensationTicks();
        boolean selfOnly = mode == RenderMode.ACTUAL && compensation > 0;
        if (definition == null || (mode != RenderMode.VIRTUAL && !selfOnly)) {
            removeBalloon(owner.getUniqueId());
            return;
        }
        var current = balloons.get(owner.getUniqueId());
        if (current != null && current.matches(owner) && current.definition.equals(definition)
                && current.selfOnly == selfOnly && current.compensation == compensation) return;
        var item = content.itemFactory().build(definition.visualItem(), owner)
                .orElseThrow(() -> new IllegalStateException("无法构建虚拟气球物品：" + definition.id()));
        removeBalloon(owner.getUniqueId());
        var stack = SpigotConversionUtil.fromBukkitItemStack(item).copy();
        balloons.put(owner.getUniqueId(), new Balloon(owner, definition, stack, ids, selfOnly, compensation));
        if (compensation > 0) backs.wearer().wearingBalloon(owner);
    }

    public boolean tick(Player owner, ContentSnapshot content) {
        Balloon balloon = balloons.get(owner.getUniqueId());
        if (balloon == null) return false;
        if (!balloon.matches(owner)) {
            removeBalloon(owner.getUniqueId());
            return true;
        }
        if (balloon.shared != null) {
            balloon.shared.advance(AccessoryPosition.observed(owner, balloon.definition, balloon.observer));
        }
        if (balloon.personal != null) {
            var feet = balloon.motion.project(owner.getLocation(), Bukkit.getCurrentTick(), balloon.compensation);
            balloon.personal.advance(AccessoryPosition.calculate(owner, balloon.definition,
                    balloon.definition.balloonLead(), feet, backs.wearer().yaw(owner)));
        }
        Set<UUID> desired = null;
        if (--balloon.viewerCountdown <= 0) {
            int interval = Math.max(1, content.settings().render().accessoryUpdateTicks());
            balloon.viewerCountdown = Math.max(1, (20 + interval - 1) / interval);
            desired = balloon.selfOnly ? Set.of(owner.getUniqueId()) : viewerResolver.resolve(owner, content).ids();
            var previous = balloon.viewers.iterator();
            while (previous.hasNext()) {
                UUID id = previous.next();
                if (!desired.contains(id)) {
                    previous.remove();
                    balloon.view(id).destroy(Bukkit.getPlayer(id));
                }
            }
        }
        if (balloon.moved()) {
            for (UUID id : balloon.viewers) {
                var view = balloon.view(id);
                if (!view.moved()) continue;
                Player viewer = Bukkit.getPlayer(id);
                if (viewer != null) view.move(viewer);
            }
        }
        if (desired != null) {
            for (UUID id : desired) {
                Player viewer = Bukkit.getPlayer(id);
                if (viewer != null && balloon.viewers.add(id))
                    balloon.view(id).spawn(viewer, balloon.vehicle, balloon.item);
            }
        }
        return false;
    }

    void move(Player owner, Location to) {
        backs.move(owner, to);
        var id = owner.getUniqueId();
        var balloon = balloons.get(id);
        if (balloon == null) return;
        if (balloon.observer != null) balloon.observer.turn(Bukkit.getCurrentTick(), to.getYaw());
        if (balloon.personal == null || !balloon.definition.balloonLead()
                || !balloon.viewers.contains(id) || !balloon.matches(owner)) return;
        var view = balloon.personal;
        if (!balloon.motion.snapTurn(view.yaw(), to.getYaw(), Bukkit.getCurrentTick())) return;
        float yaw = backs.wearer().yaw(owner);
        // 只重置佩戴者的显示，使用已获准的新位置，避免客户端沿旧坐标插值。
        view.advance(AccessoryPosition.calculate(owner, balloon.definition, true, to, yaw));
        view.destroy(owner);
        view.spawn(owner, balloon.vehicle, balloon.item);
    }

    void resetBalloonMotion(UUID ownerId) {
        var balloon = balloons.get(ownerId);
        if (balloon != null) balloon.motion.reset();
    }

    public void remove(UUID ownerId) {
        backs.remove(ownerId);
        removeBalloon(ownerId);
    }

    private void removeBalloon(UUID ownerId) {
        var balloon = balloons.remove(ownerId);
        if (balloon != null) {
            backs.wearer().balloonRemoved(ownerId);
            for (UUID id : balloon.viewers) balloon.view(id).destroy(Bukkit.getPlayer(id));
        }
    }

    public void forgetViewer(Player viewer) {
        backs.forgetViewer(viewer);
        for (var balloon : balloons.values()) {
            if (balloon.viewers.remove(viewer.getUniqueId())) {
                balloon.view(viewer.getUniqueId()).destroy(viewer);
                balloon.viewerCountdown = 0;
            }
        }
    }

    public void shutdown() {
        backs.close();
        for (UUID id : Set.copyOf(balloons.keySet())) removeBalloon(id);
    }

    private static final class Balloon {
        final CosmeticDefinition definition;
        final UUID world, ownerId;
        final int vehicle, compensation;
        final boolean selfOnly;
        final BalloonPackets shared, personal;
        final BalloonMotion motion = new BalloonMotion();
        final BalloonObserverRotation observer;
        final ItemStack item;
        final Set<UUID> viewers = new HashSet<>();
        int viewerCountdown;

        Balloon(Player owner, CosmeticDefinition definition, ItemStack item, VirtualEntityIdAllocator ids,
                boolean selfOnly, int compensation) {
            this.definition = definition;
            this.world = owner.getWorld().getUID();
            this.ownerId = owner.getUniqueId();
            this.vehicle = owner.getEntityId();
            this.shared = selfOnly ? null : new BalloonPackets(ids, definition.balloonLead());
            this.personal = compensation > 0 ? new BalloonPackets(ids, definition.balloonLead()) : null;
            this.observer = !selfOnly && compensation > 0 ? new BalloonObserverRotation() : null;
            this.compensation = compensation;
            this.selfOnly = selfOnly;
            this.item = item;
        }

        boolean matches(Player owner) {
            return vehicle == owner.getEntityId() && world.equals(owner.getWorld().getUID());
        }

        BalloonPackets view(UUID id) {
            return personal != null && ownerId.equals(id) ? personal : shared;
        }

        boolean moved() {
            return shared != null && shared.moved() || personal != null && personal.moved();
        }
    }
}
