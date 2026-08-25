package gg.fotia.cosmetic.benchmark;

public record BenchmarkScenario(
        int wearers,
        int viewers,
        int ticks,
        int equipmentInterval,
        int accessoryInterval,
        int stationaryWearers,
        int movingWearers,
        int changingWearers
) {
    public BenchmarkScenario {
        if (wearers <= 0 || viewers <= 0 || ticks <= 0) {
            throw new IllegalArgumentException("基准规模必须大于 0");
        }
        if (stationaryWearers + movingWearers + changingWearers != wearers) {
            throw new IllegalArgumentException("佩戴者负载分组总数必须等于佩戴者数量");
        }
    }

    public static BenchmarkScenario approvedMixedLoad() {
        return new BenchmarkScenario(100, 100, 1_200, 20, 2, 70, 20, 10);
    }

    public boolean equipmentTick(int tick) {
        return tick % equipmentInterval == 0;
    }

    public boolean accessoryTick(int tick) {
        return tick % accessoryInterval == 0;
    }

    public boolean moving(int wearer) {
        return wearer >= stationaryWearers && wearer < stationaryWearers + movingWearers;
    }

    public boolean changing(int wearer) {
        return wearer >= stationaryWearers + movingWearers;
    }
}
