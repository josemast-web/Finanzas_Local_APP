# Fin$Easy 0.0.17 (2026-12-30)

Visual redesign, stage 5: Resumen and the remaining screens use the calendar style (docs/11
section 9). All five stages have code. Room v8, backup v9 and the permission set are unchanged.

| Gate | Result |
|---|---|
| JVM tests | PASS. 132 parser and 144 app tests; palette tests now cover pending rows and icon tiles. |
| Format, detekt, Android Lint and build | PASS. Debug and probe build. Lint 0 errors, 27 warnings. |
| APK network gate | PASS. No network permissions in debug or probe. |
| Probe installed on the owner phone | PASS. 0.0.17-probe updated in place; the process started without a crash behind the lock screen. |
| Owner package updated | PASS. 0.0.11 to 0.0.17 in place (debug build, same signature and Room v8 schema). Original install date, permissions and notification access kept; launches without a crash. No backup had been recorded on the phone. |
| Visual review by the owner | PASS on the probe ("Se ve bien"), without a per-screen checklist. |
| Full UI-17 matrix: small width, 200% text and swipes on every screen | NOT RUN. |
| Animations, calendar, planned card, floating bar and TalkBack (UI-16, CAL-03, PLN-01, UI-13, UI-15) | NOT RUN. |

# Fin$Easy 0.0.16 (2026-12-30)

Visual redesign, stage 4: sheet turn and rolling amounts (docs/11 section 16). Stage 5
(Resumen and other screens) is not started. Room v8, backup v9 and the permission set are
unchanged.

| Gate | Result |
|---|---|
| JVM tests | PASS. 132 parser and 144 app tests, including which sheet turns. |
| Format, detekt, Android Lint and build | PASS. Debug and probe build. Lint 0 errors, 27 warnings. |
| APK network gate | PASS. No network permissions in debug or probe. |
| Probe installed on the owner phone | PASS. 0.0.16-probe updated in place, cold launch without a crash. The owner app stays at 0.0.11, untouched. |
| Animations on a device, including turn direction, smoothness and animations off (UI-16) | NOT RUN. |
| Calendar and planned card on a device, small width, TalkBack, 200% text (CAL-03, PLN-01, UI-13, UI-15) | NOT RUN. |

# Fin$Easy 0.0.15 (2026-12-30)

Visual redesign, stage 3: planned payments (docs/02, docs/11 section 16). Stages 4
(animations) and 5 (Resumen and other screens) are not started. Room v8, backup v9 and
the permission set are unchanged.

| Gate | Result |
|---|---|
| JVM tests | PASS. 132 parser and 142 app tests, including the planned-payment rules. |
| Format, detekt, Android Lint and build | PASS. Debug and probe build. Lint 0 errors, 27 warnings. |
| APK network gate | PASS. No network permissions in debug or probe. |
| Probe installed on the owner phone | PASS. 0.0.15-probe updated in place, cold launch without a crash. The owner app stays at 0.0.11, untouched. |
| Calendar and planned card on a device, small width, TalkBack, 200% text (CAL-03, PLN-01, UI-13, UI-15) | NOT RUN. |

# Fin$Easy 0.0.14 (2026-12-30)

Visual redesign, stage 2: calendar and category icons (docs/11 section 16). Room v8,
backup v9 and the permission set are unchanged.

| Gate | Result |
|---|---|
| JVM tests | PASS. 132 parser and 137 app tests, including the main movement and total of a day. |
| Format, detekt, Android Lint and build | PASS. Debug and probe build. Lint 0 errors, 27 warnings. |
| APK network gate | PASS. No network permissions in debug or probe. |
| Probe installed on the owner phone | PASS. 0.0.14-probe updated in place, cold launch without a crash. The owner app stays at 0.0.11, untouched. |
| Calendar on a device, small width, TalkBack, 200% text (CAL-03, UI-13, UI-15) | NOT RUN. |

# Fin$Easy 0.0.13 (2026-12-30)

Visual redesign, stage 1 (docs/11 sections 3, 6 and 10). Room v8, backup v9 and the
permission set are unchanged.

| Gate | Result |
|---|---|
| JVM tests | PASS. 132 parser and 133 app tests, including palette contrast (UI-14). |
| Format, detekt, Android Lint and build | PASS. Debug and probe build. Lint 0 errors, 27 warnings. |
| APK network gate | PASS. No network permissions in debug or probe. |
| Probe installed on the owner phone | PASS. `app.finanzas.probe` 0.0.13-probe updated in place, cold launch without a crash. The owner app stays at 0.0.11, untouched. |
| Visual review on the phone, small width, TalkBack, 200% text (UI-13, UI-15) | NOT RUN. |

# Fin$Easy 0.0.12 (2026-12-30)

UX audit changes (CHANGELOG). Room v8, backup v9 and the permission set are unchanged.

| Gate | Result |
|---|---|
| JVM tests | PASS. 132 parser and 131 app tests. |
| Format, detekt, Android Lint and build | PASS. Debug and probe build. Lint 0 errors, 27 warnings. |
| APK checks | PASS. No network permissions in debug or probe. |
| Database instrumentation, including UND-01..03 | PASS. All 32 tests, in the isolated probe package on the owner phone. |
| Notification probe tests | NOT VALID. Three verify steps failed because their prerequisite was missing: probe notification access and synthetic notifications between steps. |
| Probe installed on the owner phone | PASS. Separate package `app.finanzas.probe` 0.0.12-probe; the owner app stays at 0.0.11 with its dates unchanged. First launch NOT RUN. |
| Rendering, keyboard, TalkBack, 200% text, lock and rotation (UI-08, UI-13) | NOT RUN. |

# Fin$Easy 0.0.11 (2026-12-30)

Includes the 0.0.10 changes. Room v8, backup v9 and the permission set are unchanged.

| Gate | Result |
|---|---|
| JVM and static checks | PASS. 131 parser and 119 app tests. ktlint and detekt passed. Android Lint reported 0 errors and 17 warnings. |
| APK and isolated device tests | PASS. Same package signature. Debug and probe have no network permissions. All 29 database tests passed, including SMS destination filtering by period and source. |
| Installation and on-device verification | PASS. Owner package updated in place, launches, retains original installation date, all four scheduled alarms and HyperOS autostart. Test packages removed. |
| Destination refresh and notifications | PASS. Matched the Destinos query to linked confirmed expenses, verified a second backfill changed zero rows, accounts and non-merchant fields unchanged. All 15 local brand images loaded. Spending channel has a sound and initial baseline issued no notification. |
| Manual checks | NOT RUN. Actual playback on future crossings, live reminder delivery, post-reboot behavior, theme switching, manual permission denial, accessibility and interactive editing on owner device. |

# Fin$Easy 0.0.9 (2026-12-30)

Room v8 adds Nu positions and a savings goal. Logical backup v9 preserves them.
The owner build retains the package, permissions and signature from 0.0.8.

| Gate | Result |
|---|---|
| JVM tests | PASS. 129 parser and 115 app tests. |
| Format, detekt, Android Lint and build | PASS. Lint reported 0 errors, 17 warnings and one hint. |
| APK checks | PASS. 13 verifier tests. No network permissions in debug or probe. Only MainActivity and the permission-protected SMS receiver are exported in debug. |
| Database instrumentation in the isolated probe package | PASS. All 29 tests passed after correcting a stale test expectation for the existing Bancolombia parser v7. Includes migrations through Room v8 and Nu restore with an unchanged ledger. |
| Owner update and alarm registration | PASS. Installed APK matches the verified build. Original installation date, SMS and notification grants retained. HyperOS autostart enabled. Four inexact alarms registered at the intended Bogotá times. |
| Real notification delivery, reboot, interactive controls, accessibility and file-picker restore | NOT RUN on the owner phone. |

# Payroll reminder 0.0.8 (2026-12-25)

Monthly payroll notification and Resumen notice (docs/12 F19, FS-30). Two permissions and one
non-exported receiver added. No schema, backup or dependency change.

| Gate | Result |
|---|---|
| `:parser:test :app:testProbeUnitTest` | PASS, 129 parser and 104 app tests (NOM-01). |
| `ktlintCheck detekt :app:lintDebug :app:assembleDebug` | PASS. Lint 0 errors, 31 warnings. |
| `tools/verify_apk.py` | PASS. No INTERNET or ACCESS_NETWORK_STATE. |
| Exported components in the debug APK | PASS: only MainActivity and the protected SmsReceiver. |
| 0.0.8 install on owner phone (`adb install -r`, wireless debugging) | PASS; first-install date and SMS permissions retained, app opens, no crash logged, autostart verified. |
| Notification permission and alarm on owner phone | PASS: granted by the owner; alarm set for 2026-12-30 09:00 with a one-hour system window. |
| Notification display, Resumen notice and its buttons on phone (NOM-02/03) | NOT RUN; first real date is 2026-12-30. |

# Capture recovery 0.0.7 (2026-12-21)

Opening the app reconnects a stalled listener; the unenrolled-notification counter is
batched; install scripts restore HyperOS autostart. No schema, backup or permission change.

| Gate | Result |
|---|---|
| `:parser:test :app:testProbeUnitTest` | PASS, 129 parser and 98 app tests. |
| `ktlintCheck detekt :app:lintDebug :app:assembleDebug` | PASS. Lint 0 errors, 31 warnings. |
| `tools/verify_apk.py` | PASS. No INTERNET or ACCESS_NETWORK_STATE. |
| `tools/restore_autostart.bat` on owner phone | PASS, `MIUIOP(10008): allow` verified. |
| Listener on owner phone (0.0.6, autostart allowed) | PASS, bound again after process restart. |
| 0.0.7 install on owner phone | PASS; data, SMS permissions and listener binding retained, no crash. |
| In-app reconnection of a stalled listener on phone | NOT RUN (the listener was already bound). |
| `tools/build_and_install.bat` end to end | PASS after a fix: HyperOS resets autostart shortly after install, so the script waits, verifies and retries (2 attempts). |
| `tools/verify_and_install.bat` end to end | NOT RUN. |

# Capture and backup alerts 0.0.6 (2026-12-21)

Resumen warns about a disconnected notification listener and a missing or 30-day-old
backup (docs/12 F08, FS-25, FS-29). No schema, backup format, permission or dependency change.

| Gate | Result |
|---|---|
| `:parser:test :app:testProbeUnitTest` | PASS, 129 parser and 96 app tests. |
| `ktlintCheck detekt :app:lintDebug` | PASS. Lint 0 errors, 31 warnings (none in the changed banner files). |
| `:app:assembleDebug` and `tools/verify_apk.py` | PASS. No INTERNET or ACCESS_NETWORK_STATE. |
| Install on owner phone (`adb install -r`, same signature) | PASS, 0.0.6 launches; no crash; private database and SMS permissions retained. Autostart still `ignore`, listener not bound. |
| Banner display on phone, TalkBack, 200% font | NOT RUN. |
| Room device suite | NOT RUN (no DB change). |

Owner-phone finding on 0.0.5: `MIUIOP(10008): ignore` blocked autostart, no process ran
after a reboot, and the listener had last connected on 2026-11-22 (CAP-03 gap confirmed).

# Notification coverage and simpler UI 0.0.4 (2026-12-09)

Bancolombia parser v7 / sanitizer v3 and Nu/Nequi parser v2. No schema, backup format,
permission, dependency or exported-component change. Hidden screens keep their code and data.

| Gate | Result |
|---|---|
| `:parser:test :app:testProbeUnitTest` | PASS, 129 parser and 89 app tests (27 new synthetic fixtures). |
| `ktlintCheck detekt :app:lintDebug` | PASS. Lint 0 errors, 28 warnings (none from this change). |
| `:app:assembleDebug` and `tools/verify_apk.py` | PASS. No INTERNET or ACCESS_NETWORK_STATE. |
| Owner SMS dry run (local, transient, not stored) | 1,356 of 1,535 Bancolombia SMS parse; 48 notices discarded; 112 promotions/withdrawals stay metadata-only; 19 international notices lack an amount. |
| Install on owner phone (`adb install -r`, same signature) | PASS, 0.0.4 launches; no crash in logcat. |
| Room device suite | NOT RUN (no DB change). |
| Real Nu/Nequi notification samples | NOT AVAILABLE: generic coverage is synthetic. |

Owner action: re-run SMS history import in Captura so earlier metadata-only messages are
upgraded under the new templates.

# Control and planning v7 (2026-11-17)

The v5 and v6 foundations are merged in PRs #1 and #2. Room and logical backup
schema are v7 (encrypted envelope v1). The v5 migration goes through v6; older
logical backups v1–v6 keep existing defaults and start with empty planning tables.

Generic CSV reconciliation, current-month category budgets and recurring payment
review are available under Ajustes. Resumen shows budget progress and active
upcoming payments. The generic fixture is synthetic. Bancolombia preset support
awaits a reviewed owner sample, and M1/M4 still need a real-statement comparison.

## Local validation

| Gate | Result |
|---|---|
| `:parser:test :app:testProbeUnitTest` | PASS, 100 parser and 86 app tests. |
| `:app:ktlintCheck :app:detekt :app:lintDebug` | PASS. Android Lint reported 12 existing warnings and zero errors. |
| `:app:assembleDebug` | PASS. Probe and probe Android-test APKs also built. |
| `python tools/verify_apk.py` on the debug APK | PASS. No INTERNET or ACCESS_NETWORK_STATE. |
| Room suite on isolated API 37 emulator | PASS, all 26 database tests, including v5/v6 upgrades, stale and duplicate import checks, and planning restore. |

Debug APK SHA-256: `c00aa089410b59cc94cb9c6cc4e0af7046c8b44204f26acc1abc2784a427dfca`.

## Owner-phone checks

- STM-04 with the actual CSV provider, including cancellation, provider failure
  and a reconciliation measuring M1/M4.
- STM-01–03, BUD-02–03 and REC-03 touch and accessibility acceptance at 200%
  font scale and with TalkBack.
- Same-signature update on the owner's existing database and encrypted SAF
  export/restore with existing v5/v6 and new v7 backups.

# Automation v6 (2026-11-16)

Prompt 1 is merged: PR #1, main commit `c43d21c`, contains the v5 data foundation.
Branch `feature/automation-v6` adds user rules, captured transfer proposals and
reviewed sanitized fixture export.
Room/logical backup are v6; the Bancolombia parser remains v6 and its evidence
sanitizer remains v2. No dependencies, runtime permissions, exported components,
network libraries or runtime AI were added.

FIX-01 is implemented following the owner-authorized D30 clarification. Local
validation is recorded below; phone acceptance remains open.

## Validation of automation and fixture export

| Gate | Actual result |
|---|---|
| :parser:test / :app:testProbeUnitTest | PASS: 100 parser + 75 app JVM tests; zero failures/errors/skips. |
| :app:ktlintCheck / :app:detekt / :app:lintDebug | PASS; Lint has 0 errors and 16 existing non-fatal warnings. |
| :parser:ktlintCheck / :parser:detekt | PASS. |
| :app:assembleDebug | PASS. |
| :app:assembleProbe / :app:assembleProbeAndroidTest | PASS for rules/proposals at e0418a8; NOT RUN again for the fixture-only follow-up. |
| tools/verify_apk.py on the final debug APK | PASS: no INTERNET or ACCESS_NETWORK_STATE. |
| Exported-component inspection | PASS: only launcher and BROADCAST_SMS-protected receiver. |
| Emulator database suite | PASS: 23 tests at e0418a8 on emulator-5554 (API 37), isolated app.finanzas.probe only; NOT RUN again for the fixture-only follow-up (no DB changes). |
| Inspector unit tests | PASS: 13 tests. |
| FIX-01 export/digit-leak test | PASS: 8 new JVM cases cover masking, JSON shape/escaping, safe stream contents and open/write/close failures. |
| Owner-phone validation | NOT RUN for v6. |

JVM cases cover rule priority, ALL/ANY, inclusive composite ranges inside ANY,
original-value matching, null/false overrides, disabled rules, forbidden actions,
unique/ambiguous/rejected transfer pairs, the 30-minute boundary, v1-v5 backup
readers, v6 rules/rejection round-trip and proposed-leg swipe protection.
The emulator covers live pipeline rule application, category reminder removal,
force Pending surviving the old reclassifier and reimport, stale retroactive preview
rejection, owner overrides/confirmations, proposal rejection surviving restore and
a different-pair confirmation. Migration tests open v1/v3/v4/v5 with v6, compare
original movement/category/account columns and preserve calculated balances/card aliases.

FixtureTest now prints ASCII passed/total counts for every supported template,
including 0/0 gaps. This summarizes only fixtures/bancolombia.json; separate parser
tests are not counted as fixture cases. Only synthetic content was used; no owner SMS was collected or exported.
Builds used the existing Windows JDK/SDK temporary checkout described below. The v6
schema is JSON-equivalent to the Room export with compact field entries under 900 lines.
Final debug APK SHA-256: 25ecbcd33c7192c7f4498168df0be8a43192a00f95e2f51ba0b8a61ef9763898.

## FIX-01 resolution (D30)
The owner authorized a fixture-only mask on 2026-11-16. Unsupported SMS still produce
MetadataOnly during ingestion; the new MessageMasker.maskForFixture method produces
an export-only FixtureBody. All Unicode decimal digits, emails and links are masked,
including short account suffixes and supplementary Unicode digits. Names/references
need manual removal in the editable preview. Edits reset review; SAF requires an
explicit checkbox and exports the exact reviewed draft JSON with empty expectations.
No sender/timestamp metadata or original body crosses the export boundary. Approval
and content are memory-only; lost approval prevents writing after recreation.

New JVM tests also verify that financial sanitization remains unchanged, reject
security-code/oversized/blank inputs and require a successful stream close before
reporting save success. Phone preview, provider, rotation and touch checks remain
NOT RUN; this is distinct from the tested pure mask/JSON/I/O logic.

## Owner-phone checks still required

- RUL-04/06: real live/inbox capture with category/force-Pending rules, generated
  reminder removal, Settings create/edit/delete/toggle/reorder, detail/bulk shortcuts.
- RUL-02/05: explicit null/false overrides, user-confirmed status and stale previews
  during real editing; repeat import and restart must preserve owner choices.
- TRP-01..05: real owned-account pairs and ambiguity, confirm/reject/search, rejection
  across restart/restore, fee separation and unchanged account balance estimates;
  confirmed principal must disappear from income/expense totals and charts.
- BAK-02/04/05, MIG-03: SAF encrypted v6 export/restore and retained v5 backup,
  same-signature update over existing v5 data, interruption/provider failure and recovery.
- UI-04: TalkBack, 200% font and all new touch flows. FIX-01 preview editing/review, SAF export,
  cancellation, provider errors and activity recreation still require phone checks.

The owner app and phone data were not modified. Historical results below describe
prior revisions and do not establish v6 phone acceptance.

# Data foundation v5 (2026-11-13)

Room schema and logical backup schema are v5. Bancolombia parser is v6 and the SMS
sanitizer is v2. Merchants, report exclusion, category styles/parents, tags, split
allocations and expanded R7 CSV are implemented. Original SMS bodies remain transient;
no new dependencies, runtime permissions, exported components or runtime AI were added.

Validation completed with the installed Windows JDK/SDK and pinned Gradle wrapper:

| Gate | Actual result |
|---|---|
| :parser:test / :app:testProbeUnitTest | PASS: 96 parser + 59 app tests, zero failures. |
| :app:ktlintCheck / :app:detekt / :app:lintDebug | PASS; Lint has 0 errors and 16 non-fatal SDK/dependency, plural and unused-resource warnings. |
| :parser:ktlintCheck / :parser:detekt | PASS. |
| :app:assembleDebug | PASS; probe and probe Android-test APKs also built. |
| tools/verify_apk.py on the debug APK | PASS: no INTERNET or ACCESS_NETWORK_STATE. |
| Final APK exported components | PASS: only MainActivity and the BROADCAST_SMS-protected SmsReceiver. |
| Emulator database suite | PASS: 19 tests on emulator-5554 (API 37), isolated app.finanzas.probe only. |
| Inspector tests | PASS: 13 tests. |

The Room suite includes v1->v5 and v3 card-alias preservation plus explicit v3->v5
and v4->v5 tests comparing every original movement/category/account column and the
calculated balance. Four new Room classification tests cover null-only backfill,
existing fingerprint identity with an unchanged snapshot, explicit-null merchant
overrides, tag uniqueness/links, exclusions, split guards, restore and parent archival.
New JVM cases cover MER-01/02, EXC-01, CAT-01, TAG-01, SPL-01/02/03/04 and v1-v4
backup defaults plus v5 round-trip/validation/CSV. UI/inbox acceptance is separate.

A temporary Windows checkout was used because Windows Gradle's file hashing failed
on the WSL UNC path. Source, exported schemas, reports and APKs were copied back.
The v5 schema uses compact field entries (673 lines) and is JSON-identical to the
Room export; all changed files remain below 900 lines. Full gate commands and APK
SHA-256 are in docs/10_VALIDATION_REPORT.md.

Owner-phone checks still required: MER-03/04 actual inbox identity and permission/error
paths; EXC-02, CAT-02/03, TAG-02 and SPL-03/04 touch flows; TalkBack/200% font;
SAF encrypted export/restore with v5 and a retained v4 backup; same-signature update
on existing data; post-restore reimport review. No owner app or data was modified.

The historical status below documents earlier revisions; its v4 references describe
those versions and are superseded by the v5 entry above.

# Implementation status after the first owner-phone trial
2026-11-10 SMS update: `Pagaste`, `Compraste` with debit card,
`Transferiste` and `Factura Programada` have strict outgoing templates with
observed support footers. Room schema v4 stores multiple debit-card endings per
account and migrates the former single ending; logical backup schema v4 carries
the mapping. On the owner phone, saving the second enrolled card moved 22
untouched captured purchases to confirmed expenses with category reminders.
The isolated phone suite passed 11 database and two migration tests; the final
debug APK was installed without clearing owner data or permissions (docs/10).

2026-11-10 visual update: Resumen now has an estimated balance card with a local
figure-visibility switch, monthly flow pills, a confirmed-expense daily line and
category pie. Movement rows use semantic color and review swipes; only eligible
Pending rows can confirm with a gesture, and ignoring asks for confirmation.
The chart calculation and gesture eligibility have JVM tests. Device touch and
large-font visual acceptance remain open until the current APK trial is recorded
in docs/10.

2026-11-09 current-balance update: Room schema v2 adds an exact balance-snapshot
time, and logical backup schema v2 reads v1 backups. First launch requires an
account with explicit current balance before entering Resumen. Historical SMS
expenses before the snapshot remain confirmed in Movimientos and historical
reports but do not change the current balance. First launch enrolls two previously
observed SMS sender codes plus installed bank notification packages. Nequi/Nu
screenshot structures have parser coverage; no actual Bancolombia notification
sample or real-bank callback has been verified.

Revision 1.8 addition (2026-11-09): valid enrolled `Transferiste` and `Pagaste`
SMS with a resolved account and no possible duplicate become confirmed expenses on
first import, with a generated category reminder. Recognized `recibiste` SMS with
amount stays Pending as income; the amount-free international notice stays Pending
for manual completion as income. Bulk confirmation is one Room transaction and
bulk category assignment removes the generated reminder. Parser/unit/static/build
gates and seven in-memory Room tests on an API 37 emulator and the owner phone
passed (docs/10). The first owner-phone probe install was canceled by Android;
the requested retry succeeded. The updated main debug APK installed over the app
and launched without clearing data. Real inbox and touch UI validation remain open.
At that revision, Room schema and backup JSON were v1.

Revision 1.5 | 2026-11-09 | A partial Android 16 phone trial and four in-memory
Room tests now pass. Capture, SAF restore and release exit gates remain OPEN.

2026-11-09 addition: common notification text fields, separate SMS permissions,
Xiaomi autostart/battery links and a reviewed SMS-inbox import are implemented.
An isolated probe app passed a synthetic shell-notification callback and update
test on the owner phone (docs/10). Real bank delivery, inbox-provider import and
HyperOS reboot recovery are still open. Room schema remains v1; the new
IMPORTED/IMPORTED_REVIEW enum values use existing text columns.

1.6 addition (2026-11-09): SMS history import reads at most 6 months back; the
per-account opening date formerly excluded older SMS; schema v2 now books those
as history without reducing a later balance snapshot. Nequi/Nu movements resolve to the single owned account of that bank.
Nequi/Nu/payment sanitizers tolerate CRLF, repeated spaces, a missing title line,
any Nu destination bank, merchant symbols and an optional SMS footer. History
errors show guidance instead of raw codes. reference/ and check_reference.py
were removed. Inbox catch-up, evidence upgrade, provider-side count/filter, period
chips and the unrecognized-SMS review list were added (CHANGELOG 1.6, HIST-05..08).
Gradle, Lint and device gates for 1.6 were NOT run yet.

The screenshot-derived Bancolombia `Pagaste` SMS format has a narrow sanitizer
and parser. It removes the merchant and support phone, preserves bank-text seconds
and follows the confirmed expense rule above. The existing
`Transferiste` format was checked against the second supplied screenshot using
synthetic identifiers. Real SMS delivery remains unverified.

2026-11-09 owner-phone repair: configuring the owner-provided account suffix
and moving the zero-balance opening date before the six-month inbox window let
reclassification move 73 prior Pending expenses into Movements (74 imported
expenses confirmed in total). Nine parsed incomes remain Pending. Bulk
confirmation now resolves a newly configured owned account from sanitized bank
evidence, and untouched auto-confirmed expenses receive the category reminder.
Three installed bank apps were enrolled as notification sources; listener access
and Xiaomi autostart were enabled. Synthetic probe notifications passed, while
real bank delivery and reboot recovery remain open (docs/10).

## Gate order deviation (explicit)
docs/06 says to finish each exit gate before the next phase. The Phase 0 gate needs the
actual phone, so Phases 1-4 were built and verified locally (JVM tests, lint, build, APK
gate) ahead of it. A manual-transfer emulator smoke trial passed on 2026-11-04.
On 2026-11-09, manual entry, totals and an in-memory Room suite passed on the
owner's phone (docs/10). Do not rely on real financial data
until the device trial (docs/14) and the restore rehearsal (BAK-02, REL-02) pass.

## What exists now
| Phase | Delivered in code | Verified locally | Still open (needs phone or later work) |
|---|---|---|---|
| 1 Parser | reference/core moved into `:parser` (parser + `app.finanzas.security` EventIdentity/BackupCrypto); `ManualAmount` strict input; fixtures loaded from `fixtures/` as test resources | All reference cases ported to JUnit 5 (data-driven fixtures, amounts, sanitizer, dates, registry, HMAC identity, backup crypto); detekt baseline for imported reference style only | 30-50 reviewed real messages (Phase 1 step 4); new templates only from reviewed examples |
| 2 Persistence | Room schema v4 with v1→v4 and v3→v4 migrations and exported schemas; account balance-snapshot timestamp and multiple debit-card mappings; pipeline, overrides, decisions and tombstones; F04 accounts, F05 manual entry incl. own-transfer pairs | Domain logic tests; Room migrations and historical expense/balance tests on Android 16 | Cross-channel reconciliation, REP-01/02 and KEY-01 remain |
| 3 UI and lock | Bottom navigation (Resumen, Movimientos, Pendientes, Ajustes); list/search/detail/edit; F06 review (confirm, edit and confirm, ignore, metadata-only items); F08 summary with Pending separate; F12 diagnostics with copyable codes; F13 lock (biometric or device credential, 5-minute background relock, D17 warning); FLAG_SECURE; es-CO money; TalkBack amount text | Compile, Lint, ktlint, detekt; route/lock tests; synthetic account, manual entry, transfer and totals smoke on owner phone | Rest of UI-01..04 on the phone (edit, search, delete, TalkBack, 200% font, states, timeout); biometric fallback across Android versions |
| 4 Backup | Logical JSON schemaVersion 4, v1–v3 readers; encrypted export via SAF; validated restore and CSV export | Codec/crypto/validation JVM tests, prior-version decoder tests, in-memory Room rollback and valid replace on owner phone | SAF export/restore and provider/interruption tests (BAK-02/04/05); restore-write concurrency test; signed update not tested |
| 5 Reconciliation | Possible-duplicate flag and NEEDS_CLASSIFICATION for captured transfers; manual transfer pairs; captured unpaired transfer can be classified as expense/income or paired with an explicitly selected owned account using a manual counter-leg; direct unpaired confirmation blocked | Transfer-pair planning JVM tests; emulator edit-to-transfer smoke; owner-phone manual pair UI and in-memory Room guard (docs/10) | Pair proposals between two captured legs (F07), captured counter-leg device test, fees/refunds linking, category rules |
| 6 Release | Signing not configured | Unsigned `assembleRelease` and `lintRelease` pass; unsigned APK passes the no-network and exported-component checks | Owner-controlled signing key, signed release APK, update and recovery tests |

## Design decisions taken in this revision (please confirm or change)
| ID | Decision | Reason |
|---|---|---|
| R1 | Manual dependency container instead of Hilt | Small graph; avoids annotation processing risk on AGP 9 built-in Kotlin. Hilt can be added later without schema impact. |
| R2 | No WorkManager yet | Ingestion completes inside the receiver's goAsync window; no background promise is made. The payroll reminder uses one inexact AlarmManager alarm. |
| R3 | Unknown senders: stored only when the text matches a known bank template; otherwise counted only | Avoids keeping metadata about every personal SMS. Notifications from unenrolled apps are never processed. |
| R4 | Supported Bancolombia `Transferiste` SMS are expenses when the account resolves; other transfer proposals remain Pending | This is the owner's rule for the validated SMS structure; unresolved or similar movements still need review. |
| R5 | Enrollment stores bank template and explicit amount format (1.234,56 or 1,234.56) | Template format must be explicit (CLAUDE.md); missing format sends messages to Pendientes. |
| R6 | Backups exclude source enrollment | docs/04: restored enrollment must be reviewed on the new device. |
| R7 | CSV: UTF-8 with BOM, ";" separator, CRLF, decimal comma, amount without sign plus a type column | Opens correctly in Spanish-locale spreadsheets; sign is carried by the type. |
| R8 | detekt thresholds relaxed for Compose functions, DAOs and mappers; mapped exceptions listed as non-swallowed | Exceptions are mapped to approved codes and never logged (CLAUDE.md error handling). |

## Tools added
`tools/run_tasks.bat` runs the Gradle task lines in `tools/tasks.txt` (log: `tools/tasks_log.txt`).
`tools/run_phase0_setup.bat` runs the full local gate (tests, ktlint, detekt, Lint, build, APK gate).
`tools/run_device_tests.ps1` builds an isolated probe package, runs four in-memory
Room tests plus notification extraction and actual shell-post tests, using
non-streaming ADB installs. It clears and removes only the probe app, never the owner app.

The phone trial is in docs/14 and current local results are in docs/10.
R1 (manual DI) and R2 (no WorkManager) remain deviations from the
dependency preference in CLAUDE.md and await an explicit architecture decision.

## Email JSON import (0.0.3)

- EML-01 passed in the JVM suite and on the owner phone with the requested file.
  The preview counted 97 eligible records and 3 excluded notices.
- EML-03 passed on the owner phone. SAF import added 47 confirmed movements and
  11 Pending movements. It omitted 39 possible cross-source duplicates. The
  same file subsequently offered zero new movements and recognized all 58 IDs.
- MIG-01 passed on the owner phone. A same-signer ADB replacement migrated Room
  v4 to v7. Comparison of the pre-existing ledger, account, category, evidence
  and decision data verified preservation. SQLite quick check passed.
- Local gates passed with 189 JVM tests, ktlint, detekt, Lint and assembleDebug.
  The signed debug APK passed the network-permission gate.
- Fragment 1.9.1 resolves the Activity Result request-code incompatibility
  observed in the phone trial. The following install was authenticated and the
  system file picker was exercised twice.
- EML-02 passed for same-file identification on the owner phone. The synthetic
  backup codec round trip preserved the email alias and passed validation. The
  end-to-end restore test remained unverified because the emulator stopped the
  instrumented process on both final attempts.
