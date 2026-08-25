package gg.fotia.cosmetic.weapon;

import gg.fotia.cosmetic.util.PluginKeys;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

public final class VirtualProjectileCodec {
    private final PluginKeys keys;

    public VirtualProjectileCodec(PluginKeys keys) {
        this.keys = keys;
    }

    public ItemStack visual(ItemStack appearance, ItemStack original) {
        ItemStack result = appearance.clone();
        result.setAmount(1);
        ItemMeta meta = result.getItemMeta();
        PersistentDataContainer data = meta.getPersistentDataContainer();
        data.set(keys.virtualProjectile(), PersistentDataType.BYTE, (byte) 1);
        data.set(keys.virtualProjectileOriginal(), PersistentDataType.BYTE_ARRAY, original.serializeAsBytes());
        result.setItemMeta(meta);
        return result;
    }

    public boolean tagged(ItemStack item) {
        return item != null
                && !item.getType().isAir()
                && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer()
                .has(keys.virtualProjectile(), PersistentDataType.BYTE);
    }

    public ItemStack original(ItemStack item) {
        if (!tagged(item)) {
            return item.clone();
        }
        byte[] bytes = item.getItemMeta().getPersistentDataContainer()
                .get(keys.virtualProjectileOriginal(), PersistentDataType.BYTE_ARRAY);
        if (bytes == null || bytes.length == 0) {
            throw new IllegalStateException("虚拟投射物缺少原物品数据");
        }
        return ItemStack.deserializeBytes(bytes);
    }
}
