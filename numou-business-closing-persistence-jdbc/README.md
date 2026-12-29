# JDBC persistence adapter

Framework-neutral JDBC adapters for the business-closing application ports.

## Transaction contract

All repository and outbox calls must execute inside `JdbcUnitOfWork.execute(...)`.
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
- `JdbcIdempotencyPort` stores typed open-period results under a tenant/operation/key
  uniqueness boundary. Reusing a key with a different request fingerprint fails.

## Scope and runtime integration

The adapter intentionally does not choose a JDBC driver, pool, migration framework,
or application runtime. An outbox publisher/lease protocol is not implemented here;
this module guarantees atomic event persistence with the aggregate change.
