# JDBC persistence adapter

Framework-neutral JDBC adapters for the business-closing application ports.

## Transaction contract

All repository calls must execute inside `JdbcUnitOfWork.execute(...)`. Repositories
share its connection and never commit independently. Nested unit-of-work calls join
the outer transaction. The host supplies a `DataSource` and applies
`src/main/resources/db/migration/V1__business_closing.sql` using its migration
runner.

## Concurrency and retry behavior

- Calendar writes compare `storage_revision` and increment it atomically.
- Calendar schedule revisions are append-only rows keyed by tenant/calendar/revision.
- Period generation uses one unique key per tenant/calendar/schedule-revision/start-date.
  Concurrent retries converge on the canonical stored row through
  `INSERT ... ON CONFLICT DO NOTHING` followed by a read.
- The adapter intentionally does not choose a JDBC driver, pool, migration framework,
  or application runtime.

## Limitations

The adapter currently persists scheduled periods generated from calendars. The
existing period lifecycle repository remains a separate application port and will
receive its own JDBC implementation once lifecycle event/outbox transaction contracts
are finalized. Calendar creation is performed by the owning provisioning workflow;
this adapter's `save` updates an existing calendar and appends a new revision.
