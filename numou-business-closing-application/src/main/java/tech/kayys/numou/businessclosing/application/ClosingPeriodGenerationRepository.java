package tech.kayys.numou.businessclosing.application;
import tech.kayys.numou.businessclosing.domain.*;
import java.util.List;
/** Atomic upsert port. Enforce uniqueness on tenant/calendar/revision/interval start. */
public interface ClosingPeriodGenerationRepository {
 List<ClosingPeriod> createMissing(String tenantId,String businessReference,String calendarId,
   int calendarRevision,List<ClosingInterval> intervals);
}
