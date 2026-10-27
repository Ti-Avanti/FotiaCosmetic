package gg.fotia.cosmetic.integration.model;

import java.util.UUID;

/** 无 FotiaModel 依赖的生命周期边界，保持可选安装。 */
public interface ModelCosmetics extends AutoCloseable {
    void refresh(UUID player);
    void reload();
    @Override void close();
}
