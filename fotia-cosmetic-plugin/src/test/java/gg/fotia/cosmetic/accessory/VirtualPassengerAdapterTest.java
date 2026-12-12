package gg.fotia.cosmetic.accessory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class VirtualPassengerAdapterTest {
    @Test
    void interceptionStartsAfterSpawnAndPrependsTheStandOnlyOnce() {
        var view = new VirtualPassengerAdapter.View(99, true);
        int[] original = {12, 34};
        assertSame(original, view.observe(original));
        view.spawned();
        int[] mounted = view.observe(original);
        assertArrayEquals(new int[]{99, 12, 34}, mounted);
        original[0] = 123;
        assertSame(mounted, view.observe(mounted));
        assertArrayEquals(new int[]{12, 34}, view.passengers(null));
        assertArrayEquals(new int[]{99}, view.observe(new int[0]));
        assertArrayEquals(new int[0], view.passengers(null));
    }

    @Test
    void ownerOfFirstPersonChainAndDefaultModePreserveTheExternalPacket() {
        var view = new VirtualPassengerAdapter.View(99, false);
        view.spawned();
        int[] external = {24};
        assertSame(external, view.observe(external));
        assertArrayEquals(new int[]{24}, view.passengers(null));
    }
}
