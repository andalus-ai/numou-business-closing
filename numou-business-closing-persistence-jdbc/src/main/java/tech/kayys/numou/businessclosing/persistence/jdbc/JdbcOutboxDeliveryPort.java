package tech.kayys.numou.businessclosing.persistence.jdbc;

import tech.kayys.numou.businessclosing.application.OutboxDeliveryPort;
import tech.kayys.numou.businessclosing.application.OutboxMessage;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** PostgreSQL lease protocol using SKIP LOCKED and per-claim fencing tokens. */
public final class JdbcOutboxDeliveryPort implements OutboxDeliveryPort {
    private final JdbcUnitOfWork unitOfWork;

    public JdbcOutboxDeliveryPort(JdbcUnitOfWork unitOfWork) {
        this.unitOfWork = Objects.requireNonNull(unitOfWork, "unitOfWork");
    }

    @Override
    public List<OutboxMessage> claim(String workerId, Instant now, Duration leaseDuration,
                                     int limit, int maxAttempts) {
        requireText(workerId, "workerId");
        Objects.requireNonNull(now, "now");
        positive(leaseDuration, "leaseDuration");
        if (limit < 1 || limit > 500) throw new IllegalArgumentException("limit must be between 1 and 500");
        if (maxAttempts < 1) throw new IllegalArgumentException("maxAttempts must be positive");
        Instant leaseUntil = now.plus(leaseDuration);
        try {
            String exhaust = """
                    UPDATE business_closing_outbox
                       SET dead_lettered_at = ?, lease_token = NULL, leased_by = NULL, lease_until = NULL
                     WHERE published_at IS NULL AND dead_lettered_at IS NULL
                       AND attempts >= ? AND lease_until <= ?
                    """;
            try (PreparedStatement statement = unitOfWork.connection().prepareStatement(exhaust)) {
                statement.setTimestamp(1, Timestamp.from(now));
                statement.setInt(2, maxAttempts);
                statement.setTimestamp(3, Timestamp.from(now));
                statement.executeUpdate();
            }

            String sql = """
                    WITH candidates AS (
                        SELECT event_scope.event_id
                          FROM business_closing_outbox AS event_scope
                         WHERE event_scope.published_at IS NULL AND dead_lettered_at IS NULL
                           AND available_at <= ?
                           AND (lease_until IS NULL OR lease_until <= ?)
                           AND attempts < ?
                           -- Do not overtake an earlier unpublished event for this aggregate.
                           -- Dead-lettered predecessors intentionally block the stream until replay.
                           AND NOT EXISTS (
                               SELECT 1
                                 FROM business_closing_outbox AS predecessor
                                WHERE predecessor.tenant_id = event_scope.tenant_id
                                  AND predecessor.aggregate_type = event_scope.aggregate_type
                                  AND predecessor.aggregate_id = event_scope.aggregate_id
                                  AND predecessor.published_at IS NULL
                                  AND (
                                      predecessor.aggregate_revision < event_scope.aggregate_revision
                                      OR (predecessor.aggregate_revision = event_scope.aggregate_revision
                                          AND (predecessor.created_at < event_scope.created_at
                                               OR (predecessor.created_at = event_scope.created_at
                                                   AND predecessor.event_id < event_scope.event_id)))
                                  )
                           )
                         ORDER BY available_at, created_at, event_id
                         LIMIT ?
                         FOR UPDATE SKIP LOCKED
                    )
                    UPDATE business_closing_outbox AS event
                       SET lease_token = gen_random_uuid(), leased_by = ?,
                           lease_until = ?, attempts = event.attempts + 1
                      FROM candidates
                     WHERE event.event_id = candidates.event_id
                    RETURNING event.event_id, event.tenant_id, event.aggregate_type,
                              event.aggregate_id, event.aggregate_revision, event.event_type,
                              event.schema_version, event.occurred_at, event.actor_reference,
                              event.correlation_id, event.causation_id, event.payload,
                              event.lease_token, event.leased_by, event.lease_until, event.attempts
                    """;
            List<OutboxMessage> messages = new ArrayList<>();
            try (PreparedStatement statement = unitOfWork.connection().prepareStatement(sql)) {
                statement.setTimestamp(1, Timestamp.from(now));
                statement.setTimestamp(2, Timestamp.from(now));
                statement.setInt(3, maxAttempts);
                statement.setInt(4, limit);
                statement.setString(5, workerId);
                statement.setTimestamp(6, Timestamp.from(leaseUntil));
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) messages.add(map(rows));
                }
            }
            return List.copyOf(messages);
        } catch (SQLException failure) {
            throw new JdbcPersistenceException("Unable to claim outbox events", failure);
        }
    }

    @Override
    public boolean acknowledge(UUID eventId, UUID leaseToken, Instant publishedAt) {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(leaseToken, "leaseToken");
        Objects.requireNonNull(publishedAt, "publishedAt");
        String sql = """
                UPDATE business_closing_outbox
                   SET published_at = ?, lease_token = NULL, leased_by = NULL, lease_until = NULL,
                       last_error = NULL
                 WHERE event_id = ? AND lease_token = ?
                   AND published_at IS NULL AND dead_lettered_at IS NULL
                   AND lease_until > ?
                """;
        try (PreparedStatement statement = unitOfWork.connection().prepareStatement(sql)) {
            statement.setTimestamp(1, Timestamp.from(publishedAt));
            statement.setObject(2, eventId);
            statement.setObject(3, leaseToken);
            statement.setTimestamp(4, Timestamp.from(publishedAt));
            return statement.executeUpdate() == 1;
        } catch (SQLException failure) {
            throw new JdbcPersistenceException("Unable to acknowledge outbox event", failure);
        }
    }

    @Override
    public boolean retry(UUID eventId, UUID leaseToken, Instant availableAt,
                         String error, Instant failedAt, int maxAttempts) {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(leaseToken, "leaseToken");
        Objects.requireNonNull(availableAt, "availableAt");
        Objects.requireNonNull(failedAt, "failedAt");
        requireText(error, "error");
        if (maxAttempts < 1) throw new IllegalArgumentException("maxAttempts must be positive");
        String sql = """
                UPDATE business_closing_outbox
                   SET available_at = ?, last_error = ?,
                       dead_lettered_at = CASE WHEN attempts >= ? THEN ? ELSE NULL END,
                       lease_token = NULL, leased_by = NULL, lease_until = NULL
                 WHERE event_id = ? AND lease_token = ?
                   AND published_at IS NULL AND dead_lettered_at IS NULL
                   AND lease_until > ?
                """;
        try (PreparedStatement statement = unitOfWork.connection().prepareStatement(sql)) {
            statement.setTimestamp(1, Timestamp.from(availableAt));
            statement.setString(2, error);
            statement.setInt(3, maxAttempts);
            statement.setTimestamp(4, Timestamp.from(failedAt));
            statement.setObject(5, eventId);
            statement.setObject(6, leaseToken);
            statement.setTimestamp(7, Timestamp.from(failedAt));
            return statement.executeUpdate() == 1;
        } catch (SQLException failure) {
            throw new JdbcPersistenceException("Unable to schedule outbox retry", failure);
        }
    }


    @Override
    public boolean renewLease(UUID eventId, UUID leaseToken, Instant now, Duration leaseDuration) {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(leaseToken, "leaseToken");
        Objects.requireNonNull(now, "now");
        positive(leaseDuration, "leaseDuration");
        Instant leaseUntil = now.plus(leaseDuration);
        String sql = """
                UPDATE business_closing_outbox
                   SET lease_until = ?
                 WHERE event_id = ? AND lease_token = ?
                   AND published_at IS NULL AND dead_lettered_at IS NULL
                   AND lease_until > ?
                """;
        try (PreparedStatement statement = unitOfWork.connection().prepareStatement(sql)) {
            statement.setTimestamp(1, Timestamp.from(leaseUntil));
            statement.setObject(2, eventId);
            statement.setObject(3, leaseToken);
            statement.setTimestamp(4, Timestamp.from(now));
            return statement.executeUpdate() == 1;
        } catch (SQLException failure) {
            throw new JdbcPersistenceException("Unable to renew outbox lease", failure);
        }
    }

    private static OutboxMessage map(ResultSet row) throws SQLException {
        return new OutboxMessage(row.getObject("event_id", UUID.class),
                row.getString("tenant_id"), row.getString("aggregate_type"),
                row.getObject("aggregate_id", UUID.class), row.getLong("aggregate_revision"),
                row.getString("event_type"), row.getInt("schema_version"),
                row.getTimestamp("occurred_at").toInstant(), row.getString("actor_reference"),
                row.getString("correlation_id"), row.getString("causation_id"),
                row.getString("payload"), row.getObject("lease_token", UUID.class),
                row.getString("leased_by"), row.getTimestamp("lease_until").toInstant(),
                row.getInt("attempts"));
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
    }
    private static void positive(Duration value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isZero() || value.isNegative()) throw new IllegalArgumentException(name + " must be positive");
    }
}
