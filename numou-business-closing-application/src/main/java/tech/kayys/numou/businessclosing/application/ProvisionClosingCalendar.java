package tech.kayys.numou.businessclosing.application;

import tech.kayys.numou.businessclosing.domain.CalendarCadence;
import tech.kayys.numou.businessclosing.domain.CalendarId;
import tech.kayys.numou.businessclosing.domain.ClosingCalendar;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

/** Provisions a tenant-owned calendar with schedule revision 1 in one unit of work. */
public final class ProvisionClosingCalendar {
    private final ClosingCalendarProvisioningRepository calendars;
    private final AuthorizationPort authorization;
    private final UnitOfWork unitOfWork;

    public ProvisionClosingCalendar(ClosingCalendarProvisioningRepository calendars,
                                    AuthorizationPort authorization, UnitOfWork unitOfWork) {
        this.calendars = Objects.requireNonNull(calendars, "calendars");
        this.authorization = Objects.requireNonNull(authorization, "authorization");
        this.unitOfWork = Objects.requireNonNull(unitOfWork, "unitOfWork");
    }

    public Result handle(Command command, ActorContext actor) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(actor, "actor");
        if (!command.tenantId().equals(actor.tenantId())) {
            throw new SecurityException("Command tenant does not match trusted actor context");
        }
        return unitOfWork.execute(() -> {
            authorization.require(actor, "business-closing.calendar.provision",
                    command.calendarId().value().toString());
            ClosingCalendar calendar = new ClosingCalendar(command.calendarId(), command.tenantId(),
                    command.businessReference(), command.name(), command.cadence(), command.anchorDate(),
                    command.timeZone(), command.effectiveFrom());
            calendars.create(calendar);
            return new Result(calendar.id(), calendar.currentRevision().revision(), 0);
        });
    }

    public record Command(String tenantId, CalendarId calendarId, String businessReference, String name,
                          CalendarCadence cadence, LocalDate anchorDate, ZoneId timeZone,
                          LocalDate effectiveFrom) {
        public Command {
            requireText(tenantId, "tenantId");
            Objects.requireNonNull(calendarId, "calendarId");
            requireText(businessReference, "businessReference");
            requireText(name, "name");
            Objects.requireNonNull(cadence, "cadence");
            Objects.requireNonNull(anchorDate, "anchorDate");
            Objects.requireNonNull(timeZone, "timeZone");
            Objects.requireNonNull(effectiveFrom, "effectiveFrom");
        }

        private static void requireText(String value, String name) {
            if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
        }
    }

    public record Result(CalendarId calendarId, int scheduleRevision, long storageRevision) {}
}
