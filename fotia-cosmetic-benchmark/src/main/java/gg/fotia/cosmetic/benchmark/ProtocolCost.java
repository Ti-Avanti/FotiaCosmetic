package gg.fotia.cosmetic.benchmark;

final class ProtocolCost {
    static final int FULL_EQUIPMENT = 520;
    static final int COSMETIC_EQUIPMENT = 220;
    static final int TELEPORT = 34;
    static final int RELATIVE_MOVE_ROTATION = 15;
    static final int ROTATE = 9;
    static final int LEASH = 10;
    static final int ACCESSORY_STATE_CHANGE = 700;
    static final int SPAWN = 84;
    static final int METADATA = 48;
    static final int ATTRIBUTE = 48;
    static final int MOUNT = 12;
    static final int DESTROY_BASE = 8;
    static final int ENTITY_ID = 4;
    static final int HMC_BACK_SPAWN = SPAWN + METADATA + ATTRIBUTE + COSMETIC_EQUIPMENT + MOUNT;
    static final int FOTIA_BACK_SPAWN = SPAWN + METADATA + COSMETIC_EQUIPMENT;
    static final int LEAD_BALLOON_SPAWN = SPAWN * 2 + METADATA * 2 + COSMETIC_EQUIPMENT + LEASH;

    private ProtocolCost() {
    }

    static int destroy(int entityIds) {
        return DESTROY_BASE + ENTITY_ID * entityIds;
    }
}
