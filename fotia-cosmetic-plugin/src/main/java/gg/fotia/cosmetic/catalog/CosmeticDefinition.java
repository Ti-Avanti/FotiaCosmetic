package gg.fotia.cosmetic.catalog;

import gg.fotia.cosmetic.api.model.CosmeticTarget;
import gg.fotia.cosmetic.api.model.CosmeticView;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public record CosmeticDefinition(
        String id,
        CosmeticTarget target,
        String category,
        int sortOrder,
        ItemSpec icon,
        ItemSpec visualItem,
        ItemSpec actualItem,
        VisualTransform transform,
        Set<String> compatibleMaterials,
        boolean replaceWeaponMaterial,
        boolean balloonLead,
        Vector3d balloonLeadOffset,
        boolean obtainable,
        String rarity,
        FirstPersonBackpack firstPersonBackpack,
        CosmeticDefinition advanced
) {
    public CosmeticDefinition(String id, CosmeticTarget target, String category, int sortOrder,
                              ItemSpec icon, ItemSpec visualItem, ItemSpec actualItem, VisualTransform transform,
                              Set<String> compatibleMaterials, boolean replaceWeaponMaterial, boolean balloonLead,
                              Vector3d balloonLeadOffset, boolean obtainable, String rarity, FirstPersonBackpack firstPersonBackpack) {
        this(id, target, category, sortOrder, icon, visualItem, actualItem, transform, compatibleMaterials,
                replaceWeaponMaterial, balloonLead, balloonLeadOffset, obtainable, rarity, firstPersonBackpack, null);
    }

    /** 只对目录中的原始条目解析一次。子服暂缺进阶配置时隐藏该外观，避免退回普通版。 */
    public static CosmeticDefinition appearance(CosmeticDefinition base, PlayerCosmeticSnapshot profile) {
        return profile != null && profile.upgradedCosmetics().contains(base.id()) ? base.advanced() : base;
    }

    /** 仅供显示缓存及外置模型映射使用，持久化和命令始终使用原 ID。 */
    public static String appearanceKey(String id, PlayerCosmeticSnapshot profile) {
        return profile != null && profile.upgradedCosmetics().contains(id) ? id + "/advanced" : id;
    }

    CosmeticDefinition withAdvanced(CosmeticDefinition variant) {
        return new CosmeticDefinition(id, target, category, sortOrder, icon, visualItem, actualItem, transform,
                compatibleMaterials, replaceWeaponMaterial, balloonLead, balloonLeadOffset, obtainable,
                rarity, firstPersonBackpack, variant);
    }

    public CosmeticDefinition(String id, CosmeticTarget target, String category, int sortOrder,
                              ItemSpec icon, ItemSpec visualItem, ItemSpec actualItem, VisualTransform transform,
                              Set<String> compatibleMaterials, boolean replaceWeaponMaterial, boolean balloonLead,
                              Vector3d balloonLeadOffset, boolean obtainable, String rarity) {
        this(id, target, category, sortOrder, icon, visualItem, actualItem, transform, compatibleMaterials,
                replaceWeaponMaterial, balloonLead, balloonLeadOffset, obtainable, rarity, null);
    }
    public CosmeticDefinition(String id, CosmeticTarget target, String category, int sortOrder,
                              ItemSpec icon, ItemSpec visualItem, ItemSpec actualItem, VisualTransform transform,
                              Set<String> compatibleMaterials, boolean replaceWeaponMaterial, boolean balloonLead,
                              Vector3d balloonLeadOffset, boolean obtainable) {
        this(id, target, category, sortOrder, icon, visualItem, actualItem, transform, compatibleMaterials,
                replaceWeaponMaterial, balloonLead, balloonLeadOffset, obtainable, "none");
    }

    public CosmeticDefinition {
        rarity = gg.fotia.cosmetic.rarity.RarityCatalog.id(rarity);
        if (id == null || !id.matches("[a-z0-9_.-]+")) {
            throw new IllegalArgumentException("时装 id 只能包含小写字母、数字、点、下划线和连字符");
        }
        Objects.requireNonNull(target, "target");
        if (category == null || category.isBlank()) {
            throw new IllegalArgumentException("category 不能为空");
        }
        Objects.requireNonNull(icon, "icon");
        Objects.requireNonNull(visualItem, "visualItem");
        Objects.requireNonNull(transform, "transform");
        Objects.requireNonNull(balloonLeadOffset, "balloonLeadOffset");
        compatibleMaterials = Set.copyOf(compatibleMaterials);
    }

    public Optional<ItemSpec> actualItemOptional() {
        return Optional.ofNullable(actualItem);
    }

    public CosmeticView view() {
        return new CosmeticView(id, category, target, sortOrder, obtainable);
    }
}
