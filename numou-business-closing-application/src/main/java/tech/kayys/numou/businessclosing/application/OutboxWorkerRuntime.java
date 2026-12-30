package tech.kayys.numou.businessclosing.application;

import java.time.Duration;
import java.time.Instant;

/**
 * Runtime boundary for a single outbox worker loop. Implementations own clocks,
 * blocking/wakeup, process signals, and lifecycle integration.
 */
public interface OutboxWorkerRuntime {
    boolean stopRequested();
    Instant currentTime();
    /** Waits for the supplied idle interval; implementations should wake promptly on stop. */
    void await(Duration idleInterval) throws InterruptedException;
    void stateChanged(OutboxWorker.State state);
}
