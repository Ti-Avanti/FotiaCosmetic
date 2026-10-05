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

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class ActualAccessoryRenderer {
    private static final CosmeticSlot[] ACCESSORY_SLOTS = {CosmeticSlot.BACK, CosmeticSlot.BALLOON};

    private final Plugin plugin;
    private final PluginKeys keys;
    private final ViewerResolver viewerResolver;
    private final Map<UUID, EnumMap<CosmeticSlot, ActualInstance>> instances = new HashMap<>();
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
        for (CosmeticSlot slot : ACCESSORY_SLOTS) {
            RenderMode mode = content.displayPolicy().mode(
                    content.settings().serverId(),
                    player.getWorld().getName(),
                    slot
            );
            Optional<CosmeticDefinition> definition = CosmeticSelectionResolver.resolve(profile, slot, content);
            if (mode != RenderMode.ACTUAL || definition.isEmpty()) {
                remove(player.getUniqueId(), slot);
                continue;
            }
            ensure(player, slot, definition.get(), content);
        }
    }

    public boolean tick(Player player, ContentSnapshot content) {
        EnumMap<CosmeticSlot, ActualInstance> playerInstances = instances.get(player.getUniqueId());
        if (playerInstances == null) {
            return false;
        }
        boolean invalidInstanceRemoved = false;
        for (ActualInstance instance : playerInstances.values().toArray(ActualInstance[]::new)) {
            Entity carrierEntity = Bukkit.getEntity(instance.carrierId());
            if (!(carrierEntity instanceof ArmorStand carrier)
                    || !carrier.isValid()
                    || !carrier.getWorld().equals(player.getWorld())) {
                remove(player.getUniqueId(), instance.slot());
                invalidInstanceRemoved = true;
                continue;
            }
            Location location = AccessoryPosition.resolve(player, instance.definition());
            teleport(carrier, location);
            if (instance.anchorId() != null) {
                Entity anchorEntity = Bukkit.getEntity(instance.anchorId());
                if (anchorEntity instanceof PufferFish anchor && anchor.isValid()) {
                    teleport(anchor, AccessoryPosition.resolveBalloonLead(player, instance.definition()));
                    if (anchor.getLeashHolder() != player) {
                        anchor.setLeashHolder(player);
                    }
                }
            }
            if (shouldRefreshVisibility(carrier.getUniqueId(), content)) {
                updateVisibility(player, carrier, instance.anchorId(), content);
            }
        }
        return invalidInstanceRemoved;
    }

    public void remove(UUID playerId) {
        EnumMap<CosmeticSlot, ActualInstance> removed = instances.remove(playerId);
        if (removed != null) {
            removed.values().forEach(this::removeEntities);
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
            CosmeticSlot slot,
            CosmeticDefinition definition,
            ContentSnapshot content
    ) {
        EnumMap<CosmeticSlot, ActualInstance> playerInstances = instances.computeIfAbsent(
                player.getUniqueId(),
                ignored -> new EnumMap<>(CosmeticSlot.class)
        );
        ActualInstance current = playerInstances.get(slot);
        if (current != null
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
        Location location = AccessoryPosition.resolve(player, definition);
        ArmorStand carrier = player.getWorld().spawn(location, ArmorStand.class, stand -> {
            configureCarrier(stand, player.getUniqueId(), slot);
            stand.getEquipment().setHelmet(item);
        });
        UUID anchorId = null;
        if (slot == CosmeticSlot.BALLOON && definition.balloonLead()) {
            Location anchorLocation = AccessoryPosition.resolveBalloonLead(player, definition);
            PufferFish anchor = player.getWorld().spawn(anchorLocation, PufferFish.class, fish ->
                    configureAnchor(fish, player.getUniqueId(), slot)
            );
            anchor.setLeashHolder(player);
            anchorId = anchor.getUniqueId();
        }
        playerInstances.put(slot, new ActualInstance(
                slot,
                definition,
                player.getWorld().getUID(),
                carrier.getUniqueId(),
                anchorId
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

    private void remove(UUID playerId, CosmeticSlot slot) {
        EnumMap<CosmeticSlot, ActualInstance> playerInstances = instances.get(playerId);
        if (playerInstances == null) {
            return;
        }
        ActualInstance removed = playerInstances.remove(slot);
        if (removed != null) {
            removeEntities(removed);
        }
        if (playerInstances.isEmpty()) {
            instances.remove(playerId);
        }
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
            CosmeticSlot slot,
            CosmeticDefinition definition,
            UUID worldId,
            UUID carrierId,
            UUID anchorId
    ) {
    }
}
