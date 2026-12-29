package tech.kayys.numou.businessclosing.domain;

import java.util.Objects;

/** Independent operational boundary (for example, a branch, site, department, or project). */
public record ClosingScope(ClosingScopeId id, String tenantId, String businessReference,
                           String calendarId, String code, String name, boolean mandatory) {
    public ClosingScope {
        Objects.requireNonNull(id, "id");
        tenantId = requireText(tenantId, "tenantId");
        businessReference = requireText(businessReference, "businessReference");
        calendarId = requireText(calendarId, "calendarId");
        code = requireText(code, "code");
        name = requireText(name, "name");
    }
    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
        return value;
    }
}
