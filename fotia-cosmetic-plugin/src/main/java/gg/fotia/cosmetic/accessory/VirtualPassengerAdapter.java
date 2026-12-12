package gg.fotia.cosmetic.accessory;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class VirtualPassengerAdapter extends PacketListenerAbstract {
    private final ConcurrentHashMap<Integer, ConcurrentHashMap<UUID, View>> vehicles = new ConcurrentHashMap<>();
    private PacketListenerCommon registration;

    VirtualPassengerAdapter() {
        super(PacketListenerPriority.HIGHEST);
    }

    void start() {
        if (registration == null) registration = PacketEvents.getAPI().getEventManager().registerListener(this);
    }

    View watch(int vehicle, UUID viewer, int standId, boolean intercept) {
        var view = new View(standId, intercept);
        vehicles.computeIfAbsent(vehicle, ignored -> new ConcurrentHashMap<>()).put(viewer, view);
        return view;
    }

    void forget(int vehicle, UUID viewer, View view) {
        vehicles.computeIfPresent(vehicle, (ignored, views) -> {
            views.remove(viewer, view);
            return views.isEmpty() ? null : views;
        });
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (event.isCancelled() || event.getPacketType() != PacketType.Play.Server.SET_PASSENGERS || vehicles.isEmpty()) return;
        var packet = new WrapperPlayServerSetPassengers(event);
        var views = vehicles.get(packet.getEntityId());
        UUID id = event.getUser().getUUID();
        View view = views == null || id == null ? null : views.get(id);
        if (view == null) return;
        int[] original = packet.getPassengers();
        int[] rewritten = view.observe(original);
        if (rewritten != original) {
            packet.setPassengers(rewritten);
            event.markForReEncode(true);
        }
    }

    void close() {
        if (registration != null) {
            PacketEvents.getAPI().getEventManager().unregisterListener(registration);
            registration = null;
        }
        vehicles.clear();
    }

    static final class View {
        private final int standId;
        private final boolean intercept;
        private volatile boolean ready;
        private volatile int[] lastExternal;
        boolean hadChildren;

        View(int standId, boolean intercept) {
            this.standId = standId;
            this.intercept = intercept;
        }

        void spawned() {
            ready = true;
        }

        int[] passengers(Player vehicle) {
            int[] last = lastExternal;
            return last != null ? last : vehicle.getPassengers().stream().mapToInt(Entity::getEntityId).toArray();
        }

        int[] observe(int[] original) {
            for (int id : original) {
                if (id == standId) return original;
            }
            lastExternal = original.clone();
            if (!intercept || !ready) return original;
            int[] result = new int[original.length + 1];
            result[0] = standId;
            System.arraycopy(original, 0, result, 1, original.length);
            return result;
        }
    }
}
