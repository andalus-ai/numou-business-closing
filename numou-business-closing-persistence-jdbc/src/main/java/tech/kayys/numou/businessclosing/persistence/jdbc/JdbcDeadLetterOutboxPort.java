package tech.kayys.numou.businessclosing.persistence.jdbc;

import tech.kayys.numou.businessclosing.application.DeadLetterOutboxEntry;
import tech.kayys.numou.businessclosing.application.DeadLetterOutboxPort;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** PostgreSQL dead-letter inspection and audited replay adapter. */
public final class JdbcDeadLetterOutboxPort implements DeadLetterOutboxPort {
    private final JdbcUnitOfWork unitOfWork;

    public JdbcDeadLetterOutboxPort(JdbcUnitOfWork unitOfWork) {
        this.unitOfWork = Objects.requireNonNull(unitOfWork, "unitOfWork");
    }

    @Override
    public List<DeadLetterOutboxEntry> list(String tenantId, int limit, int offset) {
        requireText(tenantId, "tenantId");
        if (limit < 1 || limit > 100 || offset < 0 || offset > 1_000_000)
            throw new IllegalArgumentException("Invalid page bounds");
        String sql = """
                SELECT event_id, tenant_id, aggregate_type, aggregate_id, event_type,
                       occurred_at, attempts, last_error, dead_lettered_at, replay_count
                  FROM business_closing_outbox
                 WHERE tenant_id = ? AND dead_lettered_at IS NOT NULL AND published_at IS NULL
                 ORDER BY dead_lettered_at DESC, event_id
                 LIMIT ? OFFSET ?
                """;
        try (PreparedStatement statement = unitOfWork.connection().prepareStatement(sql)) {
            statement.setString(1, tenantId);
            statement.setInt(2, limit);
            statement.setInt(3, offset);
            try (ResultSet rows = statement.executeQuery()) {
                List<DeadLetterOutboxEntry> result = new ArrayList<>();
                while (rows.next()) result.add(new DeadLetterOutboxEntry(
                        rows.getObject("event_id", UUID.class), rows.getString("tenant_id"),
                        rows.getString("aggregate_type"), rows.getObject("aggregate_id", UUID.class),
                        rows.getString("event_type"), rows.getTimestamp("occurred_at").toInstant(),
                        rows.getInt("attempts"), rows.getString("last_error"),
                        rows.getTimestamp("dead_lettered_at").toInstant(), rows.getInt("replay_count")));
                return List.copyOf(result);
            }
        } catch (SQLException failure) {
            throw new JdbcPersistenceException("Unable to list dead-letter outbox events", failure);
        }
    }

    @Override
    public boolean replay(String tenantId, UUID eventId, String actorReference, String reason, Instant requestedAt) {
        requireText(tenantId, "tenantId");
        Objects.requireNonNull(eventId, "eventId");
        requireText(actorReference, "actorReference");
        requireText(reason, "reason");
        Objects.requireNonNull(requestedAt, "requestedAt");
        String update = """
                UPDATE business_closing_outbox
                   SET dead_lettered_at = NULL, available_at = ?, attempts = 0,
                       replay_count = replay_count + 1, last_error = NULL,
                       lease_token = NULL, leased_by = NULL, lease_until = NULL
                 WHERE tenant_id = ? AND event_id = ? AND published_at IS NULL
                   AND dead_lettered_at IS NOT NULL
                   AND lease_token IS NULL
                RETURNING replay_count, attempts
                """;
        try (PreparedStatement statement = unitOfWork.connection().prepareStatement(update)) {
            statement.setTimestamp(1, Timestamp.from(requestedAt));
            statement.setString(2, tenantId);
            statement.setObject(3, eventId);
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) return false;
                int replayCount = row.getInt("replay_count");
                // attempts is reset for a fresh delivery budget; the audit retains the
                // terminal attempt count captured immediately before this update.
                String audit = """
                        INSERT INTO business_closing_outbox_replay_audit
                            (event_id, tenant_id, replay_count, actor_reference, reason,
                             previous_attempts, requested_at)
                        SELECT event_id, tenant_id, ?, ?, ?, attempts, ?
                          FROM business_closing_outbox
                         WHERE event_id = ? AND tenant_id = ?
                        """;
                // The event update and audit insert share the same UnitOfWork. The
                // previous attempt count is read from the terminal audit snapshot below.
                try (PreparedStatement auditStatement = unitOfWork.connection().prepareStatement(audit)) {
                    auditStatement.setInt(1, replayCount);
                    auditStatement.setString(2, actorReference);
                    auditStatement.setString(3, reason);
                    auditStatement.setTimestamp(4, Timestamp.from(requestedAt));
                    auditStatement.setObject(5, eventId);
                    auditStatement.setString(6, tenantId);
                    auditStatement.executeUpdate();
                }
                return true;
            }
        } catch (SQLException failure) {
            throw new JdbcPersistenceException("Unable to replay dead-letter outbox event", failure);
        }
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
    }
}        String replay = """
                WITH target AS MATERIALIZED (
                    SELECT event_id, tenant_id, attempts
                      FROM business_closing_outbox
                     WHERE tenant_id = ? AND event_id = ? AND published_at IS NULL
                       AND dead_lettered_at IS NOT NULL AND lease_token IS NULL
                     FOR UPDATE
                ),
                replayed AS (
                    UPDATE business_closing_outbox AS event
                       SET dead_lettered_at = NULL, available_at = ?, attempts = 0,
                           replay_count = replay_count + 1, last_error = NULL,
                           lease_token = NULL, leased_by = NULL, lease_until = NULL
                      FROM target
                     WHERE event.event_id = target.event_id AND event.tenant_id = target.tenant_id
                    RETURNING event.event_id, event.tenant_id, event.replay_count,
                              target.attempts AS previous_attempts
                )
                INSERT INTO business_closing_outbox_replay_audit
                    (event_id, tenant_id, replay_count, actor_reference, reason,
                     previous_attempts, requested_at)
                SELECT event_id, tenant_id, replay_count, ?, ?, previous_attempts, ?
                  FROM replayed
                RETURNING audit_id
                """;
        try (PreparedStatement statement = unitOfWork.connection().prepareStatement(replay)) {
            statement.setString(1, tenantId);
            statement.setObject(2, eventId);
            statement.setTimestamp(3, Timestamp.from(requestedAt));
            statement.setString(4, actorReference);
            statement.setString(5, reason);
            statement.setTimestamp(6, Timestamp.from(requestedAt));
            try (ResultSet row = statement.executeQuery()) {
                return row.next();
            }
        } catch (SQLException failure) {
            throw new JdbcPersistenceException("Unable to replay dead-letter outbox event", failure);
        }
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
    }
}
