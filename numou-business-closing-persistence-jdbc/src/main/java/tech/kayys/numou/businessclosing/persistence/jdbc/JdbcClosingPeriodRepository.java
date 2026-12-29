package tech.kayys.numou.businessclosing.persistence.jdbc;

import tech.kayys.numou.businessclosing.application.ClosingPeriodRepository;
import tech.kayys.numou.businessclosing.domain.*;

import java.sql.*;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

/** Tenant-scoped lifecycle repository with row locking and optimistic aggregate revision checks. */
public final class JdbcClosingPeriodRepository implements ClosingPeriodRepository {
    private final JdbcUnitOfWork unitOfWork;

    public JdbcClosingPeriodRepository(JdbcUnitOfWork unitOfWork) {
        this.unitOfWork = unitOfWork;
    }

    @Override
    public Optional<ClosingPeriod> getForUpdate(String tenantId, ClosingPeriodId periodId) {
        String sql = """
                SELECT period_id, tenant_id, business_reference, calendar_id, calendar_revision,
                       starts_on, ends_before, time_zone, status, aggregate_revision
                  FROM closing_period
                 WHERE tenant_id = ? AND period_id = ?
                 FOR UPDATE
                """;
        try (PreparedStatement statement = unitOfWork.connection().prepareStatement(sql)) {
            statement.setString(1, tenantId);
            statement.setObject(2, periodId.value());
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) return Optional.empty();
                UUID calendarUuid = row.getObject("calendar_id", UUID.class);
                ClosingInterval interval = new ClosingInterval(
                        row.getObject("starts_on", LocalDate.class),
                        row.getObject("ends_before", LocalDate.class),
                        ZoneId.of(row.getString("time_zone")));
                return Optional.of(ClosingPeriod.reconstitute(
                        new ClosingPeriodId((UUID) row.getObject("period_id")),
                        row.getString("tenant_id"), row.getString("business_reference"),
                        calendarUuid == null ? null : calendarUuid.toString(),
                        row.getInt("calendar_revision"), interval,
                        ClosingPeriodStatus.valueOf(row.getString("status")),
                        row.getLong("aggregate_revision")));
            }
        } catch (SQLException failure) {
            throw new JdbcPersistenceException("Unable to load closing period", failure);
        }
    }

    @Override
    public void save(ClosingPeriod period, long expectedRevision) {
        if (period.revision() != expectedRevision + 1)
            throw new IllegalArgumentException("Lifecycle save must advance exactly one aggregate revision");
        String sql = """
                UPDATE closing_period
                   SET status = ?, aggregate_revision = ?
                 WHERE tenant_id = ? AND period_id = ? AND aggregate_revision = ?
                """;
        try (PreparedStatement statement = unitOfWork.connection().prepareStatement(sql)) {
            statement.setString(1, period.status().name());
            statement.setLong(2, period.revision());
            statement.setString(3, period.tenantId());
            statement.setObject(4, period.id().value());
            statement.setLong(5, expectedRevision);
            if (statement.executeUpdate() != 1)
                throw new OptimisticLockException("Closing period aggregate revision changed");
        } catch (SQLException failure) {
            throw new JdbcPersistenceException("Unable to save closing period", failure);
        }
    }
}
