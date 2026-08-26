package gg.fotia.cosmetic.benchmark;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccessoryEngineContractTest {
    private final AccessoryWorkloadEngine hmc = new HmcAccessoryEngine();
    private final AccessoryWorkloadEngine fotia = new FotiaVirtualAccessoryEngine();

    @Test
    void movingBackCountsHmcPerMoveAndFotiaAtConfiguredInterval() {
        AccessoryScenario scenario = new AccessoryScenario(
                AccessoryScenario.Loadout.BACK,
                AccessoryScenario.Activity.MOVING,
                1,
                2,
                4,
                2,
                20,
                20
        );

        AccessoryMetrics hmcMetrics = hmc.run(scenario);
        AccessoryMetrics fotiaMetrics = fotia.run(scenario);

        assertEquals(20L, hmcMetrics.packetCount());
        assertEquals(430L, hmcMetrics.protocolBytes());
        assertEquals(4L, fotiaMetrics.packetCount());
        assertEquals(60L, fotiaMetrics.protocolBytes());
        assertEquivalentState(hmcMetrics, fotiaMetrics);
    }

    @Test
    void movingLeadBalloonIncludesHmcLeashButFotiaOnlyTeleportsEntities() {
        AccessoryScenario scenario = new AccessoryScenario(
                AccessoryScenario.Loadout.BALLOON,
                AccessoryScenario.Activity.MOVING,
                1,
                2,
                4,
                2,
                20,
                20
        );

        AccessoryMetrics hmcMetrics = hmc.run(scenario);
        AccessoryMetrics fotiaMetrics = fotia.run(scenario);

        assertEquals(24L, hmcMetrics.packetCount());
        assertEquals(624L, hmcMetrics.protocolBytes());
        assertEquals(8L, fotiaMetrics.packetCount());
        assertEquals(120L, fotiaMetrics.protocolBytes());
        assertEquivalentState(hmcMetrics, fotiaMetrics);
    }

    @Test
    void walkingLeadBalloonModelsBothRenderersAtTwoTickMovementCadence() {
        AccessoryScenario scenario = new AccessoryScenario(
                AccessoryScenario.Loadout.BALLOON,
                AccessoryScenario.Activity.WALKING,
                1,
                2,
                4,
                2,
                20,
                20
        );

        AccessoryMetrics hmcMetrics = hmc.run(scenario);
        AccessoryMetrics fotiaMetrics = fotia.run(scenario);

        assertEquals(12L, hmcMetrics.packetCount());
        assertEquals(312L, hmcMetrics.protocolBytes());
        assertEquals(8L, fotiaMetrics.packetCount());
        assertEquals(120L, fotiaMetrics.protocolBytes());
        assertEquivalentState(hmcMetrics, fotiaMetrics);
    }

    @Test
    void balloonChurnUsesOneFotiaDestroyPacketForBothVirtualEntities() {
        AccessoryScenario scenario = new AccessoryScenario(
                AccessoryScenario.Loadout.BALLOON,
                AccessoryScenario.Activity.CHURN,
                1,
                2,
                41,
                2,
                20,
                20
        );

        AccessoryMetrics hmcMetrics = hmc.run(scenario);
        AccessoryMetrics fotiaMetrics = fotia.run(scenario);

        assertEquals(16L, hmcMetrics.packetCount());
        assertEquals(14L, fotiaMetrics.packetCount());
        assertEquals(2L, hmcMetrics.stateTransitions());
        assertEquivalentState(hmcMetrics, fotiaMetrics);
    }

    @Test
    void fullMatrixCoversEveryLoadoutActivityAndScaleCombination() {
        List<AccessoryScenario> scenarios = AccessoryScenario.fullMatrix();

        assertEquals(135, scenarios.size());
        for (AccessoryScenario.Loadout loadout : AccessoryScenario.Loadout.values()) {
            for (AccessoryScenario.Activity activity : AccessoryScenario.Activity.values()) {
                for (int wearers : List.of(1, 20, 100)) {
                    for (int viewers : List.of(1, 20, 100)) {
                        assertTrue(scenarios.contains(AccessoryScenario.oneMinute(
                                loadout,
                                activity,
                                wearers,
                                viewers
                        )));
                    }
                }
            }
        }
    }

    @Test
    void benchmarkIdsRoundTripForEveryJmhScenario() {
        List<AccessoryScenario> scenarios = AccessoryScenario.jmhScenarios();

        assertEquals(21, scenarios.size());
        for (AccessoryScenario scenario : scenarios) {
            assertEquals(scenario, AccessoryScenario.fromBenchmarkId(scenario.benchmarkId()));
        }
    }

    @Test
    void comparisonAppliesTwentyPercentTargetToPacketsAndBytes() {
        AccessoryScenario movingBack = new AccessoryScenario(
                AccessoryScenario.Loadout.BACK,
                AccessoryScenario.Activity.MOVING,
                1,
                2,
                4,
                2,
                20,
                20
        );
        AccessoryScenario balloonChurn = new AccessoryScenario(
                AccessoryScenario.Loadout.BALLOON,
                AccessoryScenario.Activity.CHURN,
                1,
                2,
                41,
                2,
                20,
                20
        );

        AccessoryComparison movingComparison = AccessoryComparison.measure(movingBack, hmc, fotia);
        AccessoryComparison churnComparison = AccessoryComparison.measure(balloonChurn, hmc, fotia);

        assertEquals(0.2D, movingComparison.packetRatio(), 0.000_001D);
        assertEquals(60.0D / 430.0D, movingComparison.byteRatio(), 0.000_001D);
        assertTrue(movingComparison.meetsTwentyPercentNetworkTarget());
        assertFalse(churnComparison.meetsTwentyPercentNetworkTarget());
    }

    private void assertEquivalentState(AccessoryMetrics hmcMetrics, AccessoryMetrics fotiaMetrics) {
        assertEquals(hmcMetrics.visualChecksum(), fotiaMetrics.visualChecksum());
        assertEquals(hmcMetrics.stateTransitions(), fotiaMetrics.stateTransitions());
    }
}
