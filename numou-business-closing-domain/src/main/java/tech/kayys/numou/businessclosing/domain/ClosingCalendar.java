package tech.kayys.numou.businessclosing.domain;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

/** Calendar aggregate. Historical revisions are immutable values and are retained by the repository. */
public final class ClosingCalendar {
    private final CalendarId id;
    private final String tenantId;
    private final String businessReference;
    private final String name;
    private ClosingCalendarRevision currentRevision;

    public ClosingCalendar(CalendarId id, String tenantId, String businessReference, String name,
                           CalendarCadence cadence, LocalDate anchorDate, ZoneId timeZone,
                           LocalDate effectiveFrom) {
        this(id, tenantId, businessReference, name,
                new ClosingCalendarRevision(1, cadence, anchorDate, timeZone, effectiveFrom));
    }

    private ClosingCalendar(CalendarId id, String tenantId, String businessReference, String name,
                            ClosingCalendarRevision currentRevision) {
        this.id = Objects.requireNonNull(id, "id");
        this.tenantId = requireText(tenantId, "tenantId");
        this.businessReference = requireText(businessReference, "businessReference");
        this.name = requireText(name, "name");
        this.currentRevision = Objects.requireNonNull(currentRevision, "currentRevision");
    }

    /** Persistence reconstitution. The supplied revision is immutable and already validated. */
    public static ClosingCalendar reconstitute(CalendarId id, String tenantId, String businessReference,
                                                String name, ClosingCalendarRevision currentRevision) {
        return new ClosingCalendar(id, tenantId, businessReference, name, currentRevision);
    }

    /** Creates a new revision; it never mutates an already-issued revision value. */
    public ClosingCalendarRevision revise(CalendarCadence cadence, LocalDate anchorDate,
                                           ZoneId timeZone, LocalDate effectiveFrom) {
        Objects.requireNonNull(effectiveFrom, "effectiveFrom");
        if (!effectiveFrom.isAfter(currentRevision.effectiveFrom()))
            throw new IllegalArgumentException("A revision must become effective after the current revision");
        if (effectiveFrom.isBefore(anchorDate))
            throw new IllegalArgumentException("effectiveFrom cannot precede anchorDate");
        currentRevision = new ClosingCalendarRevision(currentRevision.revision() + 1,
                cadence, anchorDate, timeZone, effectiveFrom);
        return currentRevision;
    }

    public CalendarId id() { return id; }
    public String tenantId() { return tenantId; }
    public String businessReference() { return businessReference; }
    public String name() { return name; }
    public ClosingCalendarRevision currentRevision() { return currentRevision; }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
        return value;
    }
}
