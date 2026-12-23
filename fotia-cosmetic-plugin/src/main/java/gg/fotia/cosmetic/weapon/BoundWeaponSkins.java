package gg.fotia.cosmetic.weapon;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.api.model.WeaponTarget;
import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Optional;

/** 校验物品上已经绑定的实际皮肤；本地材质限制只暂停显示，不改变归属。 */
final class BoundWeaponSkins {
    private final WeaponItemCodec codec;
    private final WeaponResolver resolver;
    private final WeaponAppearanceApplier appearances;

    BoundWeaponSkins(WeaponItemCodec codec, WeaponResolver resolver, WeaponAppearanceApplier appearances) {
        this.codec = codec;
        this.resolver = resolver;
        this.appearances = appearances;
    }

    ItemStack reconcile(Player player, Optional<PlayerCosmeticSnapshot> profile, ContentSnapshot content,
                        ItemStack item, boolean pickup) {
        if (!codec.tagged(item)) return item;
        WeaponType type = codec.weaponType(item).orElse(null);
        String skin = codec.skinId(item).orElse(null);
        if (skin == null || type == null) return codec.original(item);
        CosmeticDefinition definition = content.catalog().find(skin).orElse(null);
        if (definition == null) {
            // 其他子服交付并锁定的传奇皮肤，即使本服没有该皮肤定义，也要保留。
            if (CustomWeaponData.appearanceLocked(item) && codec.currentCarrier(item)) return item;
            return codec.original(item);
        }
        if (!(definition.target() instanceof WeaponTarget target) || target.weaponType() != type
                || !resolver.matchesBoundTarget(player, content, target, item)) return codec.original(item);
        if (!target.itemScoped()) {
            var allowed = resolver.allowedMaterials(player, content, type);
            if (allowed.isPresent()) {
                item = codec.withOriginalMaterial(item);
                if (!allowed.get().contains(codec.originalMaterial(item))) return codec.hideByMaterial(item);
            }
        }

        RenderMode mode = content.displayPolicy().weaponMode(content.settings().serverId(), player.getWorld().getName(), target);
        // 已交付的皮肤随物品保留。只允许原持有者的进阶更新外观，不能套用拾取者的进阶状态。
        boolean wasAdvanced = codec.advanced(item);
        String owner = codec.skinOwner(item);
        boolean upgrade = !wasAdvanced && definition.advanced() != null && profile.isPresent()
                && profile.get().upgradedCosmetics().contains(skin) && profile.get().ownedCosmetics().contains(skin)
                && (owner == null ? !pickup && !CustomWeaponData.appearanceLocked(item) && skin.equals(profile.get().weaponSkin(target))
                        : owner.equals(profile.get().playerId().toString()));
        if (wasAdvanced || upgrade) {
            if (definition.advanced() == null) return item;
            definition = definition.advanced();
            if (upgrade && mode == RenderMode.ACTUAL)
                return activate(player, content, item, definition, type, true, profile.get().playerId().toString());
        }
        if (mode == RenderMode.ACTUAL && codec.currentCarrier(item)) return item;
        if (target.itemScoped() && CustomWeaponData.appearanceLocked(item)) {
            return activate(player, content, item, definition, type, wasAdvanced, owner);
        }
        if (codec.hiddenByMaterial(item)) {
            return mode == RenderMode.ACTUAL ? activate(player, content, item, definition, type, wasAdvanced, owner) : item;
        }
        if (profile.isEmpty() || !skin.equals(profile.get().weaponSkin(target))) return codec.original(item);
        if (pickup) {
            return mode == RenderMode.ACTUAL && profile.get().ownedCosmetics().contains(skin) ? item : codec.original(item);
        }
        if (mode != RenderMode.ACTUAL) return codec.dormant(item);
        return activate(player, content, item, definition, type, wasAdvanced, owner);
    }

    private ItemStack activate(Player player, ContentSnapshot content, ItemStack item,
                               CosmeticDefinition definition, WeaponType type, boolean advanced, String owner) {
        var template = content.itemFactory().build(definition.visualItem(), player);
        if (template.isEmpty()) return item;
        ItemStack original = codec.original(item);
        ItemStack appearance = appearances.apply(original, template.get(), definition);
        ItemStack carrier = content.itemFactory().prepareServerCarrier(definition.visualItem(), appearance);
        ItemStack activated = codec.active(carrier, original, definition.id(), type);
        return owner == null && !advanced ? activated : codec.bind(activated, owner, advanced);
    }
}
