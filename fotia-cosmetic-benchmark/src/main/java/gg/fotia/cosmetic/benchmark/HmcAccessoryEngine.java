package gg.fotia.cosmetic.benchmark;

import java.util.Arrays;

/**
 * Replays the update paths in HMCCosmetics 2.x for a regular backpack and an item balloon with a lead.
 */
public final class HmcAccessoryEngine implements AccessoryWorkloadEngine {
    private static final int BACK_MOVE_PACKETS = 2;
    private static final int BACK_MOVE_BYTES = ProtocolCost.TELEPORT + ProtocolCost.ROTATE;
    private static final int BALLOON_MOVE_PACKETS = 3;
    private static final int BALLOON_MOVE_BYTES = ProtocolCost.TELEPORT * 2 + ProtocolCost.LEASH;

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

            if (scenario.hmcRefreshTick(tick)) {
                for (int wearer = 0; wearer < scenario.wearers(); wearer++) {
                    if (!equipped[wearer]) {
                        continue;
                    }
                    for (int slot = 0; slot < scenario.loadout().slots(); slot++) {
                        int[] refreshedViewers = WorkloadSupport.materializeViewers(
                                scenario.viewers(),
                                tick + wearer + slot
                        );
                        executionChecksum = WorkloadSupport.fold(executionChecksum, refreshedViewers);
                        viewerChecks += refreshedViewers.length;
                    }
                    if (scenario.loadout().hasBack()) {
                        executionChecksum = WorkloadSupport.foldPackets(
                                executionChecksum,
                                stableViewers,
                                BACK_MOVE_PACKETS,
                                tick + wearer
                        );
                        packets += (long) BACK_MOVE_PACKETS * scenario.viewers();
                        bytes += (long) BACK_MOVE_BYTES * scenario.viewers();
                    }
                }
            }

            if (!scenario.hmcMovementTick(tick)) {
                continue;
            }
            for (int wearer = 0; wearer < scenario.wearers(); wearer++) {
                if (!equipped[wearer]) {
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
                    bytes += (long) BACK_MOVE_BYTES * scenario.viewers();
                }
                if (scenario.loadout().hasBalloon()) {
                    int[] movementViewers = WorkloadSupport.materializeViewers(
                            scenario.viewers(),
                            tick - wearer
                    );
                    executionChecksum = WorkloadSupport.fold(executionChecksum, movementViewers);
                    executionChecksum = WorkloadSupport.foldPackets(
                            executionChecksum,
                            movementViewers,
                            BALLOON_MOVE_PACKETS,
                            tick - wearer
                    );
                    viewerChecks += movementViewers.length;
                    packets += (long) BALLOON_MOVE_PACKETS * movementViewers.length;
                    bytes += (long) BALLOON_MOVE_BYTES * movementViewers.length;
                }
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
            packets += spawning ? 5L : 1L;
            bytes += spawning ? ProtocolCost.HMC_BACK_SPAWN : ProtocolCost.destroy(1);
        }
        if (loadout.hasBalloon()) {
            packets += spawning ? 6L : 2L;
            bytes += spawning ? ProtocolCost.LEAD_BALLOON_SPAWN : ProtocolCost.destroy(1) * 2L;
        }
        return new LifecycleCost(packets, bytes);
    }

    private record LifecycleCost(long packets, long bytes) {
    }
}
