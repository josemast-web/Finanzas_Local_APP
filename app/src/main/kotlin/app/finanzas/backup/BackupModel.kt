package app.finanzas.backup

import app.finanzas.data.db.AccountDebitCardEntity
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.DecisionEntity
import app.finanzas.data.db.EventAliasEntity
import app.finanzas.data.db.KeyEpochEntity
import app.finanzas.data.db.NuGoalEntity
import app.finanzas.data.db.NuPositionEntity
import app.finanzas.data.db.ParseAttemptEntity
import app.finanzas.data.db.RawMessageEntity
import app.finanzas.data.db.TransactionEntity
import app.finanzas.data.db.TransactionEvidenceEntity
import app.finanzas.data.db.TransferGroupEntity
import app.finanzas.data.db.UserOverrideEntity

/**
 * Logical backup content (docs/04). Contains sanitized evidence only. Excluded: original
 * messages, full identifiers, OTPs, Keystore keys and source enrollment (reviewed per device).
 */
data class BackupSnapshot(
    val schemaVersion: Int,
    val createdAtMs: Long,
    val appVersion: String,
    val zoneId: String,
    val currency: String,
    val accounts: List<AccountEntity>,
    val categories: List<CategoryEntity>,
    val rawMessages: List<RawMessageEntity>,
    val aliases: List<EventAliasEntity>,
    val parseAttempts: List<ParseAttemptEntity>,
    val transactions: List<TransactionEntity>,
    val evidence: List<TransactionEvidenceEntity>,
    val overrides: List<UserOverrideEntity>,
    val decisions: List<DecisionEntity>,
    val transferGroups: List<TransferGroupEntity>,
    val keyEpochs: List<KeyEpochEntity>,
    val debitCards: List<AccountDebitCardEntity> = emptyList(),
    val tags: List<app.finanzas.data.db.TagEntity> = emptyList(),
    val transactionTags: List<app.finanzas.data.db.TransactionTagEntity> = emptyList(),
    val splits: List<app.finanzas.data.db.TransactionSplitEntity> = emptyList(),
    val rules: List<app.finanzas.data.db.RuleEntity> = emptyList(),
    val rejectedPairs: List<app.finanzas.data.db.RejectedTransferPairEntity> = emptyList(),
    val budgets: List<app.finanzas.data.db.BudgetEntity> = emptyList(),
    val recurringSeries: List<app.finanzas.data.db.RecurringSeriesEntity> = emptyList(),
    val statementImports: List<app.finanzas.data.db.StatementImportEntity> = emptyList(),
    val statementProfiles: List<app.finanzas.data.db.StatementProfileEntity> = emptyList(),
    val nuPositions: List<NuPositionEntity> = emptyList(),
    val nuGoals: List<NuGoalEntity> = emptyList()
) {
    companion object {
        const val SCHEMA_VERSION = 9
    }
}

/** Typed restore/backup failures with approved reason codes (docs/13 FS-14..17). */
enum class BackupError {
    FILE_TOO_LARGE,
    DECRYPT_FAILED,
    MALFORMED_JSON,
    UNSUPPORTED_SCHEMA,
    INVALID_CONTENT,
    WRITE_FAILED,
    READ_FAILED,
    WEAK_PASSPHRASE,
    RESTORE_FAILED
}

sealed interface DecodeResult {
    data class Ok(val snapshot: BackupSnapshot) : DecodeResult

    data class Failed(val error: BackupError, val detail: String) : DecodeResult
}

/** Counts shown before the owner confirms replacement (docs/12 F11 step 3). */
data class BackupSummary(
    val accounts: Int,
    val transactions: Int,
    val evidence: Int,
    val firstMovement: String?,
    val lastMovement: String?
)

fun BackupSnapshot.summary(): BackupSummary {
    val dates = transactions.map { it.occurredAt }.sorted()
    return BackupSummary(accounts.size, transactions.size, rawMessages.size, dates.firstOrNull(), dates.lastOrNull())
}
