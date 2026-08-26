package gg.fotia.cosmetic.benchmark;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

import java.util.concurrent.TimeUnit;

@BenchmarkMode(Mode.SampleTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@State(Scope.Thread)
public class AccessoryRenderBenchmark {
    @Param("back-moving-w001-v001")
    public String scenarioId;

    private AccessoryScenario scenario;
    private AccessoryWorkloadEngine hmc;
    private AccessoryWorkloadEngine fotia;

    @Setup(Level.Trial)
    public void setup() {
        scenario = AccessoryScenario.fromBenchmarkId(scenarioId);
        hmc = new HmcAccessoryEngine();
        fotia = new FotiaVirtualAccessoryEngine();
    }

    @Benchmark
    public AccessoryMetrics hmc() {
        return hmc.run(scenario);
    }

    @Benchmark
    public AccessoryMetrics fotia() {
        return fotia.run(scenario);
    }
}
