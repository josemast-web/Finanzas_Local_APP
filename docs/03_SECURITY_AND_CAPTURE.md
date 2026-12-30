# Security, privacy and capture

The spending channel uses the Android notification tone with high importance.
Only the level and a prompt to open the app appear outside the lock. The guide
links to the channel settings. No exact alarm, volume override or additional
permission. Expected amounts and thresholds remain in private preferences.

For the owner's six-month SMS review, the only new retained value is an
abbreviated payee in the existing merchant field for validated key transfers.
It is absent from evidence, logs and notifications. Brand selection compares
whole tokens locally. The app never calls a logo service. The permissions
guide requests SMS receipt, history and reminders one at a time, and opens
Android settings for notification listening. It grants nothing automatically.
HyperOS autostart requires manual verification in the manufacturer's UI.
Status: the debug APK permission/component manifest was inspected on 2026-11-09.
A synthetic big-text and inbox-style shell notification reached the isolated probe app's listener and
sanitizer on the owner's Android 16 phone. Real bank capture, SMS history and reboot
recovery remain unverified.

## Security boundary
Protect against unintended capture, accidental disclosure, repeated processing and
loss during updates. Do not claim protection against a compromised OS, root, a
malicious keyboard, authorized screen recording by another device, or copies the
user exports. App lock and FLAG_SECURE are defense layers, not database encryption.
Keep financial storage in private credential-protected storage. No direct-boot
financial capture is required by the MVP. Review database encryption separately
when the threat model requires it. [S9, S10]
Resumen's eye control hides its figures and charts in local UI state. It neither
changes stored amounts nor disables the existing app lock or FLAG_SECURE.

## Native components
The template intentionally permits only the launcher and protected SMS receiver
as exported app entry points. The notification listener is exported=false and uses
the system binding permission, consistent with Android's example [S3, S6]. Confirm
all merged components, including those added by libraries. Newer cross-platform transfer modes require
separate configuration review; a missing mode section must not be assumed to
disable that mode [S2]. The app has the referenced activity, receiver and service.
The final debug APK manifest has only the launcher and protected SMS receiver
exported; Compose PreviewActivity and the profile installer receiver were removed.
Runtime component and capture behavior still need testing on the intended route.

The reminder receiver (docs/12 F19 and F20) is exported=false. It handles the app's own
alarms and system boot, update and clock broadcasts. POST_NOTIFICATIONS and
RECEIVE_BOOT_COMPLETED are shared by payroll and services. Private notifications
name the service type only, without provider, amount or account. The last answered
and notified months per reminder are outside the backup.

Nu breakdowns and goals are private Room records included in encrypted backups.
Avoid personal identifiers in names. Names reject controls and more than four
digits. No source documents, credentials, account identifiers or certificates
are needed for the breakdown. The account link is the existing local UUID.

## Phone capture trial
Record device/model/build, target SDK, APK hash, signature, installation route,
permission status and actual callback result. Test after a normal install, reboot,
force stop followed by relaunch, screen lock, permission denial/revocation and
notification access changes. Do not assume an emulator result proves OEM behavior.

READ_SMS and RECEIVE_SMS are restricted permissions; their availability also depends
on installer allowlisting [S1]. Android 15 can hide OTP-sensitive notification
content from untrusted listeners [S7]. Handle unavailable content without bypassing
protection. `getActiveNotifications()` is not a historical inbox [S3]. Keep manual
entry and a clear capture-status screen available.

On a fresh first launch, the app enrolls the four Bancolombia SMS sender codes
observed on the owner's phone and the exact Bancolombia, Nequi and Nu package
names only if those packages are installed. This is a source filter, not proof of
bank authenticity. Android notification-listener access still requires the owner's
system approval. Removing a source manually is preserved after onboarding.

The app requests and displays RECEIVE_SMS and READ_SMS separately. History search
reads addresses and counts only; import reads bodies only for enrolled senders in
memory and sends them through the live sanitizer. The app never reads RCS or Android's
notification history. Android's battery-optimization exemption screen is linked,
but no direct exemption permission is requested. HyperOS has its own autostart and
battery controls; the owner must enable them for the main app. The probe listener
was initially rejected by HyperOS until autostart was allowed. A persisted listener
connection from a previous process is not treated as a live connection.

## Safe ingestion
Never log the transient original body. Bound input length before regex matching.
Reject unknown encodings/oversized bodies with generic metadata-only errors. Use
known-template sanitizers that preserve amount/date text but remove complete
identifiers and unnecessary free text. Unknown content is not safe merely because
one phone regex found no match. Approval in Pending is not a substitute for privacy
validation: the body still must be safe before storage.

For the two supported outgoing notification examples, the listener reads title and
visible body together in memory. The Nequi template requires the success title and
matching explanatory body; the Nu template requires the amount title and a matching
Bancolombia recipient-body structure. The sanitizer reconstructs bank, action and
amount only, dropping the Nu recipient. Unmatched text, title-only content and
other actions are metadata-only. Source selection uses the owner's enrolled package,
not an app name or bank prefix in the notification. These examples do not establish
coverage for other Nu or Nequi notification formats.

Since parser v2 (2026-12-09) other Nu/Nequi wordings are accepted only when the text has
one action verb (sent, received, paid/purchase) and exactly one currency amount, no
failed/requested/promotional wording, no security-code wording and no standalone 6-8
digit run. Evidence is rebuilt as `<Bank>: <Enviaste|Recibiste|Pagaste> $amount`; names,
merchants and free text are dropped. This coverage is synthetic, not a verified bank
format, so income and payments from it always require owner review.

Bancolombia service notices without money movement (card on/off, limit changes,
enrollments, scheduled-bill setup, card expiry) are recognized by explicit templates
without a currency marker and discarded without storage, like OTPs.

Known OTP/security-only messages are discarded. When a message combines financial
and security content, do not apply a broad `contains("codigo")` rule that silently
loses a payment. Use a dedicated validated template or metadata-only Pending.
The reference OTP rule is deliberately narrow; it does not cover every OTP format.

The Bancolombia SMS payment sanitizer matches the reviewed `Pagaste $amount a
merchant desde tu producto last4 el dd/MM/yyyy HH:mm:ss` structure, with or without
the bank prefix and with the optional support footer. It reconstructs evidence without
merchant or support phone. An unsupported footer, extra security text, invalid
amount or invalid bank-text time cannot become a confirmed expense. The transfer
examples from the second screenshot retain the existing `Transferiste` template;
their full destination identifier and support phone are masked/removed. These
screenshots establish structure, not authentication of the enrolled SMS sender.
The owner-supplied `Compraste` and `Factura Programada` structures use CO amount
format regardless of the US setting used for `Pagaste` and `Transferiste` on the
same sender. Their evidence sanitizers remove merchant and bill reference; only a four-digit
card or account suffix, amount and bank date/time survive in the evidence body.
Under the owner D03 amendment, Pagaste/Compraste also return a normalized merchant
separately for the movement; it is included in logical backups and explicit CSV.
Original SMS and help numbers are still never stored. A debit purchase needs
an explicit, unique card-to-account mapping. Unsupported text remains metadata-only.
The owner's inbox also showed exact help-footer variants: two contact numbers after
`Compraste` or `Pagaste`, `Inquietudes number/number` after a scheduled bill, and
`Con Bre-b es de una y gratis` or `Con llaves es de una y gratis` after an outgoing
transfer. Those footers are removed before persistence. Sender codes 87400 and
85286 were observed in addition to the previously enrolled 85540 and 85784;
890503 was not enrolled because the observed text did not start with the reviewed
Bancolombia structures. These are source filters, not bank authentication.

## Retention defaults (proposed, not bank requirements)
| Data | Default |
|---|---|
| Original body / full identifiers | Memory only; never persist. |
| Recognized OTP/security body | Discard immediately; at most aggregate counters. |
| Unsupported/suspicious message | Metadata only; suggest review/cleanup after 30 days. |
| Sanitized evidence for confirmed transactions | 12 months, configurable; explain reprocessing tradeoff. |
| Transactions / user decisions / minimal event aliases | Keep until explicit user deletion. |
| Temporary plaintext backup data | Memory only; best-effort buffer clearing; no guarantee of JVM memory erasure. |
| Explicit exports / encrypted backups | User-managed; app does not guarantee erasure from another provider. |

Deleting the app does not erase files the user exported through the system picker
[S4]. Purging tombstones can allow old evidence to be imported again; warn first.

## Local diagnostics
The counter of notifications from unenrolled apps is written in groups of 50, so up to 49
counts may be missing from diagnostics. Enrolled captures are always written immediately.

Show last successful capture, last import, listener connected/disconnected, permission
states, parser version, pending counts and last successful backup/restore test.
Do not show a success indicator when no capture route has been tested. Redacted
notifications and unavailable permissions are explicit states, not silent zeros.

## Build/release controls
Use the provided no-network APK check on the exact distributed artifact, signature
verification, local tests and the manual release checklist. Keep signing material
out of Git. Inspect staged files and history if a secret has ever been committed.
A repository scan is supplementary, not a privacy guarantee.

## Explicit fixture export (D30)
The owner authorized a separate fixture-only mask on 2026-11-16. Unsupported SMS
remain metadata-only in ingestion. The fixture method cannot authenticate, parse or
create a movement. Export starts from the already masked on-demand review list and
removes all Unicode digit code points, email addresses and links; account suffixes,
amounts and dates therefore contain no digits either. Sender and native timestamps
are absent from the JSON shape. Names and alphabetic references can remain: the
editable preview and explicit review checkbox are mandatory before SAF launch.
Editing remasks and revokes the prior review. Draft/approved text stays in memory,
never saved state; recreation loses approval and prevents writing unreviewed content.
The file is plaintext and owner-managed, with empty expected values for completion.
Provider/cancellation failures never claim success; a partial masked file may remain.

Email JSON uses a user-selected local SAF document grant and an 8 MiB limit. The importer ignores mail bodies, attachments, headers unrelated to
identity/time, and arbitrary counterparty text. It retains only validated ledger
fields, fixed labels, source time and a digest of the native Message-ID in Room
and logical backups.
