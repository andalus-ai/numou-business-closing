package tech.kayys.numou.businessclosing.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record ClosingPeriodOpened(
        UUID eventId,
        String tenantId,
        String businessReference,
        ClosingPeriodId periodId,
        long aggregateRevision,
        String actorReference,
        String correlationId,
        String causationId,
        Instant occurredAt,
        int schemaVersion) {
    public ClosingPeriodOpened {
        Objects.requireNonNull(eventId, "eventId");
        requireText(tenantId, "tenantId");
        requireText(businessReference, "businessReference");
        Objects.requireNonNull(periodId, "periodId");
        requireText(actorReference, "actorReference");
        requireText(correlationId, "correlationId");
        requireText(causationId, "causationId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        if (aggregateRevision < 1 || schemaVersion < 1) {
            throw new IllegalArgumentException("Revision and schema version must be positive");
        }
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
    }
}
