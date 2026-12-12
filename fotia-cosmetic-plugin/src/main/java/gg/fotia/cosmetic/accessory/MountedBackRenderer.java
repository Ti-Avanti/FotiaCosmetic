package gg.fotia.cosmetic.accessory;

import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.catalog.ItemSpec;
import gg.fotia.cosmetic.config.BackpackSettings;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.render.CosmeticSelectionResolver;
import gg.fotia.cosmetic.render.ViewerResolver;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 主线程维护背饰生命周期。坐骑关系和盔甲架头部物品由原版客户端渲染。 */
final class MountedBackRenderer {
    private final ViewerResolver viewerResolver;
    private final VirtualPassengerAdapter passengers = new VirtualPassengerAdapter();
    private final WearerBodyRotation wearer = new WearerBodyRotation();
    private final Map<UUID, Rig> rigs = new HashMap<>();

    MountedBackRenderer(ViewerResolver viewerResolver) {
        this.viewerResolver = viewerResolver;
    }

    void start() {
        wearer.start();
        passengers.start();
    }

    WearerBodyRotation wearer() {
        return wearer;
    }

    void move(Player owner, Location to) {
        wearer.move(owner, to);
        UUID id = owner.getUniqueId();
        var rig = rigs.get(id);
        if (rig == null || !rig.packets.ownerChain(true) || !rig.viewers.containsKey(id)) return;
        // 一次服务器 tick 可能接收数个客户端移动步。按已获准的每一步同步佩戴者，避免转身慢半拍。
        var joint = rig.packets.poses.wearerJoint(wearer.yaw(owner));
        if (joint != null) BackpackPackets.send(owner, List.of(joint), null);
    }

    void reconcile(Player owner, PlayerCosmeticSnapshot profile, ContentSnapshot content) {
        UUID id = owner.getUniqueId();
        var mode = content.displayPolicy().mode(content.settings().serverId(), owner.getWorld().getName(), CosmeticSlot.BACK);
        var definition = CosmeticSelectionResolver.resolve(profile, CosmeticSlot.BACK, content).orElse(null);
        if (mode == RenderMode.HIDDEN || definition == null) {
            remove(id);
            return;
        }
        var settings = content.settings().render().backpack();
        Rig current = rigs.get(id);
        if (current != null && current.matches(owner) && current.definition.equals(definition)
                && current.settings.equals(settings)) {
            current.dirty = true;
            return;
        }
        var special = definition.firstPersonBackpack();
        var normal = item(content, owner, definition.visualItem(), definition.id());
        var first = special == null ? null : item(content, owner, special.item(), definition.id());
        var packets = new BackpackPackets(owner.getLocation(), normal, first, special == null ? 0 : special.height());
        var next = new Rig(owner, definition, settings, packets, BackpackPose.of(owner, wearer));
        remove(id);
        wearer.wearing(owner);
        rigs.put(id, next);
        refresh(owner, next, content, next.lastPose, false);
    }

    private static ItemStack item(ContentSnapshot content, Player owner, ItemSpec spec, String id) {
        var stack = content.itemFactory().build(spec, owner)
                .orElseThrow(() -> new IllegalStateException("无法构建背饰物品：" + id));
        return SpigotConversionUtil.fromBukkitItemStack(stack).copy();
    }

    void heartbeat(ContentSnapshot content, long tick) {
        wearer.tick();
        for (var entry : rigs.entrySet()) {
            Rig rig = entry.getValue();
            boolean due = rig.settings.refreshTicks() > 0 && tick >= rig.nextSync;
            boolean checkViewers = rig.dirty || due || tick >= rig.nextViewCheck;
            if (!checkViewers && rig.viewers.isEmpty()) continue;
            Player owner = Bukkit.getPlayer(entry.getKey());
            if (owner == null || !rig.matches(owner) || owner.isDead()) continue;
            var pose = BackpackPose.of(owner, wearer);
            if (checkViewers) {
                refresh(owner, rig, content, pose, due || rig.forceSync);
                if (due) rig.nextSync = tick + rig.settings.refreshTicks();
                rig.nextViewCheck = tick + 20;
            } else {
                boolean move = pose.changedSince(rig.lastPose);
                boolean lookChanged = pose.observerLook() != rig.lastPose.observerLook();
                if (!move && !lookChanged) continue;
                for (UUID id : rig.viewers.keySet()) {
                    boolean self = id.equals(rig.owner);
                    if (self && !move) continue;
                    var viewer = Bukkit.getPlayer(id);
                    if (viewer != null) {
                        var packets = new ArrayList<PacketWrapper<?>>(3);
                        rig.packets.poses.updatePose(packets, pose, self, move, lookChanged);
                        BackpackPackets.send(viewer, packets, null);
                    }
                }
                rig.lastPose = move ? pose : rig.lastPose.withObserverLook(pose.observerLook());
            }
        }
    }

    private void refresh(Player owner, Rig rig, ContentSnapshot content, BackpackPose pose, boolean synchronize) {
        boolean forceMount = rig.forceSync || (synchronize && rig.settings.forceRidingPacket());
        rig.dirty = false;
        rig.forceSync = false;
        Set<UUID> desired = hidden(owner) ? Set.of() : viewerResolver.trackedViewers(owner, content);
        for (UUID previous : Set.copyOf(rig.viewers.keySet())) {
            if (!desired.contains(previous)) detach(owner, rig, previous, true);
        }
        if (desired.isEmpty()) return;
        boolean sendPose = synchronize || pose.changedSince(rig.lastPose);
        boolean lookChanged = rig.lastPose.observerLook() != pose.observerLook();
        var attribute = owner.getAttribute(Attribute.SCALE);
        double scale = attribute == null ? 1D : attribute.getValue();
        for (UUID id : desired) {
            var viewer = Bukkit.getPlayer(id);
            if (viewer == null) continue;
            boolean self = id.equals(owner.getUniqueId());
            var view = rig.viewers.get(id);
            if (view == null) {
                view = passengers.watch(rig.vehicle, id, rig.packets.standId(),
                        rig.settings.interceptPassengerPackets() && !rig.packets.ownerChain(self));
                rig.viewers.put(id, view);
                var packets = rig.packets.spawn(pose, self, scale, rig.settings.preventDarkness());
                rig.packets.poses.updatePose(packets, pose, self, true, true);
                mount(packets, owner, rig, self, view);
                BackpackPackets.send(viewer, packets, view::spawned);
            } else {
                var packets = new ArrayList<PacketWrapper<?>>();
                rig.packets.poses.updatePose(packets, pose, self, sendPose, lookChanged);
                if (Double.compare(scale, rig.scale) != 0) packets.add(rig.packets.scale(scale));
                if (forceMount || (synchronize && rig.packets.ownerChain(self))) mount(packets, owner, rig, self, view);
                if (!packets.isEmpty()) BackpackPackets.send(viewer, packets, null);
            }
        }
        rig.lastPose = sendPose ? pose : rig.lastPose.withObserverLook(pose.observerLook());
        rig.scale = scale;
    }

    private static void mount(List<PacketWrapper<?>> packets, Player owner, Rig rig, boolean self,
                              VirtualPassengerAdapter.View view) {
        int[] children = view.passengers(owner);
        rig.packets.mount(packets, rig.vehicle, self, children, view.hadChildren);
        view.hadChildren = children.length > 0;
    }

    private static boolean hidden(Player owner) {
        return switch (owner.getPose().name()) {
            case "SLEEPING", "SWIMMING", "FALL_FLYING", "GLIDING", "SPIN_ATTACK", "DYING" -> true;
            default -> owner.getInventory().getItemInMainHand().containsEnchantment(Enchantment.RIPTIDE);
        };
    }

    void changed(Player owner, boolean force) {
        Rig rig = rigs.get(owner.getUniqueId());
        if (rig == null) return;
        rig.dirty = true;
        rig.forceSync |= force;
    }

    void trackingChanged(Player owner, Player viewer, boolean tracking) {
        Rig rig = rigs.get(owner.getUniqueId());
        if (rig == null) return;
        rig.dirty = true;
        if (!tracking) detach(owner, rig, viewer.getUniqueId(), false);
    }

    void forgetViewer(Player viewer) {
        for (Rig rig : rigs.values()) {
            if (rig.viewers.containsKey(viewer.getUniqueId())) {
                detach(null, rig, viewer.getUniqueId(), false);
                rig.dirty = true;
            }
        }
    }

    void remove(UUID id) {
        Rig rig = rigs.remove(id);
        if (rig == null) return;
        wearer.removed(id);
        Player owner = Bukkit.getPlayer(id);
        for (UUID viewer : Set.copyOf(rig.viewers.keySet())) detach(owner, rig, viewer, true);
    }

    private void detach(Player owner, Rig rig, UUID viewerId, boolean restore) {
        var view = rig.viewers.remove(viewerId);
        if (view == null) return;
        passengers.forget(rig.vehicle, viewerId, view);
        Player viewer = Bukkit.getPlayer(viewerId);
        if (viewer == null || !viewer.getWorld().getUID().equals(rig.world)) return;
        boolean self = viewerId.equals(rig.owner);
        var packets = new ArrayList<PacketWrapper<?>>(2);
        if (restore && owner != null && rig.matches(owner) && (self || owner.getTrackedBy().contains(viewer))) {
            packets.add(new WrapperPlayServerSetPassengers(rig.vehicle, view.passengers(owner)));
        }
        packets.add(rig.packets.destroy(self));
        BackpackPackets.send(viewer, packets, null);
    }

    void close() {
        for (UUID id : Set.copyOf(rigs.keySet())) remove(id);
        wearer.close();
        passengers.close();
    }

    private static final class Rig {
        final UUID owner, world;
        final int vehicle;
        final CosmeticDefinition definition;
        final BackpackSettings settings;
        final BackpackPackets packets;
        BackpackPose lastPose;
        final Map<UUID, VirtualPassengerAdapter.View> viewers = new HashMap<>();
        double scale;
        long nextSync, nextViewCheck;
        boolean dirty, forceSync;

        Rig(Player player, CosmeticDefinition definition, BackpackSettings settings, BackpackPackets packets, BackpackPose pose) {
            this.owner = player.getUniqueId();
            this.world = player.getWorld().getUID();
            this.vehicle = player.getEntityId();
            this.lastPose = pose;
            this.definition = definition;
            this.settings = settings;
            this.packets = packets;
        }

        boolean matches(Player player) {
            return vehicle == player.getEntityId() && world.equals(player.getWorld().getUID());
        }
    }
}
