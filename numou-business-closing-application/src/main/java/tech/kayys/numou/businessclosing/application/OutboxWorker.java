package tech.kayys.numou.businessclosing.application;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Synchronous, one-shot worker lifecycle coordinator. It deliberately owns no
 * thread, scheduler, executor, clock, or transport; those remain runtime adapters.
 *
 * Stop is observed between batches. A batch already in progress is allowed to
 * finish so its claimed leases can be acknowledged or safely expire.
 */
public final class OutboxWorker {
    private final DispatchOutboxBatch dispatcher;
    private final AtomicReference<State> state = new AtomicReference<>(State.NEW);

    public OutboxWorker(DispatchOutboxBatch dispatcher) {
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
    }

    public State state() {
        return state.get();
    }

    public Summary run(Configuration configuration, OutboxWorkerRuntime runtime)
            throws InterruptedException {
        Objects.requireNonNull(configuration, "configuration");
        Objects.requireNonNull(runtime, "runtime");
        if (!state.compareAndSet(State.NEW, State.STARTING)) {
            throw new IllegalStateException("Outbox worker can only be run once; current state is " + state.get());
        }
        long batches = 0;
        long claimed = 0;
        long published = 0;
        long rescheduled = 0;
        long lostLease = 0;
        try {
            notifyState(runtime, State.STARTING);
            transition(runtime, State.RUNNING);
            while (!runtime.stopRequested()) {
                Instant now = Objects.requireNonNull(runtime.currentTime(), "runtime currentTime");
                DispatchOutboxBatch.Result result = dispatcher.handle(configuration.command(now));
                batches++;
                claimed += result.claimed();
                published += result.published();
                rescheduled += result.rescheduled();
                lostLease += result.lostLease();

                if (runtime.stopRequested()) break;
                if (result.claimed() == 0) runtime.await(configuration.idlePollInterval());
            }
            transition(runtime, State.STOPPING);
            transition(runtime, State.STOPPED);
            return new Summary(batches, claimed, published, rescheduled, lostLease);
        } catch (InterruptedException interrupted) {
            transition(runtime, State.STOPPING);
            transition(runtime, State.STOPPED);
            throw interrupted;
        } catch (RuntimeException | Error failure) {
            transition(runtime, State.FAILED);
            throw failure;
        }
    }

    private void transition(OutboxWorkerRuntime runtime, State next) {
        state.set(next);
        notifyState(runtime, next);
    }

    private void notifyState(OutboxWorkerRuntime runtime, State next) {
        runtime.stateChanged(next);
    }

    public enum State { NEW, STARTING, RUNNING, STOPPING, STOPPED, FAILED }

    public record Configuration(String workerId, Duration leaseDuration, int batchSize,
                                int maxAttempts, Duration retryBase, Duration retryMax,
                                Duration idlePollInterval) {
        public Configuration {
            if (workerId == null || workerId.isBlank()) throw new IllegalArgumentException("workerId required");
            positive(leaseDuration, "leaseDuration");
            positive(retryBase, "retryBase");
            positive(retryMax, "retryMax");
            positive(idlePollInterval, "idlePollInterval");
            if (retryMax.compareTo(retryBase) < 0) throw new IllegalArgumentException("retryMax must be >= retryBase");
            if (batchSize < 1 || batchSize > 500) throw new IllegalArgumentException("batchSize must be between 1 and 500");
            if (maxAttempts < 1 || maxAttempts > 100) throw new IllegalArgumentException("maxAttempts must be between 1 and 100");
        }

        DispatchOutboxBatch.Command command(Instant now) {
            return new DispatchOutboxBatch.Command(workerId, now, leaseDuration, batchSize,
                    maxAttempts, retryBase, retryMax);
        }

        private static void positive(Duration value, String name) {
            Objects.requireNonNull(value, name);
            if (value.isZero() || value.isNegative()) throw new IllegalArgumentException(name + " must be positive");
        }
    }

    public record Summary(long batches, long claimed, long published, long rescheduled, long lostLease) {
        public Summary {
            if (batches < 0 || claimed < 0 || published < 0 || rescheduled < 0 || lostLease < 0)
                throw new IllegalArgumentException("Worker summary values cannot be negative");
        }
    }
}
