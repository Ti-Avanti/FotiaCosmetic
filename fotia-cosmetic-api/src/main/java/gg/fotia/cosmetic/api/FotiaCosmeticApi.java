package gg.fotia.cosmetic.api;

import gg.fotia.cosmetic.api.model.CosmeticOperationResult;
import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.CosmeticView;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.api.model.WeaponType;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public interface FotiaCosmeticApi {
    /** 主线程注册菜单提供器；关闭句柄时撤销分类及其变更监听。 */
    AutoCloseable registerMenuProvider(org.bukkit.plugin.Plugin owner, gg.fotia.cosmetic.api.menu.ExternalMenuProvider provider);

    /** 主线程定位统一菜单的外部分类；未接入时返回 false，权限拒绝时不会回退绕过。 */
    boolean openExternalMenu(org.bukkit.entity.Player player, String providerId, String category);

    /** 主线程打开统一菜单的传奇分类；itemId 为空时使用首个分类。 */
    void openLegendaryMenu(org.bukkit.entity.Player player, String itemId);

    /** 主线程注册可选增强，不影响未安装提供器时的分类和皮肤预选。 */
    AutoCloseable registerLegendaryWeaponProvider(org.bukkit.plugin.Plugin owner, LegendaryWeaponProvider provider);
    /** 创建可自由移动的真实头部装备，仅复制物品，不修改玩家选择或背包；必须在主线程调用。 */
    java.util.Optional<org.bukkit.inventory.ItemStack> createHeadItem(org.bukkit.entity.Player owner, org.bukkit.inventory.ItemStack base, String cosmeticId, boolean followSelection);
    /** 向可移动头盔应用调用方提供的完整外观，保留原始装备，供临时皇冠等外观回退。 */
    org.bukkit.inventory.ItemStack applyHeadAppearance(org.bukkit.inventory.ItemStack base, org.bukkit.inventory.ItemStack appearance, String appearanceKey);
    /** 主线程读取有效的降落伞预选。仅生成展示物品，未选择、过期或隐藏时由玩法使用默认伞。 */
    default Optional<org.bukkit.inventory.ItemStack> createParachuteItem(org.bukkit.entity.Player owner) {
        return Optional.empty();
    }

    Collection<CosmeticView> cosmetics();

    Optional<CosmeticView> cosmetic(String cosmeticId);

    /** 在主线程按玩家语言生成菜单图标，不授予或装备时装。 */
    Optional<org.bukkit.inventory.ItemStack> createIcon(String cosmeticId, org.bukkit.entity.Player viewer);

    /** 主线程：为新获得的武器应用预选的实际皮肤，已有实际皮肤保持绑定。 */
    org.bukkit.inventory.ItemStack applyWeaponSkin(org.bukkit.entity.Player owner, org.bukkit.inventory.ItemStack original);

    Optional<PlayerCosmeticSnapshot> onlineSnapshot(UUID playerId);

    CompletableFuture<PlayerCosmeticSnapshot> loadSnapshot(UUID playerId);

    CompletableFuture<CosmeticOperationResult> grant(UUID playerId, String cosmeticId);

    CompletableFuture<CosmeticOperationResult> grantUntil(
            UUID playerId,
            String cosmeticId,
            Instant expiresAt
    );

    CompletableFuture<CosmeticOperationResult> revoke(UUID playerId, String cosmeticId);

    CompletableFuture<CosmeticOperationResult> equip(UUID playerId, String cosmeticId);

    CompletableFuture<CosmeticOperationResult> unequip(UUID playerId, CosmeticSlot slot);

    CompletableFuture<CosmeticOperationResult> selectWeaponSkin(
            UUID playerId,
            WeaponType weaponType,
            String cosmeticId
    );

    CompletableFuture<CosmeticOperationResult> clearWeaponSkin(UUID playerId, WeaponType weaponType);

    CompletableFuture<CosmeticOperationResult> clearWeaponSelection(UUID playerId, gg.fotia.cosmetic.api.model.WeaponTarget target);

    RenderMode renderMode(String serverId, String worldName, CosmeticSlot slot);

    RenderMode weaponRenderMode(String serverId, String worldName, WeaponType weaponType);

    void refresh(UUID playerId);
}
