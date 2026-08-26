package gg.fotia.cosmetic.benchmark;

@FunctionalInterface
public interface AccessoryWorkloadEngine {
    AccessoryMetrics run(AccessoryScenario scenario);
}
