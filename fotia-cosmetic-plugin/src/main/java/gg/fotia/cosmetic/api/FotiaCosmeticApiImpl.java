package gg.fotia.cosmetic.api;

import gg.fotia.cosmetic.api.model.CosmeticOperationResult;
import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.CosmeticView;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.profile.ProfileManager;
import gg.fotia.cosmetic.profile.ProfileMutationService;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class FotiaCosmeticApiImpl implements FotiaCosmeticApi {
    private final Supplier<ContentSnapshot> content;
    private final ProfileManager profiles;
    private final ProfileMutationService mutations;
    private final AtomicReference<Consumer<UUID>> refresher = new AtomicReference<>(ignored -> { });

    public FotiaCosmeticApiImpl(
            Supplier<ContentSnapshot> content,
            ProfileManager profiles,
            ProfileMutationService mutations
    ) {
        this.content = content;
        this.profiles = profiles;
        this.mutations = mutations;
    }

    public void setRefresher(Consumer<UUID> refresher) {
        this.refresher.set(refresher == null ? ignored -> { } : refresher);
    }

    @Override
    public Collection<CosmeticView> cosmetics() {
        return content.get().catalog().views();
    }

    @Override
    public Optional<CosmeticView> cosmetic(String cosmeticId) {
        return content.get().catalog().find(cosmeticId).map(definition -> definition.view());
    }

    @Override
    public Optional<PlayerCosmeticSnapshot> onlineSnapshot(UUID playerId) {
        return profiles.onlineSnapshot(playerId);
    }

    @Override
    public CompletableFuture<PlayerCosmeticSnapshot> loadSnapshot(UUID playerId) {
        return profiles.loadSnapshot(playerId);
    }

    @Override
    public CompletableFuture<CosmeticOperationResult> grant(UUID playerId, String cosmeticId) {
        return mutations.grant(playerId, cosmeticId);
    }

    @Override
    public CompletableFuture<CosmeticOperationResult> grantUntil(
            UUID playerId,
            String cosmeticId,
            Instant expiresAt
    ) {
        return mutations.grantUntil(playerId, cosmeticId, expiresAt);
    }

    @Override
    public CompletableFuture<CosmeticOperationResult> revoke(UUID playerId, String cosmeticId) {
        return mutations.revoke(playerId, cosmeticId);
    }

    @Override
    public CompletableFuture<CosmeticOperationResult> equip(UUID playerId, String cosmeticId) {
        return mutations.equip(playerId, cosmeticId);
    }

    @Override
    public CompletableFuture<CosmeticOperationResult> unequip(UUID playerId, CosmeticSlot slot) {
        return mutations.unequip(playerId, slot);
    }

    @Override
    public CompletableFuture<CosmeticOperationResult> selectWeaponSkin(
            UUID playerId,
            WeaponType weaponType,
            String cosmeticId
    ) {
        return mutations.selectWeaponSkin(playerId, weaponType, cosmeticId);
    }

    @Override
    public CompletableFuture<CosmeticOperationResult> clearWeaponSkin(UUID playerId, WeaponType weaponType) {
        return mutations.clearWeaponSkin(playerId, weaponType);
    }

    @Override
    public RenderMode renderMode(String serverId, String worldName, CosmeticSlot slot) {
        return content.get().displayPolicy().mode(serverId, worldName, slot);
    }

    @Override
    public RenderMode weaponRenderMode(String serverId, String worldName, WeaponType weaponType) {
        return content.get().displayPolicy().weaponMode(serverId, worldName, weaponType);
    }

    @Override
    public void refresh(UUID playerId) {
        refresher.get().accept(playerId);
    }
}
