# 0.0.17 - Nuevo estilo visual, etapa 5 (2026-12-30)

- Resumen uses the calendar tiles, month selector and rolling month amounts.
- Movimientos, Destinos, Pendientes and Ignorados group rows in rounded cards.
- Ajustes, accounts, categories, budgets and services show an icon tile per row.
- Detail, forms, backup, rules, statements, sources and diagnostics use section cards.
- Pending rows are opaque, so the swipe action no longer shows through them.
- No changes to data, permissions, backups or totals.

# 0.0.16 - Nuevo estilo visual, etapa 4 (2026-12-30)

- Changing month in Calendario turns the sheet around its rings, forward or back.
- Income, expense and "Por pagar" amounts roll to their new value.
- Both respect Android's "remove animations" setting, and TalkBack reads the final amount.
- No changes to data, permissions, backups or totals.

# 0.0.15 - Nuevo estilo visual, etapa 3 (2026-12-30)

- Calendario shows "Por pagar (estimado)" for the current and next month: unpaid services
  plus active recurring payments, with a list of what it adds. It never changes totals.
- Expected recurring payments appear on their day, and days without movements are faded.
- Tigo, Air-e and Triple A count once when they are both a service and a recurring payment.
- Nothing new is stored. Room v8, backup v9 and permissions are unchanged.

# 0.0.14 - Nuevo estilo visual, etapa 2 (2026-12-30)

- Calendario is a ring-bound sheet with a brand mark or category icon per day, a movement
  count, a mark for unconfirmed movements and a dot for services and CDT dates.
- The selected day shows its confirmed total and its movements in one card.
- Twelve new category icons. Built-in categories with the default style show a suggested
  icon and color; stored data does not change. "Compras" is now "Automático" in the picker.
- Room v8 and backup v9 are unchanged, but versions before 0.0.14 reject a backup that
  uses one of the new icons.

# 0.0.13 - Nuevo estilo visual, etapa 1 (2026-12-30)

- Green palette for light and dark, rounder cards and a top bar that blends with the
  background. Transfers keep blue through their own token; the daily chart line is blue.
- Floating bottom bar with the add button beside it, and a rounded Lista, Calendario and
  Destinos switch. Destinations and their order are unchanged.
- A unit test checks text and border contrast in both palettes. No changes to data,
  permissions, backups or totals.

# 0.0.12 - Auditoría de experiencia (2026-12-30)

- "Deshacer" after confirming, ignoring or deleting, plus Ajustes, Ignorados to restore.
  Decisions stay append-only. Room v8 and backup v9 are unchanged.
- Zero is accepted as an account balance. Locking no longer loses screen state or an
  unsaved form; leaving a changed form asks first. Drafts stay in process memory.
- Movimientos: day headings, category on each row, accent-insensitive and amount search,
  filters by account, type, status and tag, all-months search. Selection covers visible rows.
- Resumen: "Hoy" and "Por mes" sections, a spending bar based on money, separate pending
  in/out amounts, consistent net expense wording and one category list.
- Restores UI hidden in 0.0.4: report exclusion, tags, splits, statement reconciliation
  and budgets/recurring payments on Resumen, as docs 11 and 12 already described.
- Rule amounts are typed in pesos. Rules saved before keep their stored value.
- Accessible container colors, single-control checkbox rows, plainer Spanish texts and
  grouped Ajustes. Battery and autostart help lives only in the permission guide.

# 0.0.11 - Personalización y avisos de gasto (2026-12-30)

- Three editable spending thresholds with a dedicated sound channel, a silent
  initial baseline, and one warning per crossed level per monthly cycle.
- Personalización adds system/light/dark themes, initial visibility and
  movement view, preferred SMS import window and investment planning margin.
- Edit each service and payroll day, time, optional expected amount and enabled
  state. Multiple services can share a date. No new Android permissions.
- Includes the 0.0.10 changes below in a single upgrade from 0.0.9.

# 0.0.10 - Destinos y permisos (2026-12-30)

- Destinos groups confirmed SMS expenses from the last six months by display
  text. Local brand marks and fallback initials accompany the original labels.
- Bancolombia v8 preserves just the first name and remaining initials for two
  explicit key-transfer templates. Existing merchant overrides remain protected.
- Ajustes now opens a permission guide with individual requests, Android
  settings links and a HyperOS checklist. No new permissions or schema changes.

# 0.0.9 - Fin$Easy (2026-12-30)

- New launcher, lock and home branding with the existing package identity.
- Movimientos offers a daily calendar with service and CDT dates. List search
  and bulk actions remain available.
- Monthly local reminders for water, Wi-Fi and electricity at 10:00 Bogotá.
  Payroll moves to 16:00. No additional permissions.
- Nu account breakdown for CDT and Cajitas, plus liquidity planning with
  hypothetical monthly contributions. Room v8, logical backup v9. No automatic
  financial transactions, interest or changes to the backup encryption.

# 0.0.8 - Payroll reminder (2026-12-25)

- On day 30 (last day of February) at 09:00 Bogota time a notification asks the owner to
  register payroll income. Resumen shows a notice for up to 10 more days with "Registrar
  nómina" (income form) and "Ya lo registré". No income is created automatically.
- One inexact AlarmManager alarm; restored after reboot, update and clock changes. New
  permissions: POST_NOTIFICATIONS (asked once) and RECEIVE_BOOT_COMPLETED. The new receiver
  is not exported.
- No schema, backup format or dependency change. Tests: PayrollReminderTest, RouteCodecTest.

# 0.0.7 - Capture recovery (2026-12-21)

- Opening the app reconnects a stalled notification listener: rebind request first, then a
  refresh of the app's own component. Notification access is never changed by the app.
- The unenrolled-notification counter is written in groups of 50 instead of once per event.
- Install scripts restore and verify HyperOS autostart, which each APK update resets, and
  set ANDROID_HOME when missing.
- No schema, backup format, permission or dependency change. Test: CounterBatchTest.

# 0.0.6 - Capture and backup alerts (2026-12-21)

- Resumen warns when the notification listener is not connected, with the last connection
  time and a shortcut to Captura. HyperOS had blocked autostart on the owner's phone and
  the listener had not connected since 2026-11-22 without a visible warning.
- Resumen warns when no backup is recorded or the last one is 30 or more days old.
- No schema, backup format, permission or dependency change.
- Tests: RouteStatesTest (stalled capture), BackupReminderTest (30-day limit).

# 0.0.5 - Automatic categories (2026-12-09)

- Six starter category rules (merchant keyword -> Transporte, Alimentacion, Servicios
  publicos, Salud, Compras, Entretenimiento), built from merchants in the owner's last five
  months of SMS. Seeded once (DataStore flag), priority after owner rules, editable under
  Ajustes > Avanzado > Reglas.
- Uncategorized movements get the rule category on launch and after SMS import/catch-up;
  an owner-chosen category is never replaced. Merchants of old imports are filled once.
- Scheduled bills (Factura Programada) now keep the merchant name.
- Test: DefaultCategoryRulesTest (synthetic merchant names).

# 0.0.4 - Notification coverage and simpler UI (2026-12-09)

- Bancolombia parser v7, sanitizer v3: older `le informa` transfers and purchases, QR and
  Bre-B key transfers, QR key and button payments, account suffix with or without `*`,
  payments without seconds, and income variants (recepcion, nomina, QR, consignacion,
  double-star suffix, QR without prefix). Dates in yyyy/MM/dd are reordered, never guessed.
  On the owner's 1,535 Bancolombia SMS, 1,356 now parse (about 640 before).
- Service notices without money movement are discarded and never stored.
- Nu/Nequi parser v2: synthetic verb-and-single-amount coverage for sent, received and
  paid notifications; failed, requested, promotional and code-bearing text is rejected.
- Settings shows Accounts, Categories, Capture, Email import and Backup, with Sources and
  Diagnostics under Advanced. Rules, tags, budgets, recurring, statements, splits and
  report exclusion are no longer offered in the UI; data and backups are unchanged.
- Resumen: pending items open review in one tap; add-movement button on Resumen.
- Pendientes: unrecognized messages are collapsed with an "Ignorar todos" action.

# 0.0.3 - Document picker compatibility (2026-11-22)

- Pinned Fragment 1.9.1 to resolve the document picker crash on the connected phone.

# 0.0.2 - Email JSON import (2026-11-22)

- Added offline JSON preview and import for structured email movements.
- Added exact Message-ID deduplication and cross-source duplicate review.
- Preserved the Room migration path and advanced logical backups to v8 for email evidence.

# Automation v6 (2026-11-16)

## Control and planning v7

- Added generic, offline CSV statement reconciliation with reusable account
  mappings, duplicate-file protection and reviewed creation of missing movements.
- Added category budgets and current-month spending and daily allowance in Resumen.
- Added recurring payment suggestions and a 30-day view of active series.
- Advanced Room and logical backups to v7. Backups v1–v6 remain readable.
- Bancolombia preset awaits a sanitized owner CSV. Phone SAF and release validation
  remain open.

- Add ordered ALL/ANY user rules, safe classification actions, per-field override protection and rule decision reasons.
- Add capture integration, rule management/shortcuts and a stale-checked transactional retroactive preview.
- Add mutually unique captured transfer proposals within 30 minutes, explicit pair confirmation and durable rejection history.
- Advance Room/logical backup to v6 with v4/v5 migrations and v1-v5 backup readers.
- Print ASCII per-template fixture coverage, including templates with zero fixture cases.
- Add owner-authorized fixture-only masking of all Unicode digits/emails/links, editable mandatory review and SAF JSON export with empty expected fields; ingestion sanitization is unchanged.

# Data foundation v5 (2026-11-12)

- Add normalized merchant extraction/editing and identity-only null backfill from enrolled inbox SMS.
- Add report exclusion without changing balances, category styles/one-level parents and chart drill-down.
- Add archivable tags, assignment/filter/bulk controls, and checked split allocations with transfer guards.
- Advance Room/logical backup to v5; preserve v3/v4 migrations and v1-v4 backup readers.
- Extend R7 CSV with merchant/tags/excluded/split_index and one row per split allocation.
- Reconcile SMS scan contracts to the owner-authorized 3,000-row limit.
- Add synthetic parser/domain/backup/Room classification and migration coverage. 155 JVM tests and 19 emulator Room tests pass;
  static/build/APK gates and remaining owner-phone checks are recorded in docs/15; no new dependencies or runtime permissions.

# Change log
## 1.12 - 2026-11-10 (Bancolombia SMS and debit-card aliases)

- Added strict `Compraste` and `Factura Programada` expense templates and
  accepted the observed support footers of the four outgoing SMS forms.
- Added multiple debit-card endings per owned account. Room v4 migrates the
  existing single-card mapping; logical backup v4 retains all mappings and
  reads previous backup versions.
- Saving a card mapping reclassifies untouched Pending captures. Confirmed
  expenses receive a reminder to assign a category; historical expenses before
  the balance snapshot do not reduce the current balance.
- Validated 94 parser tests, 53 app JVM tests, 13 isolated Android database and
  migration tests, static checks, Lint, APK signing and the phone update.

## 1.10 - 2026-11-10 (balance card, charts and review gestures)

- Added a gradient balance card with temporary figure hiding and monthly
  income/expense pills, using checked account-balance totals.
- Added local line and pie charts for confirmed gross expenses. Pending,
  transfers and refunds are excluded from those plots; labels and a list of
  category amounts accompany the graphics.
- Added semantic Pending backgrounds and blue transfer icons in movement lists.
  Eligible Pending rows confirm on right swipe; left swipe asks before ignoring
  captured evidence. Selection mode disables gestures.
- Corrected the historical SMS import explanation shown to the owner: earlier
  expenses enter history without reducing a later balance snapshot.

## 1.9 - 2026-11-09 (first-run balance and bank sources)

- First launch now requires at least one savings account or Nequi/Nu wallet with
  an explicit current balance; Bancolombia requires the account's last four digits.
- Room schema v2 stores the balance snapshot time. Earlier confirmed SMS expenses
  remain in Movimientos and historical reports but do not reduce the entered
  balance. A tested v1-to-v2 migration preserves existing accounts.
- Logical backup schema v2 stores that timestamp and accepts v1 files by deriving
  midnight from the prior opening date; encrypted envelope v1 is unchanged.
- First launch enrolls two Bancolombia SMS sender codes observed on the owner's
  phone and exact Bancolombia, Nequi and Nu notification packages when installed.
  Android notification access remains user-controlled.
- Added a screenshot-shaped Nu masked-recipient parser case and historical expense
  balance test. No actual Bancolombia notification example was supplied.

## 1.8.1 - 2026-11-09 (owner phone repair and GitHub preparation)

- Configured the owner-provided account suffix and opening date on the phone;
  reimport moved 73 older Pending expenses to Movements, with 9 incomes still
  Pending. Installed the updated debug APK without clearing owner data.
- Bulk confirmation can resolve an account configured after income import from
  sanitized bank evidence. Untouched auto-confirmed expenses gain the missing
  category reminder; owner-edited movements remain untouched.
- Registered the installed bank notification apps, enabled listener access and
  Xiaomi background autostart. Synthetic notification tests pass; real bank
  delivery after reboot is still unverified.
- Added Git ignore rules, collaboration guidance and a local `main` commit.
  Personal source documents, local settings, build outputs and device logs are
  excluded from the GitHub upload set.

## 1.8 - 2026-11-09 (first-import booking and bulk corrections)

- Parser module 1.3.0 / Bancolombia parser v4 identifies the extended payment
  structure and revised income confirmation policy in diagnostics and parse attempts.
- Valid enrolled Bancolombia `Transferiste` and `Pagaste` SMS, including the
  no-prefix payment form, become confirmed expenses on the first history import
  when the owned account resolves and no similar movement exists. They carry a
  "Falta asignar categoría" note until categorized. No schema migration is needed.
- Recognized `recibiste` SMS with amount remains a Pending income for owner
  confirmation. The amount-free international deposit notice remains a Pending
  evidence item whose manual form starts as income.
- Bulk confirmation runs in one Room transaction, counts only Pending rows that
  actually changed, and reports confirmation separately from bulk categorization.
  Bulk category assignment clears the generated reminder when a category is set.
- Added parser and Room regression cases with synthetic identifiers and amounts.
  Final checks passed: 90 parser tests, 44 app unit tests, ktlint, detekt, Android
  Lint, APK build/network-permission gate, and seven Room tests on the emulator
  and owner phone. Real inbox import and touch UI were not exercised.
- The updated main debug APK was installed over the owner app with `adb install -r`
  and launched; no app-data clear or database inspection was performed.

## 1.7 - 2026-11-09 (owner SMS rules and bulk actions)

- Owner rules for Bancolombia SMS (parser 1.2.0, Bancolombia parser v3):
  `Transferiste` (with or without the `Bancolombia:` prefix) and `Pagaste` are always
  EXPENSE; any Bancolombia SMS saying `recibiste` with an amount and `tu cuenta/tu producto
  *1234` is INCOME (bank date/time when present, else SMS time). These templates are
  deterministic: when the account resolves and no similar movement exists they are booked
  as CONFIRMED, also when imported from the inbox. Names, keys and phones are never stored.
- The international-transfer notice (no amount) is stored as a fixed sentence and appears
  in Pendientes as "Ingreso sin monto"; "Crear movimiento manual" opens the form as income
  with the SMS date, and saving closes that pending item (decision CONFIRM on the evidence).
- Every other SMS still goes to Pendientes. Untouched Pending captures created under older
  rules are re-read from stored sanitized evidence (`PendingReclassifier`) on app resume and
  after an import; owner-edited items are never changed.
- Multi-select in Pendientes and Movimientos: long-press to select, "Todos", same category
  for all (transfer legs and kind mismatches are skipped), and bulk confirm in Pendientes.
  Each change is recorded as an owner edit/decision.
- New `tools/verify_and_install.bat`: full local gate, then `adb install --no-streaming -r`.

## 1.6 - 2026-11-09 (capture formats and history import)

- Covered the owner-phone formats: Bancolombia SMS `Transferiste` (sender 85540) and
  `Pagaste` (sender 85784), Nequi "Envio de plata exitoso" and Nu "Enviaste"
  notifications. The notification listener passes title+body candidates to the pipeline.
- Sanitizers now tolerate CRLF, repeated spaces, a missing Nequi title line, any Nu
  destination bank ("cuenta/llave/bolsillo de ..."), `$ 1.000` spacing, merchant
  symbols (`# * : + _`) and an optional or accented SMS support footer. Only amount,
  last4, date and time are stored; recipient, merchant and phone stay in memory.
- SMS history import: fixed 6-month window (America/Bogota); per-account opening
  date applied after account resolution (new outcome BEFORE_OPENING, counted in the
  result); the global latest-opening-date cutoff was removed; limit raised to 3,000;
  new SMS after the preview no longer invalidate it.
- Nequi/Nu movements carry no account digits and now resolve to the single owned,
  non-archived account of that bank (new `AccountDao.findOwnedByBank`; no schema change).
- History errors (`NO_SMS_SOURCES`, `READ_SMS_DENIED`, `TOO_MANY_SMS`, `PREVIEW_STALE`)
  show guidance text instead of a raw code.
- Removed the historical `reference/` folder and `tools/check_reference.py` (cases already
  live in `:parser`), build outputs, Gradle/Kotlin caches, `__pycache__` and old tool logs.
- Inbox reading ideas adapted (rewritten, no code copied) from PennyWise AI (AGPL-3.0):
  silent catch-up on resume after a first import (window: min(last scan, now - 3 days),
  never beyond 6 months, throttled to 15 min, app scope); upgrade of known metadata-only
  or failed evidence in place when the current parser reads it (no movement or decision
  attached); provider COUNT/MIN/MAX preview and sender filter pushed into the query, with a
  date-only fallback; 1/3/6-month period chips; on-demand masked list of unrecognized
  bank SMS (max 30, not stored); manual import runs in the app scope so leaving the screen
  does not stop it. WorkManager was not added (exported-component audit pending).
- New: `SmsInbox`, `UnrecognizedSms`, `EvidenceDao.evidenceCount/rawDecisionCount`,
  `DiagnosticsRepository.lastHistoryScanMs/recordHistoryScan`; acceptance HIST-05..08.
- Verified: 18 sanitizer/parser tests (including new tolerance cases) and the eight
  screenshot messages run through the real parser code; 2 new UnrecognizedSmsFilter tests. NOT run: full Gradle gate
  (`tools/phase0_checks.ps1`), Lint and `tools/run_device_tests.ps1`.

## 1.5 - 2026-11-09 (first owner-phone verification)

- Added four in-memory Android Room tests for manual transfer pairing, rejecting
  an unpaired captured transfer, atomic restore rollback/replacement, and capture
  deduplication with distinct same-amount events. Test HMAC keys use a separate
  alias prefix; the production default is unchanged.
- Added `tools/run_device_tests.ps1` to run them through non-streaming ADB installs;
  this phone rejects the Gradle runner's `-g` install path.
- Removed Compose PreviewActivity from the debug APK and the unneeded profile
  installer receiver from merged manifests. Only the launcher and protected SMS
  receiver remain exported in the inspected debug APK.
- On model 2311DRK48G / Android 16, the tests passed (4/4). Synthetic UI entry
  produced income COP 2,000, expense COP 1,500, own transfer COP 500, net COP 500
  and estimated account balances COP 0 / COP 500.
- Local gate passed: 73 parser and 39 app JVM tests, ktlint, detekt, Android Lint
  (10 warnings), debug build and no-network APK check. Final debug APK SHA-256 is
  `447617721B04BDA3D6F751C159720C98FA17AE43580FC3C8ED1E7930DB30F0D3`.
- Release Lint/build passed as an unsigned artifact; its APK also passed the
  no-network and exported-component inspections. `apksigner` correctly rejected
  it as unsigned, so signing and update acceptance remain open.
- Recorded the partial phone trial and remaining manual capture, UI, SAF restore
  and release gates in docs/10, docs/14, docs/15 and `docs/device_trial_results.txt`.
  No Room schema, backup format or production financial data behavior changed.

## 1.4 - 2026-11-04 (transfer classification and documentation)

- A captured unpaired transfer now needs classification. Direct confirmation is
  rejected; selecting another owned COP account in Editar y confirmar creates a
  confirmed manual counter-leg and transfer group in one Room transaction.
- The form labels the counter-account by direction. Pair-policy JVM tests cover
  distinct accounts, direction and missing counterpart (TRF-01/02).
- Transfer amounts now display without a plus/minus sign, matching docs/11; the
  transfer icon and type label carry their meaning.
- Capture identity and all Room-backed movement/account/category writes now share
  the restore mutex, preventing those writes from racing a logical replacement.
- Refreshed the current-state README and build/validation reports, corrected stale
  status lines in data/security/backup/UX documents, and removed the obsolete phase
  summary and package checksum list. No Room schema or backup-format version changed.
- Local results: 73 parser and 39 app JVM tests passed; ktlint, detekt, Android Lint
  and debug build passed; APK network-permission gate passed. An API 37 emulator
  smoke trial covered manual transfers and a post-lock-change manual write. Owner
  phone, automated Room and restore-concurrency tests remain open (docs/10).

## 1.3 - 2026-10-29 (off-device build-out of Phases 1-4)
Owner request: advance everything that does not need the phone. Phase gates that need the
phone remain open; see docs/15 for the status matrix and decisions R1-R8.

### Added
- Phase 1: reference parser, sanitizer, HMAC identity and backup crypto moved into `:parser`;
  all reference cases ported to JUnit 5 (data-driven fixtures from `fixtures/`); `ManualAmount`.
- Phase 2: Room schema v1 (exported to `app/schemas`), capture pipeline with Android Keystore
  fingerprint key epochs and a restore lock, ledger repository (manual entry, own-transfer
  pairs, edits as overrides, decisions and tombstones), accounts and categories.
- Phase 3: bottom navigation, Resumen, Movimientos (search, detail, edit), Pendientes review,
  account and category screens, app lock (biometric or device credential, 5-minute relock,
  D17 warning), diagnostics pipeline counters and copyable summary.
- Phase 4: encrypted logical backup, validated preview-and-replace restore, CSV export with
  formula neutralization; last backup/restore times in diagnostics.
- Source enrollment now records bank template and explicit amount format.
- Tests: domain, backup codec/validator, CSV, lock timing, route codec (JVM).
- Tools: `run_tasks.bat`/`run_tasks.ps1`; `verify_apk.py` accepts aapt2 declared-permission lines
  (`permission: <name>`), with two new tests.
### Changed
- Gradle daemon JDK pinned to 21 (foojay resolver); detekt 1.23.8 cannot run on JDK 25.
- detekt config (docs/15 R8) and `:parser` detekt baseline for imported reference style.
- Manifest declares telephony as optional (devices without SMS keep manual entry).
### Explicit limits
No device or emulator test has run. Room DAO behavior, capture callbacks, biometrics, SAF
providers and restore interruption are NOT RUN. Hilt and WorkManager are not used (R1, R2).

## 1.2 - 2026-10-29 (Phase 0 source)
### Added
- Gradle project: `:app` (Compose, package app.finanzas, minSdk 26, compileSdk 37, targetSdk 36)
  and pure-JVM `:parser`; pinned catalog `gradle/libs.versions.toml` (AGP 9.4.0, Gradle 9.6.1,
  Kotlin 2.4.21, Compose BOM 2026.09.00); wrapper properties.
- Quality tools (D18): ktlint-gradle 14.2.0, detekt 1.23.8 (`config/detekt/detekt.yml`), Android Lint.
- Manifest and backup XML from reference/android; INTERNET and ACCESS_NETWORK_STATE removed.
- Theme tokens from docs/11 (fixed scheme, system dark mode, spacing, shapes).
- F01 minimal, F02 capture setup, F03 source enrollment with privacy-limited discovery mode,
  Phase 0 capture diagnostics; SMS receiver reads sender/time only; notification listener
  records package/time/content presence only; FLAG_SECURE on.
- JVM unit tests: SourceRulesTest, RouteStatesTest, BogotaTimeTest, ParserInfoTest.
- `tools/phase0_checks.ps1`; docs/14 (environment check, matrix, procedure, device trial).
### Changed
- docs/07 quality block, docs/10 Phase 0 results, CLAUDE.md status and commands, README map,
  .gitignore (keep the Gradle wrapper jar).
### Explicit limits
Nothing was built or run on Android. Wrapper scripts/jar must be generated locally. KSP, Room,
Hilt, WorkManager, biometric and serialization are not pinned yet (Phase 2).

## 1.1 - 2026-10-28
Documentation-only revision. Structure adapted from "The Vibe Coding Blueprint"
(U5 in docs/09); no reference code, fixture or test was changed.

### Added
- docs/11_DESIGN_SYSTEM.md: color tokens with computed contrast, type roles, money
  and date display, states, navigation, privacy and accessibility rules.
- docs/12_UX_FLOWS.md: thirteen flows with loading/empty/success/failure behavior,
  mapped to test IDs and roadmap phases.
- docs/13_FAILURE_SCENARIOS.md: 21 local failure cases with expected behavior.
- AGENTS.md: pointer to CLAUDE.md for other coding tools.
- CLAUDE.md: planning and validation checklists, conflict handling, completion
  criteria, proposed quality tools (ktlint, detekt, Android Lint), error-handling rule.
- docs/01: decisions D13-D14 and success metrics M1-M6.
- docs/05: tests UI-03, UI-04 and KEY-01.
- docs/07: quality-check command block. docs/08: UI-flow, defect-fix and
  pre-release review prompts. docs/06: Phase 3 exit gate references UI-03/UI-04.

### Confirmed by the owner (2026-10-28)
D13 fixed color scheme, D14 Spanish UI, D15 minor digits only when nonzero,
D16 theme follows system, D17 continue without secure lock after warning,
D18 ktlint/detekt/Android Lint.

### Explicit limits
All other new content is a PROPOSED specification. No UI exists and nothing new was tested.
Reference test results in docs/10 are unchanged and still describe revision 1.0 code.

## 1.0 - 2026-10-27

### Corrected
Sanitized evidence replaces unredacted raw persistence. Source trust, parser result
and ledger confirmation are separate. Removed phone-identity guesses from digit
shape. Split exact capture deduplication from operation reconciliation. Own-transfer
matches require confirmation in the MVP. Fixed strict amount/date behavior and
provided the previously missing complete normalization utility. Corrected exported
components, backup exclusions and release logging. Replaced the unversioned backup
example with a bounded authenticated envelope and a separate full-restore contract.
Moved capture feasibility first and recovery before optional budgets/charts.

### Added
Complete Kotlin/JVM reference files and data-driven sanitized fixtures; local test
runner; Android integration XML/logging templates; fail-closed APK permission check;
scope decisions; entity/state/accounting contract; privacy/retention policy; recovery
procedure; acceptance matrix; roadmap; local build/signing guide; English phase
prompts; source/change traceability; actual validation report and package hashes.

### Explicit limits
No Android app, APK, Gradle project, validated bank allowlist, full bank parser,
Room migration, UI, complete restore implementation or phone test is supplied.
The references are not a security certification. The original Word document keeps
its Spanish organization; new technical guides and code use English.
