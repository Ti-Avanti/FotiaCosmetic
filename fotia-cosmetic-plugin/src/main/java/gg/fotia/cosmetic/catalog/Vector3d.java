package gg.fotia.cosmetic.catalog;

public record Vector3d(double x, double y, double z) {
    public Vector3d {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("向量分量必须是有限数值");
        }
    }
}
