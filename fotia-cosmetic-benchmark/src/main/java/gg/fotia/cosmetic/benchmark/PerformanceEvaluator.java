package gg.fotia.cosmetic.benchmark;

import org.openjdk.jmh.results.RunResult;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;
import org.openjdk.jmh.runner.options.TimeValue;

import java.lang.management.ManagementFactory;
import java.util.Collection;
import java.util.Locale;

public final class PerformanceEvaluator {
    private static final double REQUIRED_RATIO = 0.80D;

    private PerformanceEvaluator() {
    }

    public static void main(String[] args) throws Exception {
        BenchmarkScenario scenario = BenchmarkScenario.approvedMixedLoad();
        WorkloadEngine hmcEngine = new HmcReferenceEngine();
        WorkloadEngine fotiaEngine = new OptimizedFotiaEngine();

        WorkloadMetrics hmcMetrics = hmcEngine.run(scenario);
        WorkloadMetrics fotiaMetrics = fotiaEngine.run(scenario);
        ensureSameVisualResult(hmcMetrics, fotiaMetrics);

        CpuResult cpu = measureCpu();
        long hmcAllocated = allocatedBytesPerRun(hmcEngine, scenario);
        long fotiaAllocated = allocatedBytesPerRun(fotiaEngine, scenario);

        double cpuRatio = ratio(cpu.fotiaP95Micros(), cpu.hmcP95Micros());
        double packetRatio = ratio(fotiaMetrics.packetCount(), hmcMetrics.packetCount());
        double byteRatio = ratio(fotiaMetrics.protocolBytes(), hmcMetrics.protocolBytes());
        double allocationRatio = ratio(fotiaAllocated, hmcAllocated);

        printResults(cpu, hmcMetrics, fotiaMetrics, hmcAllocated, fotiaAllocated,
                cpuRatio, packetRatio, byteRatio, allocationRatio);

        boolean passed = cpuRatio <= REQUIRED_RATIO
                && packetRatio <= REQUIRED_RATIO
                && byteRatio <= REQUIRED_RATIO
                && allocationRatio <= 1.00D;
        if (!passed) {
            throw new IllegalStateException("PERFORMANCE_CONTRACT_FAIL");
        }
        AccessoryPerformanceEvaluator.evaluate();
        System.out.println("PERFORMANCE_CONTRACT_PASS");
    }

    private static CpuResult measureCpu() throws Exception {
        Options options = new OptionsBuilder()
                .include(RenderPlannerBenchmark.class.getSimpleName())
                .warmupIterations(2)
                .warmupTime(TimeValue.milliseconds(200))
                .measurementIterations(5)
                .measurementTime(TimeValue.milliseconds(300))
                .forks(1)
                .threads(1)
                .shouldFailOnError(true)
                .build();
        Collection<RunResult> results = new Runner(options).run();
        double hmc = percentile(results, ".hmc", 95.0D);
        double fotia = percentile(results, ".fotia", 95.0D);
        return new CpuResult(hmc, fotia);
    }

    private static double percentile(Collection<RunResult> results, String suffix, double percentile) {
        return results.stream()
                .filter(result -> result.getParams().getBenchmark().endsWith(suffix))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("缺少基准结果：" + suffix))
                .getPrimaryResult()
                .getStatistics()
                .getPercentile(percentile);
    }

    private static long allocatedBytesPerRun(WorkloadEngine engine, BenchmarkScenario scenario) {
        java.lang.management.ThreadMXBean baseBean = ManagementFactory.getThreadMXBean();
        if (!(baseBean instanceof com.sun.management.ThreadMXBean allocationBean)) {
            throw new IllegalStateException("当前 JVM 不支持线程分配量统计");
        }
        allocationBean.setThreadAllocatedMemoryEnabled(true);
        for (int index = 0; index < 3; index++) {
            engine.run(scenario);
        }
        long threadId = Thread.currentThread().threadId();
        long before = allocationBean.getThreadAllocatedBytes(threadId);
        int runs = 5;
        long checksum = 0L;
        for (int index = 0; index < runs; index++) {
            checksum ^= engine.run(scenario).executionChecksum();
        }
        long allocated = allocationBean.getThreadAllocatedBytes(threadId) - before;
        if (checksum == 0L) {
            throw new IllegalStateException("分配量测量的执行校验和无效");
        }
        return allocated / runs;
    }

    private static void ensureSameVisualResult(WorkloadMetrics hmc, WorkloadMetrics fotia) {
        if (hmc.visualChecksum() != fotia.visualChecksum()
                || hmc.stateTransitions() != fotia.stateTransitions()
                || hmc.executionChecksum() == 0L
                || fotia.executionChecksum() == 0L) {
            throw new IllegalStateException("功能等价检查失败");
        }
    }

    private static double ratio(double candidate, double baseline) {
        return candidate / baseline;
    }

    private static void printResults(
            CpuResult cpu,
            WorkloadMetrics hmc,
            WorkloadMetrics fotia,
            long hmcAllocated,
            long fotiaAllocated,
            double cpuRatio,
            double packetRatio,
            double byteRatio,
            double allocationRatio
    ) {
        System.out.printf(Locale.ROOT,
                "HMC p95=%.3f us, packets=%d, bytes=%d, allocated=%d%n",
                cpu.hmcP95Micros(), hmc.packetCount(), hmc.protocolBytes(), hmcAllocated);
        System.out.printf(Locale.ROOT,
                "Fotia p95=%.3f us, packets=%d, bytes=%d, allocated=%d%n",
                cpu.fotiaP95Micros(), fotia.packetCount(), fotia.protocolBytes(), fotiaAllocated);
        System.out.printf(Locale.ROOT,
                "Ratios cpu=%.4f packets=%.4f bytes=%.4f allocations=%.4f%n",
                cpuRatio, packetRatio, byteRatio, allocationRatio);
    }

    private record CpuResult(double hmcP95Micros, double fotiaP95Micros) {
    }
}
