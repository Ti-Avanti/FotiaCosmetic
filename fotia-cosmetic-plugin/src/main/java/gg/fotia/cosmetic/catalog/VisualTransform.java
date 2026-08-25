package gg.fotia.cosmetic.catalog;

import java.util.Objects;

public record VisualTransform(Vector3d offset) {
    public static final VisualTransform IDENTITY = new VisualTransform(
            new Vector3d(0.0D, 0.0D, 0.0D)
    );

    public VisualTransform {
        Objects.requireNonNull(offset, "offset");
    }
}
