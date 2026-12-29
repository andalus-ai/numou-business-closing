package tech.kayys.numou.businessclosing.domain;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

/** A business-date interval using inclusive start and exclusive end semantics. */
public record ClosingInterval(LocalDate startsOn, LocalDate endsBefore, ZoneId timeZone) {
    public ClosingInterval {
        Objects.requireNonNull(startsOn, "startsOn");
        Objects.requireNonNull(endsBefore, "endsBefore");
        Objects.requireNonNull(timeZone, "timeZone");
        if (!startsOn.isBefore(endsBefore)) {
            throw new IllegalArgumentException("Closing interval must have a positive duration");
        }
    }
}
