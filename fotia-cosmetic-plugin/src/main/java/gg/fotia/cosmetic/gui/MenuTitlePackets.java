package gg.fotia.cosmetic.gui;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerOpenWindow;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/** 使用服务端已分配的窗口 ID 更新完整标题，不经过旧颜色字符串或反射。 */
final class MenuTitlePackets extends PacketListenerAbstract implements AutoCloseable {
    private final Map<UUID, Window> windows = new ConcurrentHashMap<>();
    private final BiConsumer<Player, WrapperPlayServerOpenWindow> sender;
    private boolean registered;

    MenuTitlePackets() {
        this((player, packet) -> PacketEvents.getAPI().getPlayerManager().sendPacket(player, packet));
    }

    MenuTitlePackets(BiConsumer<Player, WrapperPlayServerOpenWindow> sender) {
        super(PacketListenerPriority.MONITOR);
        this.sender = sender;
    }

    void start() {
        if (!registered) {
            PacketEvents.getAPI().getEventManager().registerListener(this);
            registered = true;
        }
    }

    @Override public void onPacketSend(PacketSendEvent event) {
        if (event.isCancelled() || event.getUser() == null || event.getUser().getUUID() == null) return;
        UUID player = event.getUser().getUUID();
        if (event.getPacketType() == PacketType.Play.Server.OPEN_WINDOW) {
            var packet = new WrapperPlayServerOpenWindow(event);
            opened(player, packet.getContainerId(), packet.getType());
        } else if (event.getPacketType() == PacketType.Play.Server.CLOSE_WINDOW) {
            forget(player);
        }
    }

    void opened(UUID player, int id, int type) { windows.put(player, new Window(id, type)); }

    /** 由菜单主线程调用；网络线程只维护不可变窗口信息。 */
    boolean update(Player player, Component title) {
        Window window = windows.get(player.getUniqueId());
        if (window == null) return false;
        sender.accept(player, new WrapperPlayServerOpenWindow(window.id(), window.type(), title));
        // 客户端收到标题包后需要重发完整内容，避免未变化的槽位变空。
        player.updateInventory();
        return true;
    }

    void forget(UUID player) { windows.remove(player); }

    @Override public void close() {
        if (registered) PacketEvents.getAPI().getEventManager().unregisterListener(this);
        registered = false;
        windows.clear();
    }

    private record Window(int id, int type) { }
}
