package tech.kayys.numou.businessclosing.persistence.jdbc;

import tech.kayys.numou.businessclosing.application.ClosingPeriodGenerationRepository;
import tech.kayys.numou.businessclosing.domain.*;

import java.sql.*;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Atomic, retry-safe generation backed by a tenant/calendar/revision/start-date unique key. */
public final class JdbcClosingPeriodGenerationRepository implements ClosingPeriodGenerationRepository {
    private final JdbcUnitOfWork unitOfWork;

    public JdbcClosingPeriodGenerationRepository(JdbcUnitOfWork unitOfWork) { this.unitOfWork = unitOfWork; }

    @Override
    public List<ClosingPeriod> createMissing(String tenantId, String businessReference, String calendarId,
                                             int calendarRevision, List<ClosingInterval> intervals) {
        if (tenantId == null || tenantId.isBlank() || businessReference == null || businessReference.isBlank())
            throw new IllegalArgumentException("tenantId and businessReference are required");
        UUID calendarUuid = UUID.fromString(calendarId);
        if (calendarRevision < 1) throw new IllegalArgumentException("calendarRevision must be positive");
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
                    statement.setObject(4, calendarUuid);
                    statement.setInt(5, calendarRevision);
                    statement.setObject(6, interval.startsOn());
                    statement.setObject(7, interval.endsBefore());
                    statement.setString(8, interval.timeZone().getId());
                    statement.executeUpdate();
                }
                try (PreparedStatement statement = connection.prepareStatement(select)) {
                    statement.setString(1, tenantId);
                    statement.setObject(2, calendarUuid);
                    statement.setInt(3, calendarRevision);
                    statement.setObject(4, interval.startsOn());
                    try (ResultSet row = statement.executeQuery()) {
                        if (!row.next()) throw new SQLException("Inserted or existing period could not be read back");
                        LocalDate persistedStart = row.getObject("starts_on", LocalDate.class);
                        LocalDate persistedEnd = row.getObject("ends_before", LocalDate.class);
                        String persistedBusiness = row.getString("business_reference");
                        String persistedZone = row.getString("time_zone");
                        if (!businessReference.equals(persistedBusiness)
                                || !interval.endsBefore().equals(persistedEnd)
                                || !interval.timeZone().getId().equals(persistedZone)) {
                            throw new OptimisticLockException(
                                    "A period already exists for this calendar revision and start date with different definition");
                        }
                        ClosingInterval persistedInterval = new ClosingInterval(
                                persistedStart, persistedEnd, ZoneId.of(persistedZone));
                        canonical.add(new ClosingPeriod(
                                new ClosingPeriodId((UUID) row.getObject("period_id")),
                                row.getString("tenant_id"), persistedBusiness,
                                row.getObject("calendar_id", UUID.class).toString(),
                                row.getInt("calendar_revision"), persistedInterval));
                    }
                }
            }
            return List.copyOf(canonical);
        } catch (SQLException failure) {
            throw new JdbcPersistenceException("Unable to generate closing periods", failure);
        }
    }
}
