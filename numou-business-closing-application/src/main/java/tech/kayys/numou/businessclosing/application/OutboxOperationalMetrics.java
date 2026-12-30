package tech.kayys.numou.businessclosing.application;

import java.time.Instant;

/**
 * Payload-free operational snapshot for one tenant's outbox at a caller-supplied instant.
 * Counts describe mutually exclusive delivery states.
 */
public record OutboxOperationalMetrics(
        long pendingCount,
        long leasedCount,
        long retryScheduledCount,
        long deadLetterCount,
        long expiredLeaseCount,
        Instant oldestPendingCreatedAt,
        Instant nextRetryAt,
        Instant observedAt) {
    public OutboxOperationalMetrics {
        if (pendingCount < 0 || leasedCount < 0 || retryScheduledCount < 0
                || deadLetterCount < 0 || expiredLeaseCount < 0) {
            throw new IllegalArgumentException("Outbox metric counts cannot be negative");
        }
        if (observedAt == null) throw new IllegalArgumentException("observedAt is required");
    }
}
