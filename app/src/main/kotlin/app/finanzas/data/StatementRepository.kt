package app.finanzas.data

import androidx.room.withTransaction
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.Origin
import app.finanzas.data.db.StatementCounts
import app.finanzas.data.db.StatementImportEntity
import app.finanzas.data.db.StatementProfileEntity
import app.finanzas.data.db.TimeBasis
import app.finanzas.data.db.TransactionEntity
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.StatementCsv
import app.finanzas.domain.StatementLine
import app.finanzas.domain.StatementMapping
import app.finanzas.domain.StatementMatching
import app.finanzas.domain.StatementMovement
import app.finanzas.domain.StatementReview
import app.finanzas.parser.TxType
import java.time.LocalDate
import java.time.LocalTime
import java.time.Year
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class StatementDraft(
    val accountId: String,
    val sha: String,
    val mapping: StatementMapping,
    val lines: List<StatementLine>,
    val period: ClosedRange<LocalDate>
)

sealed interface StatementResult<out T> {
    data class Ok<T>(val value: T) : StatementResult<T>

    data object Duplicate : StatementResult<Nothing>

    data object Stale : StatementResult<Nothing>
}

class StatementRepository(private val db: FinanzasDatabase, private val restoreLock: Mutex) {
    private val dao = db.planning()

    suspend fun profile(accountId: String): StatementMapping? =
        dao.profile(accountId)?.mapping?.let(StatementMapping::decode)

    suspend fun wasImported(accountId: String, sha: String): Boolean =
        StatementMatching.duplicate(sha, dao.imported(accountId, sha))

    suspend fun preview(draft: StatementDraft): StatementResult<StatementReview> = db.withTransaction {
        checkDraft(draft) ?: StatementResult.Ok(compare(draft))
    }

    suspend fun commit(
        draft: StatementDraft,
        reviewed: StatementReview,
        selectedRows: Set<Int>
    ): StatementResult<StatementCounts> = restoreLock.withLock {
        db.withTransaction {
            checkDraft(draft)?.let { return@withTransaction it }
            val current = compare(draft)
            val selected = current.missingInApp.filter { it.row in selectedRows }
            if (reviewed != current || selected.size != selectedRows.size) return@withTransaction StatementResult.Stale
            save(draft, current, selected)
        }
    }

    private suspend fun checkDraft(draft: StatementDraft): StatementResult<Nothing>? {
        val account = db.accounts().get(draft.accountId)
        return when {
            account == null || !account.owned || account.archived -> StatementResult.Stale
            StatementMatching.duplicate(
                draft.sha,
                dao.imported(draft.accountId, draft.sha)
            ) -> StatementResult.Duplicate
            else -> null
        }
    }

    private suspend fun save(
        draft: StatementDraft,
        review: StatementReview,
        selected: List<StatementLine>
    ): StatementResult<StatementCounts> {
        val counts = StatementCounts(
            review.matched.size,
            review.missingInApp.size,
            review.missingInStatement.size,
            review.amountMismatches.size,
            review.needsReview.size,
            selected.size
        )
        val now = System.currentTimeMillis()
        val record = StatementImportEntity(
            UUID.randomUUID().toString(),
            draft.accountId,
            draft.period.start.toString(),
            draft.period.endInclusive.toString(),
            draft.sha,
            counts,
            now
        )
        if (dao.insertStatement(record) == -1L) return StatementResult.Duplicate
        dao.saveProfile(StatementProfileEntity(draft.accountId, draft.mapping.encode()))
        selected.forEach { db.transactions().insert(imported(draft.accountId, it, now)) }
        return StatementResult.Ok(counts)
    }

    private suspend fun compare(draft: StatementDraft): StatementReview {
        val start = LedgerTime.toStorage(draft.period.start.minusDays(1).atStartOfDay())
        val lastDate = Year.of(StatementCsv.MAX_YEAR).atMonth(java.time.Month.DECEMBER).atEndOfMonth()
        val end = draft.period.endInclusive.plusDays(1).coerceAtMost(lastDate).atTime(LocalTime.MAX)
        val rows = dao.reconcile(draft.accountId, start, end.toString())
        val (confirmed, protected) = rows.partition { it.status == LedgerStatus.CONFIRMED }
        return StatementMatching.compare(
            draft.lines,
            confirmed.mapNotNull(::movement),
            protected.mapNotNull(::movement),
            draft.period
        )
    }

    private fun movement(tx: TransactionEntity): StatementMovement? {
        val debit = when (tx.type) {
            TxType.EXPENSE, TxType.TRANSFER_OUT -> true
            TxType.INCOME, TxType.REFUND, TxType.TRANSFER_IN -> false
            TxType.ADJUSTMENT -> return null
        }
        return StatementMovement(tx.id, LedgerTime.fromStorage(tx.occurredAt).toLocalDate(), tx.amountMinor, debit)
    }

    private fun imported(accountId: String, line: StatementLine, now: Long): TransactionEntity = TransactionEntity(
        id = UUID.randomUUID().toString(),
        accountId = accountId,
        type = if (line.debit) TxType.EXPENSE else TxType.INCOME,
        amountMinor = line.amountMinor,
        occurredAt = LedgerTime.toStorage(line.date.atStartOfDay()),
        zoneId = LedgerTime.ZONE_ID,
        timeBasis = TimeBasis.BANK_TEXT,
        status = LedgerStatus.CONFIRMED,
        pendingReason = null,
        categoryId = null,
        description = null,
        note = null,
        origin = Origin.IMPORTED,
        transferGroupId = null,
        derivedAmountMinor = line.amountMinor,
        derivedType = if (line.debit) TxType.EXPENSE else TxType.INCOME,
        derivedOccurredAt = LedgerTime.toStorage(line.date.atStartOfDay()),
        derivedAccountLast4 = null,
        counterpartyLast4 = null,
        revision = 1,
        createdAtMs = now,
        updatedAtMs = now
    )
}
