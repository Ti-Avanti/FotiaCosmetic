package gg.fotia.cosmetic.accessory;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.world.Location;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityHeadLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VirtualAccessorySpawnPacketsTest {
    private static PacketEventsAPI<?> previous;

    @BeforeAll static void initializeCodec() {
        previous = PacketEvents.getAPI();
        var api = mock(PacketEventsAPI.class, withSettings().useConstructor().defaultAnswer(CALLS_REAL_METHODS));
        doReturn((com.github.retrooper.packetevents.manager.server.ServerManager) () -> ServerVersion.V_1_21_11)
                .when(api).getServerManager();
        PacketEvents.setAPI(api);
    }

    @AfterAll static void restoreCodec() { PacketEvents.setAPI(previous); }

    @Test void cloudMountedHelmetUsesTheLocalTorsoAngleWhileTheStandStaysLevel() {
        var back = new BackpackPosePackets(42, true);
        var pose = new BackpackPose(0, 64, 0, 93F, 80F, (byte) 82);
        var packets = new ArrayList<PacketWrapper<?>>();
        back.updatePose(packets, pose, true, true, true);
        var teleport = assertInstanceOf(WrapperPlayServerEntityTeleport.class, packets.getFirst());
        assertEquals(0F, teleport.getYaw());
        assertEquals(0F, teleport.getPitch());
        var metadata = assertInstanceOf(WrapperPlayServerEntityMetadata.class, packets.getLast()).getEntityMetadata().getFirst();
        assertEquals(16, metadata.getIndex());
        assertEquals(new Vector3f(0F, 80F, 0F), metadata.getValue());
        packets.clear();
        back.updatePose(packets, pose, true, false, true);
        assertTrue(packets.isEmpty());
        back.updatePose(packets, pose, false, false, true);
        assertEquals(1, packets.size());
        assertEquals(115.3125F, assertInstanceOf(WrapperPlayServerEntityHeadLook.class, packets.getFirst()).getHeadYaw());
    }

    @Test void armorStandIsNotAnAttackTargetFromItsFirstSpawn() {
        var data = metadataFor(EntityTypes.ARMOR_STAND);
        assertTrue(data.stream().anyMatch(field -> field.getIndex() == 15 && field.getType() == EntityDataTypes.BYTE
                && (((Byte) field.getValue()) & 0x10) != 0), "Armor stand marker flag missing");
    }

    @Test void leashAnchorOnlyReceivesTheSharedEntityFlags() {
        var data = metadataFor(EntityTypes.PUFFERFISH);
        assertEquals(2, data.size());
        assertTrue(data.stream().anyMatch(field -> field.getIndex() == 0 && Byte.valueOf((byte) 0x20).equals(field.getValue())));
        assertTrue(data.stream().anyMatch(field -> field.getIndex() == 5 && Boolean.TRUE.equals(field.getValue())));
    }

    private List<EntityData<?>> metadataFor(EntityType type) {
        var packets = VirtualAccessorySpawnPackets.create(72, UUID.randomUUID(), type, new Location(2, 69, 3, 0, 0));
        var spawn = assertInstanceOf(WrapperPlayServerSpawnEntity.class, packets.getFirst());
        var metadata = assertInstanceOf(WrapperPlayServerEntityMetadata.class, packets.getLast());
        assertEquals(type, spawn.getEntityType());
        assertEquals(spawn.getEntityId(), metadata.getEntityId());
        return metadata.getEntityMetadata();
    }
}
