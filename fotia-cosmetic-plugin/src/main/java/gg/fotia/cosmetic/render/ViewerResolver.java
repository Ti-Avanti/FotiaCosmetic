package gg.fotia.cosmetic.render;

import gg.fotia.cosmetic.config.ContentSnapshot;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 主线程内复用同一 tick 的观察者查询，候选玩家由世界空间索引提供。 */
public final class ViewerResolver {
    private final Map<UUID, Entry> cached = new HashMap<>();
    private int cacheTick = Integer.MIN_VALUE;
    private ContentSnapshot cacheContent;

    public Viewers resolve(Player owner, ContentSnapshot content) {
        int tick = Bukkit.getCurrentTick();
        if (tick != cacheTick || content != cacheContent) {
            cached.clear();
            cacheTick = tick;
            cacheContent = content;
        }
        Location location = owner.getLocation();
        Entry previous = cached.get(owner.getUniqueId());
        if (previous != null && previous.location().equals(location)) {
            return previous.viewers();
        }
        double distance = content.settings().render().viewDistance();
        double distanceSquared = distance * distance;
        boolean respectVisibility = content.settings().render().respectPlayerVisibility();
        List<Player> players = new ArrayList<>();
        Set<UUID> ids = new HashSet<>();
        players.add(owner);
        ids.add(owner.getUniqueId());
        for (Player viewer : owner.getWorld().getNearbyPlayers(location, distance)) {
            if (viewer == owner || !viewer.isOnline()
                    || viewer.getLocation().distanceSquared(location) > distanceSquared
                    || (respectVisibility && !viewer.canSee(owner))) {
                continue;
            }
            if (ids.add(viewer.getUniqueId())) {
                players.add(viewer);
            }
        }
        Viewers result = new Viewers(List.copyOf(players), Set.copyOf(ids));
        cached.put(owner.getUniqueId(), new Entry(location, result));
        return result;
    }

    public Set<UUID> trackedViewers(Player owner, ContentSnapshot content) {
        Set<UUID> tracking = new HashSet<>();
        tracking.add(owner.getUniqueId());
        for (Player viewer : owner.getTrackedBy()) {
            tracking.add(viewer.getUniqueId());
        }
        tracking.retainAll(resolve(owner, content).ids());
        return tracking;
    }

    public void clear() {
        cached.clear();
        cacheContent = null;
    }

    public record Viewers(List<Player> players, Set<UUID> ids) {
    }

    private record Entry(Location location, Viewers viewers) {
    }
}
