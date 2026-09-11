package gg.fotia.cosmetic.accessory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BackOrientationTrackerTest {
    @Test
    void requestsAnImmediateCorrectionWhenThePlayerYawChanges() {
        BackOrientationTracker tracker = new BackOrientationTracker();

        tracker.shouldSynchronize(0.0F, false);

        assertTrue(tracker.shouldSynchronize(90.0F, false));
        assertFalse(tracker.shouldSynchronize(90.0F, false));
    }

    @Test
    void requestsAForcedKeepAliveWithoutResendingOrdinaryUnchangedTicks() {
        BackOrientationTracker tracker = new BackOrientationTracker();

        tracker.shouldSynchronize(-90.0F, false);

        assertFalse(tracker.shouldSynchronize(-90.0F, false));
        assertTrue(tracker.shouldSynchronize(-90.0F, true));
    }
}
