package tech.kayys.numou.businessclosing.persistence.jdbc;

import tech.kayys.numou.businessclosing.application.ClosingPeriodGenerationRepository;
import tech.kayys.numou.businessclosing.domain.*;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/** Atomic, retry-safe generation backed by a tenant/calendar/revision/start-date unique key. */
public final class JdbcClosingPeriodGenerationRepository implements ClosingPeriodGenerationRepository {
    private final JdbcUnitOfWork unitOfWork;

    public JdbcClosingPeriodGenerationRepository(JdbcUnitOfWork unitOfWork) { this.unitOfWork = unitOfWork; }

    @Override
    public List<ClosingPeriod> createMissing(String tenantId, String businessReference, String calendarId,
                                             int calendarRevision, List<ClosingInterval> intervals) {
        if (intervals == null || intervals.isEmpty()) return List.of();
        String insert = """
                INSERT INTO closing_period
                    (period_id, tenant_id, business_reference, calendar_id, calendar_revision,
                     starts_on, ends_before, time_zone, status, aggregate_revision)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'SCHEDULED', 0)
                ON CONFLICT (tenant_id, calendar_id, calendar_revision, starts_on) DO NOTHING
                """;
        String select = """
                SELECT period_id, tenant_id, business_reference, calendar_id, calendar_revision,
                       starts_on, ends_before, time_zone
                  FROM closing_period
                 WHERE tenant_id = ? AND calendar_id = ? AND calendar_revision = ? AND starts_on = ?
                """;
        List<ClosingPeriod> canonical = new ArrayList<>(intervals.size());
        try {
            Connection connection = unitOfWork.connection();
            for (ClosingInterval interval : intervals) {
                try (PreparedStatement statement = connection.prepareStatement(insert)) {
                    statement.setObject(1, ClosingPeriodId.newId().value());
                    statement.setString(2, tenantId);
                    statement.setString(3, businessReference);
                    statement.setString(4, calendarId);
                    statement.setInt(5, calendarRevision);
                    statement.setObject(6, interval.startsOn());
                    statement.setObject(7, interval.endsBefore());
                    statement.setString(8, interval.timeZone().getId());
                    statement.executeUpdate();
                }
                try (PreparedStatement statement = connection.prepareStatement(select)) {
                    statement.setString(1, tenantId);
                    statement.setString(2, calendarId);
                    statement.setInt(3, calendarRevision);
                    statement.setObject(4, interval.startsOn());
                    try (ResultSet row = statement.executeQuery()) {
                        if (!row.next()) throw new SQLException("Inserted or existing period could not be read back");
                        ClosingInterval persistedInterval = new ClosingInterval(
                                row.getObject("starts_on", java.time.LocalDate.class),
                                row.getObject("ends_before", java.time.LocalDate.class),
                                java.time.ZoneId.of(row.getString("time_zone")));
                        canonical.add(new ClosingPeriod(
                                new ClosingPeriodId((java.util.UUID) row.getObject("period_id")),
                                row.getString("tenant_id"), row.getString("business_reference"),
                                row.getString("calendar_id"), row.getInt("calendar_revision"), persistedInterval));
                    }
                }
            }
            return List.copyOf(canonical);
        } catch (SQLException failure) {
            throw new JdbcPersistenceException("Unable to generate closing periods", failure);
        }
    }
}
