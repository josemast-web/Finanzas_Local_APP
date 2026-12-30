# Acceptance tests and release gate

- OPT-01. Round-trip the local configuration, validate bounds, reject malformed
  records, check light/dark/system palettes, confirm an optional amount never
  writes to the ledger and confirm disabling one alarm leaves the others active.
- OPT-02. Check collision dates, February clamping, separately selected times
  and the adjustable goal margin. NOM and BILL use the original defaults.
- ALERT-01. Start silently. Check strict crossings, skipped levels, refunds,
  monthly reset, preferences changes and notifications disabled. Verify only
  the highest newly crossed level sounds and that the notification is private.
Status labels: SPECIFIED, JVM_TESTED, ANDROID_TESTED, DEVICE_TESTED. Never replace a
missing test with a claim that a feature is complete. Actual results are in document 10.

| ID | Test | Pass condition |
|---|---|---|
| CAP-01 | Install through intended route. | Permissions and listener state are visible; supported capture works. |
| CAP-02 | Deny/revoke permissions. | No crash or false success; manual entry remains usable. |
| CAP-03 | Reboot/lock/force stop/relaunch. | Document capture gaps and recovery behavior on the actual device. |
| CAP-04 | Notification update/group/redaction. | No duplicate confirmed operation; hidden content is not invented. |
| CAP-06 | Big text, inbox lines, messaging text, subtext and title. | Visible content reaches the sanitizer; title-only/hidden text is never guessed as a payment. |
| CAP-07 | Screenshot-derived Nequi/Nu outgoing notifications. | Title and body produce Pending transfer proposals with exact CO amounts, SOURCE_FALLBACK time and no Nu recipient text stored. |
| CAP-09 | Fresh first launch source enrollment. | Previously observed SMS codes are enrolled; exact Nequi/Nu/Bancolombia packages are enrolled only when installed; listener permission is still user-controlled. |
| CAP-08 | Screenshot-derived Bancolombia `Pagaste` SMS. | Enrolled US-format source with resolved account yields one confirmed expense with seconds preserved and a category reminder; re-delivery is idempotent. |
| CAP-09 | Owner-supplied Bancolombia `Compraste` and `Factura Programada` SMS structures. | Strict CO amounts parse on an enrolled US-format sender; `Compraste` merchant is absent from evidence and retained only as a normalized structured field; scheduled-bill merchant, reference and reviewed help footers are removed. Several cards may map to one account; a uniquely mapped card or resolved savings suffix yields a confirmed expense. Adding a mapping reclassifies untouched Pending purchases; ambiguous mapping stays Pending. |
| CAP-05 | Unknown sender / body bank prefix. | Pending only; confirmed totals unchanged. |
| SAN-01 | Supported full identifiers. | Stored evidence contains only suffixes; parser still works. |
| SAN-02 | OTP, unknown body, mixed content. | No secret-bearing body persisted; reason is explicit. |
| SAN-03 | Names/emails/URLs/reference numbers. | Do not assume phone masking sanitizes them; fail closed unless covered. |
| SAN-04 | Sanitize twice. | Same sanitized output. |
| SAN-05 | Bancolombia payment merchant/footer and transfer destination. | Merchant, support phone and full destination are absent from stored evidence; unsupported/mixed text is metadata-only. |
| PAR-01 | US and CO explicit formats. | Exact expected Long value; no locale dependency. |
| PAR-02 | Missing currency/ambiguous grouping. | Failure, not a guessed amount. |
| PAR-03 | Extra decimals/overflow/negative/zero payment. | Failure; no truncation or wraparound. |
| PAR-04 | Invalid date/leap day/time. | Failure; no silent source-time substitution. |
| PAR-05 | Phone-like destination. | UNKNOWN unless evidence independently establishes its type. |
| PAR-06 | Unsupported bank/template. | Failure/Pending; no claimed coverage. |
| PAR-07 | Nequi/Nu screenshot structures. | Exact CO minor units; missing body, other actions, wrong format and recipient digits do not parse or persist free text. |
| PAR-08 | Bancolombia `Pagaste` with bank-text seconds. | Exact US minor units; invalid seconds/format fail; product suffix is four digits; source timestamp does not replace invalid bank time. |
| DED-01 | Same SMS imported repeatedly. | Same evidence and transaction IDs, counts and totals. |
| DED-02 | Broadcast plus inbox row for one SMS. | Alias reconciliation or review; no automatic double count. |
| DED-03 | Same transaction by two channels. | Preserve both evidences; confirm one operation. |
| DED-04 | Two equal purchases in one minute. | Both remain unless proven duplicate. |
| DED-05 | Two concurrent ingestion workers. | Unique constraints prevent race duplicates. |
| HIST-01 | Scan SMS inbox senders. | Only short/alphanumeric candidates and counts appear; no personal-length number or body is retained. |
| HIST-02 | Preview historical import. | Count, date range and selected time-window cutoff appear before confirmation; over-limit and permission errors are explicit. |
| HIST-03 | Import and reimport inbox SMS. | Valid `Transferiste`/`Pagaste`/`Compraste`/`Factura Programada` expenses with resolved account are confirmed on first import; recognized income stays Pending; repeated import and live-plus-import share an alias when PDU metadata matches. |
| HIST-04 | Import after restore/new installation. | A different fingerprint key cannot silently confirm a duplicate; owner reviews candidates. |
| HIST-05 | Choose 1, 3 or 6 months and preview. | Cutoff never exceeds 6 months; count comes from the provider without reading bodies; older confirmed expenses enter Movements and reports but do not reduce a later current-balance snapshot. |
| HIST-06 | Force-stop the app, receive a bank SMS, reopen the app. | After a first explicit import, the silent catch-up (last scan or 3 days, whichever is earlier) records it once; reopening again adds nothing. |
| HIST-07 | Reimport an SMS stored earlier as metadata-only after a parser update. | Same raw_message is upgraded and one movement appears under current booking rules; an SMS with a movement or an owner decision stays a duplicate. |
| SMS-R1 | Bancolombia four supported outgoing SMS structures, account resolved. | Confirmed EXPENSE (live and imported), absent from Pendientes, with "Falta asignar categoría" note; assigning a category removes the generated note. Debit-card purchases require an explicit unique mapping. |
| SMS-R2 | Bancolombia SMS with `recibiste`, amount and `tu cuenta *1234`. | Pending INCOME with INCOME_REVIEW until single or bulk confirmation; sender name and key not stored. |
| SMS-R3 | Bancolombia international-transfer notice. | Pending "Ingreso sin monto"; completing it creates an income and closes the item. |
| BULK-01 | Long-press rows in Pendientes/Movimientos, assign a category. | Matching movements change; transfers and kind mismatches are reported as unchanged. |
| BULK-02 | Select several Pending incomes and confirm. | Eligible movements enter Movimientos together, ineligible rows remain Pending, and the reported count is exact. Repeating the action changes nothing. |
| HIST-08 | Show unrecognized bank SMS. | Up to 30 masked items (identifiers 5+ digits, links, emails hidden; security-code SMS skipped); nothing is stored or logged. |
| REP-01 | Reprocess corrected/ignored/deleted record. | User decisions survive. |
| REP-02 | Reprocess with parser upgrade. | Proposals/version audit retained; repeat is idempotent. |
| TRF-01 | Equal amount between two owned accounts. | Explicit manual counter-leg or proposed captured pair; confirmation excludes principal from summaries. |
| TRF-02 | Multiple candidates / missing leg / fee. | No unsafe auto-pair or direct confirmation of an unpaired transfer; fee stays separate. |
| LED-01 | Refund/rejection/card payment/cash withdrawal. | Defined accounting policy; no double counting. |
| LED-03 | Register a current balance, then import an older expense. | Onboarding requires an account and explicit balance; older expense enters Movements and its period report without reducing the current balance. Room v1-to-v4 and v3-to-v4 migrations preserve balance and explicit card aliases. |
| LED-02 | Summary overflow. | Controlled error; no wrapped or rounded total. |
| UI-01 | Manual entry/edit/search/Pending. | Full offline path is usable and preserves edits. |
| UI-02 | App lock and background timeout. | Data is hidden until supported authentication succeeds. |
| UI-03 | Loading, empty, error, redacted and permission-missing states (docs/11, docs/12). | Every screen shows the defined state; no fake zeros or invented content. |
| UI-04 | Accessibility: TalkBack, 200% font scale, color-independent meaning. | Amounts readable and announced with type; no clipping; sign/icon accompanies color. |
| UI-05 | Balance card and charts. | Active-account balances are checked before summing; the eye hides figures on Resumen; daily line and pie use confirmed gross expenses only, with explicit empty/overflow states and category labels. |
| UI-06 | Swipe on Pending and Movements. | Eligible right swipe confirms once; unresolved/duplicate/transfer candidates cannot auto-confirm; left swipe asks before ignoring captured evidence; selection mode disables swipes. |
| KEY-01 | Fingerprint key unavailable or invalidated (docs/13 FS-09). | New key epoch; old key never reused; fallback-identity events go to review. |
| BAK-01 | Crypto correct/wrong password/tamper/truncate. | Authenticated round trip or controlled failure. |
| BAK-02 | Restore complete logical backup. | All IDs, decisions, links and totals retained. |
| BAK-03 | Invalid JSON/schema/FKs/IDs/amounts. | Live ledger unchanged. |
| BAK-04 | Crash/disk-full/provider error during restore. | Safe rollback or documented atomic recovery. |
| BAK-05 | New-phone restore/history reimport. | Old key epoch is not misused; preview prevents silent duplication. |
| BAK-06 | Backup reminder on Resumen. | Shown when no backup is recorded or it is 30+ days old; hidden after a verified backup; opens Respaldo. |
| MIG-01 | Install update over previous signed version. | Migration preserves all data; no destructive fallback. |
| NOM-01 | Payroll due date, window and next alarm. | Day 30 or last day of February; notice ends after 10 days; next alarm is always in the future. |
| NOM-02 | Payroll notification on the phone. | One notification per month from 16:00, also after a reboot; no amount or account shown; permission denial leaves the Resumen notice. |
| NOM-03 | Answer the payroll notice. | Saving its income form or "Ya lo registré" closes it for that month only; no income is created automatically. |
| BILL-01 | Water on 5, Wi-Fi on 19, electricity on 25 at 10:00 Bogotá. | Future alarms roll across month/year boundaries, including leap years. Each service has independent notified and answered state. |
| BILL-02 | Miss a due date, revoke notifications or mark a bill paid. | Retry through three days after the date. No duplicate notice after delivery, no provider in notifications, no ledger writes. |
| BILL-03 | Update or reboot the phone. | Brand and package match, three service alarms and payroll are scheduled, with no new permissions. |
| CAL-01 | Switch between list and calendar, select dates, change month and return from detail. | Monday-first grid, correct day counts, separate service dates and original movements, including empty days. |
| CAL-02 | Check summary and accessibility. | Totals match Resumen, service reminders are hidden by the eye, large text and spoken labels remain usable. |
| NU-01 | Add, edit and remove individual CDT and pocket allocations. | Available is the existing account estimate minus both groups. No changes to account, movements or totals. Maturity never auto-releases funds. |
| NU-02 | Invalid fields, overflow, stale updates or insufficient balance. | Invalid edits fail, mismatches remain visible without guessing available funds. |
| NU-03 | Review liquidity goal and contributions. | Calendar months keep the start day, cutoff leaves seven days and no suggested term crosses it. Projected contributions are never booked. |
| MIG-04 | Open older Room databases through v8 and logical backups through v9. | Existing rows preserved, old versions have no allocations. New allocations restore only for an owned Nu account. |
| SEC-01 | Final release APK permission inspection. | No INTERNET or ACCESS_NETWORK_STATE; inspector errors fail. |
| SEC-02 | Merged exported-component review. | Only justified entries; system permissions configured. |
| SEC-03 | Cloud/D2D backup behavior. | Financial data excluded on tested platform; limitations documented. |
| SEC-04 | Release logs and worker/saved-state payloads. | No bodies, amounts, full identifiers or secret-bearing exceptions. |
| SEC-05 | CSV text starting = + - @ or control prefixes. | Text is neutralized; plaintext warning and destination review. |
| REL-01 | Release signing and identity. | Certificate/package/version checked; update installs without data loss. |
| REL-02 | Lost-phone recovery rehearsal. | Encrypted backup restores using owner-held credentials. |

## Data foundation v5 acceptance
All data in automated coverage is synthetic. JVM checks do not establish phone acceptance.

| ID | Test | Pass condition |
|---|---|---|
| MER-01 | Normalize merchant. | Trim/collapse/uppercase; remove digit runs >=4 before truncation; max 60; empty null; idempotent. |
| MER-05 | Named key-transfer SMS and absent destinations. | Two synthetic cases retain only first name and initials, never keys or numbers. No change to evidence, type, amount or timestamp. |
| MER-06 | Destinos and offline brand images. | Only confirmed SMS expenses for enrolled senders in the selected six-month period, ordered by group total. Ambiguous brands fall back to initials. |
| PER-01 | Guía de permisos. | Review receipt, history, alerts and listener independently. Return from OS settings to refresh. Denials leave manual entry available. Verify HyperOS autostart manually. |
| MER-02 | Pagaste/Compraste extraction. | Structured merchant returned; evidence body and help-phone masking unchanged; parser/sanitizer versions advanced. |
| MER-03 | Backfill known inbox events. | Six months/enrolled sources only; fills null only by existing alias; other fields/counts/totals unchanged; repeated run changes zero. |
| MER-04 | Backfill after edits/deletion/restore. | Non-null and explicit-null overrides survive; ignored/deleted decisions survive; missing aliases create nothing. |
| EXC-01 | Exclude confirmed expense/income/refund. | Summary/charts omit it; balance and exported rows remain unchanged. |
| EXC-02 | Detail/bulk/filter. | Toggle both ways; changed count exact; excluded filter works; state survives backup and reimport. |
| CAT-01 | Category styles/hierarchy. | Fixed palette and listed icons only; suggested styles never change stored keys; same-kind parent; no self/cycle/grandchild. |
| CAT-02 | Archive parent. | Explicitly archive children atomically or reassign first; no active child under archived parent. |
| CAT-03 | Chart drill-down. | Parent aggregates children; tap legend shows child allocations; back returns to parents; totals equal. |
| TAG-01 | Tag management. | Trimmed case-insensitive unique names; edits/archive preserve assignments; invalid/duplicate names rejected. |
| TAG-02 | Form/detail/bulk/filter. | Assignment/removal preserve other tags; tag filter selects linked movements; backup retains IDs and links. |
| SPL-01 | Split validation. | Exact positive Long sum; overflow/order/foreign-parent failure; zero/negative rejected. |
| SPL-02 | Transfer guard. | Transfers and transfer-group members reject splits; converting split parent to transfer fails without changing data. |
| SPL-03 | Accounting/export/restore. | Parent counted once in balance; reports use lines, parent category ignored; CSV one row/line with 1..N index, unsplit 0; backup retains all values. |
| SPL-04 | Edit parent. | Changing amount must retain valid sum or fail atomically; removing splits restores parent category reporting. |
| MIG-02 | Open exported v3/v4 with v5. | Every movement and category field preserved; balances unchanged; new fields default; explicit card aliases preserved. |

## Corpus plan
Target 30-50 reviewed anonymized real cases for the first bank before claiming useful
coverage. Include successes, failed attempts, refunds, repeated amounts, format
variants and unsupported/security content. This is a planning target, not evidence
that the current package covers those bank operations. Synthetic negative cases
must stay labeled synthetic.

## Device result template
Date / tester / phone / Android build / SDK target / install route / APK SHA-256 /
signing certificate / test IDs / observed result / known gaps / evidence location.
Use no full SMS bodies or secrets in the report.

## Release decision
Block real-data reliance until manual entry, one capture path, idempotency, user
correction preservation, migration and full restore pass. Budget/chart availability
does not compensate for a failed integrity or recovery gate.

## Automation v6 acceptance
| ID | Test | Pass condition |
|---|---|---|
| RUL-01 | Priority, ALL/ANY, disabled rules and original-value matching. | Stable priority/ID order; first match per field; no cascading; ALL/ANY correct. |
| RUL-02 | Null/false overrides, owner confirmations and ignored/deleted records. | No protected field/status changes; decisions retained. |
| RUL-03 | Allowed/forbidden actions and bounded literal conditions. | Only classification actions decode; no confirm/amount/date/type/account actions or regex. |
| RUL-04 | New capture with category or force Pending. | Rule trace saved; generated category reminder removed; force Pending survives reclassification/reimport. |
| RUL-05 | Retroactive preview and concurrent edits. | Exact affected list/count; one transaction; stale preview rejected; second identical apply changes nothing. |
| RUL-06 | Settings and movement shortcuts. | Create/edit/delete/toggle/reorder rules; detail and bulk-category shortcuts prefill merchant/category. |
| TRP-01 | Unique pair in either time order and at 30-minute boundary. | PROPOSED only, distinct owned accounts/equal amount; no auto-confirmation. |
| TRP-02 | Ambiguity in either direction, unequal amounts or outside window. | No proposal; ambiguity marked NEEDS_CLASSIFICATION. |
| TRP-03 | Reject, restart/search, backup/restore. | Same pair never returns; leg may match a different eligible movement; decisions retained. |
| TRP-04 | Confirm pair and repeat action. | Both legs converted/confirmed atomically; principal absent from reports/charts; repeat changes nothing. |
| TRP-05 | Edit/ignore/split/manual/grouped legs. | Search preserves user decisions and excludes ineligible candidates. |
| FIX-01 | Export unrecognized fixture privacy. | Reviewed masked body only; no original text, sender number or account digits; empty expected fields for manual completion. Unicode/supplementary digits, short suffixes, emails/links and edited text are covered; mandatory preview/review before SAF; failed writes/close never report success. |
| FIX-02 | Fixture coverage summary. | Per-template passed/total counts in ASCII, including failures without hiding failed tests. |
| MIG-03 | Open v4/v5 with v6 and restore old backups. | Every original field/balance retained, automation tables empty; v1-v5 readers and v6 rules/rejections round-trip. |

## Control and planning v7

Local gate results and outstanding phone checks are recorded in docs/15.

| ID | Scenario | Expected result |
|---|---|---|
| STM-01 | Open a synthetic UTF-8 statement with quoted fields. Select the date, description, amount and direction columns and explicit formats. | Separator is detected. Wrong formats, invalid dates, overflow and both debit and credit populated fail before preview. A valid mapping is reusable for the same account. |
| STM-02 | Reconcile same-day and adjacent-day amounts, duplicate amounts, mismatches and unmatched app rows. | One-to-one matches with same-day priority, separate amount differences, and view-only app-side flags within the reviewed period. Ambiguous rows show for review. |
| STM-03 | Compare, change the ledger, then confirm selected missing rows; retry the same file. | A changed comparison requires a fresh review. Only selected eligible rows become IMPORTED. The same SHA-256 is then refused for that account and is independent for another account. |
| STM-04 | Try the phone system picker, cancel or revoke provider access, and import a reviewed real CSV. | Cancellation or read failure writes nothing. Compare against the real statement for M1 and M4 and record any period or format differences. |
| BUD-01 | Set a parent and child budget with split, report-excluded, confirmed transfer, Pending, refund and prior-month rows. | Only current month confirmed reportable expense allocations count. Parent includes child allocations. |
| BUD-02 | Test 80%, 100% and the last Bogotá calendar day. | Warning and limit states have labels and semantic colors. The last day retains the full remaining allowance. Over-limit allowance is zero. |
| BUD-03 | Edit and deactivate a budget, restore v7 and upgrade v5/v6. | One record per category, saved limits restored, older ledgers survive migration, inactive budgets stay off Resumen. |
| REC-01 | Test ordinary and scheduled bills at count, interval and spread boundaries. | Three ordinary events or two scheduled bill events, median 26–35 days, amount spread at most 10%. |
| REC-02 | Dismiss a suggestion, rerun detection and restore from a v7 backup. | The dismissed series remains suppressed. |
| REC-03 | Activate a suggestion with a due date in the next 30 days; inspect Resumen after importing new data. | Only active series in the date window appear. Review and new projections leave balances and monthly totals untouched. |

## Email JSON import

| ID | Test | Pass condition |
|---|---|---|
| EML-01 | Import synthetic structured email records. | Exact COP amounts and Bogotá times, excluded/invalid counters, only approved metadata retained. |
| EML-02 | Preview with existing manual/captured entries, edit or retry, and restore. | Similar rows default to omission, no existing edit is overwritten, concurrent commits create one copy, repeated native IDs remain recognized after restore. |
| EML-03 | Choose an email file on device, confirm, then choose it again. | SAF import reports actual counts; a repeat offers no previously added movements. |

## UX audit 0.0.12

| ID | Scenario | Expected result |
|---|---|---|
| LED-08 | Pending income and expense in the same month. | Two separate amounts, never one sum. Totals unchanged. |
| UND-01 | Confirm, ignore or delete, then tap "Deshacer"; also restore from Ajustes, Ignorados. | The movement returns to its previous status, both transfer legs together. History keeps every decision. |
| UND-02 | Undo a confirmation after editing one of the rows. | The edited row stays as edited and the app reports it. |
| UND-03 | Ignore a message, import it again, then restore it. | Import never restores it; only the owner does. |
| UI-08 | Lock, rotate or press back with an unsaved form. | Locking and rotating keep the input in memory only. Leaving asks first. Process death drops it. |
| UI-09 | Search and filter movements, then change month with a selection. | Accents, case and separators do not matter. Actions apply only to visible rows. |
| UI-10 | Create a Nu account with balance 0. | Accepted. An empty or malformed balance is rejected. |
| UI-12 | Monthly spending below, at and above a limit. | The bar shows money spent against the next limit, or the highest once all are crossed. |
| UI-13 | Enlarged text, TalkBack and small width. | Checkbox rows read as one control, cards keep readable contrast, and the calendar shows seven days at 360 dp. |
| RUL-07 | Write a rule with an amount in pesos. | Stored in minor units and shown again in pesos. Invalid text cannot be saved. |

## Visual redesign 0.0.13

| ID | Scenario | Expected result |
|---|---|---|
| UI-14 | Light and dark palettes. | Text tokens reach 4.5:1 and borders 3:1 on their surfaces; transfer differs from primary. |
| CAL-03 | Days with several movements, only Pending, only a service or CDT, and both. | The tile follows the main-movement order, marks are correct, and the day total matches the month policy, including overflow. |
| PLN-01 | Services and active series, some paid, late or without amount, in the past, current, next and later months. | Only unpaid payments of the current and next month appear. A provider is counted once, missing amounts are reported, and confirmed totals do not change. |
| UI-17 | Open every screen in light and dark, at 360 dp and 200% text; swipe rows in Movimientos and Pendientes. | Related rows form one rounded card, no text is clipped, swipe actions stay inside the card and never show through a row at rest. |
| UI-16 | Change month forward, back, across years, quickly several times and with Hoy; repeat with Android animations off and with 200% text. | The earlier sheet turns around the rings, the final month and amounts are always correct, and nothing moves with animations off. |
| UI-15 | Floating bar at 360 dp, with gesture and three-button navigation, enlarged text and a Pending badge. | No name is clipped, the last row can scroll clear of the bar, and TalkBack reads each tab with its selected state. |
