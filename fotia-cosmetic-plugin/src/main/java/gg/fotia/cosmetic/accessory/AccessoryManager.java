package gg.fotia.cosmetic.accessory;

import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.profile.ProfileManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

public final class AccessoryManager {
    private final Plugin plugin;
    private final Supplier<ContentSnapshot> content;
    private final ProfileManager profiles;
    private final ActualAccessoryRenderer actual;
    private final VirtualAccessoryRenderer virtual;
    private BukkitTask movementTask;
    private BukkitTask reconciliationTask;
    private long ticks;

    public AccessoryManager(
            Plugin plugin,
            Supplier<ContentSnapshot> content,
            ProfileManager profiles,
            ActualAccessoryRenderer actual,
            VirtualAccessoryRenderer virtual
    ) {
        this.plugin = plugin;
        this.content = content;
        this.profiles = profiles;
        this.actual = actual;
        this.virtual = virtual;
    }

    public void start() {
        actual.recoverOrphans();
        virtual.start();
        movementTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            ContentSnapshot current = content.get();
            int interval = Math.max(1, current.settings().render().accessoryUpdateTicks());
            if (ticks++ % interval != 0L) {
                return;
            }
            for (Player player : Bukkit.getOnlinePlayers()) {
                tickPlayer(player, current);
            }
        }, 1L, 1L);
        reconciliationTask = Bukkit.getScheduler().runTaskTimer(plugin, this::reconcileAll, 200L, 200L);
    }

    public void refresh(UUID playerId) {
        if (!plugin.isEnabled()) {
            return;
        }
        if (Bukkit.isPrimaryThread()) {
            Player player = Bukkit.getPlayer(playerId);
            if (player != null) {
                reconcilePlayer(player, content.get());
            }
        } else {
            Bukkit.getScheduler().runTask(plugin, () -> refresh(playerId));
        }
    }

    public void forget(UUID playerId) {
        actual.remove(playerId);
        virtual.remove(playerId);
    }

    public void forgetViewer(Player viewer) {
        actual.forgetViewer(viewer.getUniqueId());
        resetClientView(viewer);
    }

    public void resetClientView(Player viewer) {
        virtual.forgetViewer(viewer);
    }

    public void trackingChanged(Player owner, Player viewer, boolean tracking) {
        virtual.backs().trackingChanged(owner, viewer, tracking);
    }

    void finishBackpackTick() {
        virtual.backs().heartbeat(content.get(), ticks);
    }

    WearerBodyRotation wearerBody() {
        return virtual.backs().wearer();
    }

    void teleported(Player player, org.bukkit.Location to) {
        wearerBody().teleport(player, to);
        virtual.resetBalloonMotion(player.getUniqueId());
    }

    void moved(Player player, org.bukkit.Location to) {
        virtual.move(player, to);
        actual.turn(player, to.getYaw());
    }

    void backpackStateChanged(Player owner, boolean remount) {
        virtual.backs().changed(owner, remount);
    }

    public void resynchronizeBack(UUID playerId) {
        if (!plugin.isEnabled()) {
            return;
        }
        if (!Bukkit.isPrimaryThread()) {
            Bukkit.getScheduler().runTask(plugin, () -> resynchronizeBack(playerId));
            return;
        }
        Player player = Bukkit.getPlayer(playerId);
        if (player != null && !player.isDead()) {
            backpackStateChanged(player, true);
        }
    }

    public void shutdown() {
        if (movementTask != null) {
            movementTask.cancel();
            movementTask = null;
        }
        if (reconciliationTask != null) {
            reconciliationTask.cancel();
            reconciliationTask = null;
        }
        virtual.shutdown();
        actual.shutdown();
    }

    private void reconcileAll() {
        ContentSnapshot current = content.get();
        for (Player player : Bukkit.getOnlinePlayers()) {
            reconcilePlayer(player, current);
        }
    }

    private void reconcilePlayer(Player player, ContentSnapshot current) {
        Optional<PlayerCosmeticSnapshot> profile = profiles.onlineSnapshot(player.getUniqueId());
        if (profile.isEmpty() || player.isDead()) {
            forget(player.getUniqueId());
            return;
        }
        actual.reconcile(player, profile.get(), current);
        virtual.reconcile(player, profile.get(), current);
        actual.tick(player, current);
        virtual.tick(player, current);
    }

    private void tickPlayer(Player player, ContentSnapshot current) {
        Optional<PlayerCosmeticSnapshot> profile = profiles.onlineSnapshot(player.getUniqueId());
        if (profile.isEmpty() || player.isDead()) {
            forget(player.getUniqueId());
            return;
        }
        boolean invalidInstanceRemoved = actual.tick(player, current) | virtual.tick(player, current);
        if (invalidInstanceRemoved) {
            actual.reconcile(player, profile.get(), current);
            virtual.reconcile(player, profile.get(), current);
            actual.tick(player, current);
            virtual.tick(player, current);
        }
    }
}
