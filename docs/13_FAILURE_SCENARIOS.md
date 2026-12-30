# Failure scenarios and expected behavior

If Android blocks spending notifications, keep the active-cycle card available.
Recheck on return and after ledger changes. Do not create an alert when net
expense cannot be computed safely. A disabled or silenced channel, Do Not Disturb
and OEM restrictions can prevent sound. Do not change the system volume.

Unclear or unavailable SMS destinations remain unnamed. Ambiguous brand matches
use initials. Denied permissions leave manual entry available. Guide actions
offer app details if a manufacturer-specific settings page is unavailable.
A disabled channel still requires review even if the notification permission
was granted. Autostart is never reported as enabled by inference.
Revision 1.5 | 2026-11-09 | Status: behavior contract; local checks and an
in-memory restore rollback phone test are in docs/10. Other device failure
scenarios remain untested.
The app has no network and no backend, so failures are local: permissions, OS
process management, storage, keys, files and data validity. This table states what
the app must do. Device behavior varies by OEM; confirm each item on the actual phone.

General rules:
- Fail closed: an uncertain state never becomes a confirmed transaction or total.
- Never destroy data to recover (no destructive Room fallback, no silent wipe).
- Every failure has an approved ASCII reason code for diagnostics. No message bodies,
  amounts, identifiers or exception text in logs (CLAUDE.md, AppLog).
- Manual entry stays available whenever the database itself is usable.

| ID | Scenario | Expected behavior | User-visible result | Test |
|---|---|---|---|---|
| FS-01 | SMS permission denied or revoked | Stop SMS capture; keep all data; re-check state on resume. | Banner "Captura SMS sin permiso". | CAP-02 |
| FS-02 | Notification listener disconnected or killed by OEM battery policy | Record disconnect time; request rebind where the API allows; do not backfill from active notifications as history. | Diagnostics shows last connected time and a capture-gap warning. | CAP-03 |
| FS-03 | Notification content redacted (Android 15 OTP protection) | Metadata-only Pending with reason REDACTED; no guessing. | "Contenido no disponible". | CAP-04 |
| FS-03A | Nequi/Nu notification has only a title, a changed body, or an unsupported action | Store enrolled-source metadata only; no amount or recipient text persisted. | Pending metadata-only review; totals unchanged. | CAP-07, PAR-07 |
| FS-04 | Message from an unenrolled sender | Pending UNKNOWN_SOURCE; totals unchanged. | Pending item with reason. | CAP-05 |
| FS-05 | Sanitizer cannot prove the body is safe | Persist metadata and reason only. | Pending metadata-only item. | SAN-02, SAN-03 |
| FS-05A | Bancolombia `Pagaste` SMS has an unsupported footer, extra security text, unsupported merchant form, or invalid stated time | Persist only safe evidence when the full structure matches; otherwise metadata-only, with invalid date/amount marked parse failure. Never use source time to repair invalid bank time. | Pending review; confirmed totals unchanged. | CAP-08, SAN-05, PAR-08 |
| FS-05B | `Compraste` card suffix has no unique owned-account mapping, or `Factura Programada` has invalid amount/date | Keep the transaction Pending for unresolved account; invalid parsed fields do not create a confirmed movement. | Owner can link the card or review the metadata. | CAP-09, SMS-R1 |
| FS-06 | Parser failure (amount, date, currency, overflow) | Store parse_attempt with reason; no transaction. | Pending with parse reason. | PAR-02..04 |
| FS-07 | Same event delivered twice or concurrently | Unique constraint wins; one evidence row and one transaction. | Nothing duplicated. | DED-01, DED-05 |
| FS-08 | Process death during ingestion | Evidence insert is atomic; worker retries from database IDs only. | No partial transaction. | DED-05 |
| FS-09 | Fingerprint key in Keystore unavailable or invalidated | Create a new key epoch; never reuse or export the old key; mark fallback-identity events for review. | Diagnostics notes the new epoch. | KEY-01, BAK-05 |
| FS-10 | Biometric unavailable or enrollment changed | Fall back to device credential where supported; never bypass the lock. | Lock screen asks for device credential. | UI-02 |
| FS-11 | Database open failure or corruption | Do not recreate or wipe. Stop data screens; offer restore from backup; preserve the file. | Error screen with restore option and code. | BAK-04 |
| FS-12 | Room migration failure after update | Block data access; keep the original database file; no destructive fallback. | Error screen; previous APK and backup recovery documented. | MIG-01 |
| FS-13 | Disk full during insert | Transaction rolls back; capture metadata kept only if it fits. | Storage warning. | BAK-04 |
| FS-14 | Disk full or process death during restore | Validated logical rows replace the live rows in one Room transaction; rollback preserves the prior ledger. | Restore failed, data unchanged. | BAK-04 |
| FS-15 | Wrong backup passphrase, tampered or truncated file | Authenticated decryption fails; nothing written. | "No se pudo abrir el respaldo". | BAK-01 |
| FS-16 | Backup from a newer app schema | Reject before any write. | Message asks to update the app first. | BAK-03 |
| FS-17 | SAF provider unavailable or URI permission revoked | Report failure; no success timestamp update. | Error with retry. | BAK-04, SEC-05 |
| FS-18 | Device clock or time zone changed | Reporting uses bank text time in America/Bogota; capture time stored separately. | No date shift in summaries. | PAR-04 |
| FS-19 | Summary arithmetic overflow | Checked arithmetic raises a controlled error. | Error state on the total, not a wrapped number. | LED-02 |
| FS-20 | Update APK signed with a different key | Android rejects the update; data remains with the installed app. | Release checklist prevents it. | REL-01 |
| FS-21 | Phone lost or reset | Recover only from an owner-held encrypted backup and passphrase. | Documented recovery rehearsal. | REL-02 |
| FS-22 | READ_SMS denied or inbox provider unavailable | Do not scan/import; preserve ledger and show READ_SMS_DENIED or SMS_PROVIDER_UNAVAILABLE/ERROR. | Import action disabled or explicit code. | HIST-01/02 |
| FS-23 | Sources/opening dates/inbox change after preview | Reject the stale preview and ask for another scan. | PREVIEW_STALE. | HIST-02 |
| FS-24 | Inbox contains more than 3,000 eligible rows | Do not start a bulk import without a bounded plan. | TOO_MANY_SMS. | HIST-02 |
| FS-25 | HyperOS blocks listener autostart | Show disconnected on a new app process even if prior stored status was connected; on each resume request a rebind, then refresh the app's own listener component; guide owner to autostart and battery settings. The PC install scripts restore and verify autostart after an update. | Banner on Resumen with last connection time, leading to the rebind action in Captura. SMS autostart blocking is not detectable and is not claimed. | CAP-03 |
| FS-29 | No backup recorded, or the last one is 30 or more days old | Remind only; never block use or create a backup without the passphrase. | Banner on Resumen that opens Respaldo. | BAK-06 |
| FS-30 | Payroll notification blocked: permission denied, OEM autostart block, force stop or phone off on day 30 | Do not mark the month as notified; retry on the next app start within the window. | Notice on Resumen for up to 10 days after the due date. | NOM-02 |
| FS-31 | Service notifications disabled or permission changes during delivery | Keep the month unmarked and retry on resume within three days. | Resumen keeps service dates and links to Android settings. | BILL-02 |
| FS-32 | Nu allocation exceeds the current estimate, or an edited row changed | Reject invalid or stale saves and keep existing entries. Allow reducing or removing an allocation. | Review message, no invented available amount. | NU-02 |
| FS-33 | Invalid plan or arithmetic overflow | Never book or display a wrapped projection. | Prompt to check dates and amounts. | NU-03 |
| FS-34 | Undo or restore after the row changed again | Leave the newer state untouched. | Message that it could not be undone. | UND-02 |
| FS-35 | Lock, rotation or process death with an unsaved form | Lock and rotation keep it in process memory; process death drops it. Never write it to saved state. | Form reappears after unlocking, or opens empty. | UI-08 |
| FS-26 | Chart data has an invalid date or checked total overflows | Do not draw a plausible graph or change totals; show chart unavailable. | "No se pueden calcular las gráficas". | UI-05 |
| FS-27 | Swipe attempts to confirm an unresolved, duplicate or unpaired transfer | Disable the shortcut; keep the row for detail review. Ignore requires a second tap. | Row remains in Pendientes. | UI-06 |

Open questions:
- Whether FS-11 should offer a read-only export of an undamaged subset (deferred).
- Exact OEM battery-optimization guidance for the selected phone (record in docs/05 device log).

## Fixture export failures

| ID | Scenario | Expected behavior | User-visible result | Test |
|---|---|---|---|---|
| FS-28 | Fixture SAF provider denied/unavailable, write/close failure, or activity recreation while choosing destination | No success until close; lost in-memory approval prevents writing; retry requires preview/review again. A partial masked file may remain. | Explicit retry message; cancellation does not claim a save. | FIX-01 |

Statement provider failures and malformed CSV show a local error before any write.
An account-scoped duplicate hash is refused. If a ledger change invalidates the
preview, the commit writes nothing and the owner must review the updated
comparison. Budget arithmetic overflow shows the unavailable total state.

The importer rejects oversized or unreadable email JSON files before preview. Invalid
records are counted in the preview. A database change that alters the review
requires confirmation of the refreshed preview. A commit error rolls back the
full batch and presents a retry message.
