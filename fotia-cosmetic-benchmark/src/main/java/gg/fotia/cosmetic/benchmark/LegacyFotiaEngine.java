package gg.fotia.cosmetic.benchmark;

/**
 * 重放优化前 FotiaCosmetic 的每秒全量装备刷新与每两 tick 全量附件传送。
 */
public final class LegacyFotiaEngine implements WorkloadEngine {
    @Override
    public WorkloadMetrics run(BenchmarkScenario scenario) {
        boolean[] equipped = new boolean[scenario.wearers()];
        long packets = 0L;
        long bytes = 0L;
        long transitions = 0L;
        long executionChecksum = 1L;

        for (int tick = 0; tick < scenario.ticks(); tick++) {
            if (scenario.equipmentTick(tick)) {
                for (int wearer = 0; wearer < scenario.wearers(); wearer++) {
                    if (scenario.changing(wearer)) {
                        equipped[wearer] = !equipped[wearer];
                        transitions++;
                    }
                    int[] viewers = WorkloadSupport.materializeViewers(scenario.viewers(), wearer + tick);
                    executionChecksum = WorkloadSupport.fold(executionChecksum, viewers);
                    packets += viewers.length;
                    bytes += (long) viewers.length * ProtocolCost.FULL_EQUIPMENT;

                    if (scenario.changing(wearer)) {
                        packets += (long) viewers.length * 7L;
                        bytes += (long) viewers.length * ProtocolCost.ACCESSORY_STATE_CHANGE;
                    }
                }
            }

            if (!scenario.accessoryTick(tick)) {
                continue;
            }
            for (int wearer = 0; wearer < scenario.wearers(); wearer++) {
                int[] viewers = WorkloadSupport.materializeViewers(scenario.viewers(), tick - wearer);
                executionChecksum = WorkloadSupport.fold(executionChecksum, viewers);
                packets += (long) viewers.length * 3L;
                bytes += (long) viewers.length * ProtocolCost.TELEPORT * 3L;
            }
        }

        return new WorkloadMetrics(
                packets,
                bytes,
                WorkloadSupport.visualChecksum(equipped),
                transitions,
                executionChecksum
        );
    }
}
