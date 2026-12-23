package gg.fotia.cosmetic.accessory;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.render.ViewerResolver;
import gg.fotia.cosmetic.render.CosmeticSelectionResolver;
import gg.fotia.cosmetic.util.PluginKeys;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.PufferFish;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class ActualAccessoryRenderer {
    private final Plugin plugin;
    private final PluginKeys keys;
    private final ViewerResolver viewerResolver;
    private final Map<UUID, ActualInstance> instances = new HashMap<>();
    private final Map<UUID, Set<UUID>> hiddenViewers = new HashMap<>();
    private final Map<UUID, Integer> visibilityCountdowns = new HashMap<>();

    public ActualAccessoryRenderer(Plugin plugin, PluginKeys keys, ViewerResolver viewerResolver) {
        this.plugin = plugin;
        this.keys = keys;
        this.viewerResolver = viewerResolver;
    }

    public void recoverOrphans() {
        for (org.bukkit.World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity.getPersistentDataContainer().has(keys.accessoryOwner(), PersistentDataType.STRING)) {
                    entity.remove();
                }
            }
        }
    }

    public void reconcile(Player player, PlayerCosmeticSnapshot profile, ContentSnapshot content) {
        RenderMode mode = content.displayPolicy().mode(
                content.settings().serverId(), player.getWorld().getName(), CosmeticSlot.BALLOON);
        Optional<CosmeticDefinition> definition = CosmeticSelectionResolver.resolve(profile, CosmeticSlot.BALLOON, content);
        if (mode != RenderMode.ACTUAL || definition.isEmpty()) {
            remove(player.getUniqueId());
            return;
        }
        ensure(player, definition.get(), content);
    }

    public boolean tick(Player player, ContentSnapshot content) {
        ActualInstance instance = instances.get(player.getUniqueId());
        if (instance == null) {
            return false;
        }
        Entity carrierEntity = Bukkit.getEntity(instance.carrierId());
        if (!(carrierEntity instanceof ArmorStand carrier)
                || !carrier.isValid()
                || !carrier.getWorld().equals(player.getWorld())) {
            remove(player.getUniqueId());
            return true;
        }
        var pose = AccessoryPosition.observed(player, instance.definition(), instance.observer());
        teleport(carrier, pose.carrier());
        if (instance.anchorId() != null) {
            Entity anchorEntity = Bukkit.getEntity(instance.anchorId());
            if (!(anchorEntity instanceof PufferFish anchor) || !anchor.isValid()
                    || !anchor.getWorld().equals(player.getWorld())) {
                remove(player.getUniqueId());
                return true;
            }
            teleport(anchor, pose.anchor());
            if (!anchor.isLeashed() || anchor.getLeashHolder() != player) {
                anchor.setLeashHolder(player);
            }
        }
        if (shouldRefreshVisibility(carrier.getUniqueId(), content)) {
            updateVisibility(player, carrier, instance.anchorId(), content);
        }
        return false;
    }

    void turn(Player owner, float look) {
        var instance = instances.get(owner.getUniqueId());
        if (instance != null && instance.observer() != null) {
            instance.observer().turn(Bukkit.getCurrentTick(), look);
        }
    }

    public void remove(UUID playerId) {
        ActualInstance removed = instances.remove(playerId);
        if (removed != null) {
            removeEntities(removed);
        }
    }

    public void shutdown() {
        for (UUID playerId : instances.keySet().toArray(UUID[]::new)) {
            remove(playerId);
        }
    }

    public void forgetViewer(UUID playerId) {
        hiddenViewers.values().forEach(viewers -> viewers.remove(playerId));
    }

    private void ensure(
            Player player,
            CosmeticDefinition definition,
            ContentSnapshot content
    ) {
        boolean personalView = content.settings().render().balloonWearerCompensationTicks() > 0;
        ActualInstance current = instances.get(player.getUniqueId());
        if (current != null
                && (current.observer() != null) == personalView
                && current.definition().equals(definition)
                && player.getWorld().getUID().equals(current.worldId())
                && Bukkit.getEntity(current.carrierId()) != null) {
            return;
        }
        if (current != null) {
            removeEntities(current);
        }

        ItemStack item = content.itemFactory().build(definition.visualItem(), player)
                .orElseThrow(() -> new IllegalStateException("无法构建配饰物品：" + definition.id()));
        var pose = AccessoryPosition.balloon(player, definition);
        ArmorStand carrier = player.getWorld().spawn(pose.carrier(), ArmorStand.class, stand -> {
            configureCarrier(stand, player.getUniqueId(), CosmeticSlot.BALLOON);
            stand.getEquipment().setHelmet(item);
        });
        // 实体依旧由服务器追踪；佩戴者看到单独补偿过插值的一份，避免双气球。
        if (personalView) player.hideEntity(plugin, carrier);
        UUID anchorId = null;
        if (pose.anchor() != null) {
            PufferFish anchor = player.getWorld().spawn(pose.anchor(), PufferFish.class, fish ->
                    configureAnchor(fish, player.getUniqueId(), CosmeticSlot.BALLOON)
            );
            if (personalView) player.hideEntity(plugin, anchor);
            anchor.setLeashHolder(player);
            anchorId = anchor.getUniqueId();
        }
        instances.put(player.getUniqueId(), new ActualInstance(
                definition,
                player.getWorld().getUID(),
                carrier.getUniqueId(),
                anchorId,
                personalView ? new BalloonObserverRotation() : null
        ));
    }

    private void configureCarrier(ArmorStand stand, UUID owner, CosmeticSlot slot) {
        stand.setInvisible(true);
        stand.setMarker(true);
        stand.setGravity(false);
        stand.setSilent(true);
        stand.setInvulnerable(true);
        stand.setPersistent(false);
        stand.setCollidable(false);
        stand.setCanPickupItems(false);
        tag(stand, owner, slot);
    }

    private void configureAnchor(PufferFish fish, UUID owner, CosmeticSlot slot) {
        fish.setInvisible(true);
        fish.setAI(false);
        fish.setGravity(false);
        fish.setSilent(true);
        fish.setInvulnerable(true);
        fish.setPersistent(false);
        fish.setCollidable(false);
        fish.setRemoveWhenFarAway(false);
        tag(fish, owner, slot);
    }

    private void tag(Entity entity, UUID owner, CosmeticSlot slot) {
        entity.getPersistentDataContainer().set(
                keys.accessoryOwner(),
                PersistentDataType.STRING,
                owner.toString()
        );
        entity.getPersistentDataContainer().set(
                keys.accessorySlot(),
                PersistentDataType.STRING,
                slot.name().toLowerCase(java.util.Locale.ROOT)
        );
    }

    private void updateVisibility(
            Player owner,
            ArmorStand carrier,
            UUID anchorId,
            ContentSnapshot content
    ) {
        if (!content.settings().render().respectPlayerVisibility()) {
            Set<UUID> previouslyHidden = hiddenViewers.remove(carrier.getUniqueId());
            if (previouslyHidden != null) {
                Entity anchor = anchorId == null ? null : Bukkit.getEntity(anchorId);
                for (UUID viewerId : previouslyHidden) {
                    Player viewer = Bukkit.getPlayer(viewerId);
                    if (viewer != null) {
                        viewer.showEntity(plugin, carrier);
                        if (anchor != null) {
                            viewer.showEntity(plugin, anchor);
                        }
                    }
                }
            }
            return;
        }
        Entity anchor = anchorId == null ? null : Bukkit.getEntity(anchorId);
        Set<UUID> hidden = hiddenViewers.computeIfAbsent(carrier.getUniqueId(), ignored -> new HashSet<>());
        ViewerResolver.Viewers desired = viewerResolver.resolve(owner, content);
        // 已隐藏的玩家靠近时由空间查询重新发现，远处仍在跟踪实体的玩家需要撤销显示。
        Set<Player> candidates = new HashSet<>(carrier.getTrackedBy());
        if (anchor != null) {
            candidates.addAll(anchor.getTrackedBy());
        }
        candidates.addAll(desired.players());
        for (Player viewer : candidates) {
            boolean visible = desired.ids().contains(viewer.getUniqueId());
            if (visible && hidden.remove(viewer.getUniqueId())) {
                viewer.showEntity(plugin, carrier);
                if (anchor != null) {
                    viewer.showEntity(plugin, anchor);
                }
            } else if (!visible && hidden.add(viewer.getUniqueId())) {
                viewer.hideEntity(plugin, carrier);
                if (anchor != null) {
                    viewer.hideEntity(plugin, anchor);
                }
            }
        }
    }

    private void teleport(Entity entity, Location location) {
        if (!entity.getWorld().equals(location.getWorld())
                || entity.getLocation().distanceSquared(location) > 0.0004D
                || Math.abs(entity.getLocation().getYaw() - location.getYaw()) > 0.5F) {
            entity.teleport(location);
        }
    }

    private boolean shouldRefreshVisibility(UUID carrierId, ContentSnapshot content) {
        int remaining = visibilityCountdowns.getOrDefault(carrierId, 0);
        if (remaining > 0) {
            visibilityCountdowns.put(carrierId, remaining - 1);
            return false;
        }
        int updateTicks = Math.max(1, content.settings().render().accessoryUpdateTicks());
        visibilityCountdowns.put(carrierId, Math.max(0, (20 + updateTicks - 1) / updateTicks - 1));
        return true;
    }

    private void removeEntities(ActualInstance instance) {
        hiddenViewers.remove(instance.carrierId());
        visibilityCountdowns.remove(instance.carrierId());
        Entity carrier = Bukkit.getEntity(instance.carrierId());
        if (carrier != null) {
            carrier.remove();
        }
        if (instance.anchorId() != null) {
            Entity anchor = Bukkit.getEntity(instance.anchorId());
            if (anchor != null) {
                anchor.remove();
            }
        }
    }

    private record ActualInstance(
            CosmeticDefinition definition,
            UUID worldId,
            UUID carrierId,
            UUID anchorId,
            BalloonObserverRotation observer
    ) {
    }
}
