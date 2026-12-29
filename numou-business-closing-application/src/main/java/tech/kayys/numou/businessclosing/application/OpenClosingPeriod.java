package tech.kayys.numou.businessclosing.application;

import tech.kayys.numou.businessclosing.domain.ClosingPeriod;
import tech.kayys.numou.businessclosing.domain.ClosingPeriodId;
import tech.kayys.numou.businessclosing.domain.ClosingPeriodOpened;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/** Application use case. All writes and the outbox append must share one transaction. */
public final class OpenClosingPeriod {
    private final ClosingPeriodRepository periods;
    private final AuthorizationPort authorization;
    private final IdempotencyPort idempotency;
    private final UnitOfWork unitOfWork;
    private final OutboxPort outbox;

    public OpenClosingPeriod(ClosingPeriodRepository periods, AuthorizationPort authorization,
                             IdempotencyPort idempotency, UnitOfWork unitOfWork, OutboxPort outbox) {
        this.periods = Objects.requireNonNull(periods);
        this.authorization = Objects.requireNonNull(authorization);
        this.idempotency = Objects.requireNonNull(idempotency);
        this.unitOfWork = Objects.requireNonNull(unitOfWork);
        this.outbox = Objects.requireNonNull(outbox);
    }

    public Result handle(Command command, ActorContext actor) {
        Objects.requireNonNull(command);
        Objects.requireNonNull(actor);
        if (!command.tenantId().equals(actor.tenantId())) {
            throw new SecurityException("Command tenant does not match trusted actor context");
        }
        return unitOfWork.execute(() -> {
            Optional<Result> replay = idempotency.find(command.tenantId(), command.idempotencyKey(),
                    command.requestFingerprint());
            if (replay.isPresent()) return replay.get();

            authorization.require(actor, "business-closing.period.open",
                    command.periodId().value().toString());

            ClosingPeriod period = periods.getForUpdate(command.tenantId(), command.periodId())
                    .orElseThrow(() -> new IllegalArgumentException("Closing period not found"));
            ClosingPeriodOpened event = period.open(actor.actorReference(), actor.correlationId(),
                    command.idempotencyKey(), command.occurredAt());
            periods.save(period, command.expectedRevision());
            outbox.append(event);

            Result result = new Result(period.id(), period.status().name(), period.revision());
            idempotency.record(command.tenantId(), command.idempotencyKey(),
                    command.requestFingerprint(), result);
            return result;
        });
    }

    public record Command(String tenantId, ClosingPeriodId periodId, long expectedRevision,
                          String idempotencyKey, Instant occurredAt) {
        public Command {
            if (tenantId == null || tenantId.isBlank()) throw new IllegalArgumentException("tenantId required");
            Objects.requireNonNull(periodId);
            if (expectedRevision < 0) throw new IllegalArgumentException("expectedRevision cannot be negative");
            if (idempotencyKey == null || idempotencyKey.isBlank()) throw new IllegalArgumentException("idempotencyKey required");
            Objects.requireNonNull(occurredAt);
        }

        public String requestFingerprint() {
            return tenantId + "|" + periodId.value() + "|" + expectedRevision + "|" + occurredAt;
        }
    }

    public record Result(ClosingPeriodId periodId, String status, long revision) {}
}
