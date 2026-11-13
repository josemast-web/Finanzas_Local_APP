package app.finanzas.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import app.finanzas.parser.CaptureSource
import app.finanzas.parser.TxType

// Durable identities are UUID strings. Amounts are Long COP minor units, always positive.

@Entity(tableName = "account", indices = [Index("last4"), Index("debitCardLast4")])
data class AccountEntity(
    @PrimaryKey val id: String,
    val label: String,
    val type: AccountType,
    val owned: Boolean,
    val bankId: String?,
    val last4: String?,
    val currency: String,
    val openingBalanceMinor: Long,
    val openingDate: String,
    val archived: Boolean,
    val createdAtMs: Long,
    @ColumnInfo(defaultValue = "''") val openingAt: String = "${openingDate}T00:00:00",
    /** Legacy v3 column, copied into account_debit_card by v3-to-v4 migration. */
    val debitCardLast4: String? = null
)

@Entity(
    tableName = "account_debit_card",
    primaryKeys = ["accountId", "last4"],
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("last4")]
)
data class AccountDebitCardEntity(val accountId: String, val last4: String)

@Entity(
    tableName = "category",
    foreignKeys = [ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["parentId"])],
    indices = [Index("parentId")]
)
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kind: CategoryKind,
    val sortOrder: Int,
    val archived: Boolean,
    val system: Boolean,
    @ColumnInfo(defaultValue = "'blue'") val colorKey: String = "blue",
    @ColumnInfo(defaultValue = "'ShoppingCart'") val iconKey: String = "ShoppingCart",
    val parentId: String? = null
)

/** Sanitized evidence only; the original body is never stored (docs/02, docs/03). */
@Entity(tableName = "raw_message", indices = [Index("capturedAtMs")])
data class RawMessageEntity(
    @PrimaryKey val id: String,
    val sourceKind: CaptureSource,
    val sourceKey: String?,
    val bankId: String?,
    val sanitizedBody: String?,
    val sourceTimestampMs: Long,
    val capturedAtMs: Long,
    val sanitizerVersion: Int?,
    val parserVersion: Int?,
    val trust: TrustState,
    val parseState: ParseState,
    val reasonCode: String?,
    val pendingReason: PendingReason?,
    val keyEpoch: Int
)

@Entity(
    tableName = "event_alias",
    primaryKeys = ["namespace", "alias"],
    foreignKeys = [
        ForeignKey(entity = RawMessageEntity::class, parentColumns = ["id"], childColumns = ["rawMessageId"])
    ],
    indices = [Index("rawMessageId")]
)
data class EventAliasEntity(val namespace: String, val alias: String, val rawMessageId: String, val keyEpoch: Int)

@Entity(
    tableName = "parse_attempt",
    foreignKeys = [
        ForeignKey(entity = RawMessageEntity::class, parentColumns = ["id"], childColumns = ["rawMessageId"])
    ],
    indices = [Index("rawMessageId")]
)
data class ParseAttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rawMessageId: String,
    val parserVersion: Int,
    val result: String,
    val reason: String?,
    val createdAtMs: Long
)

@Entity(
    tableName = "ledger_transaction",
    foreignKeys = [
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"]),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"])
    ],
    indices = [
        Index("accountId"),
        Index("categoryId"),
        Index("status"),
        Index("occurredAt"),
        Index("transferGroupId")
    ]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val accountId: String?,
    val type: TxType,
    val amountMinor: Long,
    val occurredAt: String,
    val zoneId: String,
    val timeBasis: TimeBasis,
    val status: LedgerStatus,
    val pendingReason: PendingReason?,
    val categoryId: String?,
    val description: String?,
    val note: String?,
    val origin: Origin,
    val transferGroupId: String?,
    val derivedAmountMinor: Long?,
    val derivedType: TxType?,
    val derivedOccurredAt: String?,
    val derivedAccountLast4: String?,
    val counterpartyLast4: String?,
    val revision: Int,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val merchant: String? = null,
    @ColumnInfo(defaultValue = "0") val excludeFromReports: Boolean = false
)

/** MVP: one message supports at most one movement (unique rawMessageId). */
@Entity(
    tableName = "transaction_evidence",
    primaryKeys = ["transactionId", "rawMessageId"],
    foreignKeys = [
        ForeignKey(entity = TransactionEntity::class, parentColumns = ["id"], childColumns = ["transactionId"]),
        ForeignKey(entity = RawMessageEntity::class, parentColumns = ["id"], childColumns = ["rawMessageId"])
    ],
    indices = [Index(value = ["rawMessageId"], unique = true)]
)
data class TransactionEvidenceEntity(val transactionId: String, val rawMessageId: String, val role: EvidenceRole)

@Entity(
    tableName = "user_override",
    primaryKeys = ["transactionId", "field"],
    foreignKeys = [
        ForeignKey(entity = TransactionEntity::class, parentColumns = ["id"], childColumns = ["transactionId"])
    ]
)
data class UserOverrideEntity(
    val transactionId: String,
    val field: String,
    val value: String?,
    val revision: Int,
    val updatedAtMs: Long
)

/** User decisions and minimal tombstones; reprocessing must not undo them (D11). */
@Entity(tableName = "decision", indices = [Index(value = ["targetKind", "targetId"])])
data class DecisionEntity(
    @PrimaryKey val id: String,
    val targetKind: DecisionTarget,
    val targetId: String,
    val choice: DecisionChoice,
    val reason: String?,
    val revision: Int,
    val createdAtMs: Long
)

@Entity(
    tableName = "transfer_group",
    indices = [
        Index(value = ["outTransactionId"], unique = true),
        Index(value = ["inTransactionId"], unique = true)
    ]
)
data class TransferGroupEntity(
    @PrimaryKey val id: String,
    val outTransactionId: String,
    val inTransactionId: String,
    val state: TransferState,
    val createdAtMs: Long
)

/** Fingerprint key epochs (docs/13 FS-09). Keys live in Android Keystore under keystoreAlias. */
@Entity(tableName = "key_epoch")
data class KeyEpochEntity(
    @PrimaryKey val epoch: Int,
    val keystoreAlias: String,
    val active: Boolean,
    val createdAtMs: Long
)
