package tech.kayys.numou.businessclosing.application;

import static org.junit.jupiter.api.Assertions.*;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import tech.kayys.numou.businessclosing.domain.CalendarCadence;
import tech.kayys.numou.businessclosing.domain.CalendarId;

class CalendarWorkflowCommandTest {
 @Test void generationCommandRequiresTrustedTenantAndHorizon() {
  assertThrows(IllegalArgumentException.class,()->new GenerateClosingPeriods.Command("",CalendarId.newId(),LocalDate.now()));
  assertThrows(NullPointerException.class,()->new GenerateClosingPeriods.Command("tenant",null,LocalDate.now()));
 }
 @Test void revisionCommandRequiresPositiveStorageRevision() {
  assertThrows(IllegalArgumentException.class,()->new ReviseClosingCalendar.Command("tenant",CalendarId.newId(),-1,
   CalendarCadence.MONTHLY,LocalDate.of(2026,1,1),ZoneId.of("Asia/Jakarta"),LocalDate.of(2026,1,1)));
 }
}
