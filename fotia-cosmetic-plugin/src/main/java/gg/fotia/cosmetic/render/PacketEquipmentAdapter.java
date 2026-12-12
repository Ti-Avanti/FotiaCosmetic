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
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPlayerInventory;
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
    private final java.util.function.Predicate<UUID> concealsEquipment;
    private final ConcurrentHashMap<Integer, EquipmentSnapshot> snapshots = new ConcurrentHashMap<>();
    private final PacketListenerAbstract listener = new OutgoingEquipmentListener();
    private PacketListenerCommon registration;
    private PacketListenerCommon inventoryRegistration;
    private volatile Consumer<UUID> refreshInventory = ignored -> {};

    public PacketEquipmentAdapter(BiFunction<ItemStack, Player, ItemStack> clientItems) {
        this(clientItems, id -> false);
    }

    public PacketEquipmentAdapter(BiFunction<ItemStack, Player, ItemStack> clientItems, org.bukkit.plugin.Plugin plugin) {
        this(clientItems, FotiaVisionEquipmentMask.forPlugin(plugin));
    }

    private PacketEquipmentAdapter(BiFunction<ItemStack, Player, ItemStack> clientItems,
                                   java.util.function.Predicate<UUID> concealsEquipment) {
        this.clientItems = Objects.requireNonNull(clientItems, "clientItems");
        this.concealsEquipment = concealsEquipment;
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
            restorePreviousHand(wearer, previous, -1);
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
        int handSlot = overrides.containsKey(EquipmentSlot.HAND) ? wearer.getInventory().getHeldItemSlot() : -1;
        EquipmentSnapshot next = new EquipmentSnapshot(wearer.getUniqueId(), converted, currentViewerIds, handSlot);
        snapshots.put(wearer.getEntityId(), next);
        if (previous == null) {
            sendEquipment(wearer, converted, EquipmentSlots.standard(), viewers);
            return;
        }
        restorePreviousHand(wearer, previous, handSlot);

        HashSet<UUID> removedViewerIds = difference(previous.viewers(), currentViewerIds);
        sendEquipment(wearer, Map.of(), EquipmentSlots.standard(), onlinePlayers(removedViewerIds));

        HashSet<UUID> addedViewerIds = difference(currentViewerIds, previous.viewers());
        sendEquipment(wearer, converted, EquipmentSlots.standard(), onlinePlayers(addedViewerIds));

        List<EquipmentSlot> changedSlots = changedSlots(previous.overrides(), converted);
        if (handSlot >= 0 && handSlot != previous.handSlot() && !changedSlots.contains(EquipmentSlot.HAND)) {
            sendEquipment(wearer, converted, List.of(EquipmentSlot.HAND), List.of(wearer));
        }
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

    void synchronizeOwnSlot(Player wearer, int index) { SelfEquipmentUpdates.sendSlot(wearer, index, clientItems); }

    private void restorePreviousHand(Player wearer, EquipmentSnapshot previous, int handSlot) {
        if (previous.handSlot() >= 0 && previous.handSlot() != handSlot) {
            synchronizeOwnSlot(wearer, previous.handSlot());
        }
    }

    void synchronizeOwnEquipment(Player wearer) { SelfEquipmentUpdates.send(wearer, clientItems); }

    public void remove(Player wearer, Collection<Player> viewers) {
        EquipmentSnapshot previous = snapshots.remove(wearer.getEntityId());
        if (previous == null) {
            return;
        }
        restorePreviousHand(wearer, previous, -1);
        HashSet<UUID> resetViewerIds = new HashSet<>(previous.viewers());
        resetViewerIds.addAll(viewerIds(viewers));
        sendEquipment(wearer, Map.of(), EquipmentSlots.standard(), onlinePlayers(resetViewerIds));
    }

    public boolean tracks(Player wearer) {
        return snapshots.containsKey(wearer.getEntityId());
    }

    /** 交互只需要修复投影槽。替代原版换手状态包时，必须同时校正另一只手的真实物品。 */
    void repairProjections(Player wearer, Collection<Player> viewers) {
        EquipmentSnapshot snapshot = snapshots.get(wearer.getEntityId());
        if (snapshot == null) return;
        var slots = new ArrayList<EquipmentSlot>(snapshot.overrides().size());
        boolean hands = snapshot.handSlot() >= 0 || snapshot.overrides().containsKey(protocolSlot(EquipmentSlot.OFF_HAND));
        for (var slot : EquipmentSlots.standard()) {
            boolean hand = slot == EquipmentSlot.HAND || slot == EquipmentSlot.OFF_HAND;
            if (hand ? hands : snapshot.overrides().containsKey(protocolSlot(slot))) slots.add(slot);
        }
        sendEquipment(wearer, snapshot.overrides(), slots, viewers);
    }

    /** 新观察者开始追踪时补齐所有装备。 */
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
                new EquipmentSnapshot(previous.wearerId(), previous.overrides(), currentViewerIds, previous.handSlot())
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
        if (snapshot == null || user.getUUID() == null || !snapshot.viewers().contains(user.getUUID())) return Map.of();
        if (!concealsEquipment.test(user.getUUID())) return snapshot.overrides();
        var result = new EnumMap<com.github.retrooper.packetevents.protocol.player.EquipmentSlot,
                com.github.retrooper.packetevents.protocol.item.ItemStack>(
                        com.github.retrooper.packetevents.protocol.player.EquipmentSlot.class);
        result.putAll(snapshot.overrides());
        result.put(com.github.retrooper.packetevents.protocol.player.EquipmentSlot.HELMET, FotiaVisionEquipmentMask.blank());
        result.put(com.github.retrooper.packetevents.protocol.player.EquipmentSlot.OFF_HAND, FotiaVisionEquipmentMask.blank());
        return result;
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
            boolean self = viewer.getUniqueId().equals(wearer.getUniqueId());
            boolean masked = self && concealsEquipment.test(viewer.getUniqueId());
            ArrayList<Equipment> equipment = new ArrayList<>(slots.size());
            for (EquipmentSlot bukkitSlot : slots) {
                com.github.retrooper.packetevents.protocol.player.EquipmentSlot protocolSlot = protocolSlot(bukkitSlot);
                com.github.retrooper.packetevents.protocol.item.ItemStack item = masked && FotiaVisionEquipmentMask.covers(protocolSlot)
                        ? FotiaVisionEquipmentMask.blank() : overrides.get(protocolSlot);
                if (item == null) {
                    // 时装覆盖项已经渲染；其余真实装备必须补齐接收者的客户端模型。
                    ItemStack rendered = clientItems.apply(currentItem(wearer, bukkitSlot), viewer);
                    item = SpigotConversionUtil.fromBukkitItemStack(rendered);
                }
                // 自己换手时客户端可能已切到另一格，主手外观必须发往明确的快捷栏格子。
                if (self && bukkitSlot == EquipmentSlot.HAND) {
                    int index = wearer.getInventory().getHeldItemSlot();
                    PacketEvents.getAPI().getPlayerManager().sendPacket(viewer, new WrapperPlayServerSetPlayerInventory(index, item.copy()));
                    continue;
                }
                equipment.add(new Equipment(protocolSlot, item.copy()));
            }
            if (!equipment.isEmpty()) PacketEvents.getAPI().getPlayerManager().sendPacket(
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
            boolean self = snapshot.wearerId().equals(event.getUser().getUUID());
            boolean masked = self && concealsEquipment.test(snapshot.wearerId());
            for (Equipment entry : wrapper.getEquipment()) {
                if (masked && FotiaVisionEquipmentMask.covers(entry.getSlot())) {
                    rewritten.add(new Equipment(entry.getSlot(), FotiaVisionEquipmentMask.blank().copy()));
                    continue;
                }
                if (self && FotiaVisionEquipmentMask.isMask(entry.getItem())) {
                    rewritten.add(entry);
                    continue;
                }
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
            Set<UUID> viewers,
            int handSlot
    ) {
        private EquipmentSnapshot(UUID wearerId, Map<com.github.retrooper.packetevents.protocol.player.EquipmentSlot,
                com.github.retrooper.packetevents.protocol.item.ItemStack> overrides,
                Set<UUID> viewers, int handSlot) {
            EnumMap<com.github.retrooper.packetevents.protocol.player.EquipmentSlot,
                    com.github.retrooper.packetevents.protocol.item.ItemStack> copy =
                    new EnumMap<>(com.github.retrooper.packetevents.protocol.player.EquipmentSlot.class);
            overrides.forEach((slot, item) -> copy.put(slot, item.copy()));
            this.wearerId = wearerId;
            this.overrides = Map.copyOf(copy);
            this.viewers = Set.copyOf(viewers);
            this.handSlot = handSlot;
        }
    }
}
