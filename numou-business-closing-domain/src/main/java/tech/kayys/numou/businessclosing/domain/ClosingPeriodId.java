package tech.kayys.numou.businessclosing.domain;

import java.util.Objects;
import java.util.UUID;

public record ClosingPeriodId(UUID value) {
    public ClosingPeriodId {
        Objects.requireNonNull(value, "value");
    }

    public static ClosingPeriodId newId() {
        return new ClosingPeriodId(UUID.randomUUID());
    }
}
