package gg.fotia.cosmetic.api.model;

public enum OperationStatus {
    SUCCESS,
    INVALID_REQUEST,
    COSMETIC_NOT_FOUND,
    ALREADY_OWNED,
    NOT_OWNED,
    ALREADY_SELECTED,
    NOT_SELECTED,
    TARGET_MISMATCH,
    CANCELLED,
    STORAGE_ERROR,
    NOT_READY
}
