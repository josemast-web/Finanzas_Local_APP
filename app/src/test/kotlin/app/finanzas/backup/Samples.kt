package app.finanzas.backup

import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.AccountType
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.CategoryKind
import app.finanzas.data.db.DecisionChoice
import app.finanzas.data.db.DecisionEntity
import app.finanzas.data.db.DecisionTarget
import app.finanzas.data.db.EventAliasEntity
import app.finanzas.data.db.EvidenceRole
import app.finanzas.data.db.KeyEpochEntity
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.Origin
import app.finanzas.data.db.ParseAttemptEntity
import app.finanzas.data.db.ParseState
import app.finanzas.data.db.PendingReason
import app.finanzas.data.db.RawMessageEntity
import app.finanzas.data.db.TimeBasis
import app.finanzas.data.db.TransactionEntity
import app.finanzas.data.db.TransactionEvidenceEntity
import app.finanzas.data.db.TransferGroupEntity
import app.finanzas.data.db.TransferState
import app.finanzas.data.db.TrustState
import app.finanzas.data.db.UserOverrideEntity
import app.finanzas.parser.CaptureSource
import app.finanzas.parser.TxType

/** Synthetic snapshot covering every table (no real data). */
object Samples {
    private const val SANITIZED =
        "Bancolombia: Transferiste \$5,000.00 desde tu cuenta *1234 a la cuenta *XXXXXX2233 el 25/10/26 a las 10:21"

    fun tx(id: String, type: TxType, account: String?, group: String? = null, amount: Long = 500_000) =
        TransactionEntity(
            id = id, accountId = account, type = type, amountMinor = amount, occurredAt = "2026-10-25T10:21",
            zoneId = "America/Bogota", timeBasis = TimeBasis.MANUAL, status = LedgerStatus.CONFIRMED,
            pendingReason = null, categoryId = null, description = null, note = "=cmd", origin = Origin.MANUAL,
            transferGroupId = group, derivedAmountMinor = null, derivedType = null, derivedOccurredAt = null,
            derivedAccountLast4 = null, counterpartyLast4 = null, revision = 1, createdAtMs = 1, updatedAtMs = 1
        )

    private fun account(id: String, label: String, type: AccountType, bank: String?, last4: String?, opening: Long) =
        AccountEntity(id, label, type, true, bank, last4, "COP", opening, "2026-01-01", false, 1)

    fun snapshot(): BackupSnapshot {
        val raw = RawMessageEntity(
            id = "r1", sourceKind = CaptureSource.SMS, sourceKey = "12345", bankId = "bancolombia",
            sanitizedBody = SANITIZED, sourceTimestampMs = 1, capturedAtMs = 2, sanitizerVersion = 1,
            parserVersion = 1, trust = TrustState.ENROLLED_SOURCE, parseState = ParseState.SUCCESS,
            reasonCode = null, pendingReason = PendingReason.NEEDS_CLASSIFICATION, keyEpoch = 1
        )
        val captured = tx("t1", TxType.TRANSFER_OUT, "a1").copy(
            origin = Origin.CAPTURED, status = LedgerStatus.PENDING, pendingReason = PendingReason.NEEDS_CLASSIFICATION,
            timeBasis = TimeBasis.BANK_TEXT, derivedAmountMinor = 500_000, derivedType = TxType.TRANSFER_OUT,
            derivedOccurredAt = "2026-10-25T10:21",
            derivedAccountLast4 = "1234",
            counterpartyLast4 = "2233",
            note = null
        )
        return BackupSnapshot(
            schemaVersion = BackupSnapshot.SCHEMA_VERSION, createdAtMs = 10,
            appVersion = "test", zoneId = "America/Bogota", currency = "COP",
            accounts = listOf(
                account("a1", "Ahorros", AccountType.SAVINGS, "bancolombia", "1234", 0),
                account("a2", "Efectivo", AccountType.CASH, null, null, 10_000)
            ),
            categories = listOf(CategoryEntity("c1", "Comida", CategoryKind.EXPENSE, 1, false, true)),
            rawMessages = listOf(raw),
            aliases = listOf(EventAliasEntity("sms-fp-e1", "f1:abc", "r1", 1)),
            parseAttempts = listOf(ParseAttemptEntity(7, "r1", 1, "SUCCESS", null, 2)),
            transactions = listOf(
                captured,
                tx("t2", TxType.TRANSFER_OUT, "a1", "g1"),
                tx("t3", TxType.TRANSFER_IN, "a2", "g1")
            ),
            evidence = listOf(TransactionEvidenceEntity("t1", "r1", EvidenceRole.PRIMARY)),
            overrides = listOf(UserOverrideEntity("t1", "note", null, 2, 3)),
            decisions = listOf(DecisionEntity("d1", DecisionTarget.TRANSACTION, "t1", DecisionChoice.EDIT, null, 2, 3)),
            transferGroups = listOf(TransferGroupEntity("g1", "t2", "t3", TransferState.CONFIRMED, 1)),
            keyEpochs = listOf(KeyEpochEntity(1, "finanzas_fp_e1", true, 1))
        )
    }
}
