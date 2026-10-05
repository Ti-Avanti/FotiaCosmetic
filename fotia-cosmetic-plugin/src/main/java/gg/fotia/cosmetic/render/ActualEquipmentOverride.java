package gg.fotia.cosmetic.render;

import org.bukkit.inventory.ItemStack;

/** 仅供本次渲染使用的真实装备覆盖，不写入时装所有权。 */
record ActualEquipmentOverride(String id, ItemStack item, boolean movable) {
    ActualEquipmentOverride(String id, ItemStack item) { this(id, item, false); }
}
