# Business Closing — Architecture Overview

## Purpose
Coordinate a business's operational reporting and review cycle and preserve reproducible closing evidence. This is a neutral capability for retail, services, projects and multi-party ventures.

## Explicit boundaries
| Capability | Owns |
|---|---|
| Business Closing | Business calendars and periods, operational scope, cut-off, reconciliation coordination, requirements, review and finalized business snapshots |
| Finance | Accounting periods, journals, ledger integrity, fiscal close, financial statements, payment and settlement |
| Venture | Undertaking lifecycle: completion, suspension, transition and dissolution |
| Syirkah | Akad/agreement terms, partner capital, profit/loss allocation, entitlement, liability, distribution and liquidation decisions |
| Governance | Authority, delegation and approval policy contracts |

A Business Closing period may be finalized while accounting close or partner approval is pending, if its own configured requirements permit it. A finalized business snapshot does not create journals, partner entitlements, distributions, payments, asset sales or dissolution.

## Implemented domain model
- `ClosingCalendar` owns the current schedule definition. `ClosingCalendarRevision` is an immutable value with cadence, anchor date, timezone and effective date.
- `ClosingPeriod` is a separate aggregate with a half-open business-date interval, lifecycle and optional calendar/revision provenance.
- `ClosingPeriodGenerator` is a pure domain service. It calculates boundaries from the calendar anchor and pins each generated interval to a revision.
- `ClosingScope` defines an independent operational boundary, such as a branch, site, department or project.
- `ClosingRequirement` defines reusable checklist/evidence criteria. Period-specific execution and evidence remain separate.
- Application workflows expose calendar revision and period generation through tenant-scoped repository, authorization and unit-of-work ports. Period generation relies on an atomic create-missing contract with uniqueness key tenant/calendar/revision/start date.

## Revision and generation invariants
- Use explicit IANA time zones and half-open intervals `[startsOn, endsBefore)`.
- Calendar revisions never rewrite periods generated from an earlier revision.
- A revision effective mid-period clips only the first generated interval to its effective date.
- Generation is deterministic; persistence adapters enforce uniqueness and return canonical persisted periods on retries.
- Calendar storage revision (optimistic concurrency) is distinct from the calendar's business schedule revision.

## Integration direction
Source capabilities publish versioned facts/events. Business Closing coordinates references and evidence through application ports; it does not access their private tables. Finance provides accounting-close/statement references. Syirkah consumes finalized business evidence for agreement-specific calculations and decisions. Venture receives lifecycle decisions through its own contracts.

## Delivery increments
1. Domain and application foundations; calendar, scope and requirement definitions; period generation.
2. Cut-off, reconciliation coordination, blockers and review workflows.
3. Persistence, API, messaging and observability adapters after contracts are reviewed.
4. Immutable snapshot publication and controlled reopening.
5. Integration contracts with Finance, Venture, Syirkah and Governance.
