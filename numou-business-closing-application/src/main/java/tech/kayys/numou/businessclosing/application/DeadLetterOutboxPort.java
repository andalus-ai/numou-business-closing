package tech.kayys.numou.businessclosing.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface DeadLetterOutboxPort {
    List<DeadLetterOutboxEntry> list(String tenantId, int limit, int offset);
    boolean replay(String tenantId, UUID eventId, String actorReference, String reason, Instant requestedAt);
}
