# Scope and implementation decisions
Revision 1.1 | 2026-10-28

## Baseline retained from the supplied material
Android; Kotlin; Compose; Room; COP in Long minor units; an independent parser;
local capture; editable transactions; Pending; categorized totals; explicit exports.
These are source-derived requirements, not proof of implemented features.

## Accepted package corrections
The following are engineering decisions proposed in this revision. They are not
facts established by the original snippets or by a live bank integration.

| ID | Decision | Reason |
|---|---|---|
| D01 | One user, phone and bank first. | Validate capture and data integrity before breadth. |
| D02 | No paid API, server or runtime AI. | Preserve local operation and avoid service charges. |
| D03 | Sanitize before storage; unknown content is metadata-only. Owner amendment: a normalized merchant may be stored separately; original SMS bodies remain memory-only. | Do not retain secrets to improve parsing. |
| D04 | Separate source trust, parse result and ledger status. | Parsing is not authentication. |
| D05 | Separate capture identity and operation reconciliation. | SMS/notification overlap is not a repeated event. |
| D06 | Confirm own-transfer matches in the MVP. | Equal amount/time does not establish identity. |
| D07 | Validate amounts/dates strictly; no silent fallback for invalid data. | Avoid plausible but wrong totals. |
| D08 | Backup, restore and migration before real-data reliance. | A complete restore is more important than charts. |
| D09 | Local build and signing first. | Hosted build and AI subscriptions are optional. |
| D10 | Keep unknown identifier type UNKNOWN. | Phone-like shape does not prove phone/account type. |
| D11 | Preserve edited/ignored/deleted decisions during reprocessing. | A parser change must not undo user intent. |
| D12 | Pin compatible versions after selection. | Reproducibility requires exact dependencies. |
| D13 | Fixed semantic color scheme; no dynamic color (docs/11). | Income, expense and Pending must look the same on every device. |
| D14 | UI strings in Spanish (Colombia); code, logs and docs in English. | Owner audience; consistent engineering artifacts. |
| D15 | Show minor COP digits only when nonzero. | Most COP amounts are whole pesos; storage still keeps two minor digits. |
| D16 | Follow the system appearance by default. Owner amendment 2026-12-30 adds explicit light and dark choices under Personalización. | Use the existing fixed palettes. |
| D17 | Without a device secure lock, allow use after an explicit warning. | Owner choice; risk is stated, not hidden. |
| D18 | Quality tools: ktlint, detekt, Android Lint. | Free, open source, run locally at build time; no service or account. |
| D19 | Historical SMS import requires a source and preview. Valid outgoing expenses enter history; those before the current-balance snapshot do not change that balance. | Preserve the owner's first-import rule and the recorded current balance. |
| D20 | Reports may exclude a movement without changing its account balance. | Reporting is separate from the ledger. |
| D21 | Categories use fixed palette/icon keys and at most one parent level of the same kind. | Stable offline presentation and bounded aggregation. |
| D22 | Tags are case-insensitively unique, archivable labels; assignments survive reprocessing. | Preserve owner organization. |
| D23 | Split lines replace parent category allocation, sum exactly with checked Long arithmetic, and cannot belong to transfers. | Allocate reports without changing balances. |
| D24 | Room and logical backup v5 preserve all v3/v4 data; older backup readers remain. | Recovery and safe upgrades. |

D03 amendment and D20-D24 follow the owner's data-foundation-v5 request.
The owner authorized reconciling docs/12 and docs/13 to the existing 3,000-row SMS preview limit.

D13-D18 were confirmed by the owner on 2026-10-28. D19 follows the owner's
2026-11-09 request to add inbox import; real-message acceptance remains open.

## MVP
Manual income/expense entry, one validated capture path, owned-account setup,
transaction list/detail/edit, basic categories, Pending, calculated monthly totals,
explicit export, encrypted backup/restore, diagnostics and safe in-place updates.
Support partial operation when SMS or notification access is unavailable. No feature
may require becoming the default SMS app or bypassing Android protection just to
produce a demo.

## Defer
More banks, automatic own-transfer confirmation, ML classification,
OCR, bank login, scraping, exchange rates, cloud sync, multi-device merge, stores,
automatic updater and social distribution. Do not add Docker, Kubernetes, a local
HTTP backend or a vector database to this Android-only project.
The owner requested basic line and pie charts on 2026-11-10; they use local confirmed
expenses and do not change the backup/recovery gate in D08.

## Success metrics (proposed targets, measured on the owner's phone)
These decide whether the first bank path is reliable enough to add a second bank.
They are planning targets, not results.

| ID | Metric | Target | Measured by |
|---|---|---|---|
| M1 | Confirmed transactions later found wrong (amount, date, type or account). | 0 in a 30-day trial. | Monthly comparison with the bank statement. |
| M2 | Supported-template messages that end in Pending for a parse reason. | Below 5% of reviewed corpus. | Fixture corpus plus trial log. |
| M3 | Capture coverage: captured events / statement movements for enrolled sources. | Recorded per route; no target before device data. | 30-day trial log (docs/05 device template). |
| M4 | Duplicate confirmed operations. | 0. | Statement comparison; DED tests. |
| M5 | Pending review effort. | Queue cleared in under 5 minutes per week. | Owner observation. |
| M6 | Restore rehearsal on a second device or clean install. | Pass before real-data reliance and after each schema change. | BAK-02, REL-02. |

M1 and M4 are hard gates. M2, M3 and M5 inform scope, not release.

## Inputs still needed
| Input | Status / safe collection method |
|---|---|
| Phone model, Android version, install route | Not supplied; record in device-test log. |
| Actual sender codes / bank packages | Not supplied; verify locally, do not guess. |
| Account labels, type and suffixes | Not supplied; enter locally; internal UUID is identity. |
| Validated real-message corpus | Only two source-derived structures were supplied. Collect 30-50 sanitized cases as a coverage goal, not a guarantee. |
| Bank template format mapping | Only demonstrated outgoing-transfer structures; do not generalize to every message. |
| Signing key and secure backup location | Must be created and managed by the owner, not put in this ZIP. |
| Tested Gradle/AGP/Kotlin/SDK matrix | Not supplied; select and pin during Phase 0. |
| Recovery password and restore test device | Must be selected locally. |

## Meaning of local and zero service cost
The running app does not connect to a service. Local compilation needs installed
SDK/JDK tools and cached dependencies. First installation and dependency updates
normally require downloads. User-selected storage providers can synchronize an
export independently [S4]. Existing hardware and power are assumed. See sources.

## Automation v6 decisions

| ID | Decision | Reason |
|---|---|---|
| D25 | Rules run in ascending priority, stable ID order for ties; first matching rule per field wins. Matching uses original values. | Predictable classification without cascading effects. |
| D26 | Rules only classify, label, exclude reports or request Pending; user overrides and user status decisions win. | D11; rules cannot confirm or rewrite financial facts. |
| D27 | Captured own-transfer proposals require mutual uniqueness within 30 minutes; explicit confirmation converts the two directions into transfer legs. | D06; amount/time alone does not prove ownership of a transfer. |
| D28 | Rejected transfer pairs are durable independent rows, retained through backup. | A rejection must survive retries without blocking a different pair forever. |
| D29 | Retroactive rules require a preview whose rules, affected rows and patches still match at commit. | Reject stale previews rather than applying unreviewed changes. |
| D30 | Owner-authorized fixture-only MessageMasker output masks every Unicode digit and emails/links; require editable preview and explicit review before SAF export. | Unsupported messages cannot supply ingestion-safe evidence; fixture drafts have a separate export boundary. |

D30 was authorized by the owner on 2026-11-16 after the FIX-01 contract clarification.

## Control and planning v7 decisions

| ID | Decision | Reason |
|---|---|---|
| D31 | Generic UTF-8 CSV uses explicit column, direction, date and COP amount formats. Reconciliation is account-scoped and file hashes are unique per account. | Measure M1 and M4 without retaining statement files or guessing a bank format. |
| D32 | Reconciliation reads the account ledger and creates only explicitly selected and confirmed missing rows. Unmatched app movements, amount differences and ambiguous rows remain review evidence for the current session. | Preserve D11, existing confirmed amounts and account history. |
| D33 | Each expense category has one editable monthly budget record. Parents include child allocations. Gross confirmed reportable expenses determine progress and the remaining allowance. | Budget checks use the same reporting allocation as Resumen. |
| D34 | Recurring payment detection is local and deterministic. Dismissal is durable, and only active series appear in the next 30 days. | A projection never books a movement or changes a total. |
| D35 | Room and logical backup advance to v7. Older backups default planning tables to empty. The v7 backup retains statement deduplication, mappings and recurring decisions. | Preserve recovery and idempotency through migration and restore. |

The Bancolombia preset is pending a reviewed, sanitized owner statement in
`fixtures/statements/`. The synthetic generic CSV in that folder does not
represent a bank format.
