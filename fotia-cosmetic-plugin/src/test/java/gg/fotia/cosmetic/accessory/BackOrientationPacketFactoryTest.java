package gg.fotia.cosmetic.accessory;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.injector.ChannelInjector;
import com.github.retrooper.packetevents.manager.player.PlayerManager;
import com.github.retrooper.packetevents.manager.protocol.ProtocolManager;
import com.github.retrooper.packetevents.manager.server.ServerManager;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.netty.NettyManager;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityHeadLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class BackOrientationPacketFactoryTest {
    private static PacketEventsAPI<?> previousApi;

    @BeforeAll
    static void initializePacketEventsVersion() {
        previousApi = PacketEvents.getAPI();
        PacketEvents.setAPI(new TestPacketEventsApi());
    }

    @AfterAll
    static void restorePacketEventsApi() {
        PacketEvents.setAPI(previousApi);
    }

    @Test
    void keepsTheArmorStandBodyAndHelmetFacingThePlayerYaw() {
        List<PacketWrapper<?>> packets = BackOrientationPacketFactory.create(
                42,
                new Vector3d(10.25D, 64.5D, -4.75D),
                -135.0F
        );

        assertEquals(2, packets.size());
        WrapperPlayServerEntityTeleport body = assertInstanceOf(
                WrapperPlayServerEntityTeleport.class,
                packets.getFirst()
        );
        assertEquals(42, body.getEntityId());
        assertEquals(new Vector3d(10.25D, 64.5D, -4.75D), body.getPosition());
        assertEquals(Vector3d.zero(), body.getDeltaMovement());
        assertEquals(-135.0F, body.getYaw());
        assertEquals(0.0F, body.getPitch());

        WrapperPlayServerEntityHeadLook head = assertInstanceOf(
                WrapperPlayServerEntityHeadLook.class,
                packets.getLast()
        );
        assertEquals(42, head.getEntityId());
        assertEquals(-135.0F, head.getHeadYaw());
    }

    private static final class TestPacketEventsApi extends PacketEventsAPI<Object> {
        private final ServerManager serverManager = () -> ServerVersion.V_1_21_11;

        @Override
        public boolean isLoaded() {
            return true;
        }

        @Override
        public void init() {
        }

        @Override
        public boolean isInitialized() {
            return true;
        }

        @Override
        public boolean isTerminated() {
            return false;
        }

        @Override
        public Object getPlugin() {
            return null;
        }

        @Override
        public ServerManager getServerManager() {
            return serverManager;
        }

        @Override
        public ProtocolManager getProtocolManager() {
            return null;
        }

        @Override
        public PlayerManager getPlayerManager() {
            return null;
        }

        @Override
        public NettyManager getNettyManager() {
            return null;
        }

        @Override
        public ChannelInjector getInjector() {
            return null;
        }
    }
}
