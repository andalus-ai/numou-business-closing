package tech.kayys.numou.businessclosing.persistence.jdbc;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import org.postgresql.ds.PGSimpleDataSource;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutorService;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class JdbcOutboxPostgresIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private static PGSimpleDataSource dataSource;
    private JdbcUnitOfWork unitOfWork;
    private JdbcOutboxDeliveryPort delivery;
    private JdbcDeadLetterOutboxPort deadLetters;

    @BeforeAll
    static void migrateSchema() throws Exception {
        dataSource = new PGSimpleDataSource();
        dataSource.setURL(POSTGRES.getJdbcUrl());
        dataSource.setUser(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        for (String migration : List.of(
                "V1__business_closing.sql",
                "V2__closing_period_lifecycle_outbox.sql",
                "V3__calendar_provisioning_idempotency.sql",
                "V4__outbox_delivery_leases.sql",
                "V5__dead_letter_operations.sql")) {
            String resource = "/db/migration/" + migration;
            String sql;
            try (var stream = JdbcOutboxPostgresIntegrationTest.class.getResourceAsStream(resource)) {
                assertNotNull(stream, "Missing migration " + resource);
                sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            }
            try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
                for (String command : sql.split(";")) {
                    if (!command.isBlank()) statement.execute(command);
                }
            }
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        unitOfWork = new JdbcUnitOfWork(dataSource);
        delivery = new JdbcOutboxDeliveryPort(unitOfWork);
        deadLetters = new JdbcDeadLetterOutboxPort(unitOfWork);
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("TRUNCATE business_closing_outbox_replay_audit, business_closing_outbox");
        }
    }

    @Test
    void competingWorkersDoNotClaimTheSameLockedEvent() throws Exception {
        UUID eventId = insertEvent("tenant-a");
        CountDownLatch firstClaimed = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> unitOfWork.execute(() -> {
                List<?> claimed = delivery.claim("worker-a", Instant.parse("2026-01-01T00:00:00Z"),
                        Duration.ofMinutes(1), 1, 5);
                assertEquals(1, claimed.size());
                firstClaimed.countDown();
                try {
                    if (!releaseFirst.await(10, TimeUnit.SECONDS)) throw new AssertionError("test timed out");
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(interrupted);
                }
                return claimed;
            }));
            assertTrue(firstClaimed.await(10, TimeUnit.SECONDS));
            JdbcUnitOfWork secondUnitOfWork = new JdbcUnitOfWork(dataSource);
            JdbcOutboxDeliveryPort secondDelivery = new JdbcOutboxDeliveryPort(secondUnitOfWork);
            List<?> second = secondUnitOfWork.execute(() -> secondDelivery.claim(
                    "worker-b", Instant.parse("2026-01-01T00:00:01Z"),
                    Duration.ofMinutes(1), 1, 5));
            assertTrue(second.isEmpty(), "second worker must skip the row locked by worker-a");
            releaseFirst.countDown();
            first.get(10, TimeUnit.SECONDS);
        } finally {
            releaseFirst.countDown();
            executor.shutdownNow();
        }
        assertEquals(1, attempts(eventId));
    }

    @Test
    void expiredLeaseCanBeReclaimedAndOldWorkerCannotAcknowledge() {
        UUID eventId = insertEvent("tenant-a");
        Instant firstTime = Instant.parse("2026-01-01T00:00:00Z");
        var first = unitOfWork.execute(() -> delivery.claim("worker-a", firstTime,
                Duration.ofSeconds(10), 1, 5)).get(0);
        var second = unitOfWork.execute(() -> delivery.claim("worker-b", firstTime.plusSeconds(11),
                Duration.ofSeconds(10), 1, 5)).get(0);

        assertNotEquals(first.leaseToken(), second.leaseToken());
        assertFalse(unitOfWork.execute(() -> delivery.acknowledge(eventId, first.leaseToken(),
                firstTime.plusSeconds(12))));
        assertTrue(unitOfWork.execute(() -> delivery.acknowledge(eventId, second.leaseToken(),
                firstTime.plusSeconds(12))));
    }


    @Test
    void renewalExtendsOnlyTheCurrentUnexpiredLease() {
        UUID eventId = insertEvent("tenant-a");
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        var message = unitOfWork.execute(() -> delivery.claim("worker-a", now,
                Duration.ofSeconds(10), 1, 5)).get(0);

        assertTrue(unitOfWork.execute(() -> delivery.renewLease(eventId, message.leaseToken(),
                now.plusSeconds(5), Duration.ofSeconds(20))));
        assertFalse(unitOfWork.execute(() -> delivery.renewLease(eventId, UUID.randomUUID(),
                now.plusSeconds(6), Duration.ofSeconds(20))));
        assertFalse(unitOfWork.execute(() -> delivery.renewLease(eventId, message.leaseToken(),
                now.plusSeconds(26), Duration.ofSeconds(20))));
        assertFalse(unitOfWork.execute(() -> delivery.acknowledge(eventId, message.leaseToken(),
                now.plusSeconds(27))));
    }

    @Test
    void retryExhaustionMovesEventToDeadLetterAndReplayIsAuditedAtomically() throws Exception {
        UUID eventId = insertEvent("tenant-a");
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        var message = unitOfWork.execute(() -> delivery.claim("worker-a", now,
                Duration.ofSeconds(30), 1, 1)).get(0);
        assertTrue(unitOfWork.execute(() -> delivery.retry(eventId, message.leaseToken(),
                now.plusSeconds(30), "broker unavailable", now.plusSeconds(1), 1)));

        var dead = unitOfWork.execute(() -> deadLetters.list("tenant-a", 10, 0));
        assertEquals(1, dead.size());
        assertEquals(1, dead.get(0).attempts());
        assertEquals("broker unavailable", dead.get(0).lastError());

        assertTrue(unitOfWork.execute(() -> deadLetters.replay("tenant-a", eventId,
                "operator-7", "Broker recovered", now.plusSeconds(60))));
        assertTrue(unitOfWork.execute(() -> deadLetters.list("tenant-a", 10, 0)).isEmpty());
        assertEquals(0, attempts(eventId));
        assertEquals(1, replayCount(eventId));
        assertEquals(1, replayAuditCount(eventId));
        assertEquals(1, auditedPreviousAttempts(eventId));
        assertEquals("operator-7", auditedActor(eventId));
        assertEquals("Broker recovered", auditedReason(eventId));
    }

    @Test
    void concurrentReplayRequestsOnlyProduceOneAuditRecord() throws Exception {
        UUID eventId = insertEvent("tenant-a");
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        var message = unitOfWork.execute(() -> delivery.claim("worker-a", now,
                Duration.ofSeconds(30), 1, 1)).get(0);
        assertTrue(unitOfWork.execute(() -> delivery.retry(eventId, message.leaseToken(),
                now.plusSeconds(30), "terminal failure", now.plusSeconds(1), 1)));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> replayAs(eventId, "operator-a", "first request", now.plusSeconds(60)));
            var second = executor.submit(() -> replayAs(eventId, "operator-b", "second request", now.plusSeconds(60)));
            assertEquals(1, (first.get() ? 1 : 0) + (second.get() ? 1 : 0));
        } finally {
            executor.shutdownNow();
        }
        assertEquals(1, replayAuditCount(eventId));
        assertEquals(1, replayCount(eventId));
    }

    private boolean replayAs(UUID eventId, String actor, String reason, Instant at) {
        JdbcUnitOfWork workerUnitOfWork = new JdbcUnitOfWork(dataSource);
        JdbcDeadLetterOutboxPort workerPort = new JdbcDeadLetterOutboxPort(workerUnitOfWork);
        return workerUnitOfWork.execute(() -> workerPort.replay("tenant-a", eventId, actor, reason, at));
    }

    private UUID insertEvent(String tenantId) {
        UUID eventId = UUID.randomUUID();
        String sql = """
                INSERT INTO business_closing_outbox
                    (event_id, tenant_id, aggregate_type, aggregate_id, aggregate_revision,
                     event_type, schema_version, occurred_at, actor_reference,
                     correlation_id, causation_id, payload)
                VALUES (?, ?, 'ClosingPeriod', ?, 1, 'ClosingPeriodOpened', 1, ?,
                        'integration-test', 'correlation-1', 'causation-1', '{}')
                """;
        try (Connection connection = dataSource.getConnection(); PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, eventId);
            statement.setString(2, tenantId);
            statement.setObject(3, UUID.randomUUID());
            statement.setObject(4, java.sql.Timestamp.from(Instant.parse("2026-01-01T00:00:00Z")));
            statement.executeUpdate();
            return eventId;
        } catch (Exception failure) {
            throw new AssertionError(failure);
        }
    }

    private int attempts(UUID id) throws Exception {
        return integer("SELECT attempts FROM business_closing_outbox WHERE event_id = ?", id);
    }
    private int replayCount(UUID id) throws Exception {
        return integer("SELECT replay_count FROM business_closing_outbox WHERE event_id = ?", id);
    }
    private int replayAuditCount(UUID id) throws Exception {
        return integer("SELECT count(*) FROM business_closing_outbox_replay_audit WHERE event_id = ?", id);
    }
    private int auditedPreviousAttempts(UUID id) throws Exception {
        return integer("SELECT previous_attempts FROM business_closing_outbox_replay_audit WHERE event_id = ?", id);
    }
    private String auditedActor(UUID id) throws Exception {
        return string("SELECT actor_reference FROM business_closing_outbox_replay_audit WHERE event_id = ?", id);
    }
    private String auditedReason(UUID id) throws Exception {
        return string("SELECT reason FROM business_closing_outbox_replay_audit WHERE event_id = ?", id);
    }
    private int integer(String sql, UUID id) throws Exception {
        try (Connection connection = dataSource.getConnection(); PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, id);
            try (ResultSet row = statement.executeQuery()) { assertTrue(row.next()); return row.getInt(1); }
        }
    }
    private String string(String sql, UUID id) throws Exception {
        try (Connection connection = dataSource.getConnection(); PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, id);
            try (ResultSet row = statement.executeQuery()) { assertTrue(row.next()); return row.getString(1); }
        }
    }
}
