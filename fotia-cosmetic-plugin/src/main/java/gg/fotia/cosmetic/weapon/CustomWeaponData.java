package gg.fotia.cosmetic.weapon;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/** FotiaCustomItems 的公开物品标记；换肤恢复外观时同步当前冷却与充能状态。 */
final class CustomWeaponData {
    private static final String NAMESPACE = "fotiacustomitems";
    private static final NamespacedKey ITEM_ID = new NamespacedKey(NAMESPACE, "item_id");
    private static final NamespacedKey APPEARANCE_LOCKED = new NamespacedKey(NAMESPACE, "appearance_locked");
    private CustomWeaponData() {}

    static String id(ItemStack item) {
        return item == null || !item.hasItemMeta() ? null : item.getPersistentDataContainer().get(ITEM_ID, PersistentDataType.STRING);
    }
    static boolean appearanceLocked(ItemStack item) {
        return item != null && item.hasItemMeta() && item.getPersistentDataContainer().has(APPEARANCE_LOCKED, PersistentDataType.LONG);
    }

    static void preserve(ItemMeta visible, ItemMeta restored) {
        var destination = restored.getPersistentDataContainer();
        for (var key : java.util.Set.copyOf(destination.getKeys())) if (key.getNamespace().equals(NAMESPACE)) destination.remove(key);
        // ItemMeta 是独立副本；只复制自定义武器的完整数据，不引入皮肤载体或 CraftEngine 的外观 id。
        var source = visible.clone().getPersistentDataContainer();
        for (var key : java.util.Set.copyOf(source.getKeys())) if (!key.getNamespace().equals(NAMESPACE)) source.remove(key);
        source.copyTo(destination, true);
    }
}
