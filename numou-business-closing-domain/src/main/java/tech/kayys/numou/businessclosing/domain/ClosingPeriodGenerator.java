package tech.kayys.numou.businessclosing.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Pure schedule calculation. Persistence and duplicate prevention belong to the application layer. */
public final class ClosingPeriodGenerator {

    public List<GeneratedPeriod> generate(ClosingCalendarRevision calendar, LocalDate throughDate) {
        Objects.requireNonNull(calendar, "calendar");
        Objects.requireNonNull(throughDate, "throughDate");
        List<GeneratedPeriod> periods = new ArrayList<>();
        LocalDate boundary = calendar.anchorDate();
        int sequence = 0;

        while (boundary.isBefore(throughDate)) {
            LocalDate nextBoundary = nextBoundary(calendar, boundary);
            LocalDate effectiveStart = boundary.isBefore(calendar.effectiveFrom())
                    ? calendar.effectiveFrom() : boundary;
            if (effectiveStart.isBefore(nextBoundary)) {
                periods.add(new GeneratedPeriod(sequence++, calendar.revision(),
                        new ClosingInterval(effectiveStart, nextBoundary, calendar.timeZone())));
            }
            boundary = nextBoundary;
        }
        return List.copyOf(periods);
    }

    private LocalDate nextBoundary(ClosingCalendarRevision calendar, LocalDate boundary) {
        return switch (calendar.cadence()) {
            case WEEKLY -> boundary.plusWeeks(1);
            case MONTHLY -> calendar.anchorDate().plusMonths(
                    monthsBetween(calendar.anchorDate(), boundary) + 1);
            case QUARTERLY -> calendar.anchorDate().plusMonths(
                    monthsBetween(calendar.anchorDate(), boundary) + 3);
            case YEARLY -> calendar.anchorDate().plusYears(
                    boundary.getYear() - calendar.anchorDate().getYear() + 1L);
        };
    }

    private long monthsBetween(LocalDate anchor, LocalDate boundary) {
        return (long) (boundary.getYear() - anchor.getYear()) * 12
                + boundary.getMonthValue() - anchor.getMonthValue();
    }

    public record GeneratedPeriod(int sequence, int calendarRevision, ClosingInterval interval) {}
}
