package gg.fotia.cosmetic.render;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.Equipment;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerWindowItems;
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

public final class PacketEquipmentAdapter {
    private final ConcurrentHashMap<Integer, EquipmentSnapshot> snapshots = new ConcurrentHashMap<>();
    private final PacketListenerAbstract listener = new OutgoingEquipmentListener();
    private PacketListenerCommon registration;

    public void start() {
        if (registration == null) {
            registration = PacketEvents.getAPI().getEventManager().registerListener(listener);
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
        EquipmentSnapshot next = new EquipmentSnapshot(converted, currentViewerIds);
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
                new EquipmentSnapshot(previous.overrides(), currentViewerIds)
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
        snapshots.clear();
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
        ArrayList<Equipment> equipment = new ArrayList<>(slots.size());
        for (EquipmentSlot bukkitSlot : slots) {
            com.github.retrooper.packetevents.protocol.player.EquipmentSlot protocolSlot = protocolSlot(bukkitSlot);
            com.github.retrooper.packetevents.protocol.item.ItemStack item = overrides.get(protocolSlot);
            if (item == null) {
                item = SpigotConversionUtil.fromBukkitItemStack(currentItem(wearer, bukkitSlot));
            }
            equipment.add(new Equipment(protocolSlot, item.copy()));
        }
        List<Equipment> payload = List.copyOf(equipment);
        for (Player viewer : viewers) {
            PacketEvents.getAPI().getPlayerManager().sendPacket(
                    viewer,
                    new WrapperPlayServerEntityEquipment(wearer.getEntityId(), payload)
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
                return;
            }
            if (event.getPacketType() == PacketType.Play.Server.SET_SLOT) {
                rewriteSelfSetSlot(event);
                return;
            }
            if (event.getPacketType() == PacketType.Play.Server.WINDOW_ITEMS) {
                rewriteSelfWindowItems(event);
            }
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

        private void rewriteSelfSetSlot(PacketSendEvent event) {
            EquipmentSnapshot snapshot = selfSnapshot(event);
            if (snapshot == null) {
                return;
            }
            WrapperPlayServerSetSlot wrapper = new WrapperPlayServerSetSlot(event);
            SelfInventoryProjection.projectedItem(
                    wrapper.getWindowId(),
                    wrapper.getSlot(),
                    snapshot.overrides()
            ).ifPresent(item -> {
                wrapper.setItem(item.copy());
                event.markForReEncode(true);
            });
        }

        private void rewriteSelfWindowItems(PacketSendEvent event) {
            EquipmentSnapshot snapshot = selfSnapshot(event);
            if (snapshot == null) {
                return;
            }
            WrapperPlayServerWindowItems wrapper = new WrapperPlayServerWindowItems(event);
            List<com.github.retrooper.packetevents.protocol.item.ItemStack> current = wrapper.getItems();
            List<com.github.retrooper.packetevents.protocol.item.ItemStack> projected =
                    SelfInventoryProjection.projectedItems(
                            wrapper.getWindowId(),
                            current,
                            snapshot.overrides(),
                            item -> item.copy()
                    );
            if (projected == current) {
                return;
            }
            wrapper.setItems(projected);
            event.markForReEncode(true);
        }

        private EquipmentSnapshot selfSnapshot(PacketSendEvent event) {
            EquipmentSnapshot snapshot = snapshots.get(event.getUser().getEntityId());
            return visibleTo(event, snapshot) ? snapshot : null;
        }

        private boolean visibleTo(PacketSendEvent event, EquipmentSnapshot snapshot) {
            UUID viewerId = event.getUser().getUUID();
            return snapshot != null && viewerId != null && snapshot.viewers().contains(viewerId);
        }
    }

    private record EquipmentSnapshot(
            Map<com.github.retrooper.packetevents.protocol.player.EquipmentSlot,
                    com.github.retrooper.packetevents.protocol.item.ItemStack> overrides,
            Set<UUID> viewers
    ) {
        private EquipmentSnapshot(Map<com.github.retrooper.packetevents.protocol.player.EquipmentSlot,
                com.github.retrooper.packetevents.protocol.item.ItemStack> overrides,
                Set<UUID> viewers) {
            EnumMap<com.github.retrooper.packetevents.protocol.player.EquipmentSlot,
                    com.github.retrooper.packetevents.protocol.item.ItemStack> copy =
                    new EnumMap<>(com.github.retrooper.packetevents.protocol.player.EquipmentSlot.class);
            overrides.forEach((slot, item) -> copy.put(slot, item.copy()));
            this.overrides = Map.copyOf(copy);
            this.viewers = Set.copyOf(viewers);
        }
    }
}
