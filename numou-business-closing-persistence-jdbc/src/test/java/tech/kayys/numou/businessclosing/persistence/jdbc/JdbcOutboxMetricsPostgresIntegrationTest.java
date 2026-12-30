package tech.kayys.numou.businessclosing.persistence.jdbc;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class JdbcOutboxMetricsPostgresIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");
    private static PGSimpleDataSource dataSource;
    private JdbcUnitOfWork unitOfWork;
    private JdbcOutboxMetricsPort metrics;

    @BeforeAll
    static void migrateSchema() throws Exception {
        dataSource = new PGSimpleDataSource();
        dataSource.setURL(POSTGRES.getJdbcUrl());
        dataSource.setUser(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        for (String migration : List.of("V1__business_closing.sql",
                "V2__closing_period_lifecycle_outbox.sql",
                "V3__calendar_provisioning_idempotency.sql",
                "V4__outbox_delivery_leases.sql",
                "V5__dead_letter_operations.sql")) {
            String resource = "/db/migration/" + migration;
            String sql;
            try (var stream = JdbcOutboxMetricsPostgresIntegrationTest.class.getResourceAsStream(resource)) {
                assertNotNull(stream, "Missing migration " + resource);
                sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            }
            try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
                for (String command : sql.split(";")) if (!command.isBlank()) statement.execute(command);
            }
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        unitOfWork = new JdbcUnitOfWork(dataSource);
        metrics = new JdbcOutboxMetricsPort(unitOfWork);
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("TRUNCATE business_closing_outbox_replay_audit, business_closing_outbox");
        }
    }

    @Test
    void reportsMutuallyExclusiveDeliveryStatesAndTenantIsolation() throws Exception {
        Instant now = Instant.parse("2026-12-30T00:00:00Z");
        insert("tenant-a", now.minusSeconds(100), now.minusSeconds(100), null, null, null); // pending
        insert("tenant-a", now.minusSeconds(90), now.minusSeconds(90), now.plusSeconds(60), UUID.randomUUID(), null); // leased
        insert("tenant-a", now.minusSeconds(80), now.plusSeconds(120), null, null, null); // retry scheduled
        insert("tenant-a", now.minusSeconds(70), now.minusSeconds(70), null, null, now.minusSeconds(10)); // dead letter
        insert("tenant-a", now.minusSeconds(60), now.minusSeconds(60), now.minusSeconds(1), UUID.randomUUID(), null); // expired lease
        insert("tenant-b", now.minusSeconds(50), now.minusSeconds(50), null, null, null); // other tenant

        var result = unitOfWork.execute(() -> metrics.snapshot("tenant-a", now));
        assertEquals(1, result.pendingCount());
        assertEquals(1, result.leasedCount());
        assertEquals(1, result.retryScheduledCount());
        assertEquals(1, result.deadLetterCount());
        assertEquals(1, result.expiredLeaseCount());
        assertEquals(now.minusSeconds(100), result.oldestPendingCreatedAt());
        assertEquals(now.plusSeconds(120), result.nextRetryAt());
        assertEquals(now, result.observedAt());
    }

    private void insert(String tenant, Instant created, Instant availableAt,
                        Instant leaseUntil, UUID leaseToken, Instant deadAt) throws Exception {
        String sql = """
                INSERT INTO business_closing_outbox
                    (event_id, tenant_id, aggregate_type, aggregate_id, aggregate_revision,
                     event_type, schema_version, occurred_at, actor_reference,
                     correlation_id, causation_id, payload, created_at, available_at,
                     lease_token, leased_by, lease_until, dead_lettered_at)
                VALUES (?, ?, 'ClosingPeriod', ?, 1, 'ClosingPeriodOpened', 1, ?,
                        'integration-test', 'correlation-1', 'causation-1', '{}', ?, ?,
                        ?, ?, ?, ?)
                """;
        try (Connection connection = dataSource.getConnection(); PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, UUID.randomUUID());
            statement.setString(2, tenant);
            statement.setObject(3, UUID.randomUUID());
            statement.setObject(4, java.sql.Timestamp.from(created));
            statement.setTimestamp(5, java.sql.Timestamp.from(created));
            statement.setTimestamp(6, java.sql.Timestamp.from(availableAt));
            statement.setObject(7, leaseToken);
            statement.setString(8, leaseToken == null ? null : "worker");
            statement.setTimestamp(9, leaseUntil == null ? null : java.sql.Timestamp.from(leaseUntil));
            statement.setTimestamp(10, deadAt == null ? null : java.sql.Timestamp.from(deadAt));
            statement.executeUpdate();
        }
    }
}
