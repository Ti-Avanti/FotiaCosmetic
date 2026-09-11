package gg.fotia.cosmetic.accessory;

import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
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
    public void onQuit(PlayerQuitEvent event) {
        accessories.forget(event.getPlayer().getUniqueId());
        accessories.forgetViewer(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        accessories.forget(event.getEntity().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        accessories.forget(event.getPlayer().getUniqueId());
        Bukkit.getScheduler().runTask(plugin, () -> accessories.refresh(event.getPlayer().getUniqueId()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent event) {
        Bukkit.getScheduler().runTask(plugin, () -> accessories.refresh(event.getPlayer().getUniqueId()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getFrom().getWorld().equals(event.getTo().getWorld())) {
            Bukkit.getScheduler().runTask(plugin, () ->
                    accessories.resynchronizeBack(event.getPlayer().getUniqueId())
            );
        }
    }
}
