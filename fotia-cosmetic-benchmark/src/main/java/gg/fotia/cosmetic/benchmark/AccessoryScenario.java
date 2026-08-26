package gg.fotia.cosmetic.benchmark;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public record AccessoryScenario(
        Loadout loadout,
        Activity activity,
        int wearers,
        int viewers,
        int ticks,
        int fotiaUpdateInterval,
        int viewerRefreshInterval,
        int churnInterval
) {
    public AccessoryScenario {
        Objects.requireNonNull(loadout, "loadout");
        Objects.requireNonNull(activity, "activity");
        if (wearers <= 0 || viewers <= 0 || ticks <= 0) {
            throw new IllegalArgumentException("Benchmark scale must be positive");
        }
        if (fotiaUpdateInterval <= 0 || viewerRefreshInterval <= 0 || churnInterval <= 0) {
            throw new IllegalArgumentException("Benchmark intervals must be positive");
        }
    }

    public static AccessoryScenario oneMinute(
            Loadout loadout,
            Activity activity,
            int wearers,
            int viewers
    ) {
        return new AccessoryScenario(loadout, activity, wearers, viewers, 1_200, 2, 20, 20);
    }

    public static List<AccessoryScenario> fullMatrix() {
        List<AccessoryScenario> scenarios = new ArrayList<>(108);
        for (Loadout loadout : Loadout.values()) {
            for (Activity activity : Activity.values()) {
                for (int wearers : List.of(1, 20, 100)) {
                    for (int viewers : List.of(1, 20, 100)) {
                        scenarios.add(oneMinute(loadout, activity, wearers, viewers));
                    }
                }
            }
        }
        return List.copyOf(scenarios);
    }

    public static List<AccessoryScenario> jmhScenarios() {
        List<AccessoryScenario> scenarios = new ArrayList<>(18);
        for (Loadout loadout : Loadout.values()) {
            for (Activity activity : Activity.values()) {
                scenarios.add(oneMinute(loadout, activity, 100, 100));
            }
            scenarios.add(oneMinute(loadout, Activity.MOVING, 1, 1));
            scenarios.add(oneMinute(loadout, Activity.MOVING, 20, 20));
        }
        return List.copyOf(scenarios);
    }

    public String benchmarkId() {
        return "%s-%s-w%03d-v%03d".formatted(
                loadout.name().toLowerCase(Locale.ROOT),
                activity.name().toLowerCase(Locale.ROOT),
                wearers,
                viewers
        );
    }

    public static AccessoryScenario fromBenchmarkId(String benchmarkId) {
        String[] parts = benchmarkId.split("-");
        if (parts.length != 4 || !parts[2].startsWith("w") || !parts[3].startsWith("v")) {
            throw new IllegalArgumentException("Invalid accessory benchmark id: " + benchmarkId);
        }
        return oneMinute(
                Loadout.valueOf(parts[0].toUpperCase(Locale.ROOT)),
                Activity.valueOf(parts[1].toUpperCase(Locale.ROOT)),
                Integer.parseInt(parts[2].substring(1)),
                Integer.parseInt(parts[3].substring(1))
        );
    }

    public boolean hmcRefreshTick(int tick) {
        return tick % viewerRefreshInterval == 0;
    }

    public boolean fotiaUpdateTick(int tick) {
        return tick % fotiaUpdateInterval == 0;
    }

    public boolean churnTick(int tick) {
        return activity == Activity.CHURN && tick > 0 && tick % churnInterval == 0;
    }

    public boolean moving() {
        return activity == Activity.WALKING
                || activity == Activity.MOVING
                || activity == Activity.ROTATING;
    }

    public boolean hmcMovementTick(int tick) {
        if (!moving()) {
            return false;
        }
        return activity != Activity.WALKING || tick % fotiaUpdateInterval == 0;
    }

    public enum Loadout {
        BACK(true, false),
        BALLOON(false, true),
        BOTH(true, true);

        private final boolean back;
        private final boolean balloon;

        Loadout(boolean back, boolean balloon) {
            this.back = back;
            this.balloon = balloon;
        }

        public boolean hasBack() {
            return back;
        }

        public boolean hasBalloon() {
            return balloon;
        }

        public int slots() {
            return (back ? 1 : 0) + (balloon ? 1 : 0);
        }
    }

    public enum Activity {
        STATIC,
        WALKING,
        MOVING,
        ROTATING,
        CHURN
    }
}
