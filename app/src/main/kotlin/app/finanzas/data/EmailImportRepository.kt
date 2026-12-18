package app.finanzas.data

import androidx.room.withTransaction
import app.finanzas.capture.SupportedBanks
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.EventAliasEntity
import app.finanzas.data.db.EvidenceRole
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.Origin
import app.finanzas.data.db.ParseState
import app.finanzas.data.db.PendingReason
import app.finanzas.data.db.RawMessageEntity
import app.finanzas.data.db.TransactionEntity
import app.finanzas.data.db.TransactionEvidenceEntity
import app.finanzas.data.db.TrustState
import app.finanzas.domain.EmailBatch
import app.finanzas.domain.EmailJson
import app.finanzas.domain.EmailMovement
import app.finanzas.domain.EmailProduct
import app.finanzas.domain.ExpenseCategoryNote
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.ProductKind
import app.finanzas.parser.CaptureSource
import app.finanzas.parser.TxType
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class EmailEntry(
    val movement: EmailMovement,
    val accountId: String?,
    val accountLast4: String?,
    val reason: PendingReason?
)

internal data class EmailReview(
    val new: List<EmailEntry>,
    val possible: List<EmailEntry>,
    val repeated: Int,
    val excluded: Int,
    val invalid: Int
)

internal data class EmailSaved(val confirmed: Int, val pending: Int, val skippedPossible: Int, val repeated: Int)

internal sealed interface EmailCommit {
    data class Saved(val counts: EmailSaved) : EmailCommit

    data class Stale(val review: EmailReview) : EmailCommit
}

internal class EmailImportRepository(private val db: FinanzasDatabase, private val restoreLock: Mutex) {
    suspend fun preview(batch: EmailBatch): EmailReview = db.withTransaction { compare(batch) }

    suspend fun commit(batch: EmailBatch, review: EmailReview, selectedPossible: Set<Int>): EmailCommit =
        restoreLock.withLock {
            db.withTransaction {
                val current = compare(batch)
                if (current != review) return@withTransaction EmailCommit.Stale(current)
                val selected = current.possible.filter { it.movement.row in selectedPossible }
                val entries = current.new + selected
                val now = System.currentTimeMillis()
                val activeCategories = entries.mapNotNull { it.movement.categoryId }.distinct().filter { id ->
                    db.categories().get(id)?.archived == false
                }.toSet()
                entries.forEach { save(it, now, it.movement.categoryId?.takeIf(activeCategories::contains)) }
                val confirmed = entries.count { it.reason == null }
                EmailCommit.Saved(
                    EmailSaved(
                        confirmed = confirmed,
                        pending = entries.size - confirmed,
                        skippedPossible = current.possible.size - selected.size,
                        repeated = current.repeated
                    )
                )
            }
        }

    private suspend fun compare(batch: EmailBatch): EmailReview {
        val seen = batch.rows.map { it.alias }.distinct().chunked(ALIAS_QUERY_SIZE).flatMap {
            db.evidence().aliasesIn(EmailJson.ALIAS_NAMESPACE, it)
        }.toMutableSet()
        val unique = batch.rows.filter { seen.add(it.alias) }
        val index = EmailMatching(candidates(unique))
        val bankAccounts = db.accounts().findOwnedByBank(SupportedBanks.BANCOLOMBIA)
        val bankIds = bankAccounts.map { it.id }.toSet()
        val accounts = unique.mapNotNull { it.product }.distinct().associateWith { resolveAccount(it, bankAccounts) }
        val entries = unique.map { row ->
            val account = accounts[row.product]
            val reason = when {
                index.possible(row, account?.id, bankIds) -> PendingReason.POSSIBLE_DUPLICATE
                account == null -> PendingReason.UNRESOLVED_ACCOUNT
                row.type == TxType.INCOME -> PendingReason.INCOME_REVIEW
                row.needsReview -> PendingReason.IMPORTED_REVIEW
                else -> null
            }
            EmailEntry(row, account?.id, account?.last4, reason)
        }
        val (possible, new) = entries.partition { it.reason == PendingReason.POSSIBLE_DUPLICATE }
        return EmailReview(new, possible, batch.rows.size - unique.size, batch.excluded, batch.invalid)
    }

    private suspend fun candidates(rows: List<EmailMovement>): List<TransactionEntity> {
        if (rows.isEmpty()) return emptyList()
        val first = rows.minOf { it.time.occurredAt }.toLocalDate().minusDays(1).atStartOfDay()
        val end = rows.maxOf { it.time.occurredAt }.toLocalDate().plusDays(2).atStartOfDay()
        return db.transactions().emailImportCandidates(LedgerTime.toStorage(first), LedgerTime.toStorage(end))
    }

    private suspend fun resolveAccount(product: EmailProduct, bankAccounts: List<AccountEntity>): AccountEntity? {
        val last4 = product.suffix
        val matches = when (product.kind) {
            ProductKind.ACCOUNT -> bankAccounts.filter { it.last4 == last4 }
            ProductKind.MASKED_ACCOUNT -> bankAccounts.filter { it.last4?.endsWith(last4) == true }
            ProductKind.DEBIT_CARD -> db.accounts().findOwnedByDebitCardLast4(last4)
            ProductKind.ACCOUNT_OR_DEBIT ->
                (bankAccounts.filter { it.last4 == last4 } + db.accounts().findOwnedByDebitCardLast4(last4))
                    .distinctBy { it.id }
        }
        return matches.singleOrNull { it.bankId == SupportedBanks.BANCOLOMBIA && it.currency == "COP" }
    }

    private suspend fun save(entry: EmailEntry, now: Long, categoryId: String?) {
        val row = entry.movement
        val raw = RawMessageEntity(
            id = UUID.randomUUID().toString(),
            sourceKind = CaptureSource.EMAIL,
            sourceKey = null,
            bankId = SupportedBanks.BANCOLOMBIA,
            sanitizedBody = null,
            sourceTimestampMs = row.time.sourceMs,
            capturedAtMs = now,
            sanitizerVersion = null,
            parserVersion = null,
            trust = TrustState.UNKNOWN_SOURCE,
            parseState = ParseState.SUCCESS,
            reasonCode = null,
            pendingReason = null,
            keyEpoch = 0
        )
        val status = if (entry.reason == null) LedgerStatus.CONFIRMED else LedgerStatus.PENDING
        val date = LedgerTime.toStoragePreservingSeconds(row.time.occurredAt)
        val movement = TransactionEntity(
            id = UUID.randomUUID().toString(),
            accountId = entry.accountId,
            type = row.type,
            amountMinor = row.amountMinor,
            occurredAt = date,
            zoneId = LedgerTime.ZONE_ID,
            timeBasis = row.time.basis,
            status = status,
            pendingReason = entry.reason,
            categoryId = categoryId,
            description = row.kind.label,
            note = ExpenseCategoryNote.TEXT.takeIf { categoryId == null && status == LedgerStatus.CONFIRMED },
            origin = Origin.IMPORTED,
            transferGroupId = null,
            derivedAmountMinor = row.amountMinor,
            derivedType = row.type,
            derivedOccurredAt = date,
            derivedAccountLast4 = entry.accountLast4,
            counterpartyLast4 = null,
            revision = 1,
            createdAtMs = now,
            updatedAtMs = now
        )
        db.evidence().insertRaw(raw)
        db.evidence().insertAlias(EventAliasEntity(EmailJson.ALIAS_NAMESPACE, row.alias, raw.id, 0))
        db.transactions().insert(movement)
        db.evidence().insertEvidence(TransactionEvidenceEntity(movement.id, raw.id, EvidenceRole.PRIMARY))
    }

    private companion object {
        const val ALIAS_QUERY_SIZE = 500
    }
}
