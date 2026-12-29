package tech.kayys.numou.businessclosing.domain;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

/** Immutable schedule definition pinned by every period generated from it. */
public record ClosingCalendarRevision(int revision, CalendarCadence cadence, LocalDate anchorDate,
                                      ZoneId timeZone, LocalDate effectiveFrom) {
    public ClosingCalendarRevision {
        if (revision < 1) throw new IllegalArgumentException("revision must be positive");
        Objects.requireNonNull(cadence, "cadence");
        Objects.requireNonNull(anchorDate, "anchorDate");
        Objects.requireNonNull(timeZone, "timeZone");
        Objects.requireNonNull(effectiveFrom, "effectiveFrom");
        if (effectiveFrom.isBefore(anchorDate))
            throw new IllegalArgumentException("effectiveFrom cannot precede anchorDate");
    }
}
