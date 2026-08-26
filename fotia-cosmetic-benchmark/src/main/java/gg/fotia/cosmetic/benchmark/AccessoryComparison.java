package gg.fotia.cosmetic.benchmark;

public record AccessoryComparison(
        AccessoryScenario scenario,
        AccessoryMetrics hmc,
        AccessoryMetrics fotia,
        double packetRatio,
        double byteRatio
) {
    private static final double REQUIRED_RATIO = 0.80D;

    public static AccessoryComparison measure(
            AccessoryScenario scenario,
            AccessoryWorkloadEngine hmcEngine,
            AccessoryWorkloadEngine fotiaEngine
    ) {
        AccessoryMetrics hmc = hmcEngine.run(scenario);
        AccessoryMetrics fotia = fotiaEngine.run(scenario);
        if (hmc.visualChecksum() != fotia.visualChecksum()
                || hmc.stateTransitions() != fotia.stateTransitions()
                || hmc.executionChecksum() == 0L
                || fotia.executionChecksum() == 0L) {
            throw new IllegalStateException("Accessory visual-state equivalence check failed: "
                    + scenario.benchmarkId());
        }
        return new AccessoryComparison(
                scenario,
                hmc,
                fotia,
                ratio(fotia.packetCount(), hmc.packetCount()),
                ratio(fotia.protocolBytes(), hmc.protocolBytes())
        );
    }

    public boolean meetsTwentyPercentNetworkTarget() {
        return packetRatio <= REQUIRED_RATIO && byteRatio <= REQUIRED_RATIO;
    }

    private static double ratio(long candidate, long baseline) {
        if (baseline == 0L) {
            return candidate == 0L ? 1.0D : Double.POSITIVE_INFINITY;
        }
        return (double) candidate / baseline;
    }
}
