package gg.fotia.cosmetic.profile;

import gg.fotia.cosmetic.api.model.*;
import gg.fotia.cosmetic.trim.ArmorTrimCatalog;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public final class TrimMutations {
    record Change(OperationStatus status, ArmorTrimProfile value) {
        static Change fail(OperationStatus status) { return new Change(status, null); }
        static Change success(ArmorTrimProfile value) { return new Change(OperationStatus.SUCCESS, value); }
    }
    private final ProfileMutationService mutations;
    private final Supplier<ArmorTrimCatalog> catalog;

    TrimMutations(ProfileMutationService mutations, Supplier<ArmorTrimCatalog> catalog) {
        this.mutations = mutations;
        this.catalog = catalog;
    }

    public CompletableFuture<CosmeticOperationResult> grant(UUID id, String pattern, long expiry) {
        return mutations.mutateTrim(id, pattern, current -> {
            if (catalog.get().pattern(pattern) == null) return Change.fail(OperationStatus.COSMETIC_NOT_FOUND);
            long now = System.currentTimeMillis();
            if (expiry != 0 && expiry <= now) return Change.fail(OperationStatus.INVALID_REQUEST);
            var next = current.grant(pattern, expiry, now);
            return next == current ? Change.fail(OperationStatus.ALREADY_OWNED) : Change.success(next);
        });
    }

    public CompletableFuture<CosmeticOperationResult> revoke(UUID id, String pattern, boolean onlyExpired) {
        return mutations.mutateTrim(id, pattern, current -> {
            if (!current.patterns().containsKey(pattern) || onlyExpired && current.owns(pattern, System.currentTimeMillis()))
                return Change.fail(OperationStatus.NOT_OWNED);
            return Change.success(current.revoke(pattern));
        });
    }

    public CompletableFuture<CosmeticOperationResult> select(UUID id, CosmeticSlot slot, ArmorTrimProfile.Selection value) {
        return mutations.mutateTrim(id, value == null ? slot.name() : value.pattern(), current -> {
            if (!ArmorTrimProfile.SLOTS.contains(slot)) return Change.fail(OperationStatus.TARGET_MISMATCH);
            if (value != null) {
                if (catalog.get().resolve(value) == null) return Change.fail(OperationStatus.COSMETIC_UNAVAILABLE);
                if (!current.owns(value.pattern(), System.currentTimeMillis())) return Change.fail(OperationStatus.NOT_OWNED);
            }
            var next = current.select(slot, value);
            if (next == current) return Change.fail(value == null ? OperationStatus.NOT_SELECTED : OperationStatus.ALREADY_SELECTED);
            return Change.success(next);
        });
    }
}
