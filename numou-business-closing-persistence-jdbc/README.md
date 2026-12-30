# JDBC persistence adapter

Framework-neutral JDBC adapters for the business-closing application ports.

## Transaction contract

All repository, outbox, delivery and dead-letter calls must execute inside `JdbcUnitOfWork.execute(...)`.
They share one connection and never commit independently. Nested calls join the
outer transaction; a nested failure marks it rollback-only. The host supplies a
`DataSource` and applies the ordered SQL migrations in this module.

## Concurrency and retry behavior

- Calendar writes compare `storage_revision` and increment it atomically.
- Calendar provisioning inserts the calendar root and initial immutable schedule
  revision in the same transaction. Duplicate tenant/calendar identities fail.
- Calendar schedule revisions are append-only rows keyed by tenant/calendar/revision.
- Period generation uses a unique key per tenant/calendar/schedule-revision/start-date.
  Concurrent retries converge on the canonical stored row. A conflicting interval
  definition for that key fails explicitly.
- Period lifecycle writes lock the tenant-scoped row and compare
  `aggregate_revision`; the aggregate revision advances exactly once per transition.
- `JdbcOutboxPort` inserts the versioned event in the same transaction as the
  aggregate update.
- `JdbcOutboxDeliveryPort` claims rows with PostgreSQL `FOR UPDATE SKIP LOCKED`,
  assigns a per-claim fencing token, and increments attempts atomically.
- Acknowledgement and retry require the current lease token; stale workers cannot
  mutate a row after a later worker has reclaimed it.
- Retry scheduling uses capped exponential backoff. Exhausted rows are retained
  with `dead_lettered_at` and `last_error`.
- `JdbcDeadLetterOutboxPort` lists failures within a tenant and supports audited,
  authorized replay. Replay resets the attempt budget but retains the prior attempt
  count, actor, reason and timestamp in an immutable audit row.
- Delivery is at-least-once. A crash after external publish but before acknowledgement
  can cause redelivery; downstream consumers must deduplicate by event ID.
- `JdbcIdempotencyPort` stores typed open-period results under a tenant/operation/key
  uniqueness boundary. Reusing a key with a different request fingerprint fails.

## Scope and runtime integration

The adapter intentionally does not choose a JDBC driver, pool, migration framework,
or application runtime. The host schedules `DispatchOutboxBatch` and provides a
transport-specific `OutboxEventPublisher`. Delivery methods participate in the
caller's unit of work; publishing itself deliberately occurs outside a database
transaction.

## Outbox operational metrics

`JdbcOutboxMetricsPort` provides a read-only, tenant-scoped aggregate snapshot for
`GetOutboxOperationalMetrics`. It classifies ready pending events, active leases,
scheduled retries, dead letters, and expired leases, and reports the oldest
unpublished event creation time and next scheduled retry time.

The application query requires the
`business-closing.outbox.metrics.read` authorization action and rejects tenant
mismatches before persistence is accessed. The caller supplies the observation
instant, making snapshots deterministic and avoiding a hidden system clock. The
projection does not expose event payloads, correlation metadata, or raw delivery
errors.

Metric states are mutually exclusive: expired leases are separate from active
leases; scheduled retries have no lease and a future `available_at`; ready pending
events have no lease and are due at the observation instant. Published events are
excluded. Runtime-specific exporters, dashboards, alert thresholds, schedulers,
and worker lifecycle management belong in deployment/runtime adapters.

## Worker lifecycle orchestration

The application module provides `OutboxWorker` as a synchronous, one-shot lifecycle
coordinator around `DispatchOutboxBatch`. It owns no threads, scheduler, executor,
clock, or transport. A host supplies `OutboxWorkerRuntime` for stop signaling,
current time, interruptible idle waiting, and lifecycle notifications.

The worker processes bounded batches using the configured lease, retry, and attempt
limits. It waits only after an empty claim, then polls again when work was found.
Graceful stop is observed between batches: an in-flight batch completes its publish
and acknowledgement/retry handling before the worker transitions to STOPPED.
Unexpected dispatch/runtime failures transition to FAILED; interruption transitions
to STOPPED and is propagated to the host. A worker instance is intentionally
one-shot; restart policy and process supervision belong to the runtime.

Multiple worker instances may run concurrently. PostgreSQL row claiming with
`FOR UPDATE SKIP LOCKED` and per-claim lease fencing remains the coordination
mechanism. Each worker's batch size bounds its claim volume; the deployment controls
the number of worker instances and therefore aggregate concurrency. This avoids
introducing a framework-specific executor or hidden in-process thread pool into the
application layer.


## Lease renewal for long-running publishers

The delivery port supports token-fenced lease renewal. Renewal succeeds only while
the event is unpublished, not dead-lettered, the supplied token is current, and the
existing lease is still live at the supplied instant. Renewal extends the lease
from that instant without changing the token; an expired lease cannot be revived.

The heartbeat-aware publisher overload preserves the original single-argument
method for compatibility. Long-running transport adapters may override the overload
and call the supplied heartbeat during transport-supported progress callbacks. A
false heartbeat result means ownership has been lost and the transport must stop.
The application does not create a renewal thread or claim it can cancel a blocked
synchronous publisher. Configure transport delivery deadlines and heartbeat cadence
in the runtime/transport adapter, leaving enough lease margin for database latency.


## Aggregate ordering and partition concurrency

Claims are ordered within each aggregate stream by aggregate revision, then
creation timestamp and event ID as deterministic tie-breakers. A later event is
not claimable until every earlier event for the same tenant, aggregate type, and
aggregate ID has been published. This remains true while a predecessor is leased,
scheduled for retry, or dead-lettered. A dead-lettered predecessor therefore
blocks its aggregate stream until an authorized replay succeeds; unrelated
aggregates remain independently claimable by the same or other workers.

This provides per-aggregate ordering without serializing the entire outbox.
Workers may claim and publish unrelated aggregates concurrently. Consumers should
still deduplicate by event ID and validate aggregate revision because delivery is
at-least-once and downstream processing may be independently concurrent.
