package tech.kayys.numou.businessclosing.application;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class DispatchOutboxBatchTest {
    private static final Instant NOW = Instant.parse("2026-12-30T00:00:00Z");

    @Test
    void publishesAndAcknowledgesClaimedMessages() {
        UUID eventId = UUID.randomUUID();
        UUID token = UUID.randomUUID();
        AtomicInteger acknowledged = new AtomicInteger();
        OutboxMessage message = message(eventId, token, 1);
        OutboxDeliveryPort port = new OutboxDeliveryPort() {
            @Override public List<OutboxMessage> claim(String worker, Instant now, Duration lease, int limit, int max) {
                return List.of(message);
            }
            @Override public boolean acknowledge(UUID id, UUID lease, Instant at) {
                assertEquals(eventId, id); assertEquals(token, lease); acknowledged.incrementAndGet(); return true;
            }
            @Override public boolean retry(UUID id, UUID lease, Instant at, String error, Instant failed, int max) {
                fail("unexpected retry"); return false;
            }
        };
        AtomicInteger published = new AtomicInteger();
        DispatchOutboxBatch useCase = useCase(port, ignored -> published.incrementAndGet());

        DispatchOutboxBatch.Result result = useCase.handle(command());

        assertEquals(1, published.get());
        assertEquals(1, acknowledged.get());
        assertEquals(new DispatchOutboxBatch.Result(1, 1, 0, 0), result);
    }

    @Test
    void schedulesRetryWhenPublisherFails() {
        UUID eventId = UUID.randomUUID();
        UUID token = UUID.randomUUID();
        AtomicInteger retried = new AtomicInteger();
        OutboxMessage message = message(eventId, token, 2);
        OutboxDeliveryPort port = new OutboxDeliveryPort() {
            @Override public List<OutboxMessage> claim(String worker, Instant now, Duration lease, int limit, int max) {
                return List.of(message);
            }
            @Override public boolean acknowledge(UUID id, UUID lease, Instant at) {
                fail("unexpected acknowledgement"); return false;
            }
            @Override public boolean retry(UUID id, UUID lease, Instant at, String error, Instant failed, int max) {
                assertEquals(NOW.plusSeconds(20), at);
                assertTrue(error.contains("transport unavailable"));
                retried.incrementAndGet();
                return true;
            }
        };
        DispatchOutboxBatch useCase = useCase(port, ignored -> { throw new IllegalStateException("transport unavailable"); });

        DispatchOutboxBatch.Result result = useCase.handle(command());

        assertEquals(1, retried.get());
        assertEquals(new DispatchOutboxBatch.Result(1, 0, 1, 0), result);
    }


    @Test
    void exposesHeartbeatAndRenewsLeaseDuringLongRunningPublish() {
        UUID eventId = UUID.randomUUID();
        UUID token = UUID.randomUUID();
        AtomicInteger renewed = new AtomicInteger();
        OutboxMessage message = message(eventId, token, 1);
        OutboxDeliveryPort port = new OutboxDeliveryPort() {
            @Override public List<OutboxMessage> claim(String worker, Instant now, Duration lease, int limit, int max) {
                return List.of(message);
            }
            @Override public boolean acknowledge(UUID id, UUID lease, Instant at) { return true; }
            @Override public boolean retry(UUID id, UUID lease, Instant at, String error, Instant failed, int max) {
                fail("unexpected retry"); return false;
            }
            @Override public boolean renewLease(UUID id, UUID lease, Instant at, Duration duration) {
                assertEquals(eventId, id);
                assertEquals(token, lease);
                assertEquals(NOW.plusSeconds(15), at);
                assertEquals(Duration.ofSeconds(30), duration);
                renewed.incrementAndGet();
                return true;
            }
        };
        OutboxEventPublisher publisher = new OutboxEventPublisher() {
            @Override public void publish(OutboxMessage ignored) { fail("heartbeat-aware overload expected"); }
            @Override public void publish(OutboxMessage value, OutboxLeaseHeartbeat heartbeat) {
                assertTrue(heartbeat.renew(NOW.plusSeconds(15)));
            }
        };

        DispatchOutboxBatch.Result result = useCase(port, publisher).handle(command());

        assertEquals(1, renewed.get());
        assertEquals(new DispatchOutboxBatch.Result(1, 1, 0, 0), result);
    }

    @Test
    void doesNotPublishAnAlreadyExpiredClaim() {
        OutboxMessage expired = new OutboxMessage(UUID.randomUUID(), "tenant-a", "CLOSING_PERIOD",
                UUID.randomUUID(), 1, "ClosingPeriodOpened", 1, NOW, "actor-a", "correlation-a",
                "cause-a", "{}", UUID.randomUUID(), "worker-a", NOW, 1);
        AtomicInteger published = new AtomicInteger();
        OutboxDeliveryPort port = new OutboxDeliveryPort() {
            @Override public List<OutboxMessage> claim(String worker, Instant now, Duration lease, int limit, int max) {
                return List.of(expired);
            }
            @Override public boolean acknowledge(UUID id, UUID lease, Instant at) { return false; }
            @Override public boolean retry(UUID id, UUID lease, Instant at, String error, Instant failed, int max) { return false; }
        };
        DispatchOutboxBatch.Result result = useCase(port, ignored -> published.incrementAndGet()).handle(command());
        assertEquals(0, published.get());
        assertEquals(new DispatchOutboxBatch.Result(1, 0, 0, 1), result);
    }

    private static DispatchOutboxBatch useCase(OutboxDeliveryPort port, OutboxEventPublisher publisher) {
        UnitOfWork uow = new UnitOfWork() {
            @Override public <T> T execute(Supplier<T> work) { return work.get(); }
        };
        return new DispatchOutboxBatch(port, publisher, uow);
    }

    private static DispatchOutboxBatch.Command command() {
        return new DispatchOutboxBatch.Command("worker-a", NOW, Duration.ofSeconds(30),
                10, 5, Duration.ofSeconds(10), Duration.ofMinutes(5));
    }

    private static OutboxMessage message(UUID eventId, UUID token, int attempts) {
        return new OutboxMessage(eventId, "tenant-a", "CLOSING_PERIOD", UUID.randomUUID(),
                1, "ClosingPeriodOpened", 1, NOW, "actor-a", "correlation-a", "cause-a",
                "{}", token, "worker-a", NOW.plusSeconds(30), attempts);
    }
}
