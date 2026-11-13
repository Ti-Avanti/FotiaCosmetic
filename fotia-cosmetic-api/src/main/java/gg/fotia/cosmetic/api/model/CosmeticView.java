package gg.fotia.cosmetic.api.model;

import java.util.Objects;

public record CosmeticView(
        String id,
        String category,
        CosmeticTarget target,
        int sortOrder,
        boolean obtainable
) {
    public CosmeticView {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(target, "target");
    }
    public CosmeticView(String id, String category, CosmeticTarget target, int sortOrder) {
        this(id, category, target, sortOrder, true);
    }
}
