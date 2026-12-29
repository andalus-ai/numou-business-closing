package tech.kayys.numou.businessclosing.persistence.jdbc;

import tech.kayys.numou.businessclosing.application.ClosingCalendarRepository;
import tech.kayys.numou.businessclosing.domain.*;

import java.sql.*;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

/** PostgreSQL-compatible calendar persistence with append-only revision history and optimistic locking. */
public final class JdbcClosingCalendarRepository implements ClosingCalendarRepository {
    private final JdbcUnitOfWork unitOfWork;

    public JdbcClosingCalendarRepository(JdbcUnitOfWork unitOfWork) { this.unitOfWork = unitOfWork; }

    @Override
    public Optional<ClosingCalendar> getForUpdate(String tenantId, CalendarId calendarId) {
        String sql = """
                SELECT c.business_reference, c.name, c.storage_revision,
                       r.schedule_revision, r.cadence, r.anchor_date, r.time_zone, r.effective_from
                  FROM closing_calendar c
                  JOIN closing_calendar_revision r
                    ON r.tenant_id = c.tenant_id AND r.calendar_id = c.calendar_id
                   AND r.schedule_revision = c.current_schedule_revision
                 WHERE c.tenant_id = ? AND c.calendar_id = ?
                 FOR UPDATE OF c
                """;
        try (PreparedStatement statement = unitOfWork.connection().prepareStatement(sql)) {
            statement.setString(1, tenantId);
            statement.setObject(2, calendarId.value());
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) return Optional.empty();
                ClosingCalendarRevision revision = new ClosingCalendarRevision(
                        rows.getInt("schedule_revision"),
                        CalendarCadence.valueOf(rows.getString("cadence")),
                        rows.getObject("anchor_date", LocalDate.class),
                        ZoneId.of(rows.getString("time_zone")),
                        rows.getObject("effective_from", LocalDate.class));
                return Optional.of(ClosingCalendar.reconstitute(calendarId, tenantId,
                        rows.getString("business_reference"), rows.getString("name"), revision));
            }
        } catch (SQLException failure) {
            throw new JdbcPersistenceException("Unable to load closing calendar", failure);
        }
    }

    @Override
    public void save(ClosingCalendar calendar, long expectedStorageRevision) {
        String update = """
                UPDATE closing_calendar
                   SET current_schedule_revision = ?, storage_revision = storage_revision + 1
                 WHERE tenant_id = ? AND calendar_id = ? AND storage_revision = ?
                """;
        String insertRevision = """
                INSERT INTO closing_calendar_revision
                    (tenant_id, calendar_id, schedule_revision, cadence, anchor_date, time_zone, effective_from)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
        try {
            Connection connection = unitOfWork.connection();
            try (PreparedStatement statement = connection.prepareStatement(update)) {
                statement.setInt(1, calendar.currentRevision().revision());
                statement.setString(2, calendar.tenantId());
                statement.setObject(3, calendar.id().value());
                statement.setLong(4, expectedStorageRevision);
                if (statement.executeUpdate() != 1)
                    throw new OptimisticLockException("Closing calendar storage revision changed");
            }
            try (PreparedStatement statement = connection.prepareStatement(insertRevision)) {
                ClosingCalendarRevision revision = calendar.currentRevision();
                statement.setString(1, calendar.tenantId());
                statement.setObject(2, calendar.id().value());
                statement.setInt(3, revision.revision());
                statement.setString(4, revision.cadence().name());
                statement.setObject(5, revision.anchorDate());
                statement.setString(6, revision.timeZone().getId());
                statement.setObject(7, revision.effectiveFrom());
                statement.executeUpdate();
            }
        } catch (SQLException failure) {
            throw new JdbcPersistenceException("Unable to save closing calendar", failure);
        }
    }
}
