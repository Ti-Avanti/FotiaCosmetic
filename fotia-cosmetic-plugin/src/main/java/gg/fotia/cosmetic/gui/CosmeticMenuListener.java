package gg.fotia.cosmetic.gui;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongSupplier;

public final class CosmeticMenuListener implements Listener {
    private final CosmeticMenuService menus;
    private final LongSupplier clickCooldownMillis;
    private final Map<UUID, Long> lastClicks = new HashMap<>();

    public CosmeticMenuListener(CosmeticMenuService menus, LongSupplier clickCooldownMillis) {
        this.menus = menus;
        this.clickCooldownMillis = clickCooldownMillis;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof CosmeticMenuHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        int rawSlot = event.getRawSlot();
        if (rawSlot < 0 || rawSlot >= event.getView().getTopInventory().getSize()) {
            return;
        }
        MenuAction action = holder.action(rawSlot);
        if (action == null || coolingDown(player.getUniqueId())) {
            return;
        }
        menus.handle(player, holder, action, event.getClick());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof CosmeticMenuHolder)) {
            return;
        }
        int topSize = event.getView().getTopInventory().getSize();
        if (event.getRawSlots().stream().anyMatch(slot -> slot < topSize)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastClicks.remove(event.getPlayer().getUniqueId());
        menus.quit(event.getPlayer().getUniqueId());
    }

    private boolean coolingDown(UUID playerId) {
        long now = System.currentTimeMillis();
        Long previous = lastClicks.put(playerId, now);
        return previous != null && now - previous < clickCooldownMillis.getAsLong();
    }
}
