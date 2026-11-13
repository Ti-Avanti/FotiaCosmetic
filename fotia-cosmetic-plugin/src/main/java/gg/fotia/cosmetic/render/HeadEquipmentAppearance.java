package gg.fotia.cosmetic.render;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.DataComponentType;
import java.util.Set;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

/** 真实装备只接收外观组件，不能继承时装来源的物品身份或网络回写标记。 */
final class HeadEquipmentAppearance {
    private HeadEquipmentAppearance() {}

    static ItemStack apply(ItemStack base, ItemStack appearance) {
        if (appearance == null) return base.clone();
        ItemStack result = base.clone();
        result.setAmount(1);
        for (var type : AppearanceComponents.TYPES) {
            if (!appearance.hasData(type)) result.unsetData(type);
        }
        result.copyDataFrom(appearance, AppearanceComponents.TYPES::contains);
        var meta = result.getItemMeta();
        // 纸张等帽子使用物品模型；改为钻石材质后必须显式覆盖默认盔甲模型。
        // 有自定义装备组件的时装保留其模型，普通物品帽子的装备模型留空。
        var appearanceMeta = appearance.getItemMeta();
        var equippable = appearanceMeta.getEquippable();
        equippable.setSlot(org.bukkit.inventory.EquipmentSlot.HEAD);
        if (!appearanceMeta.hasEquippable()) equippable.setModel(null);
        meta.setEquippable(equippable);
        if (appearanceMeta.hasDisplayName()) meta.displayName(appearanceMeta.displayName());
        if (appearanceMeta.hasItemName()) meta.itemName(appearanceMeta.itemName());
        if (appearanceMeta.hasLore()) meta.lore(appearanceMeta.lore());
        meta.addItemFlags(appearanceMeta.getItemFlags().toArray(ItemFlag[]::new));
        meta.setHideTooltip(appearanceMeta.isHideTooltip());
        result.setItemMeta(meta);
        // 物品的默认模型可能不在差异数据中，切换真实材质后重新写入完整模型。
        var model = appearance.getData(DataComponentTypes.ITEM_MODEL);
        if (model != null) result.setData(DataComponentTypes.ITEM_MODEL, model);
        return result;
    }

    private static final class AppearanceComponents {
        private static final Set<DataComponentType> TYPES = Set.of(
                DataComponentTypes.ITEM_MODEL, DataComponentTypes.CUSTOM_MODEL_DATA,
                DataComponentTypes.TOOLTIP_STYLE, DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE,
                DataComponentTypes.DYED_COLOR, DataComponentTypes.TRIM, DataComponentTypes.PROFILE,
                DataComponentTypes.RARITY);
    }
}
