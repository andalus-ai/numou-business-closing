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

## Domain model implemented
- `ClosingCalendar` owns the current schedule definition. Each `ClosingCalendarRevision` is an immutable value with cadence, anchor date, timezone and effective date.
- `ClosingPeriod` is a separate aggregate with a half-open business-date interval and lifecycle.
- `ClosingPeriodGenerator` is a pure domain service. It calculates boundaries from the calendar anchor and pins every generated interval to its calendar revision. Persistence and duplicate prevention remain application responsibilities.
- `ClosingScope` defines an independent operational boundary, such as a branch, site, department or project.
- `ClosingRequirement` defines reusable checklist/evidence criteria. Period-specific execution and evidence are not stored in the definition.
- Reopening remains a separately authorized correction workflow; finalized evidence is never edited in place.

## Integration direction
Source capabilities publish versioned facts/events. Business Closing coordinates references and evidence through application ports; it does not access their private tables. Finance provides accounting-close/statement references. Syirkah consumes finalized business evidence for agreement-specific calculations and decisions. Venture receives lifecycle decisions through its own contracts.

## Engineering rules
- Keep domain code framework- and persistence-neutral.
- Use explicit IANA time zones and half-open intervals `[startsOn, endsBefore)`.
- Calendar revisions never rewrite periods generated from an earlier revision.
- Keep calendar, period, scope and requirement as separate aggregates.
- Enforce trusted tenant context, authorization, idempotency, optimistic concurrency and transactional outbox semantics in application use cases.
- Register this repository and its modules in the Numou capability catalog before declaring the module catalog-complete.

## Delivery increments
1. Domain/application foundations and calendar/scope/requirement definitions with period generation.
2. Cut-off, reconciliation coordination, blockers and review workflows.
3. Persistence, API, messaging and observability adapters after contracts are reviewed.
4. Immutable snapshot publication and controlled reopening.
5. Integration contracts with Finance, Venture, Syirkah and Governance.
