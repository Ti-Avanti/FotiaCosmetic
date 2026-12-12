package gg.fotia.cosmetic.render;

import gg.fotia.cosmetic.config.ContentSnapshot;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ListIterator;
import java.util.function.Supplier;

public final class ActualEquipmentProtectionListener implements Listener {
    private final ActualEquipmentManager equipment;
    private final Supplier<ContentSnapshot> content;
    private final InventorySynchronizer inventorySynchronizer;

    public ActualEquipmentProtectionListener(
            ActualEquipmentManager equipment,
            Supplier<ContentSnapshot> content,
            Plugin plugin
    ) {
        this(equipment, content, new InventorySynchronizer(plugin));
    }

    ActualEquipmentProtectionListener(
            ActualEquipmentManager equipment,
            Supplier<ContentSnapshot> content,
            InventorySynchronizer inventorySynchronizer
    ) {
        this.equipment = equipment;
        this.content = content;
        this.inventorySynchronizer = inventorySynchronizer;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (equipment.tagged(event.getCurrentItem()) || equipment.tagged(event.getCursor())) {
            event.setCancelled(true);
            inventorySynchronizer.refresh(player);
            return;
        }
        int hotbarButton = event.getHotbarButton();
        if ((hotbarButton >= 0 && equipment.tagged(player.getInventory().getItem(hotbarButton)))
                || (event.getClick() == ClickType.SWAP_OFFHAND
                && equipment.tagged(player.getInventory().getItemInOffHand()))) {
            event.setCancelled(true);
            inventorySynchronizer.refresh(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player && (equipment.tagged(event.getOldCursor())
                || event.getRawSlots().stream().anyMatch(slot -> equipment.tagged(event.getView().getItem(slot))))) {
            event.setCancelled(true);
            inventorySynchronizer.refresh(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        if (equipment.tagged(event.getOffHandItem()) || equipment.tagged(event.getMainHandItem())) {
            event.setCancelled(true);
            inventorySynchronizer.refresh(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrop(PlayerDropItemEvent event) {
        if (equipment.tagged(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
            inventorySynchronizer.refresh(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItemDamage(PlayerItemDamageEvent event) {
        if (equipment.tagged(event.getItem())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        equipment.onDeath(event.getEntity(), event.getKeepInventory(),
                content.get().settings().render().reEquipAfterDeath());
        if (event.getKeepInventory()) {
            return;
        }
        ListIterator<ItemStack> iterator = event.getDrops().listIterator();
        while (iterator.hasNext()) {
            ItemStack drop = iterator.next();
            if (!equipment.tagged(drop)) {
                continue;
            }
            ItemStack original = equipment.unwrapLoose(drop);
            if (original == null || original.getType().isAir()) {
                iterator.remove();
            } else {
                iterator.set(original);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onItemSpawn(ItemSpawnEvent event) {
        ItemStack stack = event.getEntity().getItemStack();
        if (equipment.tagged(stack)) {
            ItemStack original = equipment.unwrapLoose(stack);
            if (original == null || original.getType().isAir()) {
                event.setCancelled(true);
            } else {
                event.getEntity().setItemStack(original);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        ItemStack stack = event.getItem().getItemStack();
        if (equipment.tagged(stack)) {
            ItemStack original = equipment.unwrapLoose(stack);
            if (original == null || original.getType().isAir()) {
                event.setCancelled(true);
                event.getItem().remove();
            } else {
                event.getItem().setItemStack(original);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent event) {
        equipment.onQuit(event.getPlayer(), content.get().settings().render().restoreOnQuit());
    }
}
