package gg.fotia.cosmetic.render;

import gg.fotia.cosmetic.api.model.ArmorTrimProfile;
import gg.fotia.cosmetic.trim.ArmorTrimCatalog;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.*;

/** 只改发送给客户端的盔甲副本；创造背包回传副本时取回服务器记录的原件。主线程使用。 */
final class ArmorTrimProjection implements Listener {
    record Copy(String token, ItemStack original, ItemStack appearance, ItemStack projected) {}
    private final NamespacedKey marker;
    private final Map<UUID, Deque<Copy>> recent = new HashMap<>();
    private final Map<UUID, Map<EquipmentSlot, String>> active = new HashMap<>();

    private final java.util.function.BiConsumer<Player,Integer> correctSlot;

    ArmorTrimProjection(Plugin plugin, java.util.function.BiConsumer<Player,Integer> correctSlot) {
        marker = new NamespacedKey(plugin, "trim_projection");
        this.correctSlot = correctSlot;
    }

    boolean apply(Player player, ArmorTrimProfile profile, ArmorTrimCatalog catalog, Map<EquipmentSlot,ItemStack> overrides) {
        var id = player.getUniqueId();
        if (!catalog.enabled() || profile.selections().isEmpty()) return active.remove(id) != null;
        var tokens = new EnumMap<EquipmentSlot,String>(EquipmentSlot.class);
        long now = System.currentTimeMillis();
        profile.selections().forEach((slot, choice) -> {
            if (!profile.owns(choice.pattern(), now)) return;
            var trim = catalog.resolve(choice);
            if (trim == null) return;
            var equipment = EquipmentSlots.bukkit(slot);
            var real = player.getInventory().getItem(equipment);
            if (real == null || !Tag.ITEMS_TRIMMABLE_ARMOR.isTagged(real.getType())) return;
            var visible = overrides.getOrDefault(equipment, real);
            if (visible == null || !Tag.ITEMS_TRIMMABLE_ARMOR.isTagged(visible.getType())
                    || !(visible.getItemMeta() instanceof ArmorMeta meta) || trim.equals(meta.getTrim())) return;
            meta.setTrim(trim);
            var appearance = visible.clone();
            appearance.setItemMeta(meta);
            var copy = remember(id, real, appearance);
            tokens.put(equipment, copy.token());
            overrides.put(equipment, copy.projected());
        });
        if (tokens.isEmpty()) return active.remove(id) != null;
        return !tokens.equals(active.put(id, tokens));
    }

    Copy remember(UUID id, ItemStack original, ItemStack appearance) {
        var copies = recent.computeIfAbsent(id, ignored -> new ArrayDeque<>());
        for (var copy : copies)
            if (copy.original().equals(original) && copy.appearance().equals(appearance)) return copy;
        String token = UUID.randomUUID().toString();
        var projected = appearance.clone();
        projected.editMeta(meta -> meta.getPersistentDataContainer().set(marker, PersistentDataType.STRING, token));
        var copy = new Copy(token, original.clone(), appearance, projected);
        copies.addFirst(copy);
        if (copies.size() > 16) copies.removeLast();
        return copy;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void creative(InventoryCreativeEvent event) {
        var incoming = event.getCursor();
        if (incoming == null || !incoming.hasItemMeta()) return;
        var tags = incoming.getItemMeta().getPersistentDataContainer();
        if (!tags.has(marker, PersistentDataType.STRING)) return;
        var token = tags.get(marker, PersistentDataType.STRING);
        if (token == null) return;
        if (event.getWhoClicked() instanceof Player player && event.getRawSlot() >= 0
                && event.getClickedInventory() instanceof org.bukkit.inventory.PlayerInventory) correctSlot.accept(player, event.getSlot());
        var copies = recent.get(event.getWhoClicked().getUniqueId());
        if (copies != null) for (var copy : copies) {
            if (copy.token().equals(token)) {
                event.setCursor(copy.original().clone());
                return;
            }
        }
        event.setCancelled(true);
    }

    void forget(UUID id) { active.remove(id); recent.remove(id); }
}
