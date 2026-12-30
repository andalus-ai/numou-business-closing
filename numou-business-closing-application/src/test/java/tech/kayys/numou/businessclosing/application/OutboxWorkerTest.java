package tech.kayys.numou.businessclosing.application;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class OutboxWorkerTest {
    private static final Instant NOW = Instant.parse("2026-12-30T00:00:00Z");

    @Test
    void pollsAgainAfterWorkAndStopsGracefullyBetweenBatches() throws Exception {
        AtomicInteger claims = new AtomicInteger();
        OutboxDeliveryPort delivery = new OutboxDeliveryPort() {
            @Override public List<OutboxMessage> claim(String worker, Instant now, Duration lease, int limit, int max) {
                claims.incrementAndGet();
                return List.of();
            }
            @Override public boolean acknowledge(java.util.UUID id, java.util.UUID token, Instant at) { return false; }
            @Override public boolean retry(java.util.UUID id, java.util.UUID token, Instant at, String error, Instant failed, int max) { return false; }
        };
        OutboxWorker worker = worker(delivery);
        FakeRuntime runtime = new FakeRuntime();
        runtime.stopAfterWait = true;

        OutboxWorker.Summary summary = worker.run(configuration(), runtime);

        assertEquals(1, claims.get());
        assertEquals(new OutboxWorker.Summary(1, 0, 0, 0, 0), summary);
        assertEquals(OutboxWorker.State.STOPPED, worker.state());
        assertEquals(List.of(OutboxWorker.State.STARTING, OutboxWorker.State.RUNNING,
                OutboxWorker.State.STOPPING, OutboxWorker.State.STOPPED), runtime.states);
        assertEquals(1, runtime.waits);
    }

    @Test
    void doesNotPollWhenStopRequestedBeforeStartAndRejectsSecondRun() throws Exception {
        AtomicInteger claims = new AtomicInteger();
        OutboxDeliveryPort delivery = new OutboxDeliveryPort() {
            @Override public List<OutboxMessage> claim(String worker, Instant now, Duration lease, int limit, int max) {
                claims.incrementAndGet();
                return List.of();
            }
            @Override public boolean acknowledge(java.util.UUID id, java.util.UUID token, Instant at) { return false; }
            @Override public boolean retry(java.util.UUID id, java.util.UUID token, Instant at, String error, Instant failed, int max) { return false; }
        };
        OutboxWorker worker = worker(delivery);
        FakeRuntime runtime = new FakeRuntime();
        runtime.stopInitially = true;
        worker.run(configuration(), runtime);
        assertThrows(IllegalStateException.class, () -> worker.run(configuration(), runtime));
        assertEquals(0, claims.get());
    }

    @Test
    void marksWorkerFailedWhenDispatchFails() {
        OutboxDeliveryPort delivery = new OutboxDeliveryPort() {
            @Override public List<OutboxMessage> claim(String worker, Instant now, Duration lease, int limit, int max) {
                throw new IllegalStateException("database unavailable");
            }
            @Override public boolean acknowledge(java.util.UUID id, java.util.UUID token, Instant at) { return false; }
            @Override public boolean retry(java.util.UUID id, java.util.UUID token, Instant at, String error, Instant failed, int max) { return false; }
        };
        OutboxWorker worker = worker(delivery);
        FakeRuntime runtime = new FakeRuntime();
        assertThrows(IllegalStateException.class, () -> worker.run(configuration(), runtime));
        assertEquals(OutboxWorker.State.FAILED, worker.state());
        assertEquals(OutboxWorker.State.FAILED, runtime.states.get(runtime.states.size() - 1));
    }

    private static OutboxWorker worker(OutboxDeliveryPort delivery) {
        UnitOfWork uow = new UnitOfWork() {
            @Override public <T> T execute(Supplier<T> work) { return work.get(); }
        };
        return new OutboxWorker(new DispatchOutboxBatch(delivery, ignored -> {}, uow));
    }

    private static OutboxWorker.Configuration configuration() {
        return new OutboxWorker.Configuration("worker-a", Duration.ofSeconds(30), 25, 5,
                Duration.ofSeconds(2), Duration.ofMinutes(2), Duration.ofSeconds(1));
    }

    private static final class FakeRuntime implements OutboxWorkerRuntime {
        final List<OutboxWorker.State> states = new ArrayList<>();
        boolean stopInitially;
        boolean stopAfterWait;
        int waits;
        @Override public boolean stopRequested() { return stopInitially || (stopAfterWait && waits > 0); }
        @Override public Instant currentTime() { return NOW.plusSeconds(waits); }
        @Override public void await(Duration interval) { assertEquals(Duration.ofSeconds(1), interval); waits++; }
        @Override public void stateChanged(OutboxWorker.State state) { states.add(state); }
    }
}
