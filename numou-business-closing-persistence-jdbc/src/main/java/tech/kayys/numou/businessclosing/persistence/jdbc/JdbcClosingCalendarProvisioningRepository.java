package tech.kayys.numou.businessclosing.persistence.jdbc;

import tech.kayys.numou.businessclosing.application.ClosingCalendarProvisioningRepository;
import tech.kayys.numou.businessclosing.domain.ClosingCalendar;
import tech.kayys.numou.businessclosing.domain.ClosingCalendarRevision;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Objects;

/** Inserts the calendar root and initial immutable revision in the caller's transaction. */
public final class JdbcClosingCalendarProvisioningRepository implements ClosingCalendarProvisioningRepository {
    private final JdbcUnitOfWork unitOfWork;

    public JdbcClosingCalendarProvisioningRepository(JdbcUnitOfWork unitOfWork) {
        this.unitOfWork = Objects.requireNonNull(unitOfWork, "unitOfWork");
    }

    @Override
    public void create(ClosingCalendar calendar) {
        Objects.requireNonNull(calendar, "calendar");
        ClosingCalendarRevision revision = calendar.currentRevision();
        String insertCalendar = """
                INSERT INTO closing_calendar
                    (tenant_id, calendar_id, business_reference, name,
                     current_schedule_revision, storage_revision)
                VALUES (?, ?, ?, ?, ?, 0)
                """;
        String insertRevision = """
                INSERT INTO closing_calendar_revision
                    (tenant_id, calendar_id, schedule_revision, cadence, anchor_date, time_zone, effective_from)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
        try {
            Connection connection = unitOfWork.connection();
            try (PreparedStatement statement = connection.prepareStatement(insertCalendar)) {
                statement.setString(1, calendar.tenantId());
                statement.setObject(2, calendar.id().value());
                statement.setString(3, calendar.businessReference());
                statement.setString(4, calendar.name());
                statement.setInt(5, revision.revision());
                statement.executeUpdate();
            }
            try (PreparedStatement statement = connection.prepareStatement(insertRevision)) {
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
            throw new JdbcPersistenceException("Unable to provision closing calendar", failure);
        }
    }
}
