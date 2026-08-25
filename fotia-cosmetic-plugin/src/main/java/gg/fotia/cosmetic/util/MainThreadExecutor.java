package gg.fotia.cosmetic.util;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public final class MainThreadExecutor {
    private final Plugin plugin;

    public MainThreadExecutor(Plugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    public CompletableFuture<Void> run(Runnable action) {
        return supply(() -> {
            action.run();
            return null;
        });
    }

    public <T> CompletableFuture<T> supply(Supplier<T> action) {
        Objects.requireNonNull(action, "action");
        CompletableFuture<T> future = new CompletableFuture<>();
        Runnable task = () -> {
            try {
                future.complete(action.get());
            } catch (Throwable throwable) {
                future.completeExceptionally(throwable);
            }
        };
        if (Bukkit.isPrimaryThread()) {
            task.run();
        } else if (plugin.isEnabled()) {
            Bukkit.getScheduler().runTask(plugin, task);
        } else {
            future.completeExceptionally(new IllegalStateException("插件已关闭"));
        }
        return future;
    }
}
