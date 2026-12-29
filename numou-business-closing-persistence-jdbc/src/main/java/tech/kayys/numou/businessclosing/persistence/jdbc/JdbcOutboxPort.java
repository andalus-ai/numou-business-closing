package tech.kayys.numou.businessclosing.persistence.jdbc;

import tech.kayys.numou.businessclosing.application.OutboxPort;
import tech.kayys.numou.businessclosing.domain.ClosingPeriodOpened;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Objects;

/** Transactional outbox adapter; append participates in the caller's JDBC unit of work. */
public final class JdbcOutboxPort implements OutboxPort {
    private final JdbcUnitOfWork unitOfWork;

    public JdbcOutboxPort(JdbcUnitOfWork unitOfWork) {
        this.unitOfWork = Objects.requireNonNull(unitOfWork, "unitOfWork");
    }

    @Override
    public void append(ClosingPeriodOpened event) {
        Objects.requireNonNull(event, "event");
        String sql = """
                INSERT INTO business_closing_outbox
                    (event_id, tenant_id, aggregate_type, aggregate_id, aggregate_revision,
                     event_type, schema_version, occurred_at, actor_reference,
                     correlation_id, causation_id, payload)
                VALUES (?, ?, 'CLOSING_PERIOD', ?, ?, 'ClosingPeriodOpened', ?, ?, ?, ?, ?, ?)
                """;
        String payload = "{\"periodId\":\"" + event.periodId().value()
                + "\",\"businessReference\":\"" + escape(event.businessReference())
                + "\",\"status\":\"OPEN\"}";
        try (PreparedStatement statement = unitOfWork.connection().prepareStatement(sql)) {
            statement.setObject(1, event.eventId());
            statement.setString(2, event.tenantId());
            statement.setObject(3, event.periodId().value());
            statement.setLong(4, event.aggregateRevision());
            statement.setInt(5, event.schemaVersion());
            statement.setTimestamp(6, Timestamp.from(event.occurredAt()));
            statement.setString(7, event.actorReference());
            statement.setString(8, event.correlationId());
            statement.setString(9, event.causationId());
            statement.setString(10, payload);
            statement.executeUpdate();
        } catch (SQLException failure) {
            throw new JdbcPersistenceException("Unable to append closing period outbox event", failure);
        }
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
    }
}
