package tech.kayys.numou.businessclosing.application;
import tech.kayys.numou.businessclosing.domain.*;
import java.time.*;
import java.util.Objects;
/** Authorized calendar revision command. The adapter retains prior revisions append-only. */
public final class ReviseClosingCalendar {
 private final ClosingCalendarRepository calendars; private final AuthorizationPort authorization; private final UnitOfWork unitOfWork;
 public ReviseClosingCalendar(ClosingCalendarRepository c,AuthorizationPort a,UnitOfWork u){calendars=Objects.requireNonNull(c);authorization=Objects.requireNonNull(a);unitOfWork=Objects.requireNonNull(u);}
 public Result handle(Command c,ActorContext actor){
  Objects.requireNonNull(c);Objects.requireNonNull(actor);
  if(!c.tenantId().equals(actor.tenantId()))throw new SecurityException("Command tenant does not match trusted actor context");
  return unitOfWork.execute(()->{
   authorization.require(actor,"business-closing.calendar.revise",c.calendarId().value().toString());
   ClosingCalendar calendar=calendars.getForUpdate(c.tenantId(),c.calendarId()).orElseThrow(()->new IllegalArgumentException("Closing calendar not found"));
   ClosingCalendarRevision revision=calendar.revise(c.cadence(),c.anchorDate(),c.timeZone(),c.effectiveFrom());
   calendars.save(calendar,c.expectedStorageRevision());return new Result(calendar.id(),revision.revision(),revision.effectiveFrom());
  });
 }
 public record Command(String tenantId,CalendarId calendarId,long expectedStorageRevision,CalendarCadence cadence,LocalDate anchorDate,ZoneId timeZone,LocalDate effectiveFrom){
  public Command{if(tenantId==null||tenantId.isBlank())throw new IllegalArgumentException("tenantId required");Objects.requireNonNull(calendarId);Objects.requireNonNull(cadence);Objects.requireNonNull(anchorDate);Objects.requireNonNull(timeZone);Objects.requireNonNull(effectiveFrom);if(expectedStorageRevision<0)throw new IllegalArgumentException("expectedStorageRevision cannot be negative");}
 }
 public record Result(CalendarId calendarId,int calendarRevision,LocalDate effectiveFrom){}
}
