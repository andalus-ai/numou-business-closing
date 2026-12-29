# Numou Business Closing — Contributor Guidelines

These rules complement [Numou Core](https://github.com/andalus-ai/numu/blob/main/AGENTS.md). Consult the [Capability Catalog](https://github.com/andalus-ai/numu/blob/main/docs/catalog/README.md) and [Domain Capability Matrix](https://github.com/andalus-ai/numu/blob/main/docs/architecture/DOMAIN-CAPABILITY-MATRIX.md) before adding modules or dependencies.

## Ownership
- Business Closing owns neutral business-period orchestration: calendars, periods, scope, operational cut-off, reconciliation coordination, requirements, review, finalization and immutable business snapshots.
- Finance owns accounting periods, journals, ledger integrity, fiscal close, financial statements and payment/settlement execution.
- Venture owns undertaking lifecycle, including completion, suspension, transition and dissolution.
- Syirkah owns Sharia-specific agreements, partner entitlements, profit/loss allocation, liabilities and distribution.
- Business Closing finalization is not accounting close, venture dissolution, profit allocation or payment.

## Engineering rules
- Keep domain code framework- and persistence-neutral.
- Depend on Numou Foundation contracts; do not duplicate Money, tenant, identity, authorization or event primitives.
- Tenant, business and actor context must come from trusted execution context; identifiers are not authorization.
- Use tenant-scoped repositories, optimistic concurrency, durable idempotency and transactional outbox contracts for side-effecting commands.
- Finalized snapshots are immutable. Corrections create a new revision with explicit predecessor/supersession evidence.
- Use versioned contracts/events; never publish persistence entities.
- Avoid cyclic compile-time dependencies and direct cross-capability database access.
- Every module must be registered in the Numou capability catalog and documented in the module inventory.
- Run focused tests and the complete Maven reactor where available. State honestly which checks were run.
