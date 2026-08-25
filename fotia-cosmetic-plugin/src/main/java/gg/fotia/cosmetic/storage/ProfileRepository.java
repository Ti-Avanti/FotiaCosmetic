package gg.fotia.cosmetic.storage;

import java.util.UUID;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public interface ProfileRepository {
    CompletableFuture<Void> initialize();

    CompletableFuture<ProfileData> load(UUID playerId);

    CompletableFuture<Void> save(ProfileData profile);

    CompletableFuture<Set<UUID>> knownPlayerIds();

    CompletableFuture<Void> close();
}
