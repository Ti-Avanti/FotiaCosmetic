package gg.fotia.cosmetic.weapon;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.WeaponTarget;
import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Optional;
import java.util.Arrays;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.stream.Collectors;
import java.util.regex.Pattern;

public final class WeaponResolver {
    private final BiPredicate<Player, String> ordinaryCustomItem;

    public WeaponResolver(BiPredicate<Player, String> ordinaryCustomItem) {
        this.ordinaryCustomItem = ordinaryCustomItem;
    }

    public Optional<ResolvedWeapon> selected(
            Player player,
            PlayerCosmeticSnapshot profile,
            ContentSnapshot content,
            ItemStack originalItem
    ) {
        if (originalItem == null || originalItem.getType().isAir()) {
            return Optional.empty();
        }
        // 实体武器交付后连普通皮肤也固定下来，拾取者的预选不能重涂别人的武器。
        if (CustomWeaponData.appearanceLocked(originalItem)) return Optional.empty();
        var catalog = content.catalog();
        String itemId = CustomWeaponData.id(originalItem);
        if (catalog.hasWeaponItem(itemId)) {
            for (WeaponType type : WeaponType.values()) {
                WeaponTarget target = new WeaponTarget(type, itemId);
                var definition = catalog.find(profile.weaponSkin(target)).map(d -> CosmeticDefinition.appearance(d, profile));
                if (definition.isPresent() && definition.get().target().equals(target) && matches(definition.get(), originalItem.getType()))
                    return Optional.of(new ResolvedWeapon(type, definition.get()));
            }
            // 已配置专属皮肤的传奇武器不使用普通材质分类的皮肤选择。
            return Optional.empty();
        }
        if (profile.selectedWeaponSkins().isEmpty() || !allowsOrdinarySkin(player, content, itemId)) {
            return Optional.empty();
        }
        for (WeaponType weaponType : WeaponType.values()) {
            String cosmeticId = profile.selectedWeaponSkins().get(weaponType);
            Optional<CosmeticDefinition> definition = catalog.find(cosmeticId).map(d -> CosmeticDefinition.appearance(d, profile));
            if (definition.isEmpty()
                    || !(definition.get().target() instanceof WeaponTarget target)
                    || target.itemScoped()
                    || target.weaponType() != weaponType
                    || allowedMaterials(player, content, weaponType)
                            .filter(materials -> !materials.contains(originalItem.getType())).isPresent()
                    || !matches(definition.get(), originalItem.getType())) {
                continue;
            }
            return Optional.of(new ResolvedWeapon(weaponType, definition.get()));
        }
        return Optional.empty();
    }

    boolean matchesBoundTarget(Player player, ContentSnapshot content, WeaponTarget target, ItemStack item) {
        String itemId = CustomWeaponData.id(item);
        if (target.itemScoped()) return target.itemId().equals(itemId);
        return !CustomWeaponData.appearanceLocked(item) && !content.catalog().hasWeaponItem(itemId)
                && allowsOrdinarySkin(player, content, itemId);
    }

    private boolean allowsOrdinarySkin(Player player, ContentSnapshot content, String itemId) {
        return itemId == null || (!content.legendaryMenu().weapons().containsKey(itemId)
                && ordinaryCustomItem.test(player, itemId));
    }

    Optional<Set<Material>> allowedMaterials(Player player, ContentSnapshot content, WeaponType type) {
        return content.displayPolicy().weaponMaterials(content.settings().serverId(), player.getWorld().getName(), type);
    }

    public boolean matches(CosmeticDefinition definition, Material material) {
        String materialName = material.name();
        for (String matcher : definition.compatibleMaterials()) {
            if (matcher.startsWith("#")) {
                if (matchesTag(matcher.substring(1), material)) {
                    return true;
                }
            } else if (matcher.contains("*")) {
                String regex = Arrays.stream(matcher.split("\\*", -1))
                        .map(Pattern::quote)
                        .collect(Collectors.joining(".*"));
                if (materialName.matches(regex)) {
                    return true;
                }
            } else if (matcher.equalsIgnoreCase(materialName)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesTag(String rawKey, Material material) {
        NamespacedKey key = NamespacedKey.fromString(rawKey);
        if (key == null) {
            return false;
        }
        Tag<Material> tag = Bukkit.getTag(Tag.REGISTRY_ITEMS, key, Material.class);
        return tag != null && tag.isTagged(material);
    }

    public record ResolvedWeapon(WeaponType weaponType, CosmeticDefinition definition) {
    }
}
