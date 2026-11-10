# Phase 0 local baseline and phone trial

Status 2026-11-09: the local Gradle gate, APK network-permission check, four
in-memory Room instrumentation tests and a synthetic manual-entry smoke trial
passed on the owner's Android 16 phone (docs/10 and `docs/device_trial_results.txt`).
The Phase 0 capture exit gate remains OPEN: no bank SMS or notification capture
has been tested on this phone.

## Local baseline

The project has `:app` and `:parser`, Gradle wrapper scripts, pinned dependencies
(`gradle/libs.versions.toml`) and the quality tools. Use the commands in docs/07
or `tools/phase0_checks.ps1` before installing. Record the SHA-256 of the exact
APK installed. The current artifact is a debug APK, not a signed release.

## Phone trial

Use a test account and data. In Android Studio, select the connected phone and
Run `app`, or install `app/build/outputs/apk/debug/app-debug.apk` with
`adb install --no-streaming -r`. This phone intermittently rejected streaming
installs and rejected the Gradle test runner's `-g` install. For instrumentation,
use `tools/run_device_tests.ps1` instead of `connectedDebugAndroidTest` on this phone.
Do not uninstall between trials: uninstalling deletes local app data. On Android
versions that restrict sideloaded permissions, record the restriction and use only
the operating system's own app settings.

| Test | Action | Record |
|---|---|---|
| CAP-01 | Grant SMS and notification access in Ajustes > Captura. Register a sender code or bank app observed on this phone in Ajustes > Fuentes. Receive one supported bank event. | Permission/listener state, source key type, callback result, Pending state and diagnostics count. Do not paste the message body. |
| CAP-02 | Deny then revoke each capture permission; return to the app. | No crash or false success; manual entry remains usable. |
| CAP-03 | Test reboot, force stop followed by relaunch, and locked-screen delivery. | Gaps and reconnect behavior for this phone/OEM. |
| CAP-04 | Observe a notification update/group and redacted content if available. | No invented content or duplicate confirmed operation. |
| CAP-05 | Receive an ordinary SMS from an unregistered sender. | No confirmed movement; diagnostics behavior. |
| SEC-02/03 | Inspect exported components and system backup/device-transfer behavior on this install route. | Observed behavior, platform/build and limitations. |
| UI-02 | Authenticate on launch and after five minutes in the background; test device credential fallback. | Lock and recents behavior. |

Record the phone model, Android build, target SDK, installation route, APK hash,
debug certificate, test ID, observed result and evidence location using the
template in docs/05. No full SMS body, account number, OTP or signing secret belongs
in the report. The owner-only `PASOS_MANUALES_PENDIENTES.txt` has an additional
Spanish checklist locally; it is not part of the Git repository.

## Gate

Local build, instrumented Room checks and a synthetic UI smoke do not close
CAP-01..05 or the SAF backup recovery gate. Keep real-data reliance blocked until
the remaining phone results and restore rehearsal in docs/05 are recorded. Current
implementation gaps are in docs/15.
