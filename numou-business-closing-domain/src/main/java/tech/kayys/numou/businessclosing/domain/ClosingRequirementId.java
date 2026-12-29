package tech.kayys.numou.businessclosing.domain;

import java.util.UUID;

public record ClosingRequirementId(UUID value) {
    public ClosingRequirementId {
        if (value == null) throw new IllegalArgumentException("value is required");
    }
    public static ClosingRequirementId newId() { return new ClosingRequirementId(UUID.randomUUID()); }
}
