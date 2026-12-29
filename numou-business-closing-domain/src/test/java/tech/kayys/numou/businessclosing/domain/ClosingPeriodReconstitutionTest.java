package tech.kayys.numou.businessclosing.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ClosingPeriodReconstitutionTest {
    @Test
    void reconstitutesPersistedLifecycleWithoutChangingState() {
        ClosingPeriodId id = new ClosingPeriodId(UUID.randomUUID());
        ClosingInterval interval = new ClosingInterval(
                LocalDate.parse("2026-01-01"), LocalDate.parse("2026-02-01"), ZoneId.of("Asia/Jakarta"));

        ClosingPeriod period = ClosingPeriod.reconstitute(id, "tenant-a", "business-a",
                UUID.randomUUID().toString(), 3, interval, ClosingPeriodStatus.OPEN, 7);

        assertEquals(id, period.id());
        assertEquals("tenant-a", period.tenantId());
        assertEquals("business-a", period.businessReference());
        assertEquals(3, period.calendarRevision());
        assertEquals(ClosingPeriodStatus.OPEN, period.status());
        assertEquals(7, period.revision());
        assertThrows(IllegalStateException.class,
                () -> period.open("actor", "correlation", "causation", java.time.Instant.now()));
    }

    @Test
    void rejectsInvalidPersistedRevision() {
        ClosingInterval interval = new ClosingInterval(
                LocalDate.parse("2026-01-01"), LocalDate.parse("2026-02-01"), ZoneId.of("UTC"));
        assertThrows(IllegalArgumentException.class, () -> ClosingPeriod.reconstitute(
                new ClosingPeriodId(UUID.randomUUID()), "tenant-a", "business-a",
                UUID.randomUUID().toString(), 1, interval, ClosingPeriodStatus.SCHEDULED, -1));
    }
}
