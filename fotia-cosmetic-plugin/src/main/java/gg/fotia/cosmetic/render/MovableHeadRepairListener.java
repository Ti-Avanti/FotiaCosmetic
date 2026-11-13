package gg.fotia.cosmetic.render;

import gg.fotia.cosmetic.config.ContentSnapshot;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/** 恢复旧版可移动头盔，不触碰普通物品，也不限制大逃杀正式比赛的装备移动。 */
public final class MovableHeadRepairListener implements Listener {
    private final Plugin plugin;
    private final MovableHeadItems items;
    private final InventorySynchronizer synchronizer;
    private final Set<UUID> pending = new HashSet<>();

    public MovableHeadRepairListener(Plugin plugin, Supplier<ContentSnapshot> content) {
        this.plugin = plugin;
        items = new MovableHeadItems(content);
        synchronizer = new InventorySynchronizer(plugin);
        Bukkit.getOnlinePlayers().forEach(this::schedule);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) { schedule(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameMode(PlayerGameModeChangeEvent event) { schedule(event.getPlayer()); }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCreative(InventoryCreativeEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack incoming = event.getCursor();
        ItemStack repaired = items.repair(player, incoming);
        if (repaired != incoming) {
            event.setCursor(repaired);
            synchronizer.refresh(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        ItemStack incoming = event.getItem().getItemStack();
        ItemStack repaired = items.repair(player, incoming);
        if (repaired != incoming) event.getItem().setItemStack(repaired);
    }

    private void schedule(Player player) {
        if (!pending.add(player.getUniqueId())) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            pending.remove(player.getUniqueId());
            if (!player.isOnline()) return;
            boolean changed = false;
            var inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getSize(); slot++) {
                ItemStack current = inventory.getItem(slot);
                ItemStack repaired = items.repair(player, current);
                if (repaired == current) continue;
                inventory.setItem(slot, repaired);
                changed = true;
            }
            ItemStack cursor = player.getItemOnCursor();
            ItemStack repaired = items.repair(player, cursor);
            if (repaired != cursor) {
                player.setItemOnCursor(repaired);
                changed = true;
            }
            if (changed) player.updateInventory();
        });
    }
}
