package gg.fotia.cosmetic.catalog;

import gg.fotia.cosmetic.api.model.CosmeticTarget;
import gg.fotia.cosmetic.api.model.CosmeticView;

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
        FirstPersonBackpack firstPersonBackpack
) {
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
