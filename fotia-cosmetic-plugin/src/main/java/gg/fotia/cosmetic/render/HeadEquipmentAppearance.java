package gg.fotia.cosmetic.render;

import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;

/** 从时装复制完整外观组件，再恢复战斗装备的真实材质和属性。 */
final class HeadEquipmentAppearance {
    private HeadEquipmentAppearance() {}

    static ItemStack apply(ItemStack base, ItemStack appearance) {
        if (appearance == null) return base.clone();
        ItemStack result = appearance.clone();
        result.setType(base.getType());
        result.setAmount(1);
        var meta = result.getItemMeta();
        var original = base.getItemMeta();
        // 纸张等帽子使用物品模型；改为钻石材质后必须显式覆盖默认盔甲模型。
        // 有自定义装备组件的时装保留其模型，普通物品帽子的装备模型留空。
        var appearanceMeta = appearance.getItemMeta();
        var equippable = appearanceMeta.getEquippable();
        equippable.setSlot(org.bukkit.inventory.EquipmentSlot.HEAD);
        if (!appearanceMeta.hasEquippable()) equippable.setModel(null);
        meta.setEquippable(equippable);
        meta.setAttributeModifiers(original.getAttributeModifiers());
        meta.setUnbreakable(original.isUnbreakable());
        for (var enchantment : java.util.Set.copyOf(meta.getEnchants().keySet())) meta.removeEnchant(enchantment);
        original.getEnchants().forEach((enchantment, level) -> meta.addEnchant(enchantment, level, true));
        original.getPersistentDataContainer().copyTo(meta.getPersistentDataContainer(), true);
        if (meta instanceof Damageable damage && original instanceof Damageable source) damage.setDamage(source.getDamage());
        result.setItemMeta(meta);
        return result;
    }
}
