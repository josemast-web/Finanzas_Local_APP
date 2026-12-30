# Data contract and processing pipeline
Status: Room v8 adds Nu allocations and an optional liquidity goal to v7.
Validation is tracked in docs/15.

## Nu account breakdown and liquidity goal

Migration 7 to 8 creates two empty tables. Existing accounts, balances and
ledger rows are unchanged. Each nu_position has a UUID, an owned COP Nu
account FK, a bounded display name, positive Long minor units and either
CDT with an ISO maturity or POCKET (Cajita) without one. The bank cannot
change while the account has allocations or a goal. Archiving retains them.

Nu already includes the principal held in CDT and Cajitas. The displayed
unallocated amount subtracts both sums exactly once from AccountBalance.estimate.
An unavailable estimate or shortfall is flagged. Never infer a withdrawal,
interest, maturity payment or debit. Updates validate the old row and the live
balance under the restore lock, inside one Room transaction. Allow reductions
to repair a shortfall. The first reviewed batch requires sufficient funds,
a matching account and no prior allocation or goal.

nu_goal is keyed by account ID. It holds the first contribution date, positive
monthly COP amount and target date (up to ten years later). Each date uses
the original day or the shorter month's last day. The scenario includes
contributions from today through the target, current Cajitas and CDT due by
the target. No interest, income or withdrawals are assumed. The example terms
use the published December 2026 Nu schedule for 60 through 360 days and the
COP 50,000 minimum. See [Nu's published terms](https://www.datocms-assets.com/197474/1796318331-cdt-nu-plazos-y-tasas-1.pdf)
and [product conditions](https://nu.com.co/cdt). Require at least seven days between a suggested maturity
and the target. Actual terms and settlement dates need confirmation in Nu.

## Device preferences and spending alerts

The settings store persists the theme, initial summary visibility, initial
movement tab, default history window, liquidity margin and reminder schedules.
Defaults match the previous fixed dates. One schedule per service and one for
payroll can be disabled, moved within the month and assigned an optional amount
for display. Monthly days are clamped to month length, independently each month.
The Nu cutoff defaults to seven days and accepts a margin from 0 to 90 days.

Limits use checked Long minor units, strictly increasing. Defaults are COP
1,000,000, 1,500,000 and 2,000,000 from day 1. Use confirmed expenses minus
refunds in the active Bogotá cycle, excluding transfers and excluded rows.
Store the highest crossed level with cycle start and limit configuration.
An initial or edited configuration is a silent baseline. A new cycle resets
the prior high-water mark. A single change crossing several thresholds
posts one alert for the highest. Equality does not trigger a warning.

Service bills are configurable calendar entries. Private settings keep the last
answered and notified months independently for each service. They never
create recurring series, evidence, ledger entries or balances.

## Entities and invariants
Use UUIDs for durable domain identities. Suffixes, labels, amounts and dates are not
unique identities. Use foreign keys, explicit unique indexes and transactions.

| Entity | Required content / invariant |
|---|---|
| account / account_debit_card | Owned account and current-balance snapshot; zero or more explicit debit-card last4 aliases per account. A card suffix shared by accounts resolves to Pending. The legacy v3 account column is retained as null after migration. |
| raw_message | id, source kind, enrolled source key, sanitized body or null, source timestamp, captured timestamp, sanitizer version, parse version, trust state, parse state, reason code. No original body. |
| event_alias | source namespace/key epoch, stable alias, raw_message_id; UNIQUE(namespace, alias). Native IDs are installation-scoped. |
| parse_attempt | message_id, parser version, result/reason, derived candidate; no original input or secret-bearing exception. |
| transaction | id, account_id, positive amountMinor, movement type, occurredAt, time basis/precision, status, original derived values, revision. |
| transaction_evidence | transaction_id, raw_message_id, role; several messages can support one movement. MVP: one message supports at most one movement. |
| user_override | transaction_id, field, replacement, edit revision; protect edited fields on reprocessing. |
| decision | evidence or transaction target, accept/ignore/delete/merge choice, reason, revision; retain a minimal tombstone unless the user purges it explicitly. |
| transfer_group | id, source leg, destination leg, proposed/confirmed/rejected, user confirmation; distinct owned accounts and equal COP amount. |
| category / rule | stable IDs, ordered rules and explicit matching conditions; manual category overrides win. |

A missing source account or a suffix shared by two accounts creates Pending. Do not
invent an account or silently choose the first match. A merged transaction retains
all evidence; a proposed merge must be reversible.

## Independent state axes
- Trust: ENROLLED_SOURCE, UNKNOWN_SOURCE, USER_CONFIRMED. This describes the app's
  evidence policy; it does not certify the bank's identity.
- Parse: NOT_RUN, SUCCESS, NOT_TRANSACTION, FAILURE, UNSAFE_TO_STORE, REDACTED.
- Ledger: PENDING, CONFIRMED, IGNORED, DELETED. Only CONFIRMED records affect totals.
- Origin: MANUAL, CAPTURED, IMPORTED. An imported, valid Bancolombia `Transferiste`,
  `Pagaste`, `Compraste` or `Factura Programada` with a uniquely resolved account and no similar movement starts
  CONFIRMED as EXPENSE. It has no category and carries the note "Falta asignar categoría".
  `Compraste` resolves through a separately registered debit-card suffix. Recognized income starts PENDING with INCOME_REVIEW. Other imported candidates
  remain PENDING until owner confirmation.
- Own transfer: NONE, PROPOSED, CONFIRMED, REJECTED.

## Pipeline
Capture in memory -> source policy -> bounded sanitization / OTP discard -> event
identity -> atomic evidence insert -> financial parse -> account resolution ->
user overrides -> possible duplicate/transfer proposal -> confirmation -> totals.

If sanitization cannot establish that retained fields are safe, save only metadata
and a generic review code. Do not retain a body to create a future fixture. The user
may later create a reviewed sanitized example from their own message app.
WorkManager receives database IDs only. It never receives original bodies.

## Level 1: exact capture deduplication
Prefer stable native IDs inside an installation/source namespace. A notification
key alone is not unique over time: account for updates and key reuse. Repeated
callbacks with identical native identity and content should share evidence.
SMS broadcast events may not provide the inbox row ID, and inbox dates can differ
from the SMS PDU timestamp. Keep both native aliases when the app safely establishes
that they identify one event; do not assume they are always interchangeable.

For a fallback fingerprint, the reference uses HMAC-SHA256 over length-delimited
source kind, sender identity, source timestamp, native locator, subscription scope
and original text, while that text is still in memory. No parsed fields participate.
The timestamp is the source timestamp, not import time. Keep a version/key epoch.
Use an install-scoped secret protected with Android Keystore in the actual app;
the reference helper accepts a SecretKey and does not implement Android key creation or storage.
Do not store or export the original text just to recompute the fingerprint.

Inbox import uses the same SMS sender normalization, original body, PDU sent time
(`date_sent` when positive), subscription scope and empty native locator as the live
SMS receiver. Capture time and import time do not enter the fingerprint. If a phone
stores a different `date_sent` than the broadcast PDU timestamp, exact deduplication
may fail; the second candidate remains Pending for review. This requires a live-SMS
device comparison before claiming DED-02 fully verified.

The importer reads only `content://sms/inbox` after READ_SMS is granted. Sender
discovery retains at most 10 short/alphanumeric candidate keys and counts, never
personal-length numbers or bodies. A preview counts enrolled senders in the selected
one-, three- or six-month window. At most 3,000 rows are accepted per preview. After explicit import,
valid outgoing Bancolombia expenses with resolved accounts and no similar movement
are IMPORTED/CONFIRMED. Recognized income and uncertain candidates remain
IMPORTED/PENDING. Historical expenses before the current-balance snapshot remain in
Movements and historical reports, but are excluded from the estimated balance.
Room v1 to v2 adds `account.openingAt`, initialized to midnight on the old opening
date. Room v2 to v3 added nullable `account.debitCardLast4`; Room v3 to v4 copies
that explicit suffix into `account_debit_card` and clears the old column. New
accounts can link several cards. New accounts snapshot the current date and time.
Logical backup schema v4 stores card aliases; the v3 reader migrates its single
explicit card without inferring any others.

Use UNIQUE constraints and atomic inserts to make concurrent retries safe. Distinct
native IDs must preserve two legitimate identical purchases. Fallback collisions
or indistinguishable events remain review candidates. A hash is evidence of repeat
input, not proof that there was only one real-world payment.

## Level 2: cross-channel operation reconciliation
SMS and notification keys intentionally differ. Compare derived account, direction,
amount, time precision, merchant/reference where available, and source coverage.
These are candidate signals, not capture keys. In the MVP, require user confirmation
unless an independently validated immutable operation reference establishes equality.
Never merge solely by equal amount and minute. Keep both message IDs linked to the
confirmed operation. Conflicting amount/date/account values remain Pending.
Manual entries can also be proposed for reconciliation with later captured evidence.

## Own transfers are not duplicate events
A transfer has two account legs. Preserve both for account movement calculations,
but exclude the confirmed principal from household income/expense. The v6
window is 30 minutes, configurable and not proof of a match. Different owned accounts,
equal amounts, compatible directions and unique pairing are mandatory to propose.
Fees are separate expenses. Refunds/reversals must not become transfer pairs.
One missing leg remains unresolved; a manual counter-leg needs explicit user action.
For a captured unpaired transfer, "Editar y confirmar" can create the missing manual
counter-leg only after the owner selects a distinct owned COP account. The captured
leg retains its evidence and both legs receive one confirmed transfer-group ID in a
single Room transaction. Direct confirmation of an unpaired transfer is rejected.
This is an explicit classification, not an automatic match to another captured leg.

## Accounting policy proposed for the MVP
| Type | Income/expense summary | Account movement |
|---|---|---|
| Expense | Add to expense. | Outflow. |
| Income | Add to income. | Inflow. |
| Confirmed own transfer | Exclude both principal legs. | Outflow/inflow in the two accounts. |
| Refund | Reduce expense; use its own date and category/link to original. | Inflow; do not also count as ordinary income. |
| Rejected attempt | No posted transaction. | None. |
| Fee | Expense. | Outflow. |
| Cash withdrawal | Transfer to an owned cash account if cash is tracked. Otherwise Pending until policy is chosen. | Avoid later counting both withdrawal and cash spending. |
| Credit-card payment | Settlement transfer when purchases were already recorded. | Use the card-liability sign convention, not a second expense. |
| Opening balance / reconciliation adjustment | Exclude from ordinary income/expense. | Adjust the calculated balance explicitly. |

Credit-card debt and asset balances need separate display conventions. Define tests
before enabling card balances. Do not label a debt decrease as income. COP-only
means two minor digits for storage, not that every source necessarily displays decimals.
Use checked arithmetic for individual amounts and summary totals.
The optional line and pie visualizations use confirmed gross EXPENSE movements
only. They exclude Pending, transfers and refunds; the existing net monthly total
still subtracts refunds. Invalid dates or overflow suppress the graphs rather
than changing ledger totals.

## Time contract
Store source event time and capture time as distinct instants. Preserve parsed local
bank time, zone (America/Bogota by default), time precision and time basis. A valid
message time determines the reporting date. Missing time in a supported template
may use source time with SOURCE_FALLBACK labeling. Invalid stated time is a failure.
The screenshot-derived Nequi and Nu outgoing notifications contain no bank-text time
or owned account suffix. Their parsed transfer proposals use the native notification
post time and SOURCE_FALLBACK; the account remains unresolved and the movement Pending.
The Nu recipient name is not stored. Neither template creates a confirmed transfer
or a paired leg automatically.
The screenshot-derived Bancolombia `Pagaste` SMS keeps amount, product suffix and
bank-text date/time, including seconds. Merchant is normalized into a separate structured field; support phone is removed.
The evidence body still omits both. The owner rule treats it and `Transferiste` as EXPENSE. An
enrolled, resolved, non-duplicate example is confirmed on first import or live
capture, with a category reminder note. Assigning a category removes that generated
note. Stored transaction time accepts the
existing minute form and the new canonical seconds form; no Room column changes.
The owner-supplied `Compraste` structure uses CO amounts and the debit card suffix;
several cards can belong to one Bancolombia account, but each card must resolve to
one owned account to confirm automatically. Adding a card mapping reclassifies
untouched Pending expenses. `Factura Programada` uses CO amounts and the savings suffix, preserving the bank date and
falling back to the source clock for time. Scheduled-bill merchants and references are discarded.
Reviewed two-number help footers and the Bre-b/llaves transfer footers are removed
by the sanitizer; they never enter the transaction or backup.
Never use device locale or travel time zone silently. Two-digit years map to 2000-2099
only for the documented template. Validate plausible historical bounds in the app.

## Owner undo and restore (0.0.12)
Decisions are append-only and the latest one applies. Undoing or restoring never
deletes the earlier decision: it adds an EDIT decision with reason RESTORED or
UNDO_CONFIRM. A discarded movement keeps its pending reason, so it returns to PENDING
when it has one and to CONFIRMED otherwise. Both legs of a transfer change together.
Undoing a confirmation applies only to rows not edited since; others stay unchanged and
the app says so. Only the owner's action restores: capture, reimport and reprocessing
never do. An ignored message is one whose latest decision is IGNORE. Schema and backup
format are unchanged.

## Reprocessing / deletion / restore
Treat evidence as immutable except explicit privacy retention deletion. Run a newer
parser to produce a proposal; apply only non-overridden fields. Keep ignored/deleted
choices effective through repeated import, restart, upgrades and backup restore.
For retention-based body deletion, retain a minimal evidence identity and decisions,
and report that body-level reprocessing is no longer possible.
The Bancolombia parser v2 does not retroactively reinterpret older metadata-only
SMS rows: their original text was never persisted. Since 1.6, reimporting or
catching up an exact known event (same alias) whose evidence is metadata-only,
redacted or failed, has no linked movement and no owner decision, upgrades that
same raw_message in place and creates one movement under the current confirmation
rule; identity, epoch and
decisions are untouched. Evidence with a movement or a decision stays a duplicate.

A restored installation receives a new fingerprint key epoch; old device-native
aliases are not valid native IDs on the new device. Restore existing evidence and
ledger IDs as-is. Disable automatic historical reimport by default after restore.
If the user enables it, use a reconciliation preview and do not promise exact
cross-install idempotency from old keyed hashes. This avoids silently double-counting
an inbox history when the original key is not exported.
RCS conversations and messages already removed from the SMS inbox are unavailable.

## Data foundation v5
- `ledger_transaction.merchant`: nullable normalized merchant, trimmed, whitespace collapsed,
  uppercase with Locale.ROOT, digit runs of four or more removed before truncation to
  60 characters. Empty becomes null. Manual edits record a `merchant` user override,
  including an explicit null. Pagaste/Compraste extract it beside the masked body;
  canonical evidence remains unchanged. Bancolombia parser version 6; sanitizer version 2.
- `excludeFromReports`: non-null false by default. Excluded movements remain in the
  account ledger and CSV, but never contribute to Summary, charts or budgets.
- `category.colorKey`: blue, purple, teal, orange or gray (docs/11 chart palette).
  `iconKey`: ShoppingCart (default, shown as automatic), Home, Favorite, Star, Build,
  Restaurant, Car, Bag, Receipt, Health, School, Phone, Movie, Flight, Gift, Pet or Money.
  The last twelve exist since 0.0.14; older versions reject a backup that uses them.
  `parentId`: nullable self FK; a child cannot be a parent; kinds must match. Archiving
  a parent explicitly archives children atomically, or the owner reassigns them first.
- `tag(id, name COLLATE NOCASE UNIQUE, archived)` and
  `transaction_tag(transactionId, tagId)` with composite PK and FKs. Tag names are
  1-30 characters, trimmed, without controls or the CSV tag separator `|`.
  Archiving preserves links. Bulk assignment adds/removes one label without replacing others.
- `transaction_split(id, transactionId, categoryId, amountMinor, note, sortOrder)`:
  FKs to movement/category; positive Long amounts, notes at most 200 characters,
  unique IDs and contiguous zero-based order. Checked sums must equal the parent.
  Empty lines remove the split; transfers and transfer-group legs reject nonempty lines.
  Editing parent amount/type must retain a valid allocation or fail atomically.
- Reports expand confirmed split movements into allocations and ignore the parent category.
  Pending counts remain one per parent. Charts aggregate categories by parent and allow
  tapping a parent legend row to show child allocations. Balance calculations never expand splits.
- The owner opted for abbreviated destinations on outgoing Bancolombia SMS.
  Sanitizer v4 and Bancolombia parser v8 accept the two known key-transfer
  templates with an explicit destination. The merchant field receives the first
  word and the initial of each remaining word. The canonical evidence is unchanged.
  Missing or unsafe names stay null. No phone, key, account or contact lookup.
- Destinos groups by exact display text for confirmed SMS expenses associated
  with enrolled senders over six Bogotá calendar months. One ledger row counts
  once even with multiple evidence links. Unnamed rows remain a review group.
- Merchant backfill requires READ_SMS, enrolled sources, the six-month window and
  the 3,000-row preview bound. It recomputes the existing fingerprint in memory,
  looks up an existing event alias and updates only a linked null merchant with no
  merchant override. Ignored/deleted movements and ignored evidence are protected.
  No movement, evidence, amount, category, date, note, revision or balance is created/changed.
  A restored installation cannot match another installation's fingerprint key.
- Migrations 4->5 and 3->5 add defaults and empty classification tables without
  reprocessing the ledger. 3->5 first preserves explicit card aliases through 3->4.

## Automation v6
Room v6 adds `rule(id, name, enabled, priority, matchMode, conditionsJson,
actionsJson, createdAtMs, updatedAtMs)` and
`rejected_transfer_pair(outId, inId, rejectedAtMs)` (composite primary key).
Migrations 5->6 and 4->6 preserve ledger/classification rows; the latter composes
4->5 and 5->6. No destructive fallback. Logical backup v6 includes both tables;
versions 1-5 read with empty automation tables.

`RuleEngine`, `RuleJson` and `TransferProposals` are plain Kotlin without Android
imports. Conditions are bounded literal text comparisons (equals/contains/starts
with, case-insensitive), positive Long amount min/max, type/account/capture route/
bank equality, inclusive day-of-month ranges/bounds and weekday sets (ISO 1..7).
A composite range is one condition, including inside ANY.
ALL requires every condition, ANY requires one; empty conditions are rejected.
No user regex. Actions have a strict JSON whitelist: category, normalized merchant,
add tags, report exclusion and force Pending. Unknown/forbidden actions fail closed.
Categories must be active and kind-compatible; archived/missing tags are skipped.
Each field's first matching rule wins, including the tag-addition field as a whole.
The engine matches original values, independent of previous rules' assignments.

New captures apply rules after parsing/account resolution within their insert
transaction. Applied rules produce `decision.reason = RULE:<id>` (not an owner
override). Rule category assignment removes only the generated category reminder.
Rule-applied captures advance revision so the older Pending reclassifier cannot
confirm them later. Explicit null/false owner overrides protect their fields;
owner decisions protect status. Ignored/deleted rows are excluded from previews.
Split/group membership protects category; group membership also protects status.
A preview lists affected rows; commit recomputes it under the restore lock and
one Room transaction, and refuses changed rules/rows/patches.

Transfer search runs on each new movement and explicitly from Pendientes. Candidates
have captured/imported evidence, one outgoing (EXPENSE/TRANSFER_OUT) and one incoming
(INCOME/TRANSFER_IN) direction, equal positive amount, distinct active owned COP
accounts and bank times at most 30 minutes apart (TransferProposals.WINDOW_MINUTES).
Manual, split, already-grouped and owner-edited/confirmed movements are excluded;
prior pair rejection alone does not exclude a leg from a different pair.
Both directions must have exactly one candidate after excluding stored rejected
pairs. Ambiguous candidates become Pending/NEEDS_CLASSIFICATION. Unique pairs create
PROPOSED groups and leg references without changing financial types or confirming.
Existing income/expense booking continues until explicit pair confirmation.
Confirmation converts both types to transfer, clears their categories and confirms
both legs atomically; summaries/charts already omit transfer principal. Rejection
removes the proposal/link, retains original financial values/status, and stores
the rejected IDs plus owner decisions. Direct single-leg confirmation of a proposal
is blocked. Fees/refunds are not paired. User choices are preserved.

## Reviewed fixture export
The unrecognized-SMS review list offers an export-only draft, separate from ingestion.
`MessageMasker.maskForFixture` returns a typed `FixtureBody`, or null for blank,
oversized or security-code text. It replaces every Unicode decimal digit (including
supplementary code points), hides emails/links before truncating, normalizes whitespace
and bounds output to 300 characters. It never changes `sanitize` or parser versions.
The export receives review-list masked text, never inbox originals or sender metadata.

The user can remove personal names/references in the preview. Edits are remasked and
reset the review checkbox. Only the approved typed text reaches SAF. JSON is an array
in the fixtures/bancolombia.json shape: fixed bank/source, a replaceable draft ID,
empty amountFormat and expected string fields, and null expected amountMinor. No
received/source timestamps or sender fields are exported. Complete the draft manually
before adding it to the runnable corpus. No plaintext temporary file, Room row, log
or saved-state body is created. Success requires the provider stream to close.

## Control and planning v7

- `statement_import` stores a UUID, account and reviewed inclusive period, SHA-256
  over the original file bytes, result counts and creation timestamp. The unique
  account/hash index and the movement inserts share one Room transaction. A
  compare-and-commit check rejects changed results before any writes.
- `statement_profile` keeps one mapping per account. The mapping stores numeric
  column positions and explicit date, amount and direction choices. The delimiter
  is redetected for each file. The parser accepts UTF-8 CSV with a header and
  comma, semicolon or tab separators. Date/time comparisons use Bogotá ledger
  dates. Defaults use the earliest and latest parsed transaction dates.
- Reconciliation compares the selected account's confirmed directional movements,
  including transfer legs and report-excluded entries. The matcher consumes each
  movement once and gives same-day matches priority over either adjacent day.
  Ties are stable by date, input order and movement ID. Amount differences are
  flagged for mutually unique unmatched same-direction candidates within one day.
  An unresolved candidate near an outstanding Pending, ignored or deleted entry
  remains for review. App-side flags are limited to the reviewed period.
- Accepted missing rows use the statement date at midnight Bogotá, origin
  IMPORTED, status CONFIRMED and income or expense according to direction. The
  file and original fields stay in memory. Result previews show a reduced
  description. No original statement header, transaction description or provider
  URI is persisted. Existing ledger entries, status and evidence are preserved.
- `budget` stores one record per expense-capable category, with monthly positive COP
  minor-unit limit, active flag and creation timestamp. Progress sums current
  Bogotá-month confirmed gross expenses after exclusions and confirmed transfer
  removal. Allocations come from split lines when available. A parent includes
  direct child categories. Allowance is nonnegative remaining minor units divided
  by calendar days left including today, rounded down.
- `recurring_series` stores one row per normalized merchant key with estimated
  median amount, rounded-down median cadence, last occurrence, next due date and
  SUGGESTED, ACTIVE or DISMISSED status. Detection uses confirmed reportable expense
  events and uses the full payment across its split allocations. The group needs
  three occurrences, a median interval of 26–35 days, and a max-to-min amount
  spread no greater than 10% of the minimum. Two canonically identified
  `Factura Programada` occurrences also qualify. For those messages without a
  retained merchant or description, the fallback groups by owned account. Fallback
  keys are derived from existing descriptions with numeric tokens, links and
  email removed. Detection runs at app start and after statement and SMS imports.
  Projections are informational and remain outside the ledger.

## Email JSON imports

A user-selected JSON file is read locally. The importer accepts up to 3,000
entries in a UTF-8 `emails` array and uses `message_id`, `date` (ISO timestamp
with offset) and structured `transaccion` fields. It ignores the file summary
and excludes entries marked `contabilizar: false`. Rows intended for posting
require a positive JSON number with at most two decimals, explicit COP and a
recognized direction. Malformed rows are counted separately. The adapter maps
recognized operation and category labels to fixed app values. A matching
account or debit card must be unique.

Each accepted record and its SHA-256 alias of the native email Message-ID are
inserted atomically under the shared restore lock. A repeated ID cannot create
another movement, even after edits, ignore/delete or logical backup restore.
Distinct email IDs are retained as distinct evidence. Similar existing movements
from other sources are flagged based on direction, amount, time and compatible
account, including original derived values where available. Same-day matching
is used when the email gives only a date or the existing record is manual;
timed cross-source matches use the standard 10-minute window. The owner can
send selected cases to Pending for review or omit them. Account-resolved ordinary expenses with
validated dates can post after preview confirmation. Incomes, refunds, possible
internal transfers, unclassified or unresolved cases are created as Pending.

## Planned payments (0.0.15)

`PlannedPayments` derives the expected payments of the current and next month. Nothing is
stored, and the result never enters the ledger, balances, budgets, reports or backups.
- Services: unpaid ones, using the reminder rule and its three-day grace period.
- Recurring: ACTIVE series at `nextDueDate`, or one cadence later for the next month. A
  series more than three days late is no longer expected.
- A series whose brand is Triple A, Tigo or Air-e is the same payment as that service. The
  service date wins; its amount is the owner's, else the series estimate. A confirmed
  payment to that provider in the month settles it. Other series are assumed distinct, so
  an unidentified "Factura programada" can repeat a service: the card lists every item.
- A payment without an amount is counted separately, never as zero. Overflow shows the
  total as unavailable.
