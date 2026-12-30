package tech.kayys.numou.businessclosing.application;

import java.util.List;
import java.util.Objects;

/** Tenant-scoped, authorized inspection of terminal outbox failures. */
public final class ListDeadLetterOutboxMessages {
    private final DeadLetterOutboxPort outbox;
    private final AuthorizationPort authorization;
    private final UnitOfWork unitOfWork;

    public ListDeadLetterOutboxMessages(DeadLetterOutboxPort outbox, AuthorizationPort authorization,
                                        UnitOfWork unitOfWork) {
        this.outbox = Objects.requireNonNull(outbox, "outbox");
        this.authorization = Objects.requireNonNull(authorization, "authorization");
        this.unitOfWork = Objects.requireNonNull(unitOfWork, "unitOfWork");
    }

    public List<DeadLetterOutboxEntry> handle(Query query, ActorContext actor) {
        Objects.requireNonNull(query, "query");
        Objects.requireNonNull(actor, "actor");
        if (!query.tenantId().equals(actor.tenantId())) throw new SecurityException("Tenant mismatch");
        authorization.require(actor, "business-closing.outbox.dead-letter.read", query.tenantId());
        return unitOfWork.execute(() -> outbox.list(query.tenantId(), query.limit(), query.offset()));
    }

    public record Query(String tenantId, int limit, int offset) {
        public Query {
            if (tenantId == null || tenantId.isBlank()) throw new IllegalArgumentException("tenantId required");
            if (limit < 1 || limit > 100) throw new IllegalArgumentException("limit must be between 1 and 100");
            if (offset < 0 || offset > 1_000_000) throw new IllegalArgumentException("offset out of range");
        }
    }
}
