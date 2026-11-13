package gg.fotia.cosmetic.profile;

import gg.fotia.cosmetic.config.NetworkSettings;
import gg.fotia.cosmetic.storage.ProfileData;
import gg.fotia.cosmetic.storage.ProfileRepository;
import gg.fotia.cosmetic.util.MainThreadExecutor;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** 主线程只采集版本与应用结果；数据库查询与资料读取均在仓储线程执行。 */
final class ProfileSynchronizer {
    private final Plugin plugin;
    private final ProfileRepository repository;
    private final MainThreadExecutor mainThread;
    private final NetworkSettings settings;
    private final Supplier<Map<UUID, Long>> online;
    private final Consumer<ProfileData> apply;
    private final ArrayDeque<UUID> pending = new ArrayDeque<>();
    private BukkitTask task;
    private boolean running;
    private long nextWarning;

    ProfileSynchronizer(Plugin plugin, ProfileRepository repository, MainThreadExecutor mainThread,
                        NetworkSettings settings, Supplier<Map<UUID, Long>> online, Consumer<ProfileData> apply) {
        this.plugin = plugin;
        this.repository = repository;
        this.mainThread = mainThread;
        this.settings = settings;
        this.online = online;
        this.apply = apply;
    }

    void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::poll,
                settings.syncIntervalTicks(), settings.syncIntervalTicks());
    }

    void stop() {
        if (task != null) task.cancel();
        task = null;
        pending.clear();
    }

    private void poll() {
        if (running) return;
        Map<UUID, Long> current = online.get();
        if (pending.isEmpty()) pending.addAll(current.keySet());
        Map<UUID, Long> batch = new HashMap<>();
        while (!pending.isEmpty() && batch.size() < settings.batchSize()) {
            UUID id = pending.removeFirst();
            if (current.containsKey(id)) batch.put(id, current.get(id));
        }
        if (batch.isEmpty()) return;
        running = true;
        repository.revisions(batch.keySet()).thenCompose(versions -> {
            var loads = versions.entrySet().stream()
                    .filter(entry -> entry.getValue() > batch.getOrDefault(entry.getKey(), Long.MAX_VALUE))
                    .map(entry -> repository.load(entry.getKey()).thenCompose(data -> mainThread.run(() -> {
                        if (task != null) apply.accept(data);
                    }))).toArray(CompletableFuture[]::new);
            return CompletableFuture.allOf(loads);
        }).whenComplete((ignored, error) -> mainThread.run(() -> {
            running = false;
            if (task != null && error != null && System.currentTimeMillis() >= nextWarning) {
                nextWarning = System.currentTimeMillis() + 30_000L;
                plugin.getLogger().warning("跨服资料同步暂时失败，将自动重试：" + error.getMessage());
            }
        }));
    }
}
