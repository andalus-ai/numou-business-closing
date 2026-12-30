package tech.kayys.numou.businessclosing.application;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

public final class DispatchOutboxBatch {
    private final OutboxDeliveryPort delivery;
    private final OutboxEventPublisher publisher;
    private final UnitOfWork unitOfWork;

    public DispatchOutboxBatch(OutboxDeliveryPort delivery, OutboxEventPublisher publisher, UnitOfWork unitOfWork) {
        this.delivery = Objects.requireNonNull(delivery, "delivery");
        this.publisher = Objects.requireNonNull(publisher, "publisher");
        this.unitOfWork = Objects.requireNonNull(unitOfWork, "unitOfWork");
    }

    public Result handle(Command command) {
        Objects.requireNonNull(command, "command");
        List<OutboxMessage> claimed = unitOfWork.execute(() -> delivery.claim(
                command.workerId(), command.now(), command.leaseDuration(), command.batchSize(), command.maxAttempts()));
        int published = 0, rescheduled = 0, lostLease = 0;
        for (OutboxMessage message : claimed) {
            if (!message.leasedBy().equals(command.workerId()) || !message.leaseUntil().isAfter(command.now())) {
                lostLease++;
                continue;
            }
            AtomicReference<Instant> lastObservedAt = new AtomicReference<>(command.now());
            OutboxLeaseHeartbeat heartbeat = now -> {
                Objects.requireNonNull(now, "heartbeat time");
                try {
                    boolean renewed = unitOfWork.execute(() -> delivery.renewLease(message.eventId(),
                            message.leaseToken(), now, command.leaseDuration()));
                    if (renewed) lastObservedAt.accumulateAndGet(now,
                            (previous, candidate) -> candidate.isAfter(previous) ? candidate : previous);
                    return renewed;
                } catch (RuntimeException persistenceFailure) {
                    throw new LeaseHeartbeatPersistenceException(persistenceFailure);
                }
            };
            try {
                publisher.publish(message, heartbeat);
            } catch (LeaseHeartbeatPersistenceException persistenceFailure) {
                throw persistenceFailure;
            } catch (LeaseOwnershipLostException ownershipLost) {
                lostLease++;
                continue;
            } catch (RuntimeException publishFailure) {
                String error = safeError(publishFailure);
                Instant failedAt = lastObservedAt.get();
                Instant retryAt = failedAt.plus(backoff(command.retryBase(), command.retryMax(), message.attempts()));
                boolean scheduled = unitOfWork.execute(() -> delivery.retry(message.eventId(), message.leaseToken(),
                        retryAt, error, failedAt, command.maxAttempts()));
                if (scheduled) rescheduled++; else lostLease++;
                continue;
            }
            boolean acknowledged = unitOfWork.execute(() ->
                    delivery.acknowledge(message.eventId(), message.leaseToken(), lastObservedAt.get()));
            if (acknowledged) published++; else lostLease++;
        }
        return new Result(claimed.size(), published, rescheduled, lostLease);
    }

    private static Duration backoff(Duration base, Duration maximum, int attempt) {
        long multiplier = 1L << Math.min(Math.max(attempt - 1, 0), 30);
        long delay;
        try { delay = Math.multiplyExact(base.toMillis(), multiplier); }
        catch (ArithmeticException overflow) { delay = Long.MAX_VALUE; }
        return Duration.ofMillis(Math.min(delay, maximum.toMillis()));
    }
    private static String safeError(RuntimeException failure) {
        String message = failure.getMessage();
        String value = failure.getClass().getSimpleName() + (message == null ? "" : ": " + message);
        return value.length() <= 2000 ? value : value.substring(0, 2000);
    }

    public static final class LeaseHeartbeatPersistenceException extends RuntimeException {
        public LeaseHeartbeatPersistenceException(RuntimeException cause) {
            super("Unable to renew outbox lease", cause);
        }
    }
    public static final class LeaseOwnershipLostException extends RuntimeException {
        public LeaseOwnershipLostException() { super("Outbox lease ownership was lost during publication"); }
    }

    public record Command(String workerId, Instant now, Duration leaseDuration,
                          int batchSize, int maxAttempts, Duration retryBase, Duration retryMax) {
        public Command {
            if (workerId == null || workerId.isBlank()) throw new IllegalArgumentException("workerId required");
            Objects.requireNonNull(now, "now");
            positive(leaseDuration, "leaseDuration"); positive(retryBase, "retryBase"); positive(retryMax, "retryMax");
            if (retryMax.compareTo(retryBase) < 0) throw new IllegalArgumentException("retryMax must be >= retryBase");
            if (batchSize < 1 || batchSize > 500) throw new IllegalArgumentException("batchSize must be between 1 and 500");
            if (maxAttempts < 1 || maxAttempts > 100) throw new IllegalArgumentException("maxAttempts must be between 1 and 100");
        }
        private static void positive(Duration value, String name) {
            Objects.requireNonNull(value, name);
            if (value.isZero() || value.isNegative()) throw new IllegalArgumentException(name + " must be positive");
        }
    }
    public record Result(int claimed, int published, int rescheduled, int lostLease) {}
}
