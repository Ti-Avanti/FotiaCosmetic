package gg.fotia.cosmetic.benchmark;

import org.openjdk.jmh.results.RunResult;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;
import org.openjdk.jmh.runner.options.TimeValue;

import java.lang.management.ManagementFactory;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class AccessoryPerformanceEvaluator {
    private static final double REQUIRED_RATIO = 0.80D;

    private AccessoryPerformanceEvaluator() {
    }

    static void evaluate() throws Exception {
        AccessoryWorkloadEngine hmcEngine = new HmcAccessoryEngine();
        AccessoryWorkloadEngine fotiaEngine = new FotiaVirtualAccessoryEngine();
        List<AccessoryComparison> comparisons = AccessoryScenario.fullMatrix().stream()
                .map(scenario -> AccessoryComparison.measure(scenario, hmcEngine, fotiaEngine))
                .toList();

        System.out.printf(Locale.ROOT,
                "ACCESSORY_MATRIX mode=VIRTUAL scenarios=%d duration_ticks=1200 update_ticks=2%n",
                comparisons.size());
        comparisons.stream()
                .filter(comparison -> comparison.scenario().wearers() == 100)
                .filter(comparison -> comparison.scenario().viewers() == 100)
                .forEach(AccessoryPerformanceEvaluator::printNetworkResult);

        boolean networkPassed = comparisons.stream()
                .filter(comparison -> comparison.scenario().moving())
                .allMatch(AccessoryComparison::meetsTwentyPercentNetworkTarget);

        Map<String, CpuPair> cpuResults = measureCpu();
        boolean cpuPassed = true;
        for (AccessoryScenario scenario : AccessoryScenario.jmhScenarios()) {
            CpuPair cpu = requiredCpuResult(cpuResults, scenario.benchmarkId());
            long hmcAllocated = allocatedBytesPerRun(hmcEngine, scenario);
            long fotiaAllocated = allocatedBytesPerRun(fotiaEngine, scenario);
            double p95Ratio = ratio(cpu.fotia().p95(), cpu.hmc().p95());
            double allocationRatio = ratio(fotiaAllocated, hmcAllocated);
            printCpuResult(scenario, cpu, hmcAllocated, fotiaAllocated, p95Ratio, allocationRatio);
            if (scenario.wearers() == 100
                    && scenario.viewers() == 100
                    && scenario.moving()
                    && p95Ratio > REQUIRED_RATIO) {
                cpuPassed = false;
            }
        }

        if (!networkPassed || !cpuPassed) {
            throw new IllegalStateException("ACCESSORY_PERFORMANCE_CONTRACT_FAIL"
                    + " network=" + networkPassed + " cpu=" + cpuPassed);
        }
        System.out.println("ACCESSORY_PERFORMANCE_CONTRACT_PASS");
    }

    private static Map<String, CpuPair> measureCpu() throws Exception {
        String[] scenarioIds = AccessoryScenario.jmhScenarios().stream()
                .map(AccessoryScenario::benchmarkId)
                .toArray(String[]::new);
        Options options = new OptionsBuilder()
                .include(AccessoryRenderBenchmark.class.getSimpleName())
                .param("scenarioId", scenarioIds)
                .warmupIterations(2)
                .warmupTime(TimeValue.milliseconds(200))
                .measurementIterations(5)
                .measurementTime(TimeValue.milliseconds(300))
                .forks(1)
                .threads(1)
                .shouldFailOnError(true)
                .build();
        Collection<RunResult> results = new Runner(options).run();
        Map<String, CpuPairBuilder> builders = new HashMap<>();
        for (RunResult result : results) {
            String scenarioId = result.getParams().getParam("scenarioId");
            CpuSample sample = new CpuSample(
                    percentile(result, 50.0D),
                    percentile(result, 95.0D),
                    percentile(result, 99.0D)
            );
            CpuPairBuilder builder = builders.computeIfAbsent(scenarioId, ignored -> new CpuPairBuilder());
            if (result.getParams().getBenchmark().endsWith(".hmc")) {
                builder.hmc = sample;
            } else if (result.getParams().getBenchmark().endsWith(".fotia")) {
                builder.fotia = sample;
            }
        }
        Map<String, CpuPair> pairs = new HashMap<>();
        builders.forEach((scenarioId, builder) -> pairs.put(scenarioId, builder.build(scenarioId)));
        return Map.copyOf(pairs);
    }

    private static double percentile(RunResult result, double percentile) {
        return result.getPrimaryResult().getStatistics().getPercentile(percentile);
    }

    private static CpuPair requiredCpuResult(Map<String, CpuPair> results, String scenarioId) {
        CpuPair result = results.get(scenarioId);
        if (result == null) {
            throw new IllegalStateException("Missing accessory JMH result: " + scenarioId);
        }
        return result;
    }

    private static long allocatedBytesPerRun(AccessoryWorkloadEngine engine, AccessoryScenario scenario) {
        java.lang.management.ThreadMXBean baseBean = ManagementFactory.getThreadMXBean();
        if (!(baseBean instanceof com.sun.management.ThreadMXBean allocationBean)) {
            throw new IllegalStateException("Current JVM does not support thread allocation measurement");
        }
        allocationBean.setThreadAllocatedMemoryEnabled(true);
        for (int index = 0; index < 2; index++) {
            engine.run(scenario);
        }
        long threadId = Thread.currentThread().threadId();
        long before = allocationBean.getThreadAllocatedBytes(threadId);
        long checksum = 0L;
        int runs = 3;
        for (int index = 0; index < runs; index++) {
            checksum ^= engine.run(scenario).executionChecksum();
        }
        long allocated = allocationBean.getThreadAllocatedBytes(threadId) - before;
        if (checksum == 0L) {
            throw new IllegalStateException("Accessory allocation checksum is invalid: " + scenario.benchmarkId());
        }
        return allocated / runs;
    }

    private static void printNetworkResult(AccessoryComparison comparison) {
        System.out.printf(Locale.ROOT,
                "ACCESSORY_NET id=%s hmc_packets=%d fotia_packets=%d packet_ratio=%.4f "
                        + "hmc_bytes=%d fotia_bytes=%d byte_ratio=%.4f "
                        + "hmc_viewer_checks=%d fotia_viewer_checks=%d target=%s%n",
                comparison.scenario().benchmarkId(),
                comparison.hmc().packetCount(),
                comparison.fotia().packetCount(),
                comparison.packetRatio(),
                comparison.hmc().protocolBytes(),
                comparison.fotia().protocolBytes(),
                comparison.byteRatio(),
                comparison.hmc().viewerChecks(),
                comparison.fotia().viewerChecks(),
                networkStatus(comparison));
    }

    private static String networkStatus(AccessoryComparison comparison) {
        if (comparison.hmc().packetCount() == 0L
                && comparison.fotia().packetCount() == 0L
                && comparison.hmc().protocolBytes() == 0L
                && comparison.fotia().protocolBytes() == 0L) {
            return "NO_TRAFFIC";
        }
        return comparison.meetsTwentyPercentNetworkTarget() ? "PASS" : "BELOW_20_PERCENT";
    }

    private static void printCpuResult(
            AccessoryScenario scenario,
            CpuPair cpu,
            long hmcAllocated,
            long fotiaAllocated,
            double p95Ratio,
            double allocationRatio
    ) {
        System.out.printf(Locale.ROOT,
                "ACCESSORY_CPU id=%s "
                        + "hmc_p50=%.3f hmc_p95=%.3f hmc_p99=%.3f "
                        + "fotia_p50=%.3f fotia_p95=%.3f fotia_p99=%.3f "
                        + "p95_ratio=%.4f hmc_allocated=%d fotia_allocated=%d allocation_ratio=%.4f%n",
                scenario.benchmarkId(),
                cpu.hmc().p50(), cpu.hmc().p95(), cpu.hmc().p99(),
                cpu.fotia().p50(), cpu.fotia().p95(), cpu.fotia().p99(),
                p95Ratio,
                hmcAllocated,
                fotiaAllocated,
                allocationRatio);
    }

    private static double ratio(double candidate, double baseline) {
        return baseline == 0.0D ? (candidate == 0.0D ? 1.0D : Double.POSITIVE_INFINITY) : candidate / baseline;
    }

    private record CpuSample(double p50, double p95, double p99) {
    }

    private record CpuPair(CpuSample hmc, CpuSample fotia) {
    }

    private static final class CpuPairBuilder {
        private CpuSample hmc;
        private CpuSample fotia;

        private CpuPair build(String scenarioId) {
            if (hmc == null || fotia == null) {
                throw new IllegalStateException("Incomplete accessory JMH result: " + scenarioId);
            }
            return new CpuPair(hmc, fotia);
        }
    }
}
