package gg.fotia.cosmetic.render;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

/** 创造物品栏先在本地放置物品，待服务端写入完成后只纠正实际落点。 */
final class CreativeSlotUpdates {
    private final Plugin plugin;
    private final BiConsumer<Player,Integer> send;
    private final Map<UUID, BitSet> pending = new HashMap<>();

    CreativeSlotUpdates(Plugin plugin, BiConsumer<Player,Integer> send) {
        this.plugin = plugin;
        this.send = send;
    }

    void queue(Player player, int slot) {
        if (slot < 0 || slot >= player.getInventory().getSize()) return;
        UUID id = player.getUniqueId();
        var slots = pending.get(id);
        if (slots == null) {
            slots = new BitSet();
            pending.put(id, slots);
            Bukkit.getScheduler().runTask(plugin, () -> {
                var changed = pending.remove(id);
                if (player.isOnline()) changed.stream().forEach(index -> send.accept(player, index));
            });
        }
        slots.set(slot);
    }
}
