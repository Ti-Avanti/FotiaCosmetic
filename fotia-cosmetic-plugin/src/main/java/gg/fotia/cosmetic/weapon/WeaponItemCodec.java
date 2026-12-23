package gg.fotia.cosmetic.weapon;

import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.util.PluginKeys;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.Repairable;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class WeaponItemCodec {
    private static final byte CURRENT_CARRIER_VERSION = 1;
    private static final byte DORMANT = 0;
    private static final byte ACTIVE = 1;
    private static final byte MATERIAL_HIDDEN = 2;
    private final PluginKeys keys;

    public WeaponItemCodec(PluginKeys keys) {
        this.keys = keys;
    }

    public boolean tagged(ItemStack item) {
        if (empty(item) || !item.hasItemMeta()) {
            return false;
        }
        var data = item.getPersistentDataContainer();
        return data.has(keys.weaponSkin(), PersistentDataType.STRING)
                && data.has(keys.weaponType(), PersistentDataType.STRING)
                && data.has(keys.weaponOriginalItem(), PersistentDataType.BYTE_ARRAY);
    }

    public boolean active(ItemStack item) {
        if (!tagged(item)) {
            return false;
        }
        return state(item) == ACTIVE;
    }

    private byte state(ItemStack item) {
        return item.getPersistentDataContainer()
                .getOrDefault(keys.weaponActive(), PersistentDataType.BYTE, DORMANT);
    }

    boolean hiddenByMaterial(ItemStack tagged) {
        return state(tagged) == MATERIAL_HIDDEN;
    }

    ItemStack withOriginalMaterial(ItemStack item) {
        if (item.getPersistentDataContainer().has(keys.weaponOriginalMaterial(), PersistentDataType.STRING)) return item;
        // 旧载体只在首次遇到材质规则时解码原物品，之后刷新不再解码。
        String material = original(item).getType().name();
        ItemStack upgraded = item.clone();
        upgraded.editMeta(meta -> meta.getPersistentDataContainer().set(keys.weaponOriginalMaterial(), PersistentDataType.STRING, material));
        return upgraded;
    }

    Material originalMaterial(ItemStack tagged) {
        return Material.getMaterial(tagged.getPersistentDataContainer().get(keys.weaponOriginalMaterial(), PersistentDataType.STRING));
    }

    public boolean currentCarrier(ItemStack item) {
        if (!active(item)) {
            return false;
        }
        Byte version = item.getPersistentDataContainer()
                .get(keys.weaponCarrierVersion(), PersistentDataType.BYTE);
        return version != null && version == CURRENT_CARRIER_VERSION;
    }

    public Optional<String> skinId(ItemStack item) {
        if (!tagged(item)) {
            return Optional.empty();
        }
        return Optional.ofNullable(item.getPersistentDataContainer()
                .get(keys.weaponSkin(), PersistentDataType.STRING));
    }

    public Optional<WeaponType> weaponType(ItemStack item) {
        if (!tagged(item)) {
            return Optional.empty();
        }
        String raw = item.getPersistentDataContainer()
                .get(keys.weaponType(), PersistentDataType.STRING);
        if (raw == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(WeaponType.valueOf(raw.toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    public ItemStack original(ItemStack item) {
        if (!tagged(item)) {
            return item.clone();
        }
        byte[] bytes = item.getPersistentDataContainer()
                .get(keys.weaponOriginalItem(), PersistentDataType.BYTE_ARRAY);
        if (bytes == null || bytes.length == 0) {
            throw new IllegalStateException("武器皮肤缺少原物品数据");
        }
        try {
            return preserveRuntimeState(item, ItemStack.deserializeBytes(bytes));
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("武器皮肤中的原物品数据已损坏", exception);
        }
    }

    ItemStack preserveRuntimeState(ItemStack visible, ItemStack original) {
        original.setAmount(visible.getAmount());
        ItemMeta visibleMeta = visible.getItemMeta();
        ItemMeta originalMeta = original.getItemMeta();
        CustomWeaponData.preserve(visibleMeta, originalMeta);
        if (visibleMeta instanceof Damageable visibleDamage
                && originalMeta instanceof Damageable originalDamage) {
            originalDamage.setDamage(visibleDamage.getDamage());
        }
        if (visibleMeta instanceof Repairable visibleRepair
                && originalMeta instanceof Repairable originalRepair) {
            originalRepair.setRepairCost(visibleRepair.getRepairCost());
        }
        originalMeta.setUnbreakable(visibleMeta.isUnbreakable());
        original.setItemMeta(originalMeta);

        Set<Enchantment> originalEnchantments = Set.copyOf(original.getEnchantments().keySet());
        originalEnchantments.forEach(original::removeEnchantment);
        for (Map.Entry<Enchantment, Integer> enchantment : visible.getEnchantments().entrySet()) {
            original.addUnsafeEnchantment(enchantment.getKey(), enchantment.getValue());
        }
        return original;
    }

    public ItemStack active(
            ItemStack appearance,
            ItemStack pristineOriginal,
            String skinId,
            WeaponType weaponType
    ) {
        return tag(appearance, pristineOriginal, skinId, weaponType, ACTIVE);
    }

    public ItemStack dormant(ItemStack item) {
        return hide(item, DORMANT);
    }

    String skinOwner(ItemStack item) {
        return item.getPersistentDataContainer().get(keys.weaponSkinOwner(), PersistentDataType.STRING);
    }

    boolean advanced(ItemStack item) {
        return item.getPersistentDataContainer().has(keys.weaponAdvanced(), PersistentDataType.BYTE);
    }

    ItemStack bind(ItemStack item, String owner, boolean upgraded) {
        if (owner == null && !upgraded) return item;
        item.editMeta(meta -> {
            var tags = meta.getPersistentDataContainer();
            if (owner != null) tags.set(keys.weaponSkinOwner(), PersistentDataType.STRING, owner);
            if (upgraded) tags.set(keys.weaponAdvanced(), PersistentDataType.BYTE, (byte) 1);
        });
        return item;
    }

    ItemStack hideByMaterial(ItemStack item) {
        return hide(item, MATERIAL_HIDDEN);
    }

    private ItemStack hide(ItemStack item, byte state) {
        if (!active(item)) return item;
        ItemStack original = original(item);
        return bind(tag(
                original,
                original,
                skinId(item).orElseThrow(),
                weaponType(item).orElseThrow(),
                state
        ), skinOwner(item), advanced(item));
    }

    private ItemStack tag(
            ItemStack visible,
            ItemStack pristineOriginal,
            String skinId,
            WeaponType weaponType,
            byte state
    ) {
        ItemStack tagged = visible.clone();
        ItemMeta meta = tagged.getItemMeta();
        PersistentDataContainer data = meta.getPersistentDataContainer();
        data.set(keys.weaponSkin(), PersistentDataType.STRING, skinId);
        data.set(keys.weaponType(), PersistentDataType.STRING, weaponType.name().toLowerCase(Locale.ROOT));
        data.set(keys.weaponOriginalItem(), PersistentDataType.BYTE_ARRAY, pristineOriginal.serializeAsBytes());
        data.set(keys.weaponOriginalMaterial(), PersistentDataType.STRING, pristineOriginal.getType().name());
        data.set(keys.weaponActive(), PersistentDataType.BYTE, state);
        if (state == ACTIVE) {
            data.set(keys.weaponCarrierVersion(), PersistentDataType.BYTE, CURRENT_CARRIER_VERSION);
        } else {
            data.remove(keys.weaponCarrierVersion());
        }
        tagged.setItemMeta(meta);
        return tagged;
    }

    private boolean empty(ItemStack item) {
        return item == null || item.getType().isAir();
    }
}
