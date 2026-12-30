package tech.kayys.numou.businessclosing.application;

import java.time.Instant;

/** Read-only, tenant-scoped operational projection; implementations must not return event payloads. */
public interface OutboxMetricsPort {
    OutboxOperationalMetrics snapshot(String tenantId, Instant observedAt);
}
