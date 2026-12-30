package tech.kayys.numou.businessclosing.application;

import java.time.Instant;
import java.util.UUID;

/** Operator-safe summary of a terminally failed outbox event. */
public record DeadLetterOutboxEntry(UUID eventId, String tenantId, String aggregateType,
                                    UUID aggregateId, String eventType, Instant occurredAt,
                                    int attempts, String lastError, Instant deadLetteredAt,
                                    int replayCount) {}
