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
    private static final NamespacedKey FORMAT = new NamespacedKey("fotiacosmetic", "movable_head_format");
    private final Supplier<ContentSnapshot> content;
    public MovableHeadItems(Supplier<ContentSnapshot> content) { this.content = content; }

    public Optional<ItemStack> create(Player player, PlayerCosmeticSnapshot profile, ItemStack current, String fallback, boolean followSelection) {
        if (current == null || current.getType().isAir()) return Optional.empty();
        var snapshot = content.get();
        String selected = followSelection
                ? CosmeticSelectionResolver.followingSelection(profile, CosmeticSlot.HEAD, snapshot,
                        player.getWorld().getName(), fallback)
                : fallback;
        return render(player, current, gg.fotia.cosmetic.catalog.CosmeticDefinition.appearanceKey(selected, profile));
    }

    private Optional<ItemStack> render(Player player, ItemStack current, String selected) {
        var snapshot = content.get();
        var tags = current.getItemMeta().getPersistentDataContainer();
        String previous = tags.get(SKIN, PersistentDataType.STRING);
        if (selected.equals(previous) && format(current).equals(tags.get(FORMAT, PersistentDataType.STRING))
                || selected.isEmpty() && previous == null) return Optional.of(current.clone());
        ItemStack base = original(current);
        if (selected.isEmpty()) return Optional.of(base);
        boolean advanced = selected.endsWith("/advanced");
        String baseId = advanced ? selected.substring(0, selected.length() - "/advanced".length()) : selected;
        var definition = snapshot.catalog().find(baseId).map(d -> advanced ? d.advanced() : d).orElse(null);
        if (definition == null || !(definition.target() instanceof SlotTarget target) || target.slot() != CosmeticSlot.HEAD) return Optional.empty();
        var source = definition.actualItem() == null ? definition.visualItem() : definition.actualItem();
        return snapshot.itemFactory().build(source, player, definition.icon().text())
                .map(appearance -> mark(HeadEquipmentAppearance.apply(base, appearance), base, selected));
    }

    /** 仅修复有原装备备份的旧载体；普通纸张和没有备份的物品原样保留。 */
    public ItemStack repair(Player player, ItemStack current) {
        if (current == null || current.getType().isAir()) return current;
        var tags = current.getItemMeta().getPersistentDataContainer();
        String skin = tags.get(SKIN, PersistentDataType.STRING);
        if (skin == null || !tags.has(ORIGINAL, PersistentDataType.BYTE_ARRAY)
                || format(current).equals(tags.get(FORMAT, PersistentDataType.STRING))) return current;
        try {
            var rebuilt = render(player, current, skin);
            if (rebuilt.isPresent()) return rebuilt.get();
            ItemStack base = original(current);
            return mark(HeadEquipmentAppearance.apply(base, current), base, skin);
        } catch (IllegalArgumentException | IllegalStateException invalidBackup) {
            return current;
        }
    }

    private static String format(ItemStack item) { return "1:" + item.getType().name(); }

    private static ItemStack mark(ItemStack rendered, ItemStack base, String skin) {
        var meta = rendered.getItemMeta();
        var tags = meta.getPersistentDataContainer();
        tags.set(ORIGINAL, PersistentDataType.BYTE_ARRAY, base.serializeAsBytes());
        tags.set(SKIN, PersistentDataType.STRING, skin);
        tags.set(FORMAT, PersistentDataType.STRING, format(base));
        rendered.setItemMeta(meta);
        rendered.setAmount(base.getAmount());
        return rendered;
    }

    private static ItemStack original(ItemStack current) {
        var visible = current.getItemMeta();
        byte[] bytes = visible.getPersistentDataContainer().get(ORIGINAL, PersistentDataType.BYTE_ARRAY);
        if (bytes == null) return current.clone();
        ItemStack base = ItemStack.deserializeBytes(bytes);
        var meta = base.getItemMeta();
        boolean sameMaterial = current.getType() == base.getType();
        // 变纸时可能同时丢失装备组件；缺失不代表玩家主动清除了备份中的附魔或属性。
        // 材质正常时仍同步最新状态，允许修复耐久、去除附魔等正常装备操作。
        if (sameMaterial || visible.hasEnchants()) {
            for (var enchantment : java.util.Set.copyOf(meta.getEnchants().keySet())) meta.removeEnchant(enchantment);
            visible.getEnchants().forEach((enchantment, level) -> meta.addEnchant(enchantment, level, true));
        }
        if (sameMaterial || visible.hasAttributeModifiers()) meta.setAttributeModifiers(visible.getAttributeModifiers());
        if (sameMaterial || visible.isUnbreakable()) meta.setUnbreakable(visible.isUnbreakable());
        if (meta instanceof Damageable damage && visible instanceof Damageable source
                && (sameMaterial || source.hasDamage())) damage.setDamage(source.getDamage());
        var data = visible.clone().getPersistentDataContainer(); data.remove(ORIGINAL); data.remove(SKIN); data.remove(FORMAT);
        data.copyTo(meta.getPersistentDataContainer(), true); meta.getPersistentDataContainer().remove(ORIGINAL); meta.getPersistentDataContainer().remove(SKIN);
        meta.getPersistentDataContainer().remove(FORMAT);
        base.setItemMeta(meta); base.setAmount(current.getAmount()); return base;
    }
    public ItemStack visual(ItemStack current, ItemStack appearance, String key) {
        String id = "external/" + key;
        var tags = current.getItemMeta().getPersistentDataContainer();
        if (id.equals(tags.get(SKIN, PersistentDataType.STRING))
                && format(current).equals(tags.get(FORMAT, PersistentDataType.STRING))) return current.clone();
        ItemStack base = original(current), result = HeadEquipmentAppearance.apply(base, appearance);
        return mark(result, base, id);
    }
}
