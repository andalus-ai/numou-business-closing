package tech.kayys.numou.businessclosing.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

class ClosingPeriodTest {
    @Test
    void opensScheduledPeriodAndEmitsVersionedCorrelatedEvent() {
        ClosingPeriodId id = ClosingPeriodId.newId();
        ClosingPeriod period = new ClosingPeriod(id, "tenant-1", "business-1",
                new ClosingInterval(LocalDate.parse("2026-01-01"),
                        LocalDate.parse("2026-02-01"), ZoneId.of("Asia/Jakarta")));

        ClosingPeriodOpened event = period.open("actor-1", "correlation-1",
                "command-1", Instant.parse("2026-02-01T00:00:00Z"));

        assertEquals(ClosingPeriodStatus.OPEN, period.status());
        assertEquals(1, period.revision());
        assertEquals(id, event.periodId());
        assertEquals("tenant-1", event.tenantId());
        assertEquals("correlation-1", event.correlationId());
        assertEquals("command-1", event.causationId());
        assertEquals(1, event.schemaVersion());
    }

    @Test
    void cannotOpenPeriodTwice() {
        ClosingPeriod period = new ClosingPeriod(ClosingPeriodId.newId(), "tenant-1", "business-1",
                new ClosingInterval(LocalDate.parse("2026-01-01"),
                        LocalDate.parse("2026-02-01"), ZoneId.of("Asia/Jakarta")));
        period.open("actor-1", "correlation-1", "command-1", Instant.now());

        assertThrows(IllegalStateException.class,
                () -> period.open("actor-1", "correlation-2", "command-2", Instant.now()));
    }

    @Test
    void rejectsEmptyOrReversedInterval() {
        assertThrows(IllegalArgumentException.class, () -> new ClosingInterval(
                LocalDate.parse("2026-02-01"), LocalDate.parse("2026-02-01"), ZoneId.of("UTC")));
        assertThrows(IllegalArgumentException.class, () -> new ClosingInterval(
                LocalDate.parse("2026-03-01"), LocalDate.parse("2026-02-01"), ZoneId.of("UTC")));
    }
}
