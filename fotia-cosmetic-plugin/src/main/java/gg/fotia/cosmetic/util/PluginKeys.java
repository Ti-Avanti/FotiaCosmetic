package gg.fotia.cosmetic.util;

import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

import java.util.Objects;

public record PluginKeys(
        NamespacedKey actualEquipment,
        NamespacedKey actualOwner,
        NamespacedKey actualSlot,
        NamespacedKey actualCosmetic,
        NamespacedKey actualOriginalItem,
        NamespacedKey actualOriginalEmpty,
        NamespacedKey actualToken,
        NamespacedKey weaponSkin,
        NamespacedKey weaponType,
        NamespacedKey weaponOriginalItem,
        NamespacedKey weaponOriginalMaterial,
        NamespacedKey weaponActive,
        NamespacedKey weaponCarrierVersion,
        NamespacedKey weaponSkinOwner,
        NamespacedKey weaponAdvanced,
        NamespacedKey virtualProjectile,
        NamespacedKey virtualProjectileOriginal,
        NamespacedKey accessoryOwner,
        NamespacedKey accessorySlot
) {
    public static PluginKeys create(Plugin plugin) {
        Objects.requireNonNull(plugin, "plugin");
        return new PluginKeys(
                new NamespacedKey(plugin, "actual_equipment"),
                new NamespacedKey(plugin, "actual_owner"),
                new NamespacedKey(plugin, "actual_slot"),
                new NamespacedKey(plugin, "actual_cosmetic"),
                new NamespacedKey(plugin, "actual_original_item"),
                new NamespacedKey(plugin, "actual_original_empty"),
                new NamespacedKey(plugin, "actual_token"),
                new NamespacedKey(plugin, "weapon_skin"),
                new NamespacedKey(plugin, "weapon_type"),
                new NamespacedKey(plugin, "weapon_original_item"),
                new NamespacedKey(plugin, "weapon_original_material"),
                new NamespacedKey(plugin, "weapon_active"),
                new NamespacedKey(plugin, "weapon_carrier_version"),
                new NamespacedKey(plugin, "weapon_skin_owner"),
                new NamespacedKey(plugin, "weapon_advanced"),
                new NamespacedKey(plugin, "virtual_projectile"),
                new NamespacedKey(plugin, "virtual_projectile_original"),
                new NamespacedKey(plugin, "accessory_owner"),
                new NamespacedKey(plugin, "accessory_slot")
        );
    }
}
