package gg.fotia.cosmetic.accessory;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import io.papermc.paper.event.player.PlayerUntrackEntityEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.EntityPoseChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.Plugin;

public final class AccessoryEventListener implements Listener {
    private final Plugin plugin;
    private final AccessoryManager accessories;

    public AccessoryEventListener(Plugin plugin, AccessoryManager accessories) {
        this.plugin = plugin;
        this.accessories = accessories;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        var player = event.getPlayer();
        accessories.wearerBody().newPlayerModel(player, player.getLocation());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onArmSwing(PlayerAnimationEvent event) {
        accessories.wearerBody().swing(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        accessories.wearerBody().forget(event.getPlayer().getUniqueId());
        accessories.forget(event.getPlayer().getUniqueId());
        accessories.forgetViewer(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTrack(PlayerTrackEntityEvent event) {
        if (event.getEntity() instanceof Player owner) {
            accessories.trackingChanged(owner, event.getPlayer(), true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onUntrack(PlayerUntrackEntityEvent event) {
        if (event.getEntity() instanceof Player owner) {
            accessories.trackingChanged(owner, event.getPlayer(), false);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        accessories.forget(event.getEntity().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        accessories.wearerBody().newPlayerModel(event.getPlayer(), event.getPlayer().getLocation());
        accessories.forget(event.getPlayer().getUniqueId());
        accessories.resetClientView(event.getPlayer());
        Bukkit.getScheduler().runTask(plugin, () -> accessories.refresh(event.getPlayer().getUniqueId()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent event) {
        accessories.wearerBody().newPlayerModel(event.getPlayer(), event.getRespawnLocation());
        accessories.resetClientView(event.getPlayer());
        Bukkit.getScheduler().runTask(plugin, () -> accessories.refresh(event.getPlayer().getUniqueId()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTickEnd(ServerTickEndEvent event) {
        accessories.finishBackpackTick();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        accessories.backpackMoved(event.getPlayer(), event.getTo());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPose(EntityPoseChangeEvent event) {
        if (event.getEntity() instanceof Player player) accessories.backpackStateChanged(player, false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHeldItem(PlayerItemHeldEvent event) {
        accessories.backpackStateChanged(event.getPlayer(), false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        accessories.backpackStateChanged(event.getPlayer(), false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMount(EntityMountEvent event) {
        if (event.getMount() instanceof Player vehicle) accessories.backpackStateChanged(vehicle, true);
        if (event.getEntity() instanceof Player rider) accessories.backpackStateChanged(rider, true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (event.getDismounted() instanceof Player vehicle) accessories.backpackStateChanged(vehicle, true);
        if (event.getEntity() instanceof Player rider) accessories.backpackStateChanged(rider, true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getFrom().getWorld().equals(event.getTo().getWorld())) {
            accessories.wearerBody().teleport(event.getPlayer(), event.getTo());
            Bukkit.getScheduler().runTask(plugin, () ->
                    accessories.resynchronizeBack(event.getPlayer().getUniqueId())
            );
        }
    }
}
