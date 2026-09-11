package gg.fotia.cosmetic.accessory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class VirtualPassengerAdapterTest {
    @Test
    void appendsTheVirtualArmorStandWithoutDiscardingRealPassengers() {
        assertArrayEquals(
                new int[]{12, 34, 99},
                VirtualPassengerAdapter.mergePassengers(new int[]{12, 34}, 99)
        );
    }

    @Test
    void doesNotDuplicateTheVirtualArmorStand() {
        assertArrayEquals(
                new int[]{12, 99, 34},
                VirtualPassengerAdapter.mergePassengers(new int[]{12, 99, 34}, 99)
        );
    }
}
