# Backup and restore contract

Theme, default views, reminder schedules, expected amounts, thresholds,
alert state and the Nu time margin are device-local preferences outside
the logical backup. The Nu goal and allocations remain in the encrypted backup.

Destinations reuse the existing normalized merchant field, including abbreviated
names. Backups and CSV therefore include these labels. Logos are app resources
and permission states come from the OS. No format or Room version change.
Status: encrypted logical export and validated Room restore are implemented;
in-memory Room rollback/replacement tests passed on the owner phone. SAF provider,
process interruption and full recovery tests remain open (docs/15).

## Two independent versions
`envelopeVersion` describes cryptography. `schemaVersion` inside the encrypted JSON
describes domain data. Do not confuse either with Android versionCode or Room's
internal schema number. Reject unsupported future versions without changing live data.

## Envelope version 1
The reference byte layout uses big-endian integers:
`magic(4) | version(1) | kdfId(1) | iterations(4) | salt(16) | nonce(12) | ciphertext+tag`.
Magic is ASCII FZBK, version is 1, KDF ID is 1. Header size is 38 bytes. The full
header is AES-GCM additional authenticated data. AES key size is 256 bits; tag size
is 128 bits. Each encryption generates a new 16-byte salt and 12-byte nonce.

PBKDF2-HMAC-SHA256 uses 600,000 iterations for new version-1 files. The reader accepts
600,000 to 1,000,000 iterations and caps plaintext size at 32 MiB. These are proposed
limits to control memory and malicious KDF cost. Benchmark on the target device,
off the main thread. OWASP's PBKDF2 guidance is a reference for choosing a baseline,
not an Android-backup certification [S11]. Do not silently lower the work factor.

Read at most the permitted file size BEFORE allocating the full file; the Kotlin
ByteArray utility cannot protect a caller that already loaded a huge input. Decrypt
and authenticate the complete content before parsing JSON or modifying data. Use a
strong owner-selected passphrase. The reference requires 16-1024 characters for new
backups; length alone does not guarantee entropy. It permits 1-1024 characters when
reading a backup. Do not silently normalize Unicode passwords. A lost password has no recovery backdoor.

## Logical JSON content
Include schemaVersion, createdAt, appVersion, default zone/currency, account IDs and
opening balances, categories/rules, transactions, sanitized evidence, source trust
configuration where safe, evidence links, transfer groups, user overrides, decisions,
and historical fingerprint key-epoch labels. Preserve stable domain UUIDs.

Do not include original messages, full identifiers, OTPs, signing keys, device lock
secrets or the non-exportable Android Keystore fingerprint key. Disable restored
source enrollment until it is reviewed on a new device. The old keyed fingerprints
remain historical identifiers, not recomputable new-device keys.
Logical schemaVersion 5 includes merchant, exclusion, category style/parents, tags,
transaction tags and splits, in addition to the version-4 content. Version 4 includes `account.openingAt` and `debitCards` aliases.
The reader accepts schemaVersion 1 and derives midnight from each account's
`openingDate`; versions 1 and 2 have no card mapping. Version 3 moves the single
`account.debitCardLast4` suffix into an alias row. Versions 1-4 migrate missing v5 fields to safe defaults and empty tables. Future versions are rejected.
Encrypted envelope version 1 is unchanged. Older APKs may reject a version-5 backup.
Rehearse restore with the installed version before relying on imported history.

## Consistent export
Pause ledger-changing jobs or take a consistent Room transaction snapshot. Export
logical data, not an open SQLite file copied without its WAL. Serialize inside a
bounded pipeline, encrypt in private memory and write to a user-selected document.
Report completion only after the stream has closed successfully. Delete an incomplete
document when the provider permits it, but do not promise this always succeeds.
CSV is a separate lossy plaintext export, not a restore format. Neutralize formula
prefixes in free-text cells and document the CSV encoding/column format [S12].

## Restore algorithm (implemented locally; device tests remain)
1. Require authentication and explicit replace confirmation. MVP does not merge backups.
2. Suspend capture identity, evidence, ledger, account and category writes behind a
   single restore lock. Record the
   maintenance interval; notification history missed during it may not be recoverable.
3. Read bounded input; validate header/KDF/version and authenticate/decrypt in memory.
4. Decode a versioned JSON model with strict required fields and resource limits.
5. Validate UUID uniqueness, references, currency, amounts, enums, transfer constraints,
   dates, text lengths, privacy invariants and version migration rules.
   Privacy validation accepts only canonical sanitized Bancolombia transfer/payment,
   debit-purchase and scheduled-bill
   and the two documented Nu/Nequi notification evidence forms. Canonical local
   transaction times may include seconds; old minute-only backups remain valid.
6. Build and validate a staging database, or equivalent validated in-memory model.
   Do not replace/delete the live database before validation is complete.
7. Replace domain tables inside one live Room transaction with foreign keys enforced,
   using dependency-safe delete/insert order. A rollback must preserve the prior ledger.
8. Reopen/refresh readers, check counts and totals, then mark success and release the lock.
9. Remove temporary material and resume workers. A failure reports a code and keeps
   the prior ledger. Keep a pre-restore encrypted backup when practical.

Do not implement a naive file swap while Room still has an open connection. Test
process interruption both before and during commit. No destructive migration fallback
is permitted; commit Room schemas and test supported migration paths [S8].

## New-phone duplicate policy
The device fingerprint key is not included in backups. After restore, existing ledger
IDs and decisions remain intact, but inbox-native IDs belong to another installation.
Start in manual/new-events mode. Historical reimport requires a preview and explicit
reconciliation; do not assume old HMACs will match. See the data contract.

## Mandatory restore tests
Correct password round trip; wrong password; tampered header/payload; truncation;
unsupported version/KDF; excessive work factor/file size; malformed JSON; duplicate
IDs; missing account/category; invalid transfer; old schema; interrupted write; current
ledger unchanged on failure; overridden/ignored records retained; equivalent totals.

V5 validation rejects invalid category trees/style keys, noncanonical merchants,
case-insensitive duplicate tag names, duplicate/missing tag links, orphan/duplicate
split rows, nonpositive or overflowing splits, unequal sums and split transfers.
Restore clears classification children before ledger/category parents and inserts
root categories before child categories, all inside the existing restore lock and
Room transaction. Owner merchant overrides (including null), reporting exclusions,
assignments and allocations are retained.

CSV retains R7: UTF-8 BOM, semicolon separator, CRLF, decimal comma, positive amount
and separate type. Appended columns: `merchant`, `tags` (names sorted and joined by `|`),
`excluded` (true/false), `split_index`. Unsplit rows use index 0; split rows use 1..N
and their line amount/category/note. Excluded movements are still exported. Formula
neutralization applies to merchant and tag text as well as existing free-text fields.

Automation v6 extends logical schemaVersion to 6 with `rules` and `rejectedPairs`.
Readers for versions 1-5 supply empty automation lists. Rules are validated against
allowed condition/action fields and existing category/tag IDs; rejected pairs
require distinct existing movement IDs. Restore/export retain proposals, application
reasons and owner decisions. Both new tables share the existing atomic replacement
and restore lock. The encryption envelope and KDF are unchanged.

## Control and planning v7

Logical schemaVersion 7 adds required arrays `budgets`, `recurringSeries`,
`statementImports` and `statementProfiles`. Versions 1–6 decode to empty
planning arrays and keep the existing migration defaults. Envelope version 1 is
unchanged. Validation checks unique category budgets, positive limits, valid
series cadence and dates, account-scoped unique statement hashes and canonical
CSV mappings. The four tables are replaced inside the existing atomic restore
transaction. Import hashes continue to prevent duplicates after restoration.
Original statement files, header text and external provider URIs are excluded.

Logical schemaVersion 8 recognizes metadata-only EMAIL evidence and preserves
its native Message-ID digests in the existing alias array. The v8 reader accepts
v1–v7 backups. It uses encryption envelope v1 and Room schema v7.

## Nu allocations and savings plan

Logical schema v9 requires nuPositions and nuGoals. Logical v1–v8 read as
empty lists for both. Validate owned Nu account references, position UUIDs,
names, positive amounts, maturity by kind, checked sums and one valid plan
per account. Preserve a later balance shortfall for review. Replace both tables
in the existing atomic transaction. The encrypted envelope remains v1. Service
reminder status is device-local. Allocations and forecasts are absent from CSV.
