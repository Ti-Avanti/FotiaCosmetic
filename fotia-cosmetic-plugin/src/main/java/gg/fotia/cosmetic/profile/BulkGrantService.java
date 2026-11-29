package gg.fotia.cosmetic.profile;

import gg.fotia.cosmetic.api.model.CosmeticOperationResult;
import gg.fotia.cosmetic.api.model.OperationStatus;

import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

public final class BulkGrantService {
    private static final int MAX_CONCURRENCY = 4;

    private final ProfileManager profiles;
    private final ProfileMutationService mutations;

    public BulkGrantService(ProfileManager profiles, ProfileMutationService mutations) {
        this.profiles = profiles;
        this.mutations = mutations;
    }

    public CompletableFuture<Result> grant(
            Collection<UUID> seedPlayers,
            String cosmeticId,
            Instant expiresAt
    ) {
        return grant(seedPlayers, cosmeticId, expiresAt, false);
    }

    public CompletableFuture<Result> grant(Collection<UUID> seedPlayers, String cosmeticId, Instant expiresAt, boolean trim) {
        return profiles.knownPlayerIds().thenCompose(storedPlayers -> {
            Set<UUID> players = new HashSet<>(seedPlayers);
            players.addAll(storedPlayers);
            List<UUID> playerIds = List.copyOf(players);
            List<Outcome> outcomes = Collections.synchronizedList(new java.util.ArrayList<>());
            AtomicInteger cursor = new AtomicInteger();
            int workers = Math.min(MAX_CONCURRENCY, playerIds.size());
            CompletableFuture<?>[] operations = new CompletableFuture<?>[workers];
            for (int index = 0; index < workers; index++) {
                operations[index] = runWorker(playerIds, cursor, cosmeticId, expiresAt, trim, outcomes);
            }
            return CompletableFuture.allOf(operations)
                    .thenApply(ignored -> summarize(playerIds.size(), outcomes));
        });
    }

    private CompletableFuture<Void> runWorker(
            List<UUID> playerIds,
            AtomicInteger cursor,
            String cosmeticId,
            Instant expiresAt,
            boolean trim, List<Outcome> outcomes
    ) {
        int index = cursor.getAndIncrement();
        if (index >= playerIds.size()) {
            return CompletableFuture.completedFuture(null);
        }
        var player = playerIds.get(index);
        return (trim ? mutations.trims().grant(player, cosmeticId, expiresAt == null ? 0L : expiresAt.toEpochMilli()) : grantOne(player, cosmeticId, expiresAt))
                .handle(Outcome::new)
                .thenCompose(outcome -> {
                    outcomes.add(outcome);
                    return runWorker(playerIds, cursor, cosmeticId, expiresAt, trim, outcomes);
                });
    }

    private CompletableFuture<CosmeticOperationResult> grantOne(
            UUID playerId,
            String cosmeticId,
            Instant expiresAt
    ) {
        return expiresAt == null
                ? mutations.grant(playerId, cosmeticId)
                : mutations.grantUntil(playerId, cosmeticId, expiresAt);
    }

    private Result summarize(int total, List<Outcome> outcomes) {
        int updated = 0;
        int unchanged = 0;
        int failed = 0;
        for (Outcome outcome : outcomes) {
            if (outcome.throwable() != null || outcome.result() == null) {
                failed++;
            } else if (outcome.result().successful()) {
                updated++;
            } else if (outcome.result().status() == OperationStatus.ALREADY_OWNED) {
                unchanged++;
            } else {
                failed++;
            }
        }
        return new Result(total, updated, unchanged, failed);
    }

    public record Result(int total, int updated, int unchanged, int failed) {
    }

    private record Outcome(CosmeticOperationResult result, Throwable throwable) {
    }
}
