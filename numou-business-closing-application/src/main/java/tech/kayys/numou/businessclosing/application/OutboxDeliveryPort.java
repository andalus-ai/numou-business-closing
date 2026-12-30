package tech.kayys.numou.businessclosing.application;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Durable lease/acknowledgement protocol. All methods execute inside a UnitOfWork. */
public interface OutboxDeliveryPort {
    List<OutboxMessage> claim(String workerId, Instant now, Duration leaseDuration,
                              int limit, int maxAttempts);
    boolean acknowledge(UUID eventId, UUID leaseToken, Instant publishedAt);
    boolean retry(UUID eventId, UUID leaseToken, Instant availableAt,
                  String error, Instant failedAt, int maxAttempts);
}
