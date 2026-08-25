package gg.fotia.cosmetic.benchmark;

public record WorkloadMetrics(
        long packetCount,
        long protocolBytes,
        long visualChecksum,
        long stateTransitions,
        long executionChecksum
) {
}
