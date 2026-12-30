package tech.kayys.numou.businessclosing.application;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Immutable event envelope leased to one delivery worker. */
public record OutboxMessage(
        UUID eventId, String tenantId, String aggregateType, UUID aggregateId,
        long aggregateRevision, String eventType, int schemaVersion,
        Instant occurredAt, String actorReference, String correlationId,
        String causationId, String payload, UUID leaseToken, String leasedBy,
        Instant leaseUntil, int attempts) {
    public OutboxMessage {
        Objects.requireNonNull(eventId, "eventId");
        requireText(tenantId, "tenantId");
        requireText(aggregateType, "aggregateType");
        Objects.requireNonNull(aggregateId, "aggregateId");
        if (aggregateRevision < 1 || schemaVersion < 1 || attempts < 1)
            throw new IllegalArgumentException("Revisions, schema version and attempts must be positive");
        requireText(eventType, "eventType");
        Objects.requireNonNull(occurredAt, "occurredAt");
        requireText(actorReference, "actorReference");
        requireText(correlationId, "correlationId");
        requireText(causationId, "causationId");
        Objects.requireNonNull(payload, "payload");
        Objects.requireNonNull(leaseToken, "leaseToken");
        requireText(leasedBy, "leasedBy");
        Objects.requireNonNull(leaseUntil, "leaseUntil");
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
    }
}
