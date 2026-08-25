package gg.fotia.cosmetic.api.model;

import java.util.Objects;

public record CosmeticOperationResult(OperationStatus status, String cosmeticId) {
    public CosmeticOperationResult {
        Objects.requireNonNull(status, "status");
    }

    public boolean successful() {
        return status == OperationStatus.SUCCESS;
    }

    public static CosmeticOperationResult success(String cosmeticId) {
        return new CosmeticOperationResult(OperationStatus.SUCCESS, cosmeticId);
    }
}
