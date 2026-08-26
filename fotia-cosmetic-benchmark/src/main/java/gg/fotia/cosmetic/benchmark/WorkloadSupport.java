package gg.fotia.cosmetic.benchmark;

final class WorkloadSupport {
    private WorkloadSupport() {
    }

    static int[] materializeViewers(int viewerCount, int salt) {
        int[] viewers = new int[viewerCount];
        for (int viewer = 0; viewer < viewerCount; viewer++) {
            viewers[viewer] = viewer ^ salt;
        }
        return viewers;
    }

    static long fold(long checksum, int[] viewers) {
        long result = checksum;
        for (int viewer : viewers) {
            result = Long.rotateLeft(result ^ viewer, 7) * 0x9E3779B97F4A7C15L;
        }
        return result;
    }

    static long foldPackets(long checksum, int[] viewers, int packetCount, int salt) {
        long result = checksum;
        for (int packet = 0; packet < packetCount; packet++) {
            result = fold(result ^ salt ^ packet, viewers);
        }
        return result;
    }

    static long visualChecksum(boolean[] equipped) {
        long checksum = 0xCBF29CE484222325L;
        for (int wearer = 0; wearer < equipped.length; wearer++) {
            checksum ^= equipped[wearer] ? wearer + 1L : -(wearer + 1L);
            checksum *= 0x100000001B3L;
        }
        return checksum;
    }
}
