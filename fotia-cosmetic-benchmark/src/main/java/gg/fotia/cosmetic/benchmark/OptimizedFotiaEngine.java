package gg.fotia.cosmetic.benchmark;

/**
 * 重放生产实现的脏状态合并、装备差量和附件移动阈值策略。
 */
public final class OptimizedFotiaEngine implements WorkloadEngine {
    private static final int VISIBILITY_REFRESH_TICKS = 20;
    private static final int SAFETY_RECONCILIATION_TICKS = 200;

    @Override
    public WorkloadMetrics run(BenchmarkScenario scenario) {
        boolean[] equipped = new boolean[scenario.wearers()];
        int[] stableViewers = WorkloadSupport.materializeViewers(scenario.viewers(), 0);
        long packets = 0L;
        long bytes = 0L;
        long transitions = 0L;
        long executionChecksum = WorkloadSupport.fold(1L, stableViewers);

        for (int tick = 0; tick < scenario.ticks(); tick++) {
            if (tick == 0) {
                for (int wearer = 0; wearer < scenario.wearers(); wearer++) {
                    executionChecksum = WorkloadSupport.fold(executionChecksum ^ wearer, stableViewers);
                    packets += (long) stableViewers.length * 10L;
                    bytes += (long) stableViewers.length * 1_320L;
                }
            }

            if (scenario.equipmentTick(tick)) {
                for (int wearer = 0; wearer < scenario.wearers(); wearer++) {
                    if (!scenario.changing(wearer)) {
                        continue;
                    }
                    equipped[wearer] = !equipped[wearer];
                    transitions++;
                    executionChecksum = WorkloadSupport.fold(executionChecksum ^ tick, stableViewers);
                    packets += (long) stableViewers.length * 8L;
                    bytes += (long) stableViewers.length * (
                            ProtocolCost.ACCESSORY_STATE_CHANGE + ProtocolCost.COSMETIC_EQUIPMENT
                    );
                }
            }

            if (tick % VISIBILITY_REFRESH_TICKS == 0) {
                for (int wearer = 0; wearer < scenario.wearers(); wearer++) {
                    int[] checkedViewers = WorkloadSupport.materializeViewers(scenario.viewers(), wearer + tick);
                    executionChecksum = WorkloadSupport.fold(executionChecksum, checkedViewers);
                }
            }

            if (tick % SAFETY_RECONCILIATION_TICKS == 0) {
                for (int wearer = 0; wearer < scenario.wearers(); wearer++) {
                    int[] reconciledViewers = WorkloadSupport.materializeViewers(
                            scenario.viewers(),
                            wearer - tick
                    );
                    executionChecksum = WorkloadSupport.fold(executionChecksum, reconciledViewers);
                }
            }

            if (!scenario.accessoryTick(tick)) {
                continue;
            }
            for (int wearer = 0; wearer < scenario.wearers(); wearer++) {
                if (!scenario.moving(wearer)) {
                    continue;
                }
                executionChecksum = WorkloadSupport.fold(executionChecksum ^ wearer, stableViewers);
                packets += (long) stableViewers.length * 3L;
                bytes += (long) stableViewers.length * ProtocolCost.TELEPORT * 3L;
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
