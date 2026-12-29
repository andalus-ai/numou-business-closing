package tech.kayys.numou.businessclosing.domain;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class ClosingCalendarTest {
    @Test
    void calendarRevisionDoesNotMutateEarlierRevision() {
        var calendar = new ClosingCalendar(CalendarId.newId(), "tenant-1", "business-1", "Main",
                CalendarCadence.MONTHLY, LocalDate.of(2026, 1, 1),
                ZoneId.of("Asia/Jakarta"), LocalDate.of(2026, 1, 1));
        var first = calendar.currentRevision();

        var second = calendar.revise(CalendarCadence.QUARTERLY, LocalDate.of(2026, 4, 1),
                ZoneId.of("Asia/Jakarta"), LocalDate.of(2026, 4, 1));

        assertEquals(1, first.revision());
        assertEquals(CalendarCadence.MONTHLY, first.cadence());
        assertEquals(2, second.revision());
        assertThrows(IllegalArgumentException.class, () -> calendar.revise(CalendarCadence.WEEKLY,
                LocalDate.of(2026, 2, 1), ZoneId.of("Asia/Jakarta"), LocalDate.of(2026, 3, 1)));
        assertThrows(IllegalArgumentException.class, () -> calendar.revise(CalendarCadence.WEEKLY,
                LocalDate.of(2026, 4, 1), ZoneId.of("Asia/Jakarta"), LocalDate.of(2026, 4, 1)));
    }

    @Test
    void monthlyGeneratorProducesHalfOpenPeriodsPinnedToRevision() {
        var revision = new ClosingCalendarRevision(4, CalendarCadence.MONTHLY,
                LocalDate.of(2026, 1, 1), ZoneId.of("Asia/Jakarta"), LocalDate.of(2026, 1, 1));
        var generated = new ClosingPeriodGenerator().generate(revision, LocalDate.of(2026, 4, 1));

        assertEquals(3, generated.size());
        assertEquals(LocalDate.of(2026, 1, 1), generated.get(0).interval().startsOn());
        assertEquals(LocalDate.of(2026, 2, 1), generated.get(0).interval().endsBefore());
        assertEquals(4, generated.get(2).calendarRevision());
    }

    @Test
    void revisionEffectiveMidPeriodStartsAtEffectiveDateWithoutRewritingOldWindow() {
        var revision = new ClosingCalendarRevision(2, CalendarCadence.MONTHLY,
                LocalDate.of(2026, 1, 1), ZoneId.of("UTC"), LocalDate.of(2026, 1, 15));
        var generated = new ClosingPeriodGenerator().generate(revision, LocalDate.of(2026, 3, 1));

        assertEquals(2, generated.size());
        assertEquals(LocalDate.of(2026, 1, 15), generated.get(0).interval().startsOn());
        assertEquals(LocalDate.of(2026, 2, 1), generated.get(0).interval().endsBefore());
    }
}
