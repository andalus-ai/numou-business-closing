package tech.kayys.numou.businessclosing.application;
import tech.kayys.numou.businessclosing.domain.*;
import java.time.LocalDate;
import java.util.*;
/** Orchestrates generation. Database uniqueness makes concurrent retries safe. */
public final class GenerateClosingPeriods {
 private final ClosingCalendarRepository calendars;private final ClosingPeriodGenerationRepository periods;
 private final AuthorizationPort authorization;private final UnitOfWork unitOfWork;private final ClosingPeriodGenerator generator;
 public GenerateClosingPeriods(ClosingCalendarRepository c,ClosingPeriodGenerationRepository p,AuthorizationPort a,UnitOfWork u,ClosingPeriodGenerator g){
  calendars=Objects.requireNonNull(c);periods=Objects.requireNonNull(p);authorization=Objects.requireNonNull(a);unitOfWork=Objects.requireNonNull(u);generator=Objects.requireNonNull(g);
 }
 public Result handle(Command c,ActorContext actor){
  Objects.requireNonNull(c);Objects.requireNonNull(actor);if(!c.tenantId().equals(actor.tenantId()))throw new SecurityException("Command tenant does not match trusted actor context");
  return unitOfWork.execute(()->{
   authorization.require(actor,"business-closing.period.generate",c.calendarId().value().toString());
   ClosingCalendar calendar=calendars.getForUpdate(c.tenantId(),c.calendarId()).orElseThrow(()->new IllegalArgumentException("Closing calendar not found"));
   ClosingCalendarRevision schedule=calendar.currentRevision();
   List<ClosingInterval> intervals=generator.generate(schedule,c.throughDate()).stream().map(ClosingPeriodGenerator.GeneratedPeriod::interval).toList();
   List<ClosingPeriod> created=periods.createMissing(c.tenantId(),calendar.businessReference(),calendar.id().value().toString(),schedule.revision(),intervals);
   return new Result(calendar.id(),schedule.revision(),created.size(),created.stream().map(p->p.id().value().toString()).toList());
  });
 }
 public record Command(String tenantId,CalendarId calendarId,LocalDate throughDate){
  public Command{if(tenantId==null||tenantId.isBlank())throw new IllegalArgumentException("tenantId required");Objects.requireNonNull(calendarId);Objects.requireNonNull(throughDate);}
 }
 public record Result(CalendarId calendarId,int calendarRevision,int periodCount,List<String> periodIds){public Result{periodIds=List.copyOf(periodIds);}}
}
