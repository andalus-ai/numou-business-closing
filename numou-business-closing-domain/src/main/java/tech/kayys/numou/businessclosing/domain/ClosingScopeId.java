package tech.kayys.numou.businessclosing.domain;

import java.util.UUID;

public record ClosingScopeId(UUID value) {
    public ClosingScopeId {
        if (value == null) throw new IllegalArgumentException("value is required");
    }
    public static ClosingScopeId newId() { return new ClosingScopeId(UUID.randomUUID()); }
}
