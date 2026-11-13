package gg.fotia.cosmetic.integration;

import gg.fotia.basictool.common.reward.*;
import gg.fotia.cosmetic.api.FotiaCosmeticApi;
import gg.fotia.cosmetic.profile.ProfileManager;
import java.util.concurrent.*;

public final class LevelRewards implements RewardProvider {
    private final FotiaCosmeticApi api; private final ProfileManager profiles;
    private LevelRewards(FotiaCosmeticApi api, ProfileManager profiles) { this.api = api; this.profiles = profiles; }
    public static AutoCloseable register(FotiaCosmeticApi api, ProfileManager profiles) {
        var reward = RewardProviders.register(RewardAction.Type.COSMETIC, new LevelRewards(api, profiles));
        var ownership = OwnershipProviders.register("cosmetic", (player, check) -> {
            if (!check.contexts().isEmpty() || api.cosmetic(check.value()).isEmpty() || !profiles.ready()) return CompletableFuture.completedFuture(OwnershipResult.UNAVAILABLE);
            return profiles.loadOwnershipSnapshot(player).thenApply(snapshot -> {
                if (!snapshot.ownedCosmetics().contains(check.value())) return OwnershipResult.ABSENT;
                return snapshot.expiresAt(check.value()).map(expiry -> OwnershipResult.until(expiry.toEpochMilli())).orElse(OwnershipResult.PERMANENT);
            });
        });
        return () -> { try { ownership.close(); } finally { reward.close(); } };
    }
    public boolean idempotent() { return true; }
    public CompletionStage<Result> deliver(RewardDelivery reward) {
        if (!reward.revoke() && api.cosmetic(reward.action().value()).filter(gg.fotia.cosmetic.api.model.CosmeticView::obtainable).isEmpty())
            return CompletableFuture.completedFuture(Result.INVALID);
        return profiles.applyLevelReward(reward.player(), "basictool:" + reward.source(), reward.action().value(), reward.expiresAt(), reward.version(), reward.revoke()).thenApply(v -> Result.SUCCESS);
    }
}
