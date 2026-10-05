package gg.fotia.cosmetic.item;

import com.google.common.collect.ArrayListMultimap;
import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import java.util.Set;

/** 通过稳定的 ItemMeta 接口兼容新旧提示信息组件，同时保留原物品的属性和数据。 */
public final class ItemTooltipAppearance {
    private ItemTooltipAppearance() {
    }

    public static void apply(ItemStack target, ItemStack appearance, Set<ItemFlag> configuredFlags) {
        var source = appearance.getItemMeta();
        var meta = target.getItemMeta();
        // 1.21.4 只有显式属性组件才能携带隐藏标记；复制有效属性，不改变数值或补回已移除的属性。
        if (configuredFlags.contains(ItemFlag.HIDE_ATTRIBUTES) && meta.getAttributeModifiers() == null) {
            var attributes = target.getData(DataComponentTypes.ATTRIBUTE_MODIFIERS);
            if (attributes != null) {
                var modifiers = ArrayListMultimap.<Attribute, AttributeModifier>create();
                attributes.modifiers().forEach(entry -> modifiers.put(entry.attribute(), entry.modifier()));
                meta.setAttributeModifiers(modifiers);
            }
        }
        meta.addItemFlags(source.getItemFlags().toArray(ItemFlag[]::new));
        // 旧版空白模板可能不会保留附魔等组件的隐藏标记，须在带真实数据的物品上应用配置。
        meta.addItemFlags(configuredFlags.toArray(ItemFlag[]::new));
        meta.setHideTooltip(source.isHideTooltip());
        target.setItemMeta(meta);
    }
}
