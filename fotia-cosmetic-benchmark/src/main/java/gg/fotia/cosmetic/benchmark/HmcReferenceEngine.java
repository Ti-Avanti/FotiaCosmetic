package gg.fotia.cosmetic.benchmark;

/**
 * 对照本地 HMCCosmetics 2.x 源码的定时更新与移动事件发包语义。
 */
public final class HmcReferenceEngine implements WorkloadEngine {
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

                    packets += (long) viewers.length * 3L;
                    bytes += (long) viewers.length * (
                            ProtocolCost.COSMETIC_EQUIPMENT
                                    + ProtocolCost.TELEPORT
                                    + ProtocolCost.ROTATE
                    );
                    if (scenario.changing(wearer)) {
                        packets += (long) viewers.length * 7L;
                        bytes += (long) viewers.length * ProtocolCost.ACCESSORY_STATE_CHANGE;
                    }
                }
            }

            for (int wearer = 0; wearer < scenario.wearers(); wearer++) {
                if (!scenario.moving(wearer)) {
                    continue;
                }
                int[] viewers = WorkloadSupport.materializeViewers(scenario.viewers(), tick - wearer);
                executionChecksum = WorkloadSupport.fold(executionChecksum, viewers);
                packets += (long) viewers.length * 4L;
                bytes += (long) viewers.length * (
                        ProtocolCost.TELEPORT * 2L
                                + ProtocolCost.ROTATE
                                + ProtocolCost.LEASH
                );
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
