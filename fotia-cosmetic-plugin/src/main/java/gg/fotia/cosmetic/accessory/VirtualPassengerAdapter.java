package gg.fotia.cosmetic.accessory;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class VirtualPassengerAdapter {
    private final ConcurrentHashMap<Integer, PassengerSnapshot> snapshots = new ConcurrentHashMap<>();
    private final PacketListenerAbstract listener = new OutgoingPassengerListener();
    private PacketListenerCommon registration;

    void start() {
        if (registration == null) {
            registration = PacketEvents.getAPI().getEventManager().registerListener(listener);
        }
    }

    void publish(int vehicleId, int passengerId, Set<UUID> viewers) {
        if (viewers.isEmpty()) {
            snapshots.remove(vehicleId);
            return;
        }
        snapshots.put(vehicleId, new PassengerSnapshot(passengerId, Set.copyOf(viewers)));
    }

    void synchronize(Player viewer, Player vehicle) {
        int[] serverPassengers = vehicle.getPassengers().stream()
                .mapToInt(Entity::getEntityId)
                .toArray();
        PassengerSnapshot snapshot = snapshots.get(vehicle.getEntityId());
        int[] visiblePassengers = snapshot != null && snapshot.viewers().contains(viewer.getUniqueId())
                ? mergePassengers(serverPassengers, snapshot.passengerId())
                : serverPassengers;
        PacketEvents.getAPI().getPlayerManager().sendPacket(
                viewer,
                new WrapperPlayServerSetPassengers(vehicle.getEntityId(), visiblePassengers)
        );
    }

    void close() {
        if (registration != null) {
            PacketEvents.getAPI().getEventManager().unregisterListener(registration);
            registration = null;
        }
        snapshots.clear();
    }

    static int[] mergePassengers(int[] passengers, int virtualPassenger) {
        for (int passenger : passengers) {
            if (passenger == virtualPassenger) {
                return passengers.clone();
            }
        }
        int[] merged = Arrays.copyOf(passengers, passengers.length + 1);
        merged[passengers.length] = virtualPassenger;
        return merged;
    }

    private final class OutgoingPassengerListener extends PacketListenerAbstract {
        @Override
        public void onPacketSend(PacketSendEvent event) {
            if (event.getPacketType() != PacketType.Play.Server.SET_PASSENGERS) {
                return;
            }
            WrapperPlayServerSetPassengers wrapper = new WrapperPlayServerSetPassengers(event);
            PassengerSnapshot snapshot = snapshots.get(wrapper.getEntityId());
            UUID viewerId = event.getUser().getUUID();
            if (snapshot == null || viewerId == null || !snapshot.viewers().contains(viewerId)) {
                return;
            }
            int[] current = wrapper.getPassengers();
            int[] rewritten = mergePassengers(current, snapshot.passengerId());
            if (!Arrays.equals(current, rewritten)) {
                wrapper.setPassengers(rewritten);
                event.markForReEncode(true);
            }
        }
    }

    private record PassengerSnapshot(int passengerId, Set<UUID> viewers) {
    }
}
