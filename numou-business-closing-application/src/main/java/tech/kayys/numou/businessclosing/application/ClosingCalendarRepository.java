package tech.kayys.numou.businessclosing.application;
import tech.kayys.numou.businessclosing.domain.*;
import java.util.Optional;
/** Tenant-scoped persistence port; save enforces expected storage revision. */
public interface ClosingCalendarRepository {
 Optional<ClosingCalendar> getForUpdate(String tenantId, CalendarId calendarId);
 void save(ClosingCalendar calendar,long expectedStorageRevision);
}
