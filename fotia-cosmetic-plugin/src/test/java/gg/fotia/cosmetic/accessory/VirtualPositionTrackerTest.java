package gg.fotia.cosmetic.accessory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VirtualPositionTrackerTest {
    @Test
    void accumulatesSubThresholdVerticalMovementInsteadOfDiscardingIt() {
        VirtualPositionTracker tracker = new VirtualPositionTracker();
        assertEquals(
                VirtualPositionTracker.MovementType.ABSOLUTE,
                tracker.advance(0.0D, 64.0D, 0.0D, 0.0F, 0.0F).type()
        );

        double targetY = 64.0D;
        int packets = 0;
        for (int index = 0; index < 10_000; index++) {
            targetY += 0.0002D;
            if (tracker.advance(0.0D, targetY, 0.0D, 0.0F, 0.0F).sent()) {
                packets++;
            }
        }

        assertTrue(packets < 10_000, "sub-threshold movement should still be coalesced");
        assertEquals(targetY, tracker.y(), 0.001D);
    }

    @Test
    void carriesProtocolQuantizationRemainderIntoLaterRelativePackets() {
        VirtualPositionTracker tracker = new VirtualPositionTracker();
        tracker.advance(0.0D, 100.0D, 0.0D, 0.0F, 0.0F);

        double targetY = 100.0D;
        for (int index = 0; index < 1_000; index++) {
            targetY += 0.1001D;
            tracker.advance(0.0D, targetY, 0.0D, 0.0F, 0.0F);
        }

        assertEquals(targetY, tracker.y(), 1.0D / 4096.0D);
    }
}
