package tech.kayys.numou.businessclosing.application;

import tech.kayys.numou.businessclosing.domain.ClosingCalendar;

/** Creates a calendar and its immutable initial schedule revision atomically. */
public interface ClosingCalendarProvisioningRepository {
    void create(ClosingCalendar calendar);
}
