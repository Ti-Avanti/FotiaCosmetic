package gg.fotia.cosmetic.profile;

import gg.fotia.cosmetic.api.event.CosmeticProfileLoadedEvent;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.config.PluginSettings;
import gg.fotia.cosmetic.locale.LocaleManager;
import gg.fotia.cosmetic.storage.ProfileData;
import gg.fotia.cosmetic.storage.ProfileRepository;
import gg.fotia.cosmetic.util.MainThreadExecutor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class ProfileManager {
    private final Plugin plugin;
    private final ProfileRepository repository;
    private final MainThreadExecutor mainThread;
    private final Supplier<LocaleManager> locales;
    private final Duration loadTimeout;
    private final Duration autosaveInterval;
    private final Duration expirationCheckInterval;
    private final int autosaveBatchSize;
    private final Map<UUID, PlayerProfile> onlineProfiles = new HashMap<>();
    private final java.util.Set<UUID> persistenceInFlight = new HashSet<>();
    private final ConcurrentHashMap<UUID, PlayerCosmeticSnapshot> publishedSnapshots = new ConcurrentHashMap<>();
    private final Map<UUID, Long> loadTokens = new HashMap<>();
    private final AtomicLong loadSequence = new AtomicLong();
    private final ArrayDeque<UUID> autosavePending = new ArrayDeque<>();
    private final java.util.Set<UUID> autosavesInFlight = new HashSet<>();
    private final AtomicBoolean ready = new AtomicBoolean();
    private volatile Consumer<UUID> changeListener = ignored -> { };
    private volatile BiConsumer<UUID, String> expirationListener = (ignoredPlayer, ignoredCosmetic) -> { };
    private volatile CompletableFuture<Void> initialization;
    private BukkitTask autosaveTask;
    private BukkitTask autosaveBatchTask;
    private BukkitTask expirationTask;
    private final java.util.Set<UUID> rewardLoads = new java.util.HashSet<>();

    public ProfileManager(
            Plugin plugin,
            ProfileRepository repository,
            MainThreadExecutor mainThread,
            Supplier<LocaleManager> locales,
            PluginSettings.Profile settings
    ) {
        this.plugin = plugin;
        this.repository = repository;
        this.mainThread = mainThread;
        this.locales = locales;
        this.loadTimeout = settings.loadTimeout();
        this.autosaveInterval = settings.autosaveInterval();
        this.expirationCheckInterval = settings.expirationCheckInterval();
        this.autosaveBatchSize = settings.autosaveBatchSize();
    }

    public synchronized CompletableFuture<Void> initialize() {
        if (initialization != null) {
            return initialization;
        }
        initialization = repository.initialize().thenCompose(ignored -> mainThread.run(() -> {
            ready.set(true);
            startAutosave();
            startExpirationChecks();
            for (Player player : Bukkit.getOnlinePlayers()) {
                loadOnlineAfterReady(player);
            }
        }));
        return initialization;
    }

    public CompletableFuture<Void> applyLevelReward(UUID player, String source, String resource, long expires, long version, boolean revoke) {
        return repository.applyLevelReward(player, source, resource, expires, version, revoke)
                .thenCompose(v -> refreshLevelRewards(player));
    }

    private CompletableFuture<Void> refreshLevelRewards(UUID player) {
        return repository.levelRewards(player).thenCompose(values -> mainThread.run(() -> {
            PlayerProfile profile = onlineProfiles.get(player);
            if (profile == null) return;
            var before = profile.snapshot();
            profile.externalOwnership(values);
            var after = profile.snapshot();
            if (!after.equals(before)) {
                publishedSnapshots.put(player, after);
                changeListener.accept(player);
            }
        }));
    }

    public boolean ready() {
        return ready.get();
    }

    public void setChangeListener(Consumer<UUID> listener) {
        this.changeListener = listener == null ? ignored -> { } : listener;
    }

    public void setExpirationListener(BiConsumer<UUID, String> listener) {
        this.expirationListener = listener == null
                ? (ignoredPlayer, ignoredCosmetic) -> { }
                : listener;
    }

    public void loadOnline(Player player) {
        initialize().thenRun(() -> mainThread.run(() -> loadOnlineAfterReady(player)));
    }

    public void unload(Player player) {
        UUID playerId = player.getUniqueId();
        loadTokens.remove(playerId);
        PlayerProfile profile = onlineProfiles.remove(playerId);
        publishedSnapshots.remove(playerId);
        if (profile != null && profile.dirty() && !persistenceInFlight.contains(playerId)) {
            repository.save(profile.data()).exceptionally(throwable -> {
                plugin.getLogger().severe("玩家 " + playerId + " 退出时保存资料失败：" + rootMessage(throwable));
                return null;
            });
        }
    }

    public Optional<PlayerCosmeticSnapshot> onlineSnapshot(UUID playerId) {
        return Optional.ofNullable(publishedSnapshots.get(playerId));
    }

    public CompletableFuture<PlayerCosmeticSnapshot> loadSnapshot(UUID playerId) {
        PlayerCosmeticSnapshot online = publishedSnapshots.get(playerId);
        if (online != null) {
            return CompletableFuture.completedFuture(online);
        }
        return repository.load(playerId).thenApply(ProfileData::snapshot);
    }

    /** 发奖判重读取持久拥有记录，避免另一子服刚发放后本地展示缓存尚未更新。 */
    public CompletableFuture<PlayerCosmeticSnapshot> loadOwnershipSnapshot(UUID playerId) {
        return repository.load(playerId).thenApply(ProfileData::snapshot);
    }

    public CompletableFuture<java.util.Set<UUID>> knownPlayerIds() {
        return repository.knownPlayerIds().thenApply(stored -> {
            java.util.Set<UUID> combined = new HashSet<>(stored);
            combined.addAll(publishedSnapshots.keySet());
            return java.util.Set.copyOf(combined);
        });
    }

    public CompletableFuture<Optional<ProfileHandle>> acquire(UUID playerId) {
        return mainThread.supply(() -> {
            Player onlinePlayer = Bukkit.getPlayer(playerId);
            if (onlinePlayer != null) {
                PlayerProfile profile = onlineProfiles.get(playerId);
                return new AcquireState(onlinePlayer, profile);
            }
            return new AcquireState(null, null);
        }).thenCompose(state -> {
            if (state.player() != null) {
                return CompletableFuture.completedFuture(
                        Optional.ofNullable(state.profile())
                                .map(profile -> new ProfileHandle(profile, state.player(), true))
                );
            }
            return repository.load(playerId)
                    .thenCompose(data -> mainThread.supply(() -> {
                        Player playerNow = Bukkit.getPlayer(playerId);
                        if (playerNow != null) {
                            PlayerProfile onlineProfile = onlineProfiles.get(playerId);
                            return Optional.ofNullable(onlineProfile)
                                    .map(profile -> new ProfileHandle(profile, playerNow, true));
                        }
                        return Optional.of(new ProfileHandle(new PlayerProfile(data), null, false));
                    }));
        });
    }

    public CompletableFuture<Boolean> persist(ProfileHandle handle, ProfileData before) {
        ProfileData after = handle.profile().data();
        persistenceInFlight.add(after.playerId());
        return repository.save(after).handle((ignored, throwable) -> new SaveResult(throwable == null, throwable))
                .thenCompose(result -> mainThread.supply(() -> {
                    persistenceInFlight.remove(after.playerId());
                    if (!result.success()) {
                        handle.profile().replace(before);
                        publish(handle);
                        if (handle.player() != null) {
                            locales.get().send(handle.player(), "feedback.storage-error");
                        }
                        plugin.getLogger().severe("保存玩家 " + before.playerId() + " 的资料失败："
                                + rootMessage(result.throwable()));
                        return false;
                    }
                    handle.profile().saved(after);
                    publish(handle);
                    return true;
                }));
    }

    public void publish(ProfileHandle handle) {
        if (!handle.cachedOnline()) {
            return;
        }
        PlayerProfile current = onlineProfiles.get(handle.profile().playerId());
        if (current != handle.profile() || handle.player() == null || !handle.player().isOnline()) {
            return;
        }
        PlayerCosmeticSnapshot snapshot = handle.profile().snapshot();
        publishedSnapshots.put(snapshot.playerId(), snapshot);
        changeListener.accept(snapshot.playerId());
    }

    public CompletableFuture<Void> shutdown() {
        ready.set(false);
        loadTokens.clear();
        autosavePending.clear();
        if (autosaveBatchTask != null) {
            autosaveBatchTask.cancel();
            autosaveBatchTask = null;
        }
        if (autosaveTask != null) {
            autosaveTask.cancel();
            autosaveTask = null;
        }
        if (expirationTask != null) {
            expirationTask.cancel();
            expirationTask = null;
        }
        List<CompletableFuture<Void>> saves = new ArrayList<>();
        for (PlayerProfile profile : onlineProfiles.values()) {
            saves.add(repository.save(profile.data()).exceptionally(throwable -> {
                plugin.getLogger().severe("关闭时保存玩家 " + profile.playerId() + " 失败：" + rootMessage(throwable));
                return null;
            }));
        }
        onlineProfiles.clear();
        persistenceInFlight.clear();
        autosavesInFlight.clear();
        publishedSnapshots.clear();
        return CompletableFuture.allOf(saves.toArray(CompletableFuture[]::new))
                .thenCompose(ignored -> repository.close());
    }

    private void loadOnlineAfterReady(Player player) {
        if (!ready.get() || !player.isOnline()) {
            return;
        }
        UUID playerId = player.getUniqueId();
        if (onlineProfiles.containsKey(playerId) || loadTokens.containsKey(playerId)) {
            return;
        }
        long token = nextToken(playerId);
        repository.load(playerId)
                .orTimeout(loadTimeout.toMillis(), TimeUnit.MILLISECONDS)
                .whenComplete((data, throwable) -> mainThread.run(() -> {
                    if (!ready.get() || !player.isOnline() || currentToken(playerId) != token) {
                        return;
                    }
                    loadTokens.remove(playerId);
                    if (throwable != null) {
                        plugin.getLogger().severe("加载玩家 " + playerId + " 的资料失败：" + rootMessage(throwable));
                        locales.get().send(player, "profile.load-failed");
                        return;
                    }
                    PlayerProfile profile = new PlayerProfile(data);
                    onlineProfiles.put(playerId, profile);
                    ProfileHandle handle = new ProfileHandle(profile, player, true);
                    publish(handle);
                    Bukkit.getPluginManager().callEvent(new CosmeticProfileLoadedEvent(player, profile.snapshot()));
                }));
    }

    private void startAutosave() {
        if (autosaveInterval.isZero()) {
            return;
        }
        long ticks = Math.max(20L, autosaveInterval.toSeconds() * 20L);
        autosaveTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (autosaveBatchTask != null || onlineProfiles.isEmpty()) {
                return;
            }
            autosavePending.addAll(onlineProfiles.keySet());
            autosaveBatchTask = Bukkit.getScheduler().runTaskTimer(plugin, this::saveBatch, 1L, 1L);
        }, ticks, ticks);
    }

    private void saveBatch() {
        for (int index = 0; index < autosaveBatchSize && !autosavePending.isEmpty(); index++) {
            UUID playerId = autosavePending.removeFirst();
            PlayerProfile profile = onlineProfiles.get(playerId);
            if (profile == null || !profile.dirty() || persistenceInFlight.contains(playerId)
                    || !autosavesInFlight.add(playerId)) {
                continue;
            }
            ProfileData data = profile.data();
            repository.save(data).whenComplete((ignored, throwable) -> mainThread.run(() -> {
                autosavesInFlight.remove(playerId);
                if (throwable == null) {
                    profile.saved(data);
                } else {
                    plugin.getLogger().severe("自动保存玩家 " + playerId + " 失败：" + rootMessage(throwable));
                }
            }));
        }
        if (autosavePending.isEmpty()) {
            autosaveBatchTask.cancel();
            autosaveBatchTask = null;
        }
    }

    private void startExpirationChecks() {
        long ticks = Math.max(20L, expirationCheckInterval.toSeconds() * 20L);
        expirationTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long now = System.currentTimeMillis();
            for (PlayerProfile profile : onlineProfiles.values()) {
                UUID player = profile.playerId();
                if (rewardLoads.add(player)) refreshLevelRewards(player).whenComplete((v, error) -> mainThread.run(() -> rewardLoads.remove(player)));
                for (String cosmeticId : profile.expiredCosmetics(now)) {
                    expirationListener.accept(profile.playerId(), cosmeticId);
                }
            }
        }, ticks, ticks);
    }

    private long nextToken(UUID playerId) {
        long token = loadSequence.incrementAndGet();
        loadTokens.put(playerId, token);
        return token;
    }

    private long currentToken(UUID playerId) {
        return loadTokens.getOrDefault(playerId, 0L);
    }

    private String rootMessage(Throwable throwable) {
        if (throwable == null) {
            return "unknown";
        }
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }

    private record AcquireState(Player player, PlayerProfile profile) {
    }

    private record SaveResult(boolean success, Throwable throwable) {
    }
}
