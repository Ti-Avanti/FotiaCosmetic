package gg.fotia.cosmetic.render;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class InventorySynchronizer {
    private final Consumer<Runnable> nextTick;
    private final Consumer<Player> refreshViewers;
    private final Consumer<Player> creativeEquipment;
    private final Set<UUID> pending = ConcurrentHashMap.newKeySet();

    InventorySynchronizer(Plugin plugin) {
        this(task -> Bukkit.getScheduler().runTask(plugin, task));
    }

    InventorySynchronizer(Plugin plugin, Consumer<Player> refreshViewers) {
        this(task -> Bukkit.getScheduler().runTask(plugin, task), refreshViewers);
    }

    InventorySynchronizer(Consumer<Runnable> nextTick) {
        this(nextTick, player -> {});
    }

    InventorySynchronizer(Consumer<Runnable> nextTick, Consumer<Player> refreshViewers) {
        this(nextTick, refreshViewers, SelfEquipmentUpdates::send);
    }

    InventorySynchronizer(Consumer<Runnable> nextTick, Consumer<Player> refreshViewers, Consumer<Player> creativeEquipment) {
        this.creativeEquipment = creativeEquipment;
        this.nextTick = Objects.requireNonNull(nextTick, "nextTick");
        this.refreshViewers = Objects.requireNonNull(refreshViewers, "refreshViewers");
    }

    void refresh(Player player) {
        refresh(player.getUniqueId(), () -> player);
    }

    /** 数据包线程只登记 UUID；玩家查询和 Bukkit 库存操作留在主线程。 */
    void refresh(UUID playerId) {
        refresh(playerId, () -> Bukkit.getPlayer(playerId));
    }

    private void refresh(UUID playerId, Supplier<Player> lookup) {
        if (!pending.add(playerId)) return;
        nextTick.accept(() -> {
            pending.remove(playerId);
            Player player = lookup.get();
            if (player != null && player.isOnline()) {
                if (player.getGameMode() == org.bukkit.GameMode.CREATIVE) creativeEquipment.accept(player);
                else player.updateInventory();
                refreshViewers.accept(player);
            }
        });
    }
}
