# Local build and release preparation

Status: Android project present. Exact versions are pinned in
`gradle/libs.versions.toml`; no hosted service or paid tool is required at runtime.
The first SDK/dependency download needs network access. An offline build works
only after all artifacts are cached.

## Windows local gate

From the project root, run in this order:

```powershell
.\gradlew.bat :parser:test :app:testProbeUnitTest
.\gradlew.bat ktlintCheck detekt
.\gradlew.bat :app:lintDebug
.\gradlew.bat :app:assembleDebug
python tools/verify_apk.py --aapt2 PATH_TO_AAPT2 --apk app/build/outputs/apk/debug/app-debug.apk
```

`tools/phase0_checks.ps1` runs the same local gate and reports an APK SHA-256.
The `probe` build is an isolated test app (`app.finanzas.probe`) on the phone;
`tools/run_device_tests.ps1` resets only that package and posts synthetic
notifications. The owner app remains `app.finanzas`.
The inspector fails closed on missing tools, unrecognized AAPT2 output or forbidden
INTERNET/ACCESS_NETWORK_STATE permissions. A debug APK passing this check still
needs device capture, lock, backup and update tests (docs/05, docs/14).

Run `python tools/test_verify_apk.py` for the inspector's own unit tests.
Parser cases run under Gradle/JUnit 5 (`:parser:test`). The former `reference/`
folder and `check_reference.py` were removed in 1.6; their cases live in `:parser`.

## Release signing and recovery

`assembleRelease` does not prove an APK is signed. Before distribution, configure
local signing with credentials outside the repository, inspect the final APK with
the permission gate and Android `apksigner`, and test installation as an update
over the previous signed version without uninstalling. Keep the signing keystore,
an encrypted offline recovery copy and a known-good encrypted data backup in
owner-controlled storage. Record the certificate, package, version and APK hash.

No release signing or update rehearsal has been recorded. See docs/05 REL-01/02.

## Cost and privacy

The app uses no network permission, server, paid API, account registration,
analytics or runtime AI. Hardware, electricity and initial tool downloads can
still have costs. CSV is plaintext and user-managed; encrypted backups remain
user-managed once exported through the system picker. Do not upload real bank
messages, app databases or signing material to a hosted build or AI service.
