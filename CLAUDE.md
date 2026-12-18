# Personal Finance Tracker (Android)
Revision 1.12 - 2026-11-10. Base package: `app.finanzas`.

## Purpose and current status
Build a personal COP expense tracker that runs on one Android phone without
network access. Expand to friends only after the personal acceptance gates pass.
Phases 0-4 have local code and checks; Phase 5 is partial (docs/15). An emulator
smoke trial and a partial owner-phone trial passed (docs/10); capture and SAF
restore remain untested on the phone. Never describe a
feature as implemented without code and test evidence.
These instructions apply to any developer or coding assistant; no AI subscription
is required.

## Hard constraints
- Remove INTERNET and ACCESS_NETWORK_STATE in the merged manifest. Check the final
  APK, not only source XML. No analytics, ads, crash uploads or runtime AI.
- Use Long in COP minor units. Never use Float/Double for amounts or totals. Check
  arithmetic overflow. Direction is separate from a strictly positive amount.
- Require a currency marker in message templates. Select the amount format from a
  validated template. Unknown/ambiguous input goes to Pending; never guess, round,
  truncate, or strip separators blindly.
- Never persist full account/card/phone identifiers, OTPs or unreviewed raw content.
  `raw_message` means sanitized evidence, not an original unredacted message.
- Separate the native source timestamp, app capture timestamp and transaction time.
  Use bank-text time when valid. Fall back only when a supported template omits
  time, not when its stated time is invalid. Bank zone defaults to America/Bogota.
- Keep `:parser` pure Kotlin/JVM. No Android, Room or Android logging imports.
- No paid or cloud service is a required build or runtime dependency.

## Architecture and authoritative documents
- `:app`: capture, pipeline, Room/data, Compose UI, DI, backup and diagnostics.
- `:parser`: sanitized input models, amount/date validation, parser registry, and
  bank-template parsers (Bancolombia SMS, Nequi and Nu notifications).
- `docs/02_DATA_AND_PIPELINE.md`: IDs, states, deduplication and accounting rules.
- `docs/03_SECURITY_AND_CAPTURE.md`: trust boundary, retention and device checks.
- `docs/04_BACKUP_AND_RESTORE.md`: backup format and atomic restore contract.
- `docs/05_ACCEPTANCE_TESTS.md`: acceptance criteria.
- `docs/11_DESIGN_SYSTEM.md`: visual tokens, money display and UI states.
- `docs/12_UX_FLOWS.md`: user flows with loading, empty, success and failure states.
- `docs/13_FAILURE_SCENARIOS.md`: expected behavior for local failure cases.
If these files conflict, stop the affected implementation and document a resolution.
Do not silently weaken privacy, drop evidence or change totals.

## Capture and sanitization
1. Capture an OS event into memory. Check source enrollment separately from body text.
2. Discard a recognized OTP/security-only message without storing its body or code.
3. For a supported template, sanitize identifiers and reconstruct only permitted
   fields. Persist sanitized evidence before financial parsing.
4. If safe sanitization is not available, persist only non-sensitive metadata and
   a reason code. Show Pending. Do not store the original body to improve coverage.
5. Full identifiers may be used transiently for classification but must not be
   logged, queued in WorkManager, placed in saved UI state, or persisted.
6. A 10-digit number beginning with 3 is not proof of a phone/account type or of
   Nequi, Daviplata or a Bre-B identity. Use UNKNOWN unless independently resolved.
7. Verify a preview before a user shares any sanitized fixture. Masked text can
   still contain personal names, references, merchants, dates and amounts.

## Source trust
Body prefixes select a parser; they do not authenticate a sender. Enroll real SMS
sender codes and app package names from the user's device. Never ship invented
allowlist entries. The example sender in an emulator command is not a trusted bank.
First launch may enroll only the four sender codes observed on the owner's phone
and exact bank app packages installed on the device. Android listener access still
requires the owner's system approval. Sender allowlisting reduces accidental ingestion; it is not cryptographic proof
that an SMS came from a bank. Pending/suspicious input does not affect confirmed totals.

## Idempotency and user decisions
- Use durable event aliases and a unique database constraint for capture identity.
  Native IDs are scoped to installation/source. Capture time is not event identity.
- For an exact-content fallback, use a keyed fingerprint of native metadata and
  transient original text. Preserve the fingerprint version/key epoch. See the data
  contract; the JVM helper does not implement Android Keystore or alias reconciliation.
- Never use parsed amount/category/merchant in a capture key.
- Treat cross-channel duplication as reconciliation. Keep both pieces of evidence.
  Matching amount and time alone must not merge transactions.
- Keep source evidence, derived values, user overrides and ignore/tombstone decisions
  separate. Reprocessing may propose changes but cannot undo user decisions.
- Reimporting and reprocessing the same known evidence must not change totals.

## Transactions and transfers
Use EXPENSE, INCOME, TRANSFER_OUT, TRANSFER_IN, REFUND and ADJUSTMENT as distinct
concepts. Manual records have no required message. Confirmed own transfers have
paired account legs and a transfer-group ID. Propose a match only for equal amounts,
different explicitly owned accounts and a bounded time window. Require confirmation
in the MVP. Ambiguous matches remain Pending. A fee is a separate expense.
Refunds reverse expense totals; credit-card payments must not double-count purchases.
Cash withdrawals require the cash-account decision. Balances are calculated estimates,
not a direct bank balance. See `docs/02_DATA_AND_PIPELINE.md`.

## Parser workflow
- Add a sanitized fixture and expected result before changing a parser.
- Distinguish source-derived examples from synthetic coverage. Do not call a synthetic
  test a verified bank format. Record a reason for every intentional expected-value change.
- Named groups: amount, src, dst, date, time; merchant only in a validated template.
- Reject invalid dates, excessive decimal precision, missing currency, overflow and
  full unmasked identifiers at the parser boundary.
- A Success means structurally valid parsed content, not authenticated or confirmed money.
- Run `:parser:test` for the active parser and fixture tests.
- The Bancolombia parser covers the supplied `Transferiste`, `Pagaste`, `Compraste`,
  `Factura Programada`, `recibiste`
  with amount and owned-account suffix, and amount-free international deposit notice
  structures. Valid outgoing SMS with a resolved account and no possible duplicate
  become confirmed expenses, including on history import; debit purchases require an
  explicit unique card-suffix-to-account mapping; several cards may map to one
  owned account, but a card shared by accounts stays unresolved; recognized income stays
  Pending for owner confirmation. Parser v7 (2026-12-09) adds the older `le informa`
  transfer/purchase wording, QR, Bre-B key, button payment and the income variants seen on
  the owner's phone (recepcion, nomina, QR, consignacion), rebuilt into the same canonical
  sentences. Recognized service notices (card on/off, limits, enrollments) are discarded.
  Withdrawals and promotions stay metadata-only. Nu/Nequi keep the two exact structures plus
  synthetic verb-and-single-amount coverage (enviaste/recibiste/pagaste) that needs review.

## Dependencies and code style
Retain Kotlin, Compose Material 3, Room/KSP, Hilt, Coroutines/Flow, WorkManager,
DataStore and androidx.biometric. Use kotlinx-serialization-json for the eventual
JSON adapter; use JUnit 5 for JVM tests and Android test libraries for device tests.
Defer Vico and other additions outside the accepted scope in docs/01.
At project creation, select mutually compatible stable versions, then pin exact
versions in `gradle/libs.versions.toml`; no `+`, snapshots or silent upgrades.
Keep comments concise and in English. Logs must be ASCII and contain only approved
codes. Prefer files below 300 lines. Consider responsibility-based modularization
when a production module grows beyond 900 lines; do not add modules for their own sake.
Use stateless composables and ViewModels with StateFlow. No `!!` in production code.
Read colors, type and spacing from the theme defined by docs/11; no hex in composables.
Quality tools (D18, pin at Phase 0): ktlint for formatting, detekt for static
analysis, Android Lint for `:app`. All are free and run locally; add no paid linter. Treat new warnings as failures in `:parser`.
Error handling: expected input failures are typed results (sealed `ParseResult`,
sealed repository results), not exceptions. Exceptions signal programmer errors or
I/O faults; catch them at the boundary and map to an approved reason code
(docs/13). Never swallow an error silently and never log a Throwable or its message.
Do not change unrelated files, rename public types or reformat untouched code.

## Security rules
- Launcher MainActivity is exported. Protect the exported SMS receiver with
  BROADCAST_SMS. The notification-listener template is exported=false and requires
  BIND_NOTIFICATION_LISTENER_SERVICE, as in Android's official example.
- Other components are not exported unless a documented OS integration needs it.
- Disable cloud backup and exclude sensitive domains from device transfer. Use the
  supplied XML as integration templates and verify behavior on the selected SDK/device.
- FLAG_SECURE is on by default. Authenticate on launch and after five minutes in the
  background. Test device-credential fallback across the supported Android versions.
- Release logs are disabled. Do not pass arbitrary strings or Throwable objects to AppLog.
- Full backups use versioned, authenticated encryption. Restore validation and database
  replacement are separate features; crypto success alone is not a successful restore.
- Signing keys stay outside the repository, with an encrypted offline recovery copy.
  Signing is local by default; CI secrets are an optional later decision, not a requirement.
- No destructive Room fallback, hardcoded passwords, full-database attachments, or
  unencrypted financial JSON committed to source control.

## Delivery workflow
Use the ordered gates in `docs/06_IMPLEMENTATION_ROADMAP.md`. Deliver complete changed
files and a short changelog. Do not claim an APK is signed merely because
assembleRelease ran: signing must be configured and independently verified.
No background work promises.

Before a non-trivial or multi-file change, plan first and state:
1. The documents and code read (by path).
2. Affected files and modules (`:app`, `:parser`).
3. Schema, backup-format or state-machine changes, and the migration needed.
4. Privacy impact: new data stored, logged, exported or shown.
5. Tests to add or update (by docs/05 ID) and fixtures needed.
6. A short implementation plan. Build one coherent feature or flow at a time.

After the change, validate in this order and report actual results:
1. Unit tests, then lint, ktlint and detekt, then the build (commands in docs/07).
2. Review the changed-file list; revert unintended edits.
3. Re-check the hard constraints above for the touched area.
4. Update the specification when behavior changed (docs 02-05, 11-13).
Mark every check not run as NOT RUN. Never report a check as passed without output.

Conflict handling: if a request, a document and the code disagree, do not guess.
Stop the affected part, name the conflicting statements with file paths, and ask.
A task is complete only when requirements and acceptance tests pass, the build
succeeds, no unrelated files changed, security rules hold and docs are current.

## Commands available in this package
`python tools/verify_apk.py --aapt2 PATH --apk PATH` - checks APK network permissions.
`tools/phase0_checks.ps1` - Windows: unit tests, ktlint, detekt, Lint, debug build, APK gate.
`tools/run_tasks.bat` - Windows: runs the Gradle lines in tools/tasks.txt.
These commands do not run Room tests or test a phone.
