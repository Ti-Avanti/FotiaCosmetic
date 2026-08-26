package gg.fotia.cosmetic.benchmark;

public record AccessoryMetrics(
        long packetCount,
        long protocolBytes,
        long viewerChecks,
        long stateTransitions,
        long visualChecksum,
        long executionChecksum
) {
}
