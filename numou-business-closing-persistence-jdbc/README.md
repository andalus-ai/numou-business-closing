
## Outbox operational metrics

The application exposes a read-only, tenant-scoped metrics query through
`GetOutboxOperationalMetrics`. The JDBC adapter returns payload-free aggregate counts for
ready pending events, active leases, scheduled retries, dead letters, and expired leases,
plus the oldest unpublished event creation time and next scheduled retry time. The caller
supplies the observation instant so tests and operational snapshots do not depend on a
hidden system clock. The query requires the
`business-closing.outbox.metrics.read` authorization action and rejects tenant mismatches
before persistence is accessed.

Metric states are mutually exclusive: an expired lease is counted separately from an
active lease; a retry-scheduled event has no active lease and a future `available_at`; a
ready pending event has no lease and is due at the observation instant. Published events
are excluded. No payload, correlation metadata, or raw delivery error is exposed by this
projection. Runtime-specific exporters, dashboards, alert thresholds, schedulers, and
worker lifecycle management belong in deployment/runtime adapters rather than this
framework-neutral application module.
