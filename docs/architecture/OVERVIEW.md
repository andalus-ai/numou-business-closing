# Business Closing — Architecture Overview

## Purpose
Coordinate a business's agreed operational reporting and review cycle and preserve a reproducible closing snapshot. It is a neutral capability usable by retail, services, projects and multi-party ventures.

## Explicit boundaries
| Capability | Owns |
|---|---|
| Business Closing | Business calendar/period, scope, operational cut-off, reconciliation coordination, requirements, review and finalized business snapshot |
| Finance | Accounting period, ledger/journal, fiscal close, financial statements, payment and settlement |
| Venture | Undertaking lifecycle: completion, suspension, transition and dissolution |
| Syirkah | Akad/agreement terms, partner capital, profit/loss allocation, entitlement, liability, distribution and liquidation decisions |
| Governance | Authority, delegation and approval policy contracts |

A Business Closing period may be finalized while an accounting close or partner approval is still pending, provided its own configured requirements permit it. A finalized business snapshot is evidence of the business cycle; it does not itself create journals, partner entitlements, distributions, payments, asset sales or dissolution.

## Initial model
- Calendar: schedule, frequency, timezone, effective date and immutable revision history.
- Period: half-open date interval, business scope, lifecycle and optimistic revision.
- Requirement: configured evidence/condition required for a period.
- Reconciliation case: coordination record referencing source-owned facts and reconciliation outcomes.
- Review: attributable decision and evidence.
- Snapshot: immutable, source-revision-pinned business result.
- Reopening: separately authorized correction workflow; finalized evidence is never edited in place.

## Integration direction
Source capabilities publish versioned facts/events. Business Closing coordinates references and evidence through application ports; it never reads or writes their private tables. Finance provides accounting-close/statement references. Syirkah consumes finalized business evidence to perform agreement-specific calculations and decisions. Venture receives lifecycle decisions through its own contracts.

## Delivery increments
1. M1 Domain Foundation — period, interval, identifiers, lifecycle invariants.
2. M2 Application Foundation — trusted actor context, authorization, tenant-scoped repository, idempotency, unit-of-work and transactional outbox.
3. M3 Operational close — scope, requirements, cut-off, reconciliation and review.
4. M4 Snapshot/finalization — immutable snapshot, supersession and controlled reopening.
5. M5 Adapters — persistence, API and event transport after contracts and CI are established.
