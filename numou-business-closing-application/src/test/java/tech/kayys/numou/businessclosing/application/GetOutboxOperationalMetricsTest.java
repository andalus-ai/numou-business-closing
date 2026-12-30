package tech.kayys.numou.businessclosing.application;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class GetOutboxOperationalMetricsTest {
    @Test
    void enforcesTenantAndPermissionBeforeReadingMetrics() {
        AtomicBoolean read = new AtomicBoolean();
        OutboxMetricsPort port = (tenant, at) -> {
            read.set(true);
            return new OutboxOperationalMetrics(2, 1, 3, 4, 0, null, null, at);
        };
        AuthorizationPort authorization = (actor, permission, tenant) -> {
            assertEquals("business-closing.outbox.metrics.read", permission);
            assertEquals("tenant-a", tenant);
        };
        UnitOfWork unitOfWork = new UnitOfWork() {
            @Override public <T> T execute(java.util.function.Supplier<T> work) { return work.get(); }
        };
        GetOutboxOperationalMetrics query = new GetOutboxOperationalMetrics(port, authorization, unitOfWork);
        Instant now = Instant.parse("2026-12-30T00:00:00Z");
        ActorContext actor = new ActorContext("tenant-a", "operator-1", "correlation-1");
        assertEquals(2, query.handle(new GetOutboxOperationalMetrics.Query("tenant-a", now), actor).pendingCount());
        assertTrue(read.get());

        read.set(false);
        assertThrows(SecurityException.class, () -> query.handle(
                new GetOutboxOperationalMetrics.Query("tenant-b", now), actor));
        assertFalse(read.get());
    }

    @Test
    void rejectsNegativeMetricCounts() {
        Instant now = Instant.parse("2026-12-30T00:00:00Z");
        assertThrows(IllegalArgumentException.class,
                () -> new OutboxOperationalMetrics(-1, 0, 0, 0, 0, null, null, now));
    }
}
