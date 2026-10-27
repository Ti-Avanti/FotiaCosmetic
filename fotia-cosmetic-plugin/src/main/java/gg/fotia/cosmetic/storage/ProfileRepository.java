package gg.fotia.cosmetic.storage;

import java.util.UUID;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public interface ProfileRepository {
    default CompletableFuture<Void> applyLevelReward(UUID player, String source, String resource, long expires, long version, boolean revoke) { return CompletableFuture.failedFuture(new UnsupportedOperationException()); }
    default CompletableFuture<java.util.Map<String, Long>> levelRewards(UUID player) { return CompletableFuture.completedFuture(java.util.Map.of()); }

    CompletableFuture<Void> initialize();

    CompletableFuture<ProfileData> load(UUID playerId);

    CompletableFuture<Void> save(ProfileData profile);

    CompletableFuture<Set<UUID>> knownPlayerIds();

    CompletableFuture<Void> close();
}
