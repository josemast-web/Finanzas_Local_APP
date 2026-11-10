# Sources and change traceability
Prepared 2026-10-27. User material and external verification have different roles.
Project choices (retention, size limits, confirmation policy, scope and phase order)
are proposed engineering decisions, not Android requirements or bank facts.

## User-supplied baseline
U1: medidas de seguridad.txt - eight security topics and code fragments.
U2: Principios de diseño.docx - principles, architecture, data model, stack, build phases,
and sharing plan.
U3: CLAUDE.md - development contract and security rules.
U4: datos.txt - transfer parser, amount conversion and two fixture structures.
U5: The_Vibe_Coding_Blueprint.pdf - generic documentation templates (PRD, design system,
architecture, database, security, code style, testing, agent rules, UX flows). Used in
revision 1.1 for structure only; its web/API/auth content does not apply to this app.

U1, U2 and U4 are owner-only local references and are excluded from Git. The
versioned specifications and synthetic fixtures below carry the implementation
contract for collaborators.

The supplied files did not contain a complete Android project, Gradle build, release
APK, Room implementation, validated source allowlist, full corpus or device results.
The active files replace the original instructions. The original content is not
copied into an archive folder because it contains contradictory guidance/examples.

## Correction map
| Original issue | Corrected location |
|---|---|
| Unredacted raw body versus masking requirement | CLAUDE.md; security section 4; data contract. |
| Masking loses phone-classification information | UNKNOWN kind; MessageMasker; parser fixtures. |
| A 10-digit shape is treated as confirmed phone/bank identity | No shape-only identity claim; explicit future enrollment. |
| Hash conflates capture and operation identity | EventIdentity; aliases; two-level reconciliation. |
| Equal amount/time auto-confirms own transfer | Confirmation gate and ambiguous-match handling. |
| Truncated decimals and unchecked multiplication | AmountNormalizer strict validation and overflow tests. |
| Missing normalize() and partial class fragments | Complete reference/core files with local test runner. |
| Invalid stated date silently falls back | DateNormalizer and explicit failure. |
| Launcher omitted from exported exceptions | Android manifest and development contract. |
| Notification service unnecessarily exported | exported=false template with system binding permission [S3]. |
| Backup exclusions omit paths/domains | Complete XML templates and device verification gate. |
| OTP bodies retained | Pre-persistence drop or metadata-only review. |
| Release errors accept arbitrary text/Throwable | Enum-only debug AppLog. |
| Crypto example has no version/size/KDF header | Versioned authenticated envelope; separate restore contract. |
| Backup/restore deferred behind charts | Phase 4 before real-data reliance. |
| Free/unlimited cloud build assumed | Local default; hosted-service quota caveat. |
| Broad financial claims from partial capture | Confirmed-versus-pending summaries and estimated balances. |

## External primary sources
Source IDs used in the guides resolve here. Consult the live documentation again
when choosing the Android toolchain or distributing the app.
### S1 - Android Manifest permissions
https://developer.android.com/reference/android/Manifest.permission
Use: Restricted READ_SMS and RECEIVE_SMS permissions.

### S2 - Android Auto Backup
https://developer.android.com/identity/data/autobackup
Use: Backup exclusions, device-transfer caveats and current transfer-mode syntax.

### S3 - NotificationListenerService
https://developer.android.com/reference/android/service/notification/NotificationListenerService
Use: Binding permission, exported=false example, active-notification behavior.

### S4 - Storage Access Framework
https://developer.android.com/training/data-storage/shared/documents-files
Use: User-chosen local/cloud providers and exported-document lifetime.

### S5 - Build from the command line
https://developer.android.com/build/building-cmdline
Use: Local builds and requirement for release signing.

### S6 - Intents and intent filters
https://developer.android.com/guide/components/intents-filters
Use: Explicit exported attributes and launcher activity entry point.

### S7 - Android 15 behavior changes
https://developer.android.com/about/versions/15/behavior-changes-all
Use: Sensitive/OTP notification restrictions and stopped-state behavior.

### S8 - Room database migration
https://developer.android.com/training/data-storage/room/migrating-db-versions
Use: Schema export, migration tests and destructive-fallback risk.

### S9 - Show a biometric authentication dialog
https://developer.android.com/identity/sign-in/biometric-auth
Use: Authentication integration and API-level compatibility.

### S10 - Android security risks: secure flag and tapjacking
https://developer.android.com/security/fraud-prevention/activities
Use: FLAG_SECURE as a protection layer, not an absolute guarantee.

### S11 - OWASP Password Storage Cheat Sheet
https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html
Use: PBKDF2 work-factor reference; not an Android backup standard.

### S12 - OWASP CSV Injection
https://owasp.org/www-community/attacks/CSV_Injection
Use: Spreadsheet formula hazards in untrusted text fields.

### S13 - GitHub Actions billing
https://docs.github.com/en/billing/concepts/product-billing/github-actions
Use: Private-repository quotas and possible overage charges.

### S14 - Android limited distribution
https://developer.android.com/developer-verification/guides/limited-distribution
Use: Free limited-distribution account; up to 20 explicitly authorized devices.
