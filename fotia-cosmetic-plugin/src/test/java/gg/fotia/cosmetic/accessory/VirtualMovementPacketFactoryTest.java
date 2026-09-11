package gg.fotia.cosmetic.accessory;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.injector.ChannelInjector;
import com.github.retrooper.packetevents.manager.player.PlayerManager;
import com.github.retrooper.packetevents.manager.protocol.ProtocolManager;
import com.github.retrooper.packetevents.manager.server.ServerManager;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.netty.NettyManager;
import com.github.retrooper.packetevents.protocol.entity.EntityPositionData;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityPositionSync;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRelativeMoveAndRotation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class VirtualMovementPacketFactoryTest {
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
    void absoluteMovementSynchronizesTheClientRelativePositionBase() {
        VirtualPositionTracker tracker = new VirtualPositionTracker();
        VirtualPositionTracker.Movement movement = tracker.advance(
                10.25D,
                102.8D,
                -4.5D,
                45.0F,
                12.0F
        );

        PacketWrapper<?> packet = VirtualMovementPacketFactory.create(42, movement);

        WrapperPlayServerEntityPositionSync sync = assertInstanceOf(
                WrapperPlayServerEntityPositionSync.class,
                packet
        );
        EntityPositionData values = sync.getValues();
        assertEquals(42, sync.getId());
        assertEquals(new Vector3d(10.25D, 102.8D, -4.5D), values.getPosition());
        assertEquals(Vector3d.zero(), values.getDeltaMovement());
        assertEquals(45.0F, values.getYaw());
        assertEquals(12.0F, values.getPitch());
        assertEquals(false, sync.isOnGround());
    }

    @Test
    void ordinaryMovementKeepsUsingTheCompactRelativePacket() {
        VirtualPositionTracker tracker = new VirtualPositionTracker();
        tracker.advance(10.0D, 100.0D, -4.0D, 0.0F, 0.0F);
        VirtualPositionTracker.Movement movement = tracker.advance(
                10.25D,
                101.0D,
                -3.5D,
                15.0F,
                5.0F
        );

        PacketWrapper<?> packet = VirtualMovementPacketFactory.create(73, movement);

        WrapperPlayServerEntityRelativeMoveAndRotation relative = assertInstanceOf(
                WrapperPlayServerEntityRelativeMoveAndRotation.class,
                packet
        );
        assertEquals(73, relative.getEntityId());
        assertEquals(0.25D, relative.getDeltaX());
        assertEquals(1.0D, relative.getDeltaY());
        assertEquals(0.5D, relative.getDeltaZ());
        assertEquals(15.0F, relative.getYaw());
        assertEquals(5.0F, relative.getPitch());
        assertEquals(false, relative.isOnGround());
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
