package tech.kayys.numou.businessclosing.application;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface OutboxDeliveryPort {
    List<OutboxMessage> claim(String workerId, Instant now, Duration leaseDuration, int limit, int maxAttempts);
    boolean acknowledge(UUID eventId, UUID leaseToken, Instant publishedAt);
    boolean retry(UUID eventId, UUID leaseToken, Instant availableAt, String error, Instant failedAt, int maxAttempts);
    /** Extend a live lease without changing its fencing token; expired/stale leases must be rejected. */
    default boolean renewLease(UUID eventId, UUID leaseToken, Instant now, Duration leaseDuration) { return false; }
}
