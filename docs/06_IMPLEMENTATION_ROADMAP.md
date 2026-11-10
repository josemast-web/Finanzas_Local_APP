# Ordered implementation roadmap
The estimates are intentionally omitted. Finish each acceptance gate before the next.

| Phase | Deliverable | Exit gate |
|---|---|---|
| 0 | Android skeleton plus minimal device capture trial. | Install on the actual phone, verify no-network manifest, document access limits. |
| 1 | Sanitizer/parser and reviewed first-bank corpus. | Strict amounts/dates; no unsafe retained body; supported cases pass. |
| 2 | Room schema, identities, pipeline and manual entry. | Reimport/reprocess/concurrency preserve IDs, totals and user decisions. |
| 3 | Minimal UI, Pending, app lock and capture diagnostics (docs/11, docs/12). | Review/correct/ignore works offline; uncertainty stays visible; UI-03 and UI-04 pass. |
| 4 | Encrypted full backup, validated restore and migrations. | Recovery and failed-restore rollback pass before real-data reliance. |
| 5 | Reconciliation, confirmed own transfers and rules. | Equal-amount distinct operations are retained; fees/refunds handled. |
| 6 | Local signed release and update test. | Signature/network/privacy/update/recovery checks pass. |
| Later | More templates/banks, budgets, charts and limited sharing. | Each addition has fixtures and regression tests; no paid runtime service. |

## Definition of done for each change
Complete changed files, a short changelog, explicit test commands/results, updated
specification where behavior changed, no real data/secrets, and a list of remaining
device checks. A clean compiler result does not establish bank coverage.

## Deliberate simplifications
Keep two production modules at first. A package/folder boundary is enough for many
responsibilities. Use deterministic parsing and rules, not local model inference.
Defer CI and updater integration. Keep one canonical implementation of each utility;
TXT documents link to code instead of copying fragments that drift.
