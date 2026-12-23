package gg.fotia.cosmetic.profile;

import gg.fotia.cosmetic.api.event.CosmeticOwnershipChangeEvent;
import gg.fotia.cosmetic.api.event.CosmeticOwnershipChangedEvent;
import gg.fotia.cosmetic.api.event.CosmeticSelectionChangeEvent;
import gg.fotia.cosmetic.api.event.CosmeticSelectionChangedEvent;
import gg.fotia.cosmetic.api.event.OwnershipAction;
import gg.fotia.cosmetic.api.event.SelectionAction;
import gg.fotia.cosmetic.api.model.CosmeticOperationResult;
import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.CosmeticTarget;
import gg.fotia.cosmetic.api.model.CosmeticView;
import gg.fotia.cosmetic.api.model.OperationStatus;
import gg.fotia.cosmetic.api.model.SlotTarget;
import gg.fotia.cosmetic.api.model.WeaponTarget;
import gg.fotia.cosmetic.api.model.WeaponType;
import gg.fotia.cosmetic.catalog.CosmeticCatalog;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.storage.ProfileData;
import gg.fotia.cosmetic.util.MainThreadExecutor;
import gg.fotia.cosmetic.util.SerialOperationQueue;
import gg.fotia.cosmetic.upgrade.UpgradePlan;
import org.bukkit.Bukkit;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;

public final class ProfileMutationService {
    private final ProfileManager profiles;
    private final TrimMutations trims;
    public TrimMutations trims() { return trims; }
    private final MainThreadExecutor mainThread;
    private final Supplier<CosmeticCatalog> catalogs;
    private final SerialOperationQueue<UUID> queue = new SerialOperationQueue<>();

    public ProfileMutationService(
            ProfileManager profiles,
            MainThreadExecutor mainThread,
            Supplier<CosmeticCatalog> catalogs
    ) {
        this(profiles, mainThread, catalogs, () -> gg.fotia.cosmetic.trim.ArmorTrimCatalog.DISABLED);
    }

    public ProfileMutationService(ProfileManager profiles, MainThreadExecutor mainThread, Supplier<CosmeticCatalog> catalogs,
                                  Supplier<gg.fotia.cosmetic.trim.ArmorTrimCatalog> trimCatalog) {
        trims = new TrimMutations(this, trimCatalog);
        this.profiles = profiles;
        this.mainThread = mainThread;
        this.catalogs = catalogs;
    }

    public CompletableFuture<CosmeticOperationResult> grant(UUID playerId, String cosmeticId) {
        return grant(playerId, cosmeticId, 0L);
    }

    public CompletableFuture<CosmeticOperationResult> grantUntil(
            UUID playerId,
            String cosmeticId,
            Instant expiresAt
    ) {
        if (expiresAt == null || !expiresAt.isAfter(Instant.now())) {
            return result(OperationStatus.INVALID_REQUEST, normalizeId(cosmeticId));
        }
        return grant(playerId, cosmeticId, expiresAt.toEpochMilli());
    }

    private CompletableFuture<CosmeticOperationResult> grant(
            UUID playerId,
            String cosmeticId,
            long expiresAt
    ) {
        String normalizedId = normalizeId(cosmeticId);
        Optional<CosmeticDefinition> definition = catalogs.get().find(normalizedId);
        if (definition.isEmpty()) {
            return result(OperationStatus.COSMETIC_NOT_FOUND, normalizedId);
        }
        if (!definition.get().obtainable()) return result(OperationStatus.COSMETIC_UNAVAILABLE, normalizedId);
        return mutate(playerId, handle -> grantTo(handle, normalizedId, expiresAt));
    }

    private MutationDecision grantTo(ProfileHandle handle, String normalizedId, long expiresAt) {
        UUID playerId = handle.profile().playerId();
        Instant expiration = expiration(expiresAt);
        // 离线资料加载期间可能重载目录，写入前重新检查当前上架状态。
        var current = catalogs.get().find(normalizedId);
        if (current.isEmpty()) return MutationDecision.unchanged(OperationStatus.COSMETIC_NOT_FOUND, normalizedId);
        if (!current.get().obtainable()) return MutationDecision.unchanged(OperationStatus.COSMETIC_UNAVAILABLE, normalizedId);
        if (expiresAt > 0L && expiresAt <= System.currentTimeMillis()) {
            return MutationDecision.unchanged(OperationStatus.INVALID_REQUEST, normalizedId);
        }
        if (!handle.profile().canGrant(normalizedId, expiresAt)) {
            return MutationDecision.unchanged(OperationStatus.ALREADY_OWNED, normalizedId);
        }
        CosmeticOwnershipChangeEvent event = new CosmeticOwnershipChangeEvent(
                playerId,
                handle.player(),
                current.get().view(),
                OwnershipAction.GRANT,
                expiration
        );
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            return MutationDecision.unchanged(OperationStatus.CANCELLED, normalizedId);
        }
        if (catalogs.get().find(normalizedId).filter(CosmeticDefinition::obtainable).isEmpty())
            return MutationDecision.unchanged(OperationStatus.COSMETIC_UNAVAILABLE, normalizedId);
        ProfileData before = handle.profile().data();
        if (!handle.profile().grant(normalizedId, expiresAt))
            return MutationDecision.unchanged(OperationStatus.ALREADY_OWNED, normalizedId);
        return MutationDecision.changed(
                normalizedId,
                before,
                () -> Bukkit.getPluginManager().callEvent(new CosmeticOwnershipChangedEvent(
                        playerId,
                        handle.player(),
                        current.get().view(),
                        OwnershipAction.GRANT,
                        expiration
                ))
        );
    }

    public CompletableFuture<UpgradePlan> upgrade(UUID playerId, String id, boolean random) {
        // 计划仅属于这次请求。重试会覆盖旧计划，提交成功后再通知管理员和玩家。
        class Attempt {
            UpgradePlan plan;

            MutationDecision apply(ProfileHandle handle) {
                var profile = handle.profile();
                var before = profile.data();
                var now = System.currentTimeMillis();
                var catalog = catalogs.get();
                plan = random ? UpgradePlan.random(catalog, before.snapshot(), id, now)
                        : UpgradePlan.specific(catalog, before.snapshot(), id, now);
                if (plan.kind() == UpgradePlan.Kind.GRANTED) {
                    return grantTo(handle, plan.id(), plan.expiresAt());
                }
                // 补偿也要提交版本检查。只有最终提交成功的计划才能在主线程执行控制台命令。
                if (plan.kind() == UpgradePlan.Kind.COMPENSATION)
                    return MutationDecision.changed(id, before, () -> {});
                if (plan.kind() != UpgradePlan.Kind.UPGRADED)
                    return MutationDecision.unchanged(OperationStatus.INVALID_REQUEST, plan.id());
                if (!profile.owns(plan.id())) return MutationDecision.unchanged(OperationStatus.NOT_OWNED, plan.id());
                profile.upgrade(plan.id(), now);
                return MutationDecision.changed(plan.id(), before, () -> {});
            }

            UpgradePlan result(CosmeticOperationResult result) {
                if (result.successful() || result.status() == OperationStatus.INVALID_REQUEST && plan != null
                        && plan.kind() != UpgradePlan.Kind.GRANTED && plan.kind() != UpgradePlan.Kind.COMPENSATION) return plan;
                return new UpgradePlan(result.status() == OperationStatus.CANCELLED
                        ? UpgradePlan.Kind.CANCELLED : UpgradePlan.Kind.FAILED, id);
            }
        }
        Attempt attempt = new Attempt();
        return mutate(playerId, attempt::apply).thenApply(attempt::result);
    }

    public CompletableFuture<CosmeticOperationResult> expire(UUID playerId, String cosmeticId) {
        String normalizedId = normalizeId(cosmeticId);
        return mutate(playerId, handle -> {
            if (!handle.profile().expiredCosmetics(System.currentTimeMillis()).contains(normalizedId)) {
                return MutationDecision.unchanged(OperationStatus.NOT_OWNED, normalizedId);
            }
            Optional<CosmeticDefinition> definition = catalogs.get().find(normalizedId);
            Instant expiration = expiration(handle.profile().expirationEpochMillis(normalizedId));
            ProfileData before = handle.profile().data();
            List<Runnable> selectionEvents = selectionRemovalEvents(handle, normalizedId);
            handle.profile().revoke(normalizedId);
            return MutationDecision.changed(normalizedId, before, () -> {
                definition.ifPresent(value -> Bukkit.getPluginManager().callEvent(
                        new CosmeticOwnershipChangedEvent(
                                playerId,
                                handle.player(),
                                value.view(),
                                OwnershipAction.EXPIRE,
                                expiration
                        )
                ));
                selectionEvents.forEach(Runnable::run);
            });
        });
    }

    public CompletableFuture<CosmeticOperationResult> revoke(UUID playerId, String cosmeticId) {
        String normalizedId = normalizeId(cosmeticId);
        Optional<CosmeticDefinition> definition = catalogs.get().find(normalizedId);
        if (definition.isEmpty()) {
            return result(OperationStatus.COSMETIC_NOT_FOUND, normalizedId);
        }
        return mutate(playerId, handle -> {
            if (!handle.profile().owns(normalizedId)) {
                return MutationDecision.unchanged(OperationStatus.NOT_OWNED, normalizedId);
            }
            Instant expiration = expiration(handle.profile().expirationEpochMillis(normalizedId));
            CosmeticOwnershipChangeEvent event = new CosmeticOwnershipChangeEvent(
                    playerId,
                    handle.player(),
                    definition.get().view(),
                    OwnershipAction.REVOKE,
                    expiration
            );
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled()) {
                return MutationDecision.unchanged(OperationStatus.CANCELLED, normalizedId);
            }

            ProfileData before = handle.profile().data();
            List<Runnable> selectionEvents = selectionRemovalEvents(handle, normalizedId);
            handle.profile().revoke(normalizedId);
            return MutationDecision.changed(normalizedId, before, () -> {
                Bukkit.getPluginManager().callEvent(new CosmeticOwnershipChangedEvent(
                        playerId,
                        handle.player(),
                        definition.get().view(),
                        OwnershipAction.REVOKE,
                        expiration
                ));
                selectionEvents.forEach(Runnable::run);
            });
        });
    }

    public CompletableFuture<CosmeticOperationResult> equip(UUID playerId, String cosmeticId) {
        String normalizedId = normalizeId(cosmeticId);
        Optional<CosmeticDefinition> definition = catalogs.get().find(normalizedId);
        if (definition.isEmpty()) {
            return result(OperationStatus.COSMETIC_NOT_FOUND, normalizedId);
        }
        return mutate(playerId, handle -> select(handle, definition.get(), null));
    }

    public CompletableFuture<CosmeticOperationResult> unequip(UUID playerId, CosmeticSlot slot) {
        if (slot == null) {
            return result(OperationStatus.INVALID_REQUEST, null);
        }
        return mutate(playerId, handle -> {
            String previousId = handle.profile().equipped(slot);
            if (previousId == null) {
                return MutationDecision.unchanged(OperationStatus.NOT_SELECTED, null);
            }
            CosmeticView previous = catalogs.get().find(previousId).map(CosmeticDefinition::view).orElse(null);
            SlotTarget target = new SlotTarget(slot);
            CosmeticSelectionChangeEvent event = new CosmeticSelectionChangeEvent(
                    playerId,
                    handle.player(),
                    target,
                    previous,
                    null,
                    SelectionAction.UNEQUIP
            );
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled()) {
                return MutationDecision.unchanged(OperationStatus.CANCELLED, previousId);
            }
            ProfileData before = handle.profile().data();
            handle.profile().unequip(slot);
            return MutationDecision.changed(previousId, before, () ->
                    Bukkit.getPluginManager().callEvent(new CosmeticSelectionChangedEvent(
                            playerId,
                            handle.player(),
                            target,
                            previous,
                            null,
                            SelectionAction.UNEQUIP
                    ))
            );
        });
    }

    public CompletableFuture<CosmeticOperationResult> selectWeaponSkin(
            UUID playerId,
            WeaponType weaponType,
            String cosmeticId
    ) {
        if (weaponType == null) {
            return result(OperationStatus.INVALID_REQUEST, cosmeticId);
        }
        String normalizedId = normalizeId(cosmeticId);
        Optional<CosmeticDefinition> definition = catalogs.get().find(normalizedId);
        if (definition.isEmpty()) {
            return result(OperationStatus.COSMETIC_NOT_FOUND, normalizedId);
        }
        if (!(definition.get().target() instanceof WeaponTarget target)
                || target.weaponType() != weaponType) {
            return result(OperationStatus.TARGET_MISMATCH, normalizedId);
        }
        return mutate(playerId, handle -> select(handle, definition.get(), weaponType));
    }

    public CompletableFuture<CosmeticOperationResult> clearWeaponSkin(UUID playerId, WeaponType weaponType) {
        if (weaponType == null) {
            return result(OperationStatus.INVALID_REQUEST, null);
        }
        return clearWeaponSelection(playerId, new WeaponTarget(weaponType));
    }

    public CompletableFuture<CosmeticOperationResult> clearWeaponSelection(UUID playerId, WeaponTarget target) {
        if (target == null) return result(OperationStatus.INVALID_REQUEST, null);
        return mutate(playerId, handle -> {
            String previousId = handle.profile().weaponSkin(target);
            if (previousId == null) {
                return MutationDecision.unchanged(OperationStatus.NOT_SELECTED, null);
            }
            CosmeticView previous = catalogs.get().find(previousId).map(CosmeticDefinition::view).orElse(null);
            CosmeticSelectionChangeEvent event = new CosmeticSelectionChangeEvent(
                    playerId,
                    handle.player(),
                    target,
                    previous,
                    null,
                    SelectionAction.CLEAR_WEAPON
            );
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled()) {
                return MutationDecision.unchanged(OperationStatus.CANCELLED, previousId);
            }
            ProfileData before = handle.profile().data();
            handle.profile().clearWeaponSkin(target);
            return MutationDecision.changed(previousId, before, () ->
                    Bukkit.getPluginManager().callEvent(new CosmeticSelectionChangedEvent(
                            playerId,
                            handle.player(),
                            target,
                            previous,
                            null,
                            SelectionAction.CLEAR_WEAPON
                    ))
            );
        });
    }

    private MutationDecision select(
            ProfileHandle handle,
            CosmeticDefinition definition,
            WeaponType requiredWeaponType
    ) {
        String cosmeticId = definition.id();
        if (handle.profile().upgraded(cosmeticId) && definition.advanced() == null)
            return MutationDecision.unchanged(OperationStatus.COSMETIC_UNAVAILABLE, cosmeticId);
        if (!handle.profile().owns(cosmeticId)) {
            return MutationDecision.unchanged(OperationStatus.NOT_OWNED, cosmeticId);
        }
        CosmeticTarget target = definition.target();
        String previousId;
        SelectionAction action;
        if (target instanceof SlotTarget slotTarget) {
            if (requiredWeaponType != null) {
                return MutationDecision.unchanged(OperationStatus.TARGET_MISMATCH, cosmeticId);
            }
            previousId = handle.profile().equipped(slotTarget.slot());
            action = SelectionAction.EQUIP;
        } else if (target instanceof WeaponTarget weaponTarget) {
            if (requiredWeaponType != null && weaponTarget.weaponType() != requiredWeaponType) {
                return MutationDecision.unchanged(OperationStatus.TARGET_MISMATCH, cosmeticId);
            }
            previousId = handle.profile().weaponSkin(weaponTarget);
            action = SelectionAction.SELECT_WEAPON;
        } else {
            return MutationDecision.unchanged(OperationStatus.TARGET_MISMATCH, cosmeticId);
        }
        if (cosmeticId.equals(previousId)) {
            return MutationDecision.unchanged(OperationStatus.ALREADY_SELECTED, cosmeticId);
        }

        CosmeticView previous = catalogs.get().find(previousId).map(CosmeticDefinition::view).orElse(null);
        CosmeticSelectionChangeEvent event = new CosmeticSelectionChangeEvent(
                handle.profile().playerId(),
                handle.player(),
                target,
                previous,
                definition.view(),
                action
        );
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            return MutationDecision.unchanged(OperationStatus.CANCELLED, cosmeticId);
        }

        ProfileData before = handle.profile().data();
        if (target instanceof SlotTarget slotTarget) {
            handle.profile().equip(slotTarget.slot(), cosmeticId);
        } else {
            handle.profile().selectWeaponSkin((WeaponTarget) target, cosmeticId);
        }
        return MutationDecision.changed(cosmeticId, before, () ->
                Bukkit.getPluginManager().callEvent(new CosmeticSelectionChangedEvent(
                        handle.profile().playerId(),
                        handle.player(),
                        target,
                        previous,
                        definition.view(),
                        action
                ))
        );
    }

    private List<Runnable> selectionRemovalEvents(
            ProfileHandle handle,
            String cosmeticId
    ) {
        List<Runnable> events = new ArrayList<>();
        CosmeticView previous = catalogs.get().find(cosmeticId).map(CosmeticDefinition::view).orElse(null);
        handle.profile().equippedCosmetics().forEach((slot, selected) -> {
            if (cosmeticId.equals(selected)) {
                events.add(() -> Bukkit.getPluginManager().callEvent(new CosmeticSelectionChangedEvent(
                        handle.profile().playerId(),
                        handle.player(),
                        new SlotTarget(slot),
                        previous,
                        null,
                        SelectionAction.UNEQUIP
                )));
            }
        });
        handle.profile().selectedWeaponSkins().forEach((weaponType, selected) -> {
            if (cosmeticId.equals(selected)) {
                events.add(() -> Bukkit.getPluginManager().callEvent(new CosmeticSelectionChangedEvent(
                        handle.profile().playerId(),
                        handle.player(),
                        new WeaponTarget(weaponType),
                        previous,
                        null,
                        SelectionAction.CLEAR_WEAPON
                )));
            }
        });
        handle.profile().selectedItemWeaponSkins().forEach((target, selected) -> {
            if (cosmeticId.equals(selected)) events.add(() -> Bukkit.getPluginManager().callEvent(new CosmeticSelectionChangedEvent(
                    handle.profile().playerId(), handle.player(), WeaponTarget.fromKey(target), previous, null, SelectionAction.CLEAR_WEAPON)));
        });
        return events;
    }

    CompletableFuture<CosmeticOperationResult> mutateTrim(UUID playerId, String id,
            Function<gg.fotia.cosmetic.api.model.ArmorTrimProfile, TrimMutations.Change> operation) {
        return mutate(playerId, handle -> {
            var change = operation.apply(handle.profile().armorTrims());
            if (change.value() == null) return MutationDecision.unchanged(change.status(), id);
            var before = handle.profile().data();
            handle.profile().armorTrims(change.value());
            return MutationDecision.changed(id, before, () -> {});
        });
    }

    private CompletableFuture<CosmeticOperationResult> mutate(
            UUID playerId,
            Function<ProfileHandle, MutationDecision> mutation
    ) {
        if (playerId == null) {
            return result(OperationStatus.INVALID_REQUEST, null);
        }
        return queue.submit(playerId, () -> mutateAttempt(playerId, mutation, profiles.conflictRetries()));
    }

    private CompletableFuture<CosmeticOperationResult> mutateAttempt(UUID playerId,
            Function<ProfileHandle, MutationDecision> mutation, int retries) {
        return profiles.acquire(playerId).thenCompose(optionalHandle -> {
            if (optionalHandle.isEmpty()) {
                return result(OperationStatus.NOT_READY, null);
            }
            ProfileHandle handle = optionalHandle.get();
            return mainThread.supply(() -> mutation.apply(handle)).thenCompose(decision -> {
                if (!decision.changed()) {
                    return CompletableFuture.completedFuture(decision.result());
                }
                return profiles.persist(handle, decision.before()).thenCompose(saved -> {
                    if (saved == ProfileManager.PersistResult.CONFLICT) {
                        if (retries == 0) return result(OperationStatus.CONCURRENT_UPDATE, decision.result().cosmeticId());
                        return CompletableFuture.runAsync(() -> { }, CompletableFuture.delayedExecutor(
                                        profiles.retryDelayMillis(retries), java.util.concurrent.TimeUnit.MILLISECONDS))
                                .thenCompose(ignored -> mutateAttempt(playerId, mutation, retries - 1));
                    }
                    return mainThread.supply(() -> {
                            if (saved != ProfileManager.PersistResult.SAVED) {
                                return new CosmeticOperationResult(OperationStatus.STORAGE_ERROR, decision.result().cosmeticId());
                            }
                            decision.afterPersist().run();
                            return decision.result();
                        });
                });
            });
        });
    }

    private String normalizeId(String cosmeticId) {
        return cosmeticId == null ? "" : cosmeticId.trim().toLowerCase(Locale.ROOT);
    }

    private Instant expiration(long expiresAt) {
        return expiresAt == 0L ? null : Instant.ofEpochMilli(expiresAt);
    }

    private CompletableFuture<CosmeticOperationResult> result(OperationStatus status, String cosmeticId) {
        return CompletableFuture.completedFuture(new CosmeticOperationResult(status, cosmeticId));
    }

    private record MutationDecision(
            CosmeticOperationResult result,
            boolean changed,
            ProfileData before,
            Runnable afterPersist
    ) {
        private static MutationDecision unchanged(OperationStatus status, String cosmeticId) {
            return new MutationDecision(
                    new CosmeticOperationResult(status, cosmeticId),
                    false,
                    null,
                    () -> { }
            );
        }

        private static MutationDecision changed(String cosmeticId, ProfileData before, Runnable afterPersist) {
            return new MutationDecision(
                    CosmeticOperationResult.success(cosmeticId),
                    true,
                    before,
                    afterPersist
            );
        }
    }
}
