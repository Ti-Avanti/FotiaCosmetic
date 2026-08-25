package gg.fotia.cosmetic.render;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.util.PluginKeys;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

public final class ActualItemCodec {
    private final PluginKeys keys;

    public ActualItemCodec(PluginKeys keys) {
        this.keys = keys;
    }

    public ItemStack wrap(
            ItemStack cosmeticItem,
            ItemStack originalItem,
            UUID owner,
            CosmeticSlot slot,
            String cosmeticId
    ) {
        ItemStack wrapped = cosmeticItem.clone();
        wrapped.setAmount(1);
        ItemMeta meta = wrapped.getItemMeta();
        PersistentDataContainer data = meta.getPersistentDataContainer();
        data.set(keys.actualEquipment(), PersistentDataType.BYTE, (byte) 1);
        data.set(keys.actualOwner(), PersistentDataType.STRING, owner.toString());
        data.set(keys.actualSlot(), PersistentDataType.STRING, slot.name().toLowerCase(Locale.ROOT));
        data.set(keys.actualCosmetic(), PersistentDataType.STRING, cosmeticId);
        data.set(keys.actualToken(), PersistentDataType.STRING, UUID.randomUUID().toString());
        if (empty(originalItem)) {
            data.set(keys.actualOriginalEmpty(), PersistentDataType.BYTE, (byte) 1);
            data.remove(keys.actualOriginalItem());
        } else {
            data.set(keys.actualOriginalItem(), PersistentDataType.BYTE_ARRAY, originalItem.serializeAsBytes());
            data.remove(keys.actualOriginalEmpty());
        }
        wrapped.setItemMeta(meta);
        return wrapped;
    }

    public boolean tagged(ItemStack item) {
        if (empty(item) || !item.hasItemMeta()) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer()
                .has(keys.actualEquipment(), PersistentDataType.BYTE);
    }

    public Optional<UUID> owner(ItemStack item) {
        return string(item, keys.actualOwner()).flatMap(value -> {
            try {
                return Optional.of(UUID.fromString(value));
            } catch (IllegalArgumentException exception) {
                return Optional.empty();
            }
        });
    }

    public Optional<CosmeticSlot> slot(ItemStack item) {
        return string(item, keys.actualSlot()).flatMap(value -> {
            try {
                return Optional.of(CosmeticSlot.valueOf(value.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException exception) {
                return Optional.empty();
            }
        });
    }

    public Optional<String> cosmeticId(ItemStack item) {
        return string(item, keys.actualCosmetic());
    }

    public ItemStack original(ItemStack item) {
        if (!tagged(item)) {
            return item == null ? ItemStack.of(Material.AIR) : item.clone();
        }
        PersistentDataContainer data = item.getItemMeta().getPersistentDataContainer();
        if (data.has(keys.actualOriginalEmpty(), PersistentDataType.BYTE)) {
            return ItemStack.of(Material.AIR);
        }
        byte[] bytes = data.get(keys.actualOriginalItem(), PersistentDataType.BYTE_ARRAY);
        if (bytes == null || bytes.length == 0) {
            return ItemStack.of(Material.AIR);
        }
        try {
            return ItemStack.deserializeBytes(bytes);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("实际时装中保存的原物品数据已损坏", exception);
        }
    }

    public boolean matches(ItemStack item, UUID owner, CosmeticSlot slot, String cosmeticId) {
        return tagged(item)
                && owner(item).filter(owner::equals).isPresent()
                && slot(item).filter(slot::equals).isPresent()
                && cosmeticId(item).filter(cosmeticId::equals).isPresent();
    }

    private Optional<String> string(ItemStack item, org.bukkit.NamespacedKey key) {
        if (!tagged(item)) {
            return Optional.empty();
        }
        return Optional.ofNullable(item.getItemMeta().getPersistentDataContainer()
                .get(key, PersistentDataType.STRING));
    }

    private boolean empty(ItemStack item) {
        return item == null || item.getType().isAir();
    }
}
