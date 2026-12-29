# JDBC persistence adapter

Framework-neutral JDBC adapters for the business-closing application ports.

## Transaction contract

All repository and outbox calls must execute inside `JdbcUnitOfWork.execute(...)`.
They share one connection and never commit independently. Nested calls join the
outer transaction; a nested failure marks it rollback-only. The host supplies a
`DataSource` and applies the ordered SQL migrations in this module.

## Concurrency and retry behavior

- Calendar writes compare `storage_revision` and increment it atomically.
- Calendar schedule revisions are append-only rows keyed by tenant/calendar/revision.
- Period generation uses a unique key per tenant/calendar/schedule-revision/start-date.
  Concurrent retries converge on the canonical stored row. A conflicting interval
  definition for that key fails explicitly.
- Period lifecycle writes lock the tenant-scoped row and compare
  `aggregate_revision`; the aggregate revision advances exactly once per transition.
- `JdbcOutboxPort` inserts the versioned event in the same transaction as the
  aggregate update. The outbox unique key protects against duplicate event writes
  for one aggregate revision and event type.

## Scope and runtime integration

The adapter intentionally does not choose a JDBC driver, pool, migration framework,
or application runtime. Calendar creation/provisioning remains a separate workflow.
An outbox publisher/lease protocol is deliberately not implemented here; this module
only guarantees atomic event persistence with the aggregate change.
