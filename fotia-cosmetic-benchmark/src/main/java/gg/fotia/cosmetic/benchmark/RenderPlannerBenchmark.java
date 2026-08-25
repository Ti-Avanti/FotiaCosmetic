package gg.fotia.cosmetic.benchmark;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

import java.util.concurrent.TimeUnit;

@BenchmarkMode(Mode.SampleTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@State(Scope.Thread)
public class RenderPlannerBenchmark {
    private BenchmarkScenario scenario;
    private WorkloadEngine hmc;
    private WorkloadEngine fotia;

    @Setup(Level.Trial)
    public void setup() {
        scenario = BenchmarkScenario.approvedMixedLoad();
        hmc = new HmcReferenceEngine();
        fotia = new OptimizedFotiaEngine();
    }

    @Benchmark
    public WorkloadMetrics hmc() {
        return hmc.run(scenario);
    }

    @Benchmark
    public WorkloadMetrics fotia() {
        return fotia.run(scenario);
    }
}
