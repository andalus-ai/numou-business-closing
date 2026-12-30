package tech.kayys.numou.businessclosing.application;

import java.time.Instant;
import java.util.Objects;

/** Authorized tenant-scoped query for outbox health and delivery pressure. */
public final class GetOutboxOperationalMetrics {
    private final OutboxMetricsPort metrics;
    private final AuthorizationPort authorization;
    private final UnitOfWork unitOfWork;

    public GetOutboxOperationalMetrics(OutboxMetricsPort metrics, AuthorizationPort authorization,
                                       UnitOfWork unitOfWork) {
        this.metrics = Objects.requireNonNull(metrics, "metrics");
        this.authorization = Objects.requireNonNull(authorization, "authorization");
        this.unitOfWork = Objects.requireNonNull(unitOfWork, "unitOfWork");
    }

    public OutboxOperationalMetrics handle(Query query, ActorContext actor) {
        Objects.requireNonNull(query, "query");
        Objects.requireNonNull(actor, "actor");
        if (!query.tenantId().equals(actor.tenantId())) throw new SecurityException("Tenant mismatch");
        authorization.require(actor, "business-closing.outbox.metrics.read", query.tenantId());
        return unitOfWork.execute(() -> metrics.snapshot(query.tenantId(), query.observedAt()));
    }

    public record Query(String tenantId, Instant observedAt) {
        public Query {
            if (tenantId == null || tenantId.isBlank()) throw new IllegalArgumentException("tenantId required");
            Objects.requireNonNull(observedAt, "observedAt");
        }
    }
}
