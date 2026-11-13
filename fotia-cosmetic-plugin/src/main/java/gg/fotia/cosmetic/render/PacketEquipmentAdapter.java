package gg.fotia.cosmetic.render;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.Equipment;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityStatus;
import com.github.retrooper.packetevents.protocol.player.User;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.Consumer;

public final class PacketEquipmentAdapter {
    private static final int SWAP_HANDS_STATUS = 55;
    private final BiFunction<ItemStack, Player, ItemStack> clientItems;
    private final ConcurrentHashMap<Integer, EquipmentSnapshot> snapshots = new ConcurrentHashMap<>();
    private final PacketListenerAbstract listener = new OutgoingEquipmentListener();
    private PacketListenerCommon registration;
    private PacketListenerCommon inventoryRegistration;
    private volatile Consumer<UUID> refreshInventory = ignored -> {};

    public PacketEquipmentAdapter(BiFunction<ItemStack, Player, ItemStack> clientItems) {
        this.clientItems = Objects.requireNonNull(clientItems, "clientItems");
    }

    public void start(Consumer<UUID> refreshInventory) {
        if (registration == null) {
            this.refreshInventory = Objects.requireNonNull(refreshInventory, "refreshInventory");
            registration = PacketEvents.getAPI().getEventManager().registerListener(listener);
            inventoryRegistration = PacketEvents.getAPI().getEventManager().registerListener(
                    new SelfInventoryPacketListener(this::selfOverrides, refreshInventory));
        }
    }

    public void publish(
            Player wearer,
            Map<EquipmentSlot, ItemStack> overrides,
            Collection<Player> viewers
    ) {
        Set<UUID> currentViewerIds = viewerIds(viewers);
        EquipmentSnapshot previous = snapshots.get(wearer.getEntityId());
        if (overrides.isEmpty()) {
            if (previous == null || !snapshots.remove(wearer.getEntityId(), previous)) {
                return;
            }
            HashSet<UUID> resetViewerIds = new HashSet<>(previous.viewers());
            resetViewerIds.addAll(currentViewerIds);
            sendEquipment(wearer, Map.of(), EquipmentSlots.standard(), onlinePlayers(resetViewerIds));
            return;
        }

        EnumMap<com.github.retrooper.packetevents.protocol.player.EquipmentSlot,
                com.github.retrooper.packetevents.protocol.item.ItemStack> converted =
                new EnumMap<>(com.github.retrooper.packetevents.protocol.player.EquipmentSlot.class);
        overrides.forEach((slot, item) -> converted.put(
                protocolSlot(slot),
                SpigotConversionUtil.fromBukkitItemStack(item).copy()
        ));
        EquipmentSnapshot next = new EquipmentSnapshot(wearer.getUniqueId(), converted, currentViewerIds);
        snapshots.put(wearer.getEntityId(), next);
        if (previous == null) {
            sendEquipment(wearer, converted, EquipmentSlots.standard(), viewers);
            return;
        }

        HashSet<UUID> removedViewerIds = difference(previous.viewers(), currentViewerIds);
        sendEquipment(wearer, Map.of(), EquipmentSlots.standard(), onlinePlayers(removedViewerIds));

        HashSet<UUID> addedViewerIds = difference(currentViewerIds, previous.viewers());
        sendEquipment(wearer, converted, EquipmentSlots.standard(), onlinePlayers(addedViewerIds));

        List<EquipmentSlot> changedSlots = changedSlots(previous.overrides(), converted);
        if (!changedSlots.isEmpty()) {
            ArrayList<Player> retainedViewers = new ArrayList<>(viewers.size());
            for (Player viewer : viewers) {
                if (!addedViewerIds.contains(viewer.getUniqueId())) {
                    retainedViewers.add(viewer);
                }
            }
            sendEquipment(wearer, converted, changedSlots, retainedViewers);
        }
    }

    public void remove(Player wearer, Collection<Player> viewers) {
        EquipmentSnapshot previous = snapshots.remove(wearer.getEntityId());
        if (previous == null) {
            return;
        }
        HashSet<UUID> resetViewerIds = new HashSet<>(previous.viewers());
        resetViewerIds.addAll(viewerIds(viewers));
        sendEquipment(wearer, Map.of(), EquipmentSlots.standard(), onlinePlayers(resetViewerIds));
    }

    public boolean tracks(Player wearer) {
        return snapshots.containsKey(wearer.getEntityId());
    }

    /** 主线程在交互后补发完整装备，修正旁观端预测及换手状态；保留日常刷新按差异发送的优化。 */
    public void resynchronize(Player wearer, Collection<Player> viewers) {
        EquipmentSnapshot snapshot = snapshots.get(wearer.getEntityId());
        if (snapshot != null) {
            sendEquipment(wearer, snapshot.overrides(), EquipmentSlots.standard(), viewers);
        }
    }

    public void updateViewers(Player wearer, Collection<Player> viewers) {
        EquipmentSnapshot previous = snapshots.get(wearer.getEntityId());
        if (previous == null) {
            return;
        }
        Set<UUID> currentViewerIds = viewerIds(viewers);
        if (previous.viewers().equals(currentViewerIds)) {
            return;
        }

        HashSet<UUID> removedViewerIds = difference(previous.viewers(), currentViewerIds);
        sendEquipment(wearer, Map.of(), EquipmentSlots.standard(), onlinePlayers(removedViewerIds));

        HashSet<UUID> addedViewerIds = difference(currentViewerIds, previous.viewers());
        sendEquipment(wearer, previous.overrides(), EquipmentSlots.standard(), onlinePlayers(addedViewerIds));
        snapshots.replace(
                wearer.getEntityId(),
                previous,
                new EquipmentSnapshot(previous.wearerId(), previous.overrides(), currentViewerIds)
        );
    }

    public void forget(Player wearer) {
        snapshots.remove(wearer.getEntityId());
    }

    public void close() {
        if (registration != null) {
            PacketEvents.getAPI().getEventManager().unregisterListener(registration);
            registration = null;
        }
        if (inventoryRegistration != null) {
            PacketEvents.getAPI().getEventManager().unregisterListener(inventoryRegistration);
            inventoryRegistration = null;
        }
        snapshots.clear();
        refreshInventory = ignored -> {};
    }

    private Map<com.github.retrooper.packetevents.protocol.player.EquipmentSlot,
            com.github.retrooper.packetevents.protocol.item.ItemStack> selfOverrides(User user) {
        EquipmentSnapshot snapshot = snapshots.get(user.getEntityId());
        return snapshot != null && user.getUUID() != null && snapshot.viewers().contains(user.getUUID())
                ? snapshot.overrides() : Map.of();
    }

    private void sendEquipment(
            Player wearer,
            Map<com.github.retrooper.packetevents.protocol.player.EquipmentSlot,
                    com.github.retrooper.packetevents.protocol.item.ItemStack> overrides,
            Collection<EquipmentSlot> slots,
            Collection<Player> viewers
    ) {
        if (viewers.isEmpty() || slots.isEmpty()) {
            return;
        }
        for (Player viewer : viewers) {
            ArrayList<Equipment> equipment = new ArrayList<>(slots.size());
            for (EquipmentSlot bukkitSlot : slots) {
                com.github.retrooper.packetevents.protocol.player.EquipmentSlot protocolSlot = protocolSlot(bukkitSlot);
                com.github.retrooper.packetevents.protocol.item.ItemStack item = overrides.get(protocolSlot);
                if (item == null) {
                    // 时装覆盖项已经渲染；其余真实装备必须补齐接收者的客户端模型。
                    ItemStack rendered = clientItems.apply(currentItem(wearer, bukkitSlot), viewer);
                    item = SpigotConversionUtil.fromBukkitItemStack(rendered);
                }
                equipment.add(new Equipment(protocolSlot, item.copy()));
            }
            PacketEvents.getAPI().getPlayerManager().sendPacket(
                    viewer,
                    new WrapperPlayServerEntityEquipment(wearer.getEntityId(), List.copyOf(equipment))
            );
        }
    }

    private Set<UUID> viewerIds(Collection<Player> viewers) {
        HashSet<UUID> ids = new HashSet<>(Math.max(16, viewers.size() * 2));
        for (Player viewer : viewers) {
            ids.add(viewer.getUniqueId());
        }
        return ids;
    }

    private HashSet<UUID> difference(Set<UUID> left, Set<UUID> right) {
        HashSet<UUID> difference = new HashSet<>(left);
        difference.removeAll(right);
        return difference;
    }

    private List<Player> onlinePlayers(Set<UUID> playerIds) {
        ArrayList<Player> players = new ArrayList<>(playerIds.size());
        for (UUID playerId : playerIds) {
            Player player = org.bukkit.Bukkit.getPlayer(playerId);
            if (player != null) {
                players.add(player);
            }
        }
        return players;
    }

    private List<EquipmentSlot> changedSlots(
            Map<com.github.retrooper.packetevents.protocol.player.EquipmentSlot,
                    com.github.retrooper.packetevents.protocol.item.ItemStack> previous,
            Map<com.github.retrooper.packetevents.protocol.player.EquipmentSlot,
                    com.github.retrooper.packetevents.protocol.item.ItemStack> current
    ) {
        ArrayList<EquipmentSlot> changed = new ArrayList<>();
        for (EquipmentSlot slot : EquipmentSlots.standard()) {
            com.github.retrooper.packetevents.protocol.player.EquipmentSlot protocolSlot = protocolSlot(slot);
            if (!Objects.equals(previous.get(protocolSlot), current.get(protocolSlot))) {
                changed.add(slot);
            }
        }
        return changed;
    }

    private ItemStack currentItem(Player player, EquipmentSlot slot) {
        return switch (slot) {
            case HAND -> player.getInventory().getItemInMainHand();
            case OFF_HAND -> player.getInventory().getItemInOffHand();
            case FEET -> player.getInventory().getBoots();
            case LEGS -> player.getInventory().getLeggings();
            case CHEST -> player.getInventory().getChestplate();
            case HEAD -> player.getInventory().getHelmet();
            default -> ItemStack.empty();
        };
    }

    private com.github.retrooper.packetevents.protocol.player.EquipmentSlot protocolSlot(EquipmentSlot slot) {
        return switch (slot) {
            case HAND -> com.github.retrooper.packetevents.protocol.player.EquipmentSlot.MAIN_HAND;
            case OFF_HAND -> com.github.retrooper.packetevents.protocol.player.EquipmentSlot.OFF_HAND;
            case FEET -> com.github.retrooper.packetevents.protocol.player.EquipmentSlot.BOOTS;
            case LEGS -> com.github.retrooper.packetevents.protocol.player.EquipmentSlot.LEGGINGS;
            case CHEST -> com.github.retrooper.packetevents.protocol.player.EquipmentSlot.CHEST_PLATE;
            case HEAD -> com.github.retrooper.packetevents.protocol.player.EquipmentSlot.HELMET;
            default -> throw new IllegalArgumentException("不支持的装备槽位：" + slot);
        };
    }

    private final class OutgoingEquipmentListener extends PacketListenerAbstract {
        private OutgoingEquipmentListener() {
            super(PacketListenerPriority.HIGHEST);
        }

        @Override
        public void onPacketSend(PacketSendEvent event) {
            if (event.getPacketType() == PacketType.Play.Server.ENTITY_EQUIPMENT) {
                rewriteEntityEquipment(event);
            } else if (event.getPacketType() == PacketType.Play.Server.ENTITY_STATUS) {
                protectHandSwap(event);
            }
        }

        private void protectHandSwap(PacketSendEvent event) {
            var packet = new WrapperPlayServerEntityStatus(event);
            if (packet.getStatus() != SWAP_HANDS_STATUS) return;
            EquipmentSnapshot snapshot = snapshots.get(packet.getEntityId());
            if (!visibleTo(event, snapshot)) return;
            var overrides = snapshot.overrides();
            if (!overrides.containsKey(com.github.retrooper.packetevents.protocol.player.EquipmentSlot.MAIN_HAND)
                    && !overrides.containsKey(com.github.retrooper.packetevents.protocol.player.EquipmentSlot.OFF_HAND)) return;
            // 原版用状态 55 代替双手装备包；旁观客户端会交换已经覆盖的时装，必须改为显式补发。
            event.setCancelled(true);
            refreshInventory.accept(snapshot.wearerId());
        }

        private void rewriteEntityEquipment(PacketSendEvent event) {
            WrapperPlayServerEntityEquipment wrapper = new WrapperPlayServerEntityEquipment(event);
            EquipmentSnapshot snapshot = snapshots.get(wrapper.getEntityId());
            if (!visibleTo(event, snapshot)) {
                return;
            }
            List<Equipment> rewritten = new ArrayList<>(wrapper.getEquipment().size());
            for (Equipment entry : wrapper.getEquipment()) {
                com.github.retrooper.packetevents.protocol.item.ItemStack override =
                        snapshot.overrides().get(entry.getSlot());
                rewritten.add(new Equipment(
                        entry.getSlot(),
                        (override == null ? entry.getItem() : override).copy()
                ));
            }
            wrapper.setEquipment(rewritten);
            event.markForReEncode(true);
        }

        private boolean visibleTo(PacketSendEvent event, EquipmentSnapshot snapshot) {
            UUID viewerId = event.getUser().getUUID();
            return snapshot != null && viewerId != null && snapshot.viewers().contains(viewerId);
        }
    }

    private record EquipmentSnapshot(
            UUID wearerId,
            Map<com.github.retrooper.packetevents.protocol.player.EquipmentSlot,
                    com.github.retrooper.packetevents.protocol.item.ItemStack> overrides,
            Set<UUID> viewers
    ) {
        private EquipmentSnapshot(UUID wearerId, Map<com.github.retrooper.packetevents.protocol.player.EquipmentSlot,
                com.github.retrooper.packetevents.protocol.item.ItemStack> overrides,
                Set<UUID> viewers) {
            EnumMap<com.github.retrooper.packetevents.protocol.player.EquipmentSlot,
                    com.github.retrooper.packetevents.protocol.item.ItemStack> copy =
                    new EnumMap<>(com.github.retrooper.packetevents.protocol.player.EquipmentSlot.class);
            overrides.forEach((slot, item) -> copy.put(slot, item.copy()));
            this.wearerId = wearerId;
            this.overrides = Map.copyOf(copy);
            this.viewers = Set.copyOf(viewers);
        }
    }
}
