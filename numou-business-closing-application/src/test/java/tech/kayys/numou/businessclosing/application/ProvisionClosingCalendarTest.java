package tech.kayys.numou.businessclosing.application;

import org.junit.jupiter.api.Test;
import tech.kayys.numou.businessclosing.domain.CalendarCadence;
import tech.kayys.numou.businessclosing.domain.CalendarId;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class ProvisionClosingCalendarTest {
    @Test
    void provisionsInitialRevisionOnlyAfterTenantAuthorization() {
        AtomicReference<String> authorizedAction = new AtomicReference<>();
        AtomicReference<String> persistedTenant = new AtomicReference<>();
        ClosingCalendarProvisioningRepository repository = calendar -> {
            persistedTenant.set(calendar.tenantId());
            assertEquals(1, calendar.currentRevision().revision());
        };
        AuthorizationPort authorization = (actor, action, resource) -> authorizedAction.set(action);
        UnitOfWork unitOfWork = new UnitOfWork() {
            @Override public <T> T execute(Supplier<T> work) { return work.get(); }
        };
        ProvisionClosingCalendar useCase = new ProvisionClosingCalendar(repository, authorization, unitOfWork);
        CalendarId id = CalendarId.newId();
        ProvisionClosingCalendar.Command command = new ProvisionClosingCalendar.Command(
                "tenant-a", id, "business-a", "Operations", CalendarCadence.MONTHLY,
                LocalDate.of(2026, 1, 1), ZoneId.of("Asia/Jakarta"), LocalDate.of(2026, 1, 1));

        ProvisionClosingCalendar.Result result = useCase.handle(command,
                new ActorContext("tenant-a", "actor-a", "correlation-a"));

        assertEquals("business-closing.calendar.provision", authorizedAction.get());
        assertEquals("tenant-a", persistedTenant.get());
        assertEquals(id, result.calendarId());
        assertEquals(1, result.scheduleRevision());
        assertEquals(0, result.storageRevision());
    }

    @Test
    void rejectsCrossTenantProvisioningBeforeStartingTransaction() {
        AtomicReference<Boolean> transactionStarted = new AtomicReference<>(false);
        UnitOfWork unitOfWork = new UnitOfWork() {
            @Override public <T> T execute(Supplier<T> work) {
                transactionStarted.set(true);
                return work.get();
            }
        };
        ProvisionClosingCalendar useCase = new ProvisionClosingCalendar(
                calendar -> fail("must not persist"),
                (actor, action, resource) -> fail("must not authorize"),
                unitOfWork);
        ProvisionClosingCalendar.Command command = new ProvisionClosingCalendar.Command(
                "tenant-a", CalendarId.newId(), "business-a", "Operations", CalendarCadence.MONTHLY,
                LocalDate.of(2026, 1, 1), ZoneId.of("UTC"), LocalDate.of(2026, 1, 1));

        assertThrows(SecurityException.class, () -> useCase.handle(command,
                new ActorContext("tenant-b", "actor-b", "correlation-b")));
        assertFalse(transactionStarted.get());
    }
}
