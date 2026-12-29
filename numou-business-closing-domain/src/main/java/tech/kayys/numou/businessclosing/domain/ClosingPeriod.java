package tech.kayys.numou.businessclosing.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Aggregate root for one business closing interval. */
public final class ClosingPeriod {
    private final ClosingPeriodId id;
    private final String tenantId;
    private final String businessReference;
    private final String calendarId;
    private final int calendarRevision;
    private final ClosingInterval interval;
    private ClosingPeriodStatus status;
    private long revision;

    public ClosingPeriod(ClosingPeriodId id, String tenantId, String businessReference, ClosingInterval interval) {
        this(id, tenantId, businessReference, null, 0, interval);
    }

    public ClosingPeriod(ClosingPeriodId id, String tenantId, String businessReference,
                         String calendarId, int calendarRevision, ClosingInterval interval) {
        this(id, tenantId, businessReference, calendarId, calendarRevision,
                interval, ClosingPeriodStatus.SCHEDULED, 0);
    }

    private ClosingPeriod(ClosingPeriodId id, String tenantId, String businessReference,
                          String calendarId, int calendarRevision, ClosingInterval interval,
                          ClosingPeriodStatus status, long revision) {
        this.id = Objects.requireNonNull(id, "id");
        this.tenantId = text(tenantId, "tenantId");
        this.businessReference = text(businessReference, "businessReference");
        if (calendarId == null && calendarRevision != 0)
            throw new IllegalArgumentException("calendarRevision requires calendarId");
        if (calendarId != null && (calendarId.isBlank() || calendarRevision < 1))
            throw new IllegalArgumentException("calendar identity and positive revision required");
        if (revision < 0) throw new IllegalArgumentException("revision cannot be negative");
        this.calendarId = calendarId;
        this.calendarRevision = calendarRevision;
        this.interval = Objects.requireNonNull(interval, "interval");
        this.status = Objects.requireNonNull(status, "status");
        this.revision = revision;
    }

    /** Reconstitutes persisted state without emitting new domain events. */
    public static ClosingPeriod reconstitute(ClosingPeriodId id, String tenantId, String businessReference,
                                             String calendarId, int calendarRevision, ClosingInterval interval,
                                             ClosingPeriodStatus status, long revision) {
        return new ClosingPeriod(id, tenantId, businessReference, calendarId, calendarRevision,
                interval, status, revision);
    }

    public ClosingPeriodOpened open(String actor, String correlation, String causation, Instant at) {
        if (status != ClosingPeriodStatus.SCHEDULED)
            throw new IllegalStateException("Only a scheduled period can be opened");
        text(actor, "actorReference");
        text(correlation, "correlationId");
        text(causation, "causationId");
        Objects.requireNonNull(at, "occurredAt");
        status = ClosingPeriodStatus.OPEN;
        revision++;
        return new ClosingPeriodOpened(UUID.randomUUID(), tenantId, businessReference, id,
                revision, actor, correlation, causation, at, 1);
    }

    public ClosingPeriodId id() { return id; }
    public String tenantId() { return tenantId; }
    public String businessReference() { return businessReference; }
    public String calendarId() { return calendarId; }
    public int calendarRevision() { return calendarRevision; }
    public ClosingInterval interval() { return interval; }
    public ClosingPeriodStatus status() { return status; }
    public long revision() { return revision; }

    private static String text(String value, String name) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
        return value;
    }
}
