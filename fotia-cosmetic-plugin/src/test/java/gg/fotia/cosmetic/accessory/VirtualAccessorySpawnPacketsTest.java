package gg.fotia.cosmetic.accessory;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.world.Location;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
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
