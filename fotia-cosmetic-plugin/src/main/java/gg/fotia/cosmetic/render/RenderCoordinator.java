package gg.fotia.cosmetic.render;

import gg.fotia.cosmetic.api.model.CosmeticSlot;
import gg.fotia.cosmetic.api.model.PlayerCosmeticSnapshot;
import gg.fotia.cosmetic.api.model.RenderMode;
import gg.fotia.cosmetic.catalog.CosmeticDefinition;
import gg.fotia.cosmetic.config.ContentSnapshot;
import gg.fotia.cosmetic.profile.ProfileManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

public final class RenderCoordinator {
    private final Plugin plugin;
    private final Supplier<ContentSnapshot> content;
    private final ProfileManager profiles;
    private final ActualEquipmentManager actualEquipment;
    private final PacketEquipmentAdapter packetEquipment;
    private final ViewerResolver viewerResolver;
    private final CopyOnWriteArrayList<EquipmentOverrideContributor> contributors = new CopyOnWriteArrayList<>();
    private final Set<UUID> dirtyPlayers = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean flushScheduled = new AtomicBoolean();
    private BukkitTask reconciliationTask;
    private BukkitTask visibilityTask;
    private BukkitTask joinTask;
    private final Set<UUID> joiningPlayers = ConcurrentHashMap.newKeySet();
    private TemporaryHeadCosmetics temporaryHeads;
    private final ArmorTrimProjection trims;

    public void temporaryHeads(TemporaryHeadCosmetics value) { temporaryHeads = value; }

    public RenderCoordinator(
            Plugin plugin,
            Supplier<ContentSnapshot> content,
            ProfileManager profiles,
            ActualEquipmentManager actualEquipment,
            PacketEquipmentAdapter packetEquipment,
            ViewerResolver viewerResolver
    ) {
        this.plugin = plugin;
        this.content = content;
        this.profiles = profiles;
        this.actualEquipment = actualEquipment;
        this.packetEquipment = packetEquipment;
        this.viewerResolver = viewerResolver;
        this.trims = new ArmorTrimProjection(plugin, new CreativeSlotUpdates(plugin, packetEquipment::synchronizeOwnSlot)::queue);
    }

    public void start() {
        Bukkit.getPluginManager().registerEvents(trims, plugin);
        packetEquipment.start(new InventorySynchronizer(task -> Bukkit.getScheduler().runTask(plugin, task),
                this::synchronizeViewers, packetEquipment::synchronizeOwnEquipment)::refresh);
        visibilityTask = Bukkit.getScheduler().runTaskTimer(plugin, this::refreshViewerSets, 20L, 20L);
        reconciliationTask = Bukkit.getScheduler().runTaskTimer(plugin, this::refreshAll, 200L, 200L);
    }

    private void synchronizeViewers(Player wearer) {
        List<Player> visible = viewers(wearer, content.get());
        packetEquipment.updateViewers(wearer, visible);
        packetEquipment.repairProjections(wearer, visible);
    }

    /** 等实体生成包发送后再补外观，快速重连或重新进入区块时不能只依赖 UUID 名单差异。 */
    public void tracked(Player wearer, Player viewer) {
        if (!plugin.isEnabled() || !packetEquipment.tracks(wearer)) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!wearer.isOnline() || !viewer.isOnline()) return;
            List<Player> visible = viewers(wearer, content.get());
            if (!visible.contains(viewer)) return;
            packetEquipment.updateViewers(wearer, visible);
            packetEquipment.resynchronize(wearer, List.of(viewer));
        });
    }

    public void registerContributor(EquipmentOverrideContributor contributor) {
        contributors.addIfAbsent(contributor);
    }

    public void unregisterContributor(EquipmentOverrideContributor contributor) {
        contributors.remove(contributor);
    }

    public void refresh(UUID playerId) {
        if (!plugin.isEnabled() || playerId == null) {
            return;
        }
        dirtyPlayers.add(playerId);
        scheduleFlush();
    }

    public void refreshAll() {
        if (!Bukkit.isPrimaryThread()) {
            Bukkit.getScheduler().runTask(plugin, this::refreshAll);
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            dirtyPlayers.add(player.getUniqueId());
        }
        scheduleFlush();
    }

    public void joined(UUID playerId) {
        joiningPlayers.add(playerId);
        if (joinTask != null) {
            return;
        }
        joinTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            joinTask = null;
            viewerResolver.clear();
            for (UUID joinedId : joiningPlayers) {
                refresh(joinedId);
            }
            joiningPlayers.clear();
            refreshViewerSets();
        }, 5L);
    }

    public void forget(Player player) {
        dirtyPlayers.remove(player.getUniqueId());
        joiningPlayers.remove(player.getUniqueId());
        viewerResolver.clear();
        trims.forget(player.getUniqueId());
        packetEquipment.forget(player);
    }

    public void shutdown() {
        if (joinTask != null) {
            joinTask.cancel();
            joinTask = null;
        }
        joiningPlayers.clear();
        viewerResolver.clear();
        if (reconciliationTask != null) {
            reconciliationTask.cancel();
            reconciliationTask = null;
        }
        if (visibilityTask != null) {
            visibilityTask.cancel();
            visibilityTask = null;
        }
        if (Bukkit.isPrimaryThread()) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                actualEquipment.restoreAll(player);
            }
        }
        packetEquipment.close();
        dirtyPlayers.clear();
        flushScheduled.set(false);
        contributors.clear();
    }

    private void refreshNow(UUID playerId) {
        Player player = Bukkit.getPlayer(playerId);
        if (player == null || !player.isOnline() || player.isDead()) {
            return;
        }
        ContentSnapshot current = content.get();
        List<Player> viewers = viewers(player, current);
        Optional<PlayerCosmeticSnapshot> optionalProfile = profiles.onlineSnapshot(playerId);
        if (optionalProfile.isEmpty()) {
            actualEquipment.restoreAll(player);
            packetEquipment.remove(player, viewers);
            return;
        }

        PlayerCosmeticSnapshot profile = optionalProfile.get();
        actualEquipment.reconcile(player, profile, current,
                temporaryHeads == null ? Map.of() : temporaryHeads.actual(player, profile, current));
        EnumMap<EquipmentSlot, ItemStack> overrides = new EnumMap<>(EquipmentSlot.class);
        addVirtualCosmetics(player, profile, current, overrides);
        for (EquipmentOverrideContributor contributor : contributors) {
            try {
                contributor.contribute(player, profile, current, overrides);
            } catch (RuntimeException exception) {
                plugin.getLogger().severe("装备渲染贡献器执行失败：" + exception.getMessage());
            }
        }
        boolean changedTrim = trims.apply(player, profile.armorTrims(), current.armorTrims(), overrides);
        packetEquipment.publish(player, overrides, viewers);
        if (changedTrim) packetEquipment.synchronizeOwnEquipment(player);
    }
    void movableHead(UUID playerId, org.bukkit.inventory.ItemStack fallback) {
        Player player = Bukkit.getPlayer(playerId);
        if (player != null) actualEquipment.releaseMovable(player, gg.fotia.cosmetic.api.model.CosmeticSlot.HEAD, fallback);
    }

    private void addVirtualCosmetics(
            Player player,
            PlayerCosmeticSnapshot profile,
            ContentSnapshot current,
            Map<EquipmentSlot, ItemStack> overrides
    ) {
        for (CosmeticSlot slot : CosmeticSlot.values()) {
            EquipmentSlot equipmentSlot = EquipmentSlots.bukkit(slot);
            if (equipmentSlot == null) {
                continue;
            }
            RenderMode mode = current.displayPolicy().mode(
                    current.settings().serverId(),
                    player.getWorld().getName(),
                    slot
            );
            if (mode != RenderMode.VIRTUAL) {
                continue;
            }
            Optional<CosmeticDefinition> definition = CosmeticSelectionResolver.resolve(profile, slot, current);
            if (definition.isEmpty()) {
                continue;
            }
            current.itemFactory().build(definition.get().visualItem(), player, definition.get().icon().text())
                    .ifPresent(item -> overrides.put(equipmentSlot, item));
        }
    }

    private List<Player> viewers(Player wearer, ContentSnapshot current) {
        return viewerResolver.resolve(wearer, current).players();
    }

    private void scheduleFlush() {
        if (flushScheduled.compareAndSet(false, true)) {
            Bukkit.getScheduler().runTask(plugin, this::flushDirty);
        }
    }

    private void refreshViewerSets() {
        if (!Bukkit.isPrimaryThread()) {
            Bukkit.getScheduler().runTask(plugin, this::refreshViewerSets);
            return;
        }
        ContentSnapshot current = content.get();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (packetEquipment.tracks(player)) {
                packetEquipment.updateViewers(player, viewers(player, current));
            }
        }
    }

    private void flushDirty() {
        if (!Bukkit.isPrimaryThread()) {
            scheduleFlush();
            return;
        }
        flushScheduled.set(false);
        for (UUID playerId : dirtyPlayers.toArray(UUID[]::new)) {
            if (dirtyPlayers.remove(playerId)) {
                refreshNow(playerId);
            }
        }
        if (!dirtyPlayers.isEmpty()) {
            scheduleFlush();
        }
    }
}
