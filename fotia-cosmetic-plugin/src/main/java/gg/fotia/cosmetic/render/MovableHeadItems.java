package gg.fotia.cosmetic.render;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.SlotTarget;
import gg.fotia.cosmetic.config.ContentSnapshot;
import java.util.Optional;
import java.util.function.Supplier;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.persistence.PersistentDataType;

/** 真实头盔外观载体，不使用锁槽/托管标记；移动、丢弃和死亡均按普通装备处理。 */
public final class MovableHeadItems {
    private static final NamespacedKey ORIGINAL = new NamespacedKey("fotiacosmetic", "movable_head_original");
    private static final NamespacedKey SKIN = new NamespacedKey("fotiacosmetic", "movable_head_skin");
    private final Supplier<ContentSnapshot> content;
    public MovableHeadItems(Supplier<ContentSnapshot> content) { this.content = content; }

    public Optional<ItemStack> create(Player player, PlayerCosmeticSnapshot profile, ItemStack current, String fallback, boolean followSelection) {
        if (current == null || current.getType().isAir()) return Optional.empty();
        var snapshot = content.get();
        String selected = followSelection
                ? CosmeticSelectionResolver.followingSelection(profile, CosmeticSlot.HEAD, snapshot,
                        player.getWorld().getName(), fallback)
                : fallback;
        String previous = current.getItemMeta().getPersistentDataContainer().get(SKIN, PersistentDataType.STRING);
        if (selected.equals(previous) || selected.isEmpty() && previous == null) return Optional.of(current.clone());
        ItemStack base = original(current);
        if (selected.isEmpty()) return Optional.of(base);
        var definition = snapshot.catalog().find(selected).orElse(null);
        if (definition == null || !(definition.target() instanceof SlotTarget target) || target.slot() != CosmeticSlot.HEAD) return Optional.empty();
        var source = definition.actualItem() == null ? definition.visualItem() : definition.actualItem();
        return snapshot.itemFactory().build(source, player).map(appearance -> {
            ItemStack rendered = snapshot.itemFactory().prepareServerCarrier(source, HeadEquipmentAppearance.apply(base, appearance));
            var meta = rendered.getItemMeta();
            meta.getPersistentDataContainer().set(ORIGINAL, PersistentDataType.BYTE_ARRAY, base.serializeAsBytes());
            meta.getPersistentDataContainer().set(SKIN, PersistentDataType.STRING, selected);
            rendered.setItemMeta(meta); return rendered;
        });
    }

    private static ItemStack original(ItemStack current) {
        var visible = current.getItemMeta();
        byte[] bytes = visible.getPersistentDataContainer().get(ORIGINAL, PersistentDataType.BYTE_ARRAY);
        if (bytes == null) return current.clone();
        ItemStack base = ItemStack.deserializeBytes(bytes);
        var meta = base.getItemMeta();
        for (var enchantment : java.util.Set.copyOf(meta.getEnchants().keySet())) meta.removeEnchant(enchantment);
        visible.getEnchants().forEach((enchantment, level) -> meta.addEnchant(enchantment, level, true));
        meta.setAttributeModifiers(visible.getAttributeModifiers()); meta.setUnbreakable(visible.isUnbreakable());
        if (meta instanceof Damageable damage && visible instanceof Damageable source) damage.setDamage(source.getDamage());
        var data = visible.clone().getPersistentDataContainer(); data.remove(ORIGINAL); data.remove(SKIN);
        data.copyTo(meta.getPersistentDataContainer(), true); meta.getPersistentDataContainer().remove(ORIGINAL); meta.getPersistentDataContainer().remove(SKIN);
        base.setItemMeta(meta); base.setAmount(current.getAmount()); return base;
    }
    public ItemStack visual(ItemStack current, ItemStack appearance, String key) {
        String id = "external/" + key;
        if (id.equals(current.getItemMeta().getPersistentDataContainer().get(SKIN, PersistentDataType.STRING))) return current.clone();
        ItemStack base = original(current), result = HeadEquipmentAppearance.apply(base, appearance);
        var meta = result.getItemMeta();
        meta.getPersistentDataContainer().set(ORIGINAL, PersistentDataType.BYTE_ARRAY, base.serializeAsBytes());
        meta.getPersistentDataContainer().set(SKIN, PersistentDataType.STRING, id); result.setItemMeta(meta); return result;
    }
}
