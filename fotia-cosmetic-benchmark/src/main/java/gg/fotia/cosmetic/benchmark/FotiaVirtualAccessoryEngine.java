package gg.fotia.cosmetic.benchmark;

import java.util.Arrays;

/**
 * Replays FotiaCosmetic's cached-viewer VIRTUAL accessory renderer at the default two-tick update interval.
 */
public final class FotiaVirtualAccessoryEngine implements AccessoryWorkloadEngine {
    private static final int BACK_MOVE_PACKETS = 1;
    private static final int BALLOON_MOVE_PACKETS = 2;
    private static final int RELATIVE_UPDATES_BEFORE_ABSOLUTE_SYNC = 100;

    @Override
    public AccessoryMetrics run(AccessoryScenario scenario) {
        boolean[] equipped = new boolean[scenario.wearers()];
        Arrays.fill(equipped, true);
        int[] stableViewers = WorkloadSupport.materializeViewers(scenario.viewers(), 0);
        long packets = 0L;
        long bytes = 0L;
        long viewerChecks = 0L;
        long transitions = 0L;
        long executionChecksum = WorkloadSupport.fold(1L, stableViewers);
        int relativeUpdatesSinceAbsoluteSync = 0;

        for (int tick = 0; tick < scenario.ticks(); tick++) {
            if (scenario.churnTick(tick)) {
                for (int wearer = 0; wearer < scenario.wearers(); wearer++) {
                    equipped[wearer] = !equipped[wearer];
                    transitions++;
                    LifecycleCost lifecycle = lifecycleCost(scenario.loadout(), equipped[wearer]);
                    packets += lifecycle.packets() * scenario.viewers();
                    bytes += lifecycle.bytes() * scenario.viewers();
                    executionChecksum = WorkloadSupport.fold(executionChecksum ^ tick ^ wearer, stableViewers);
                }
            }

            if (!scenario.fotiaUpdateTick(tick)) {
                continue;
            }
            boolean relativeMovement = scenario.moving()
                    && relativeUpdatesSinceAbsoluteSync < RELATIVE_UPDATES_BEFORE_ABSOLUTE_SYNC;
            int movementPacketBytes = relativeMovement
                    ? ProtocolCost.RELATIVE_MOVE_ROTATION
                    : ProtocolCost.TELEPORT;
            for (int wearer = 0; wearer < scenario.wearers(); wearer++) {
                if (!equipped[wearer]) {
                    continue;
                }
                if (scenario.hmcRefreshTick(tick)) {
                    for (int slot = 0; slot < scenario.loadout().slots(); slot++) {
                        int[] desiredViewers = WorkloadSupport.materializeViewers(
                                scenario.viewers(),
                                tick + wearer + slot
                        );
                        executionChecksum = WorkloadSupport.fold(executionChecksum, desiredViewers);
                        viewerChecks += desiredViewers.length;
                    }
                }
                if (!scenario.moving()) {
                    continue;
                }
                if (scenario.loadout().hasBack()) {
                    executionChecksum = WorkloadSupport.foldPackets(
                            executionChecksum,
                            stableViewers,
                            BACK_MOVE_PACKETS,
                            tick + wearer
                    );
                    packets += (long) BACK_MOVE_PACKETS * scenario.viewers();
                    bytes += (long) movementPacketBytes * scenario.viewers();
                }
                if (scenario.loadout().hasBalloon()) {
                    executionChecksum = WorkloadSupport.foldPackets(
                            executionChecksum,
                            stableViewers,
                            BALLOON_MOVE_PACKETS,
                            tick - wearer
                    );
                    packets += (long) BALLOON_MOVE_PACKETS * scenario.viewers();
                    bytes += (long) movementPacketBytes * BALLOON_MOVE_PACKETS * scenario.viewers();
                }
            }
            if (scenario.moving()) {
                relativeUpdatesSinceAbsoluteSync = relativeMovement
                        ? relativeUpdatesSinceAbsoluteSync + 1
                        : 0;
            }
        }

        return new AccessoryMetrics(
                packets,
                bytes,
                viewerChecks,
                transitions,
                WorkloadSupport.visualChecksum(equipped),
                executionChecksum
        );
    }

    private LifecycleCost lifecycleCost(AccessoryScenario.Loadout loadout, boolean spawning) {
        long packets = 0L;
        long bytes = 0L;
        if (loadout.hasBack()) {
            packets += spawning ? 3L : 1L;
            bytes += spawning ? ProtocolCost.FOTIA_BACK_SPAWN : ProtocolCost.destroy(1);
        }
        if (loadout.hasBalloon()) {
            packets += spawning ? 6L : 1L;
            bytes += spawning ? ProtocolCost.LEAD_BALLOON_SPAWN : ProtocolCost.destroy(2);
        }
        return new LifecycleCost(packets, bytes);
    }

    private record LifecycleCost(long packets, long bytes) {
    }
}
