package gg.fotia.cosmetic.benchmark;

@FunctionalInterface
public interface WorkloadEngine {
    WorkloadMetrics run(BenchmarkScenario scenario);
}
