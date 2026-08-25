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
    Collection<CosmeticView> cosmetics();

    Optional<CosmeticView> cosmetic(String cosmeticId);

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

    RenderMode renderMode(String serverId, String worldName, CosmeticSlot slot);

    RenderMode weaponRenderMode(String serverId, String worldName, WeaponType weaponType);

    void refresh(UUID playerId);
}
