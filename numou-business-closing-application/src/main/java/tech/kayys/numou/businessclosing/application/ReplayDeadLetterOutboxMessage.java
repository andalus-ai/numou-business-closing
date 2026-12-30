package tech.kayys.numou.businessclosing.application;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Audited operator request to make one dead-letter event eligible for delivery again. */
public final class ReplayDeadLetterOutboxMessage {
    private final DeadLetterOutboxPort outbox;
    private final AuthorizationPort authorization;
    private final UnitOfWork unitOfWork;

    public ReplayDeadLetterOutboxMessage(DeadLetterOutboxPort outbox, AuthorizationPort authorization,
                                         UnitOfWork unitOfWork) {
        this.outbox = Objects.requireNonNull(outbox, "outbox");
        this.authorization = Objects.requireNonNull(authorization, "authorization");
        this.unitOfWork = Objects.requireNonNull(unitOfWork, "unitOfWork");
    }

    public boolean handle(Command command, ActorContext actor) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(actor, "actor");
        if (!command.tenantId().equals(actor.tenantId())) throw new SecurityException("Tenant mismatch");
        authorization.require(actor, "business-closing.outbox.dead-letter.replay", command.eventId().toString());
        return unitOfWork.execute(() -> outbox.replay(command.tenantId(), command.eventId(),
                actor.actorReference(), command.reason(), command.requestedAt()));
    }

    public record Command(String tenantId, UUID eventId, String reason, Instant requestedAt) {
        public Command {
            if (tenantId == null || tenantId.isBlank()) throw new IllegalArgumentException("tenantId required");
            Objects.requireNonNull(eventId, "eventId");
            if (reason == null || reason.isBlank() || reason.length() > 1000)
                throw new IllegalArgumentException("reason must contain 1-1000 characters");
            Objects.requireNonNull(requestedAt, "requestedAt");
        }
    }
}
