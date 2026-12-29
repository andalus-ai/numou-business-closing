package tech.kayys.numou.businessclosing.domain;

import java.util.Objects;

/** Reusable rule definition. Period-specific completion/evidence is modeled separately. */
public record ClosingRequirement(ClosingRequirementId id, String tenantId, String calendarId,
                                 String scopeCode, String code, String description,
                                 boolean mandatory, int sequence) {
    public ClosingRequirement {
        Objects.requireNonNull(id, "id");
        tenantId = requireText(tenantId, "tenantId");
        calendarId = requireText(calendarId, "calendarId");
        scopeCode = requireText(scopeCode, "scopeCode");
        code = requireText(code, "code");
        description = requireText(description, "description");
        if (sequence < 0) throw new IllegalArgumentException("sequence cannot be negative");
    }
    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
        return value;
    }
}
