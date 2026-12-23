package gg.fotia.cosmetic.profile;

import gg.fotia.cosmetic.api.event.CosmeticProfileLoadedEvent;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.config.PluginSettings;
import gg.fotia.cosmetic.config.NetworkSettings;
import gg.fotia.cosmetic.storage.ProfileConflictException;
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
    private final int loadRetries;
    private final Duration autosaveInterval;
    private final Duration expirationCheckInterval;
    private final int autosaveBatchSize;
    private final NetworkSettings network;
    private final ProfileSynchronizer synchronizer;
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
        this(plugin, repository, mainThread, locales, settings, NetworkSettings.defaults());
    }

    public ProfileManager(Plugin plugin, ProfileRepository repository, MainThreadExecutor mainThread,
                          Supplier<LocaleManager> locales, PluginSettings.Profile settings, NetworkSettings network) {
        this.network = network;
        this.synchronizer = new ProfileSynchronizer(plugin, repository, mainThread, network, () -> {
            Map<UUID, Long> revisions = new HashMap<>();
            onlineProfiles.forEach((id, profile) -> revisions.put(id, profile.revision()));
            return revisions;
        }, this::applyRemote);
        this.plugin = plugin;
        this.repository = repository;
        this.mainThread = mainThread;
        this.locales = locales;
        this.loadTimeout = settings.loadTimeout();
        this.loadRetries = settings.loadRetries();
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
            synchronizer.start();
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
        return repository.load(player).thenCompose(data -> mainThread.run(() -> applyRemote(data)));
    }

    private void applyRemote(ProfileData data) {
        if (!ready.get()) return;
        PlayerProfile profile = onlineProfiles.get(data.playerId());
        if (profile == null || profile.revision() > data.revision()) return;
        var previous = publishedSnapshots.get(data.playerId());
        profile.replace(data);
        profile.saved(data);
        var snapshot = profile.snapshot();
        publishedSnapshots.put(data.playerId(), snapshot);
        if (!snapshot.equals(previous)) changeListener.accept(data.playerId());
    }

    public int conflictRetries() { return network.conflictRetries(); }

    public long retryDelayMillis(int retriesRemaining) {
        int attempt = network.conflictRetries() - retriesRemaining;
        long base = Math.min(1000L, (long) network.retryDelayMillis() << Math.min(attempt, 5));
        return java.util.concurrent.ThreadLocalRandom.current().nextLong(base, base * 2 + 1);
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
        // 每次修改以数据库最新版本为基准，使用独立副本，未提交的数据不会提前出现在菜单或装备上。
        return repository.load(playerId).thenCompose(data -> mainThread.supply(() -> {
            Player player = Bukkit.getPlayer(playerId);
            if (player != null && !onlineProfiles.containsKey(playerId)) return Optional.empty();
            applyRemote(data);
            return Optional.of(new ProfileHandle(new PlayerProfile(data), player, player != null));
        }));
    }

    public enum PersistResult { SAVED, CONFLICT, FAILED }

    public CompletableFuture<PersistResult> persist(ProfileHandle handle, ProfileData before) {
        ProfileData after = handle.profile().data();
        persistenceInFlight.add(after.playerId());
        return repository.saveChanges(before, after).handle((ignored, throwable) -> throwable)
                .thenCompose(error -> mainThread.supply(() -> {
                    persistenceInFlight.remove(after.playerId());
                    if (ProfileConflictException.causedBy(error)) return PersistResult.CONFLICT;
                    if (error != null) {
                        if (handle.player() != null) locales.get().send(handle.player(), "feedback.storage-error");
                        plugin.getLogger().severe("保存玩家 " + before.playerId() + " 的资料失败：" + rootMessage(error));
                        return PersistResult.FAILED;
                    }
                    ProfileData committed = after.withRevision(after.revision() + 1);
                    handle.profile().replace(committed);
                    handle.profile().saved(committed);
                    if (handle.cachedOnline()) applyRemote(committed);
                    return PersistResult.SAVED;
                }));
    }

    public void publish(ProfileHandle handle) {
        if (handle.cachedOnline()) applyRemote(handle.profile().data());
    }

    public CompletableFuture<Void> shutdown() {
        ready.set(false);
        synchronizer.stop();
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
            if (!profile.dirty() || persistenceInFlight.contains(profile.playerId())) continue;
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
        attemptOnlineLoad(player, nextToken(playerId), 0);
    }

    private void attemptOnlineLoad(Player player, long token, int attempt) {
        UUID playerId = player.getUniqueId();
        if (!ready.get() || !player.isOnline() || currentToken(playerId) != token) return;
        repository.load(playerId)
                .orTimeout(loadTimeout.toMillis(), TimeUnit.MILLISECONDS)
                .whenComplete((data, throwable) -> mainThread.run(() -> {
                    if (!ready.get() || !player.isOnline() || currentToken(playerId) != token) {
                        return;
                    }
                    if (throwable != null && attempt < loadRetries) {
                        long delay = 20L << Math.min(attempt, 4);
                        plugin.getLogger().warning("加载玩家 " + playerId + " 的资料失败，将在 " + delay
                                + " tick 后重试：" + rootMessage(throwable));
                        Bukkit.getScheduler().runTaskLater(plugin,
                                () -> attemptOnlineLoad(player, token, attempt + 1), delay);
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
                    expireTrims(profile, System.currentTimeMillis());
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
                    applyRemote(data.withRevision(data.revision() + 1));
                } else if (ProfileConflictException.causedBy(throwable)) {
                    refreshLevelRewards(playerId);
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

    private BiConsumer<UUID, String> trimExpiry = (player, pattern) -> {};
    public void setTrimExpirationListener(BiConsumer<UUID, String> listener) { trimExpiry = listener; }
    private void expireTrims(PlayerProfile profile, long now) {
        profile.armorTrims().patterns().forEach((pattern, end) -> {
            if (end > 0 && end <= now) trimExpiry.accept(profile.playerId(), pattern);
        });
    }

    private void startExpirationChecks() {
        long ticks = Math.max(20L, expirationCheckInterval.toSeconds() * 20L);
        expirationTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long now = System.currentTimeMillis();
            for (PlayerProfile profile : onlineProfiles.values()) {
                UUID player = profile.playerId();
                // 跨服修改由版本同步处理。时间自然到期不会增加版本，仅重读到期的外部奖励。
                if (profile.hasExpiredRewards(now) && rewardLoads.add(player)) {
                    refreshLevelRewards(player).whenComplete((ignored, error) -> mainThread.run(() -> {
                        rewardLoads.remove(player);
                        if (error != null) plugin.getLogger().warning("刷新玩家 " + player + " 的到期奖励失败：" + rootMessage(error));
                    }));
                }
                expireTrims(profile, now);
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

}
