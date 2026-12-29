package tech.kayys.numou.businessclosing.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Aggregate root for one business closing interval. */
public final class ClosingPeriod {
    private final ClosingPeriodId id;
    private final String tenantId;
    private final String businessReference;
    private final ClosingInterval interval;
    private ClosingPeriodStatus status;
    private long revision;

    public ClosingPeriod(ClosingPeriodId id, String tenantId, String businessReference,
                         ClosingInterval interval) {
        this.id = Objects.requireNonNull(id, "id");
        this.tenantId = requireText(tenantId, "tenantId");
        this.businessReference = requireText(businessReference, "businessReference");
        this.interval = Objects.requireNonNull(interval, "interval");
        this.status = ClosingPeriodStatus.SCHEDULED;
        this.revision = 0;
    }

    public ClosingPeriodOpened open(String actorReference, String correlationId,
                                    String causationId, Instant occurredAt) {
        if (status != ClosingPeriodStatus.SCHEDULED) {
            throw new IllegalStateException("Only a scheduled period can be opened");
        }
        requireText(actorReference, "actorReference");
        requireText(correlationId, "correlationId");
        requireText(causationId, "causationId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        status = ClosingPeriodStatus.OPEN;
        revision++;
        return new ClosingPeriodOpened(UUID.randomUUID(), tenantId, businessReference,
                id, revision, actorReference, correlationId, causationId, occurredAt, 1);
    }

    public ClosingPeriodId id() { return id; }
    public String tenantId() { return tenantId; }
    public String businessReference() { return businessReference; }
    public ClosingInterval interval() { return interval; }
    public ClosingPeriodStatus status() { return status; }
    public long revision() { return revision; }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
        return value;
    }
}
