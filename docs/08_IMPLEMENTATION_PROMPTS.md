# Implementation prompts
All prompts are in English. They are optional instructions, not a dependency on a
paid assistant. Paste only code, specifications and reviewed synthetic/sanitized
fixtures. Never include bank credentials, unredacted messages, keys or backups.

## Phase 0 - scaffold and capture feasibility
Read CLAUDE.md and docs/01_SCOPE_AND_DECISIONS.md through docs/07_LOCAL_BUILD_AND_ZERO_COST.md.
Create an Android project with :app and pure-JVM :parser modules, base package
app.finanzas and minSdk 26. Select compatible stable build tools and pin exact
versions. Use the Android reference XML as templates, not as a completed application.
Implement only a minimal screen, source enrollment, safe capture diagnostics and a
real-device capture trial. No complete bank messages may enter logs, saved state or
WorkManager payloads. Keep manual operation available if permissions fail. Do not
invent sender codes or package names. Report files, commands, results and unresolved
device gates. Do not claim capture works without a device observation.

## Phase 1 - parser integration
Integrate the complete JVM reference files and fixtures into :parser. Replace the
reference runner with normal Gradle/JUnit data-driven tests without weakening cases.
Keep source trust in :app, not in parser Success. Add new transaction templates only
from reviewed anonymized examples and mark synthetic cases accurately. Require
strict amounts/dates, safe sanitization and UNKNOWN identifier kind when evidence is
insufficient. Preserve metadata-only failure for unsafe unknown input. Explain any
intentional change to an expected result. Return complete changed files and tests.

## Phase 2 - persistence and manual entry
Implement the entity/state contract in docs/02_DATA_AND_PIPELINE.md with Room.
Use transactional insert/alias handling and unique constraints. Implement manual
entries and immutable sanitized evidence with separate user overrides and decisions.
Do not merge same-amount transactions on time alone. Test repeated import, concurrent
workers, notification updates, user edits, ignored evidence and tombstones. Preserve
new-install/restored-install fingerprint epochs. No destructive migration fallback.

## Phase 3 - minimum UI and review
Build offline list/detail/edit, categories, monthly totals, Pending and diagnostic
screens. Show confirmed totals separately from unresolved candidates. Implement
supported biometric/device-credential authentication and the background timeout.
Use FLAG_SECURE by default. Avoid charts until the review workflow is usable. A
parser success does not bypass source/account/duplicate review. Test manual-only mode.

## Phase 4 - backup and restore
Implement logical JSON export and complete restore around BackupCrypto according to
docs/04_BACKUP_AND_RESTORE.md. Validate versions, lengths, values, UUIDs, references
and privacy before any live write. Use a consistent snapshot and atomic restore with
a worker lock. Test all failure cases and process interruption. Preserve corrections,
ignored/deleted decisions and transfer groups. Handle new-phone fingerprint epochs
with a reconciliation preview, not silent reimport. Do not call crypto round-trip a
complete restore test. Keep signing keys and device fingerprint keys out of backups.

## Phase 5 - reconciliation and release
Implement user-confirmed duplicate reconciliation and own-transfer pairing, with
separate fee/refund treatment and reversible decisions. Add only basic deterministic
category rules. Build/sign locally, run the final-APK network check, inspect exported
components and backup behavior, verify the signing certificate and perform an in-place
update test. Return a release checklist with actual evidence and clearly marked
NOT RUN items. Do not add paid services, cloud synchronization or a new architecture.

## Any phase - implement one UI flow
Read CLAUDE.md, docs/11_DESIGN_SYSTEM.md, docs/12_UX_FLOWS.md flow [F-ID] and the
docs/05 tests it lists. Inspect existing screens, theme and ViewModels first. List
affected files and a short plan. Implement only that flow with all of its loading,
empty, success and failure states. Use theme tokens and the shared money formatter;
no hex values, no Double. Do not add dependencies. Run the docs/07 quality checks
and report results, NOT RUN items and remaining device checks.

## Any phase - fix a defect
Observed behavior: [what happens]. Expected behavior: [what should happen, with the
document and section that defines it]. Reproduction: [steps or sanitized fixture ID].
First add a failing test or a reviewed sanitized/synthetic fixture that reproduces
the defect; label its provenance. Find the root cause before editing. Make the
smallest focused fix. Confirm the new test fails before and passes after, and run
the adjacent tests for the same area (for example all PAR or DED tests). Do not
rewrite unrelated code or change other expected values without a stated reason.
Never paste an unredacted bank message into the prompt or the fixture.

## Before release - review
Review all changes since the last release against CLAUDE.md hard constraints,
docs/02 data contract, docs/03 security, docs/04 backup format and docs/13 failure
behavior. Check: final-APK network permissions (SEC-01), merged exported components
(SEC-02), backup exclusions (SEC-03), log and worker payload content (SEC-04), CSV
neutralization (SEC-05), migrations (MIG-01), signing identity (REL-01) and the
recovery rehearsal (REL-02). Report each finding with file path, impact and the
violated rule. Separate verified issues from open questions. List every check that
was not run as NOT RUN; do not claim a pass without its output.
