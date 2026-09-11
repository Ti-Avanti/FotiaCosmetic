package gg.fotia.cosmetic.render;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.Objects;
import java.util.function.Consumer;

final class InventorySynchronizer {
    private final Consumer<Runnable> nextTick;

    InventorySynchronizer(Plugin plugin) {
        this(task -> Bukkit.getScheduler().runTask(plugin, task));
    }

    InventorySynchronizer(Consumer<Runnable> nextTick) {
        this.nextTick = Objects.requireNonNull(nextTick, "nextTick");
    }

    void refresh(Player player) {
        nextTick.accept(player::updateInventory);
    }
}
