# Data foundation v5 validation - 2026-11-13

All new tests use synthetic data. These checks used the installed Windows JDK/Android
SDK through a temporary Windows checkout and the pinned Gradle wrapper. No owner
app was installed, cleared or modified. No new owner-phone acceptance is claimed.

| Command / check | Result |
|---|---|
| `.\gradlew.bat :parser:test :app:testProbeUnitTest` | PASS: 96 parser and 59 app tests, zero failures. |
| `.\gradlew.bat :app:ktlintCheck :app:detekt :app:lintDebug` | PASS: Lint 0 errors, 16 non-fatal warnings. |
| `.\gradlew.bat :parser:ktlintCheck :parser:detekt` | PASS. |
| `.\gradlew.bat :app:assembleDebug` | PASS. |
| `.\gradlew.bat :app:assembleProbe :app:assembleProbeAndroidTest` | PASS. |
| `python tools/verify_apk.py --aapt2 <SDK>/build-tools/<version>/aapt2.exe --apk app/build/outputs/apk/debug/app-debug.apk` | PASS: no INTERNET or ACCESS_NETWORK_STATE. |
| `aapt2 dump xmltree <debug-apk> --file AndroidManifest.xml` | PASS: MainActivity and protected SmsReceiver are the only exported components. |
| `python3 tools/test_verify_apk.py` | PASS: 13 tests. |
| `adb -s emulator-5554 shell am instrument -w -r -e class app.finanzas.data.RoomMigrationTest,app.finanzas.data.ClassificationDatabaseTest,app.finanzas.data.AndroidDatabaseTest app.finanzas.probe.test/androidx.test.runner.AndroidJUnitRunner` | PASS: 19 tests, 9.919 seconds on API 37. |

Migration evidence: v3->v5 and v4->v5 compare every old movement, category and account
column with seeded data and preserve the 4,999,400 minor-unit calculated balance.
The v3 card-alias and v1 start-of-day migrations also pass. Classification tests
prove identity-only backfill changes just the null merchant and creates no rows,
protect explicit-null overrides, preserve tag/exclusion/split state through restore,
and validate parent archival/reassignment. A synthetic trigger tests rollback after
replacement starts; invalid content is separately rejected before writes.

Debug APK SHA-256:
`21a80299a7f73c281880457d7cd71d76c68f27399247ea4080895a22c85bcece`.

Owner-phone checks (NOT RUN): real inbox backfill and permission/provider failures,
new touch flows, TalkBack/200% fonts, v5 SAF backup/restore with a retained v4 file,
same-signature update and post-restore reimport. See docs/15 for acceptance IDs.

Historical validation records follow; their schema/version claims describe those revisions.

# Validation report

## First-import expense and bulk rules — 2026-11-09

Tests use synthetic account suffixes, names, merchant and contact numbers. No
owner SMS body or database was copied into the test package.

| Check | Result | Evidence and limit |
|---|---|---|
| `:parser:test :app:testProbeUnitTest :app:compileProbeAndroidTestKotlin` | PASS; 90 parser and 44 app unit tests; Android test compiled | Parser accepts the reviewed prefix-free payment structure; income type remains Pending by policy. |
| `ktlintCheck detekt` and `:app:lintDebug` | PASS | Static checks after formatting the new Android test. |
| `:app:assembleDebug :app:assembleProbe :app:assembleProbeAndroidTest` | PASS | Main debug and isolated probe APKs built. |
| `verify_apk.py` on the debug APK | PASS | No INTERNET or ACCESS_NETWORK_STATE; final SHA-256 `AFF678777821BB5A9612C07C417EFF2DBDC27AC010AD8AB94EC76ECC61170769`. |
| `AndroidDatabaseTest` on API 37 emulator | PASS; 7 tests | Synthetic first import confirms two expenses, keeps one income and the amount-free notice Pending, preserves private evidence and deduplicates reimport; bulk category and confirm counts are checked. Probe packages removed. |
| `AndroidDatabaseTest` on owner phone | PASS; 7 tests | The first probe install was canceled by Android; the owner requested a retry. The second non-streaming install succeeded and all seven in-memory Room tests passed. Probe packages were removed without touching main-app data. |
| Updated main app install and launch | PASS for install/launch | `adb install --no-streaming -r` succeeded without clearing app data. `am start` launched `app.finanzas` and `pidof` returned a process. Existing ledger contents were not inspected. |
| Real inbox import and long-press UI actions on owner phone | NOT RUN | The installed app is ready, but provider import and touch UI still require a separate owner-phone trial; Room tests do not prove those paths. |

Room schema and backup JSON remain v1. The new INCOME_REVIEW enum uses an existing
text column; old app builds may reject a backup written by this version.
The parser module is 1.3.0 and the Bancolombia parser is v4.

## Bancolombia SMS screenshot examples — 2026-11-09

Two owner screenshots supplied one `Pagaste` payment structure and three
`Transferiste` examples. Tests use fictional merchants, suffixes, destinations
and support numbers; no actual SMS body was copied into a fixture or log.

| Check | Result | Evidence and limit |
|---|---|---|
| `:parser:test`, `:app:testProbeUnitTest` | PASS; 82 + 42 tests | Payment fixture, invalid seconds/format, merchant/phone removal, full transfer destination masking, precise-time round trip, backup privacy and Pending classification. |
| `ktlintCheck detekt :app:lintDebug` | PASS; Lint 11 warnings, 0 errors | Local static checks. |
| `:app:assembleDebug :app:assembleProbe :app:assembleProbeAndroidTest` | PASS | All three APKs built after the time-preserving edit. |
| `tools/run_device_tests.ps1 -SkipBuild` | PASS; 6 in-memory Room tests plus 7 notification methods | The new Room test ingested a synthetic payment, saw one Pending EXPENSE from Bancolombia parser v2 with exact amount and bank-text seconds, checked redaction and successful backup validation, then confirmed an edit preserving seconds. The existing synthetic notification tests still passed. Probe packages removed. |
| Main app install/launch and sources | PASS | Non-streaming `adb install -r` preserved four enrolled entries: two Bancolombia SMS in US format, one Nequi and one Nu notification source in CO format. `pidof` returned a process. No sender keys or labels were printed. |
| APK network-permission gate | PASS | No INTERNET or ACCESS_NETWORK_STATE. Debug APK SHA-256 `495F38789C5830DE280F94B60190BD4F17D7266E9668E347A2A42AF5DC4892E7`. |
| Real SMS capture/history using the photographed messages | NOT RUN | Device test used synthetic text in a separate package; no real SMS body was read or imported for this change. |

The Room schema and encrypted backup format stay at v1. Restore validation now
accepts canonical seconds and the documented safe evidence forms, while old
minute-only records remain readable.
The Bancolombia parser is v2. Metadata-only SMS evidence captured by an older
parser has no stored body to reprocess; live receipt of a new SMS was not tested.

## Nequi/Nu notification examples — 2026-11-09

Two screenshot-derived outgoing structures were added. The test text uses a
fictional recipient. It proves the app's sanitizer, parser and listener path for
those structures, not that every live bank notification has the same extras/text.

| Check | Result | Evidence and limit |
|---|---|---|
| `:parser:test`, `:app:testProbeUnitTest` | PASS; 76 + 39 tests | The new parser cases check exact CO amounts, missing/changed bodies and no recipient retention. |
| `ktlintCheck detekt :app:lintDebug` | PASS; Lint 11 warnings, 0 errors | Local static checks. |
| `:app:assembleDebug :app:assembleProbe :app:assembleProbeAndroidTest` | PASS | Debug and isolated probe APKs built. |
| `tools/run_device_tests.ps1 -SkipBuild` | PASS; 5 in-memory Room tests plus 7 notification methods | Actual Android 16 phone; synthetic shell notifications reached the listener. Nequi/Nu created Pending transfers with exact amounts, SOURCE_FALLBACK and no fictional recipient stored. Probe packages removed. |
| Main APK install and process | PASS | `adb install --no-streaming -r` preserved the existing four enrolled entries; `pidof app.finanzas` returned a process. |
| APK network-permission gate | PASS | No INTERNET or ACCESS_NETWORK_STATE in the built debug APK. SHA-256 `A4812A44BDF6D7928EC30538077812391D70797D05B4F9BEBD071ED84C663868`. |
| Real Nu/Nequi callback after source correction | NOT RUN | The two enrolled notification sources still have the Bancolombia template; owner must select Nu and Nequi for the respective rows. No new real bank event was generated. |

No Room migration or backup schema change. The two formats have no owned-account
suffix, so their captured transfers stay Pending for owner review.

This report records executed checks, not device acceptance. Earlier package and
reference-test history is retained in `CHANGELOG.md`, `reference_test_results.txt`
and `apk_gate_test_results.txt`.

## Current run - 2026-11-09 (owner phone, partial)

### Notification and SMS-history change (later run on the same phone)

The current debug APK was installed over `app.finanzas` with non-streaming ADB;
the package launched, and READ_SMS/RECEIVE_SMS remain granted. APK SHA-256:
`2AD002C793AE4DFE09763C8A1B297545B8E568DD6E855CEA7E43315350105CFE`.
The `probe` build has a different package ID, was reset for each test run and
removed after validation; the owner's ledger was not cleared or used for
synthetic notification data.

| Check | Result | Evidence and limit |
|---|---|---|
| `:parser:test`, `:app:testProbeUnitTest` | PASS, 73 + 39 tests | JUnit XML under `build/test-results/`. |
| `ktlintCheck detekt :app:lintDebug` | PASS; Lint 10 warnings, 0 errors | `tools/phase0_checks.ps1`, `app/build/reports/lint-results-debug.xml`. |
| `:app:assembleDebug`, APK network check | PASS | Final APK has no INTERNET or ACCESS_NETWORK_STATE. |
| `tools/run_device_tests.ps1` | PASS, 4 Room tests + 3 notification methods | Isolated probe app: visible-field extractor test, synthetic `cmd notification post -S bigtext` through the actual listener and pipeline, a same-key update, and an `inbox` style notification with empty main text and content in `EXTRA_TEXT_LINES`. Evidence was sanitized; no duplicate was confirmed. |
| Main app permission and launch | PASS for install/launch | READ_SMS and RECEIVE_SMS granted; notification-listener access granted; `pidof app.finanzas` returned a process. |
| HyperOS background autostart | PASS for setting and current binding; reboot NOT RUN | Initially `MIUIOP(10008): ignore` blocked the probe listener. The owner enabled Inicio automático for `Finanzas`; `appops` then reported allow and `dumpsys notification` showed its bound listener after updating the main APK. Idle/reboot delivery remains open. |
| Historical inbox import | NOT RUN on personal inbox | Preview, provider date_sent vs broadcast timestamp and real SMS deduplication remain to be checked without exposing personal bodies. |

CAP-01 and CAP-04 are partial; CAP-06 passed for synthetic visible-field
extraction and actual big-text/inbox notification callbacks. No bank notification,
redacted bank event, reboot recovery or live SMS was tested. The SMS import
pipeline's live/import identity and Pending origin passed in-memory on the device;
provider reading and the historical UI still require a phone trial.

Phone: model 2311DRK48G, Android 16/API 36, build BP2A.250605.031.A3.
Detailed observations and open items are in `docs/device_trial_results.txt`.

| Check | Result | Evidence and limit |
|---|---|---|
| `:parser:test`, `:app:testDebugUnitTest` | PASS, 73 + 39 tests | JUnit XML in each module's `build/test-results/`. |
| `ktlintCheck detekt` | PASS | Includes the new Android test source. |
| `:app:lintDebug` | PASS, 10 warnings, 0 errors | `app/build/reports/lint-results-debug.xml`. |
| `:app:assembleDebug`, `:app:assembleDebugAndroidTest` | PASS | Both APKs built locally. |
| `:app:lintRelease :app:assembleRelease` | PASS, unsigned output | `app-release-unsigned.apk` has no network permission and only the two intended exported components. `apksigner verify` reports `DOES NOT VERIFY`; signing/update acceptance remains open. |
| `verify_apk.py` | PASS | Final debug APK has no INTERNET or ACCESS_NETWORK_STATE. |
| Merged debug manifest | PASS for SEC-02 static check | Only MainActivity and the BROADCAST_SMS-protected SmsReceiver are exported; notification listener is not exported. Runtime behavior remains open. |
| Debug APK signing | VERIFIED | Android Debug certificate SHA-256 `FE1A467E60253C6581B0FA08CB6CB384B9E14587304C9FAADB13CEF769C19E86`. Not a release signature. |
| USB install and launch | PASS | `adb install --no-streaming -r`; `pm path` and `pidof` confirmed the package/process. Streaming installs were intermittently rejected by the phone. |
| Android Room/capture tests on actual phone | PASS, 4 tests | `tools/run_device_tests.ps1`: manual pair/discard, unpaired transfer guard, restore rollback/replace, and concurrent exact capture deduplication while retaining a distinct same-amount event. In-memory database and separate test Keystore alias. |
| UI-01 synthetic smoke | PARTIAL PASS | Two test accounts, expense COP 1,500, income COP 2,000, own transfer COP 500; summary 2,000 / 1,500 / 500; estimated balances 0 / 500. Edit/search/delete remain open. |

Previous debug APK SHA-256 (before the notification/history change):
`447617721B04BDA3D6F751C159720C98FA17AE43580FC3C8ED1E7930DB30F0D3`.
The Gradle `connectedDebugAndroidTest` task did **not** run tests on this phone:
its `-g` install was rejected and cleanup removed the target app. The successful
instrumentation result comes from manual non-streaming ADB installation and
`am instrument`, as wrapped by `tools/run_device_tests.ps1`.

In that earlier run CAP-01..05, full UI-01..04, SAF backup/restore, release signing,
migration and lost-phone recovery were NOT RUN. The later synthetic probe run above
partially covers CAP-01/04 and CAP-06. No real bank message was used.

## Current local run — 2026-11-04

| Check | Result | Evidence and limit |
|---|---|---|
| `:parser:test` | PASS, 73 tests, 0 failures/errors | JUnit XML in `parser/build/test-results/test/`. |
| `:app:testDebugUnitTest` | PASS, 39 tests, 0 failures/errors | JUnit XML in `app/build/test-results/testDebugUnitTest/`; includes TRF-01/02 pair-policy cases. |
| `ktlintCheck detekt` | PASS | No new style/static-analysis findings. |
| `:app:lintDebug` | PASS with 9 warnings | 4 version/target notices and 5 plural suggestions in `app/build/reports/lint-results-debug.xml`. |
| `:app:assembleDebug` | PASS | Generated `app/build/outputs/apk/debug/app-debug.apk`; debug build only. |
| `verify_apk.py` on that APK | PASS | No INTERNET or ACCESS_NETWORK_STATE declared in inspected APK. |
| Emulator smoke trial (API 37 AVD) | PASS for tested path | Installed/started debug APK; created two synthetic accounts, a manual transfer, then changed a confirmed expense to a transfer by selecting a distinct counter-account. A missing counter-account showed a validation error. Both legs appeared; monthly income/expense stayed $0 and estimated balances were -$1.500 / +$1.500. This is not an automated Room or phone test. |
| Final-APK emulator rerun after the restore-lock change | PASS for tested path | Reinstalled the final debug APK over the prior version; existing movements remained visible, the transfer detail showed `$ 500` without a sign, and a new synthetic `$ 1` expense saved and appeared in the monthly total. This checks normal writes, not restore concurrency. |

Commands ran on the owner Windows PC with cached dependencies (`--offline` for
Gradle). A prior style run failed on a long method/import order; the method was
refactored and the full local gate above was rerun successfully.
The final debug APK SHA-256 is
`C7CE0DECBA55BBE485010AED6895EDBD6E509180CFF71C79C82D6F776A847535`.

## Owner phone SMS and notification repair — 2026-11-09

The initial six-month inbox import had 73 Pending expenses because the only
owned Bancolombia account had no last four digits and its opening date was
later than every imported expense. The owner supplied the account suffix; it
matched all 74 imported expenses. After setting the account opening date to
May 1, 2026 with its zero opening balance and rerunning import, the phone had
74 confirmed imported expenses and 9 imported incomes still Pending. All 73
untouched auto-confirmed expenses have the missing-category reminder. One
previously owner-edited expense has no reminder; its edit was preserved.

The phone had no enrolled notification apps and notification access was off.
The installed Bancolombia, Nequi and Nu app packages were enrolled, notification
access was enabled, and the listener appeared bound in `dumpsys notification`.
MIUI autostart app-op was re-enabled after the final APK install. Delivery from
a real bank app and persistence across a reboot were NOT RUN.

`:app:testProbeUnitTest`, `:app:assembleDebug`, and `:app:assembleProbeAndroidTest`
passed. The isolated `tools/run_device_tests.ps1 -SkipBuild` run passed 8 Room
tests plus notification extraction and synthetic Bancolombia, Nequi and Nu
listener tests. The initial all-at-once Gradle instrumentation run failed three
notification verification methods because it did not post their required
notifications. The scripted rerun posted them and passed. The updated debug APK
was installed over the owner app without clearing data. On-screen selection of
two Pending incomes and two Movements succeeded, and the bulk category dialog
opened with two Movements selected. Bulk confirmation and category writes were
verified in the isolated Room suite; they were not applied to owner data.
`:app:ktlintCheck :app:detekt :app:lintDebug` passed, and the updated APK
passed `verify_apk.py` with no forbidden network permission.

The revised confirmation resolves an account added after import from the
captured income's suffix and bank evidence. The Room test confirmed that path
in a bulk action. The updated app preserves all existing Pending incomes until
the owner confirms them.

## Current-balance onboarding and source bootstrap — 2026-11-09

The screenshot contains a Nequi outgoing notification and a Nu outgoing
notification whose destination is Bancolombia. The owner had no notification
emitted by the Bancolombia app. The Nu parser has a screenshot-shaped synthetic
masked-recipient test; the Nequi structure is covered by the existing fixture.
Neither a real Nequi/Nu callback nor a Bancolombia notification format was
established by this screenshot.

| Check | Result | Evidence |
|---|---|---|
| `:parser:test` and `:app:testProbeUnitTest` | PASS | 91 parser and 47 app JVM tests, including the Nu masked-recipient form, v1 backup decode and current-balance arithmetic. |
| `:app:ktlintCheck :app:detekt :app:lintDebug :app:assembleDebug :app:assembleProbeAndroidTest` | PASS | Kotlin format, static analysis, Lint and APK builds. |
| `tools/run_device_tests.ps1 -SkipBuild` | PASS | Owner phone, isolated probe: 9 Room tests, one exported-schema v1-to-v2 migration test and seven notification extraction/synthetic listener methods. Historical expense is in the September query while the November snapshot balance is unchanged. Probe packages removed. |
| `verify_apk.py` and `apksigner verify` | PASS | No INTERNET or ACCESS_NETWORK_STATE permission; APK signature scheme v2 verifies with one debug signer. |
| Fresh app source enrollment and onboarding on owner phone | PASS for setup state | Installed the updated APK with `adb install --no-streaming -r`, then stopped the app and removed only its six private Room/DataStore files. `pm clear` was avoided because it revoked SMS and listener permissions on the isolated probe under HyperOS. On relaunch, the first-run account form showed Bancolombia/Nequi/Nu and current balance; its Save parent was disabled with empty fields. The three installed bank packages and two previously observed SMS codes appeared in the new source store. READ_SMS/RECEIVE_SMS, listener access and MIUI autostart remained enabled; the listener was bound. The owner has not entered balances yet, so post-onboarding inbox import is NOT RUN. |

Debug APK SHA-256: `972FE5DCB4F8467E6D2688FB788E0D3465662BC590ACE9A26B61D39D7977460D`.

## Balance card, charts and review swipes — 2026-11-10

| Check | Result | Evidence |
|---|---|---|
| `:parser:test :app:testProbeUnitTest` | PASS | 91 parser tests and 52 app JVM tests. New cases cover confirmed-only gross chart data, overflow, portfolio total overflow and missing balances, and swipe eligibility for unresolved accounts, duplicates, transfers and manual rows. |
| `:app:ktlintCheck :app:detekt :app:lintDebug :app:assembleDebug` | PASS | Format, static analysis, Lint and debug APK build. |
| Final debug APK | PASS | `verify_apk.py` found no network permission; `apksigner verify` accepted APK signature scheme v2. SHA-256: `C778855682CE48E7E26C1EDF6FD091C30F171E3784498B43191139608A5B641C`. |
| Owner-phone update | PASS for install and retained permissions | Final `adb install --no-streaming -r` succeeded without clearing data. READ_SMS, RECEIVE_SMS and notification-listener access remained enabled. HyperOS changed autostart to `ignore` on each APK update; `cmd appops set app.finanzas 10008 allow` restored it. The final app process ran and its listener appeared bound afterward. |
| Home content on owner phone | PASS for visible labels | The UI hierarchy showed the new balance-card label and chart section on the installed build. FLAG_SECURE prevents an ordinary screen capture; no chart plot or large-font visual audit was performed. |
| Swipe gestures on owner financial rows | NOT RUN | No real movement was confirmed or ignored for testing. JVM policy tests and Compose compilation passed; a synthetic touch trial remains open. |

## Four Bancolombia expense formats and multiple debit cards — 2026-11-10

The owner confirmed that two debit cards belong to one Bancolombia savings
account. Database schema v4 preserves the previous card enrollment and permits
multiple card endings per account. Saving the additional ending reclassifies
untouched captured Pending expenses.

| Check | Result | Evidence |
|---|---|---|
| Parser and app JVM tests | PASS | 94 parser tests and 53 app tests. The four outgoing SMS forms, both decimal conventions and year lengths have synthetic coverage. |
| Format, static analysis, Lint, builds | PASS | `ktlintCheck detekt :app:lintDebug :app:assembleDebug :app:assembleProbe :app:assembleProbeAndroidTest` completed offline. |
| Isolated phone database tests | PASS | 11 `AndroidDatabaseTest` methods and 2 `RoomMigrationTest` methods, including v1→v4 and v3→v4. |
| Owner phone account mapping | PASS | The v4 update preserved the app data. Both enrolled card endings are attached to the same account in the account screen and the Room table. |
| Pending card purchases | PASS | Read-only aggregate database check: all 22 captured purchases with the newly enrolled card are `CONFIRMED` `EXPENSE`, have no category and have the category reminder. None remain as a Pending movement. |
| Other requested outgoing forms | PASS for currently stored captures | Read-only aggregate check shows confirmed `Pagaste` (19), `Compraste` (25), `Transferiste` (55) and `Factura Programada` (10). Counts include movements confirmed before this update. |
| Prior incomes | PRESERVED | Nine previously confirmed captured incomes have owner revision 2. The new account-save reclassification did not alter them; no Pending movements remained in this owner dataset. |
| Phone permissions and autostart | PASS at final check | READ_SMS, RECEIVE_SMS and notification-listener access were enabled; the listener was bound. HyperOS showed Finanzas enabled in its auto-start screen, which was left open. The debug APK had no forbidden network permission and passed `apksigner verify`. |

The phone update used `adb install --no-streaming -r`; no app data or permissions
were cleared. Real bank notification delivery remains unverified by this SMS
test. Debug APK SHA-256:
`FDCC2E4516454F07604C252F00FA1A411CE7B054B2F0B45D75AEF2CF69430062`.

## Not run or not established

| Check | Status |
|---|---|
| Automated Room transaction tests for the new manual counter-leg, capture deduplication and restore rollback | NOT RUN |
| Full phone CAP-01..05, UI-01..04, biometric fallback and OEM behavior | PARTIAL; see owner-phone section above. |
| SAF provider error, backup interruption, new-phone history reimport | NOT RUN |
| Schema v2 migration and signed update, MIG-01/REL-01 | Room v1-to-v2 migration PASS in the isolated owner-phone probe; release-signed update NOT RUN. |
| Release APK signing and final release permission inspection | NOT RUN |
| 30–50 reviewed real-bank corpus | NOT COLLECTED; parser coverage remains limited. |

## Release decision

The debug APK is suitable only for the planned test trial. Do not rely on real
financial data until the device and recovery gates in docs/05 pass. Passing JVM
tests does not establish Room behavior, bank coverage or capture reliability.
