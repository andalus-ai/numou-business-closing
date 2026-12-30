package tech.kayys.numou.businessclosing.persistence.jdbc;

import tech.kayys.numou.businessclosing.application.OutboxMetricsPort;
import tech.kayys.numou.businessclosing.application.OutboxOperationalMetrics;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Objects;

/** PostgreSQL aggregate query for tenant-scoped outbox operational metrics. */
public final class JdbcOutboxMetricsPort implements OutboxMetricsPort {
    private final JdbcUnitOfWork unitOfWork;

    public JdbcOutboxMetricsPort(JdbcUnitOfWork unitOfWork) {
        this.unitOfWork = Objects.requireNonNull(unitOfWork, "unitOfWork");
    }

    @Override
    public OutboxOperationalMetrics snapshot(String tenantId, Instant observedAt) {
        if (tenantId == null || tenantId.isBlank()) throw new IllegalArgumentException("tenantId is required");
        Objects.requireNonNull(observedAt, "observedAt");
        String sql = """
                SELECT
                    count(*) FILTER (
                        WHERE published_at IS NULL AND dead_lettered_at IS NULL
                          AND lease_token IS NULL AND available_at <= ?
                    ) AS pending_count,
                    count(*) FILTER (
                        WHERE published_at IS NULL AND dead_lettered_at IS NULL
                          AND lease_token IS NOT NULL AND lease_until > ?
                    ) AS leased_count,
                    count(*) FILTER (
                        WHERE published_at IS NULL AND dead_lettered_at IS NULL
                          AND lease_token IS NULL AND available_at > ?
                    ) AS retry_scheduled_count,
                    count(*) FILTER (
                        WHERE published_at IS NULL AND dead_lettered_at IS NOT NULL
                    ) AS dead_letter_count,
                    count(*) FILTER (
                        WHERE published_at IS NULL AND dead_lettered_at IS NULL
                          AND lease_token IS NOT NULL AND lease_until <= ?
                    ) AS expired_lease_count,
                    min(created_at) FILTER (
                        WHERE published_at IS NULL AND dead_lettered_at IS NULL
                    ) AS oldest_pending_created_at,
                    min(available_at) FILTER (
                        WHERE published_at IS NULL AND dead_lettered_at IS NULL
                          AND lease_token IS NULL AND available_at > ?
                    ) AS next_retry_at
                FROM business_closing_outbox
                WHERE tenant_id = ?
                """;
        try (PreparedStatement statement = unitOfWork.connection().prepareStatement(sql)) {
            Timestamp now = Timestamp.from(observedAt);
            for (int i = 1; i <= 5; i++) statement.setTimestamp(i, now);
            statement.setString(6, tenantId);
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) throw new IllegalStateException("Outbox metrics aggregate returned no row");
                return new OutboxOperationalMetrics(
                        row.getLong("pending_count"),
                        row.getLong("leased_count"),
                        row.getLong("retry_scheduled_count"),
                        row.getLong("dead_letter_count"),
                        row.getLong("expired_lease_count"),
                        instant(row, "oldest_pending_created_at"),
                        instant(row, "next_retry_at"),
                        observedAt);
            }
        } catch (SQLException failure) {
            throw new JdbcPersistenceException("Unable to read outbox operational metrics", failure);
        }
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        Timestamp value = row.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
