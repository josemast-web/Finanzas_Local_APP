package app.finanzas.data

import androidx.room.withTransaction
import app.finanzas.data.db.BudgetEntity
import app.finanzas.data.db.CategoryKind
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.RecurringSeriesEntity
import app.finanzas.data.db.RecurringStatus
import app.finanzas.data.db.TransferGroupEntity
import app.finanzas.domain.BudgetCalculator
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.RecurringCandidate
import app.finanzas.domain.RecurringOccurrence
import app.finanzas.domain.RecurringPayments
import app.finanzas.parser.TxType
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PlanningRepository(private val db: FinanzasDatabase, private val restoreLock: Mutex) {
    private val dao = db.planning()
    val budgets = dao.observeBudgets()
    val series = dao.observeSeries()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun progress(days: Flow<LocalDate>) = days.flatMapLatest { today ->
        val (from, to) = LedgerTime.monthRange(YearMonth.from(today))
        combine(
            budgets,
            db.categories().observeAll(),
            db.transactions().observeRange(from, to),
            db.classifications().observeSplits(),
            dao.observeConfirmedGroups()
        ) { limits, categories, movements, splits, groups ->
            BudgetCalculator.progress(today, limits, categories, movements.map { it.tx }, splits, groups.legIds())
        }
    }

    suspend fun saveBudget(categoryId: String, limit: Long?, active: Boolean): Boolean = write {
        val category = db.categories().get(categoryId)
        val existing = dao.budget(categoryId)
        if (category == null || category.kind == CategoryKind.INCOME) return@write false
        if (active && category.archived) return@write false
        val amount = limit ?: existing?.monthlyLimitMinor ?: return@write false
        if (amount <= 0) return@write false
        val row =
            existing
                ?: BudgetEntity(UUID.randomUUID().toString(), categoryId, amount, active, System.currentTimeMillis())
        dao.saveBudget(row.copy(monthlyLimitMinor = amount, active = active))
        true
    }

    suspend fun decideSeries(id: String, status: RecurringStatus): Boolean = write {
        val row = dao.series(id) ?: return@write false
        if (row.status == RecurringStatus.DISMISSED || status == RecurringStatus.SUGGESTED) return@write false
        dao.saveSeries(row.copy(status = status))
        true
    }

    suspend fun detect() = write {
        val scheduled = dao.scheduledBills().toSet()
        val transfers = dao.confirmedGroups().legIds()
        val existing = dao.series().associateBy { it.merchantKey }
        val dismissed = existing.values.filter {
            it.status == RecurringStatus.DISMISSED
        }.mapTo(hashSetOf()) { it.merchantKey }
        val occurrences = db.backup().transactions().asSequence()
            .filter { it.status == LedgerStatus.CONFIRMED && it.type == TxType.EXPENSE }
            .filter { !it.excludeFromReports && it.id !in transfers }
            .map {
                RecurringOccurrence(
                    it.merchant,
                    it.description,
                    LedgerTime.fromStorage(it.occurredAt).toLocalDate(),
                    it.amountMinor,
                    it.id in scheduled,
                    it.accountId
                )
            }.toList()
        val candidates = RecurringPayments.detect(occurrences, dismissed)
        val candidateKeys = candidates.mapTo(hashSetOf()) { it.merchantKey }
        existing.values.filter { it.status == RecurringStatus.SUGGESTED && it.merchantKey !in candidateKeys }
            .forEach { dao.deleteSuggestion(it.id) }
        candidates.forEach { candidate ->
            val previous = existing[candidate.merchantKey]
            val updated = candidate.toEntity(previous)
            if (updated != previous) dao.saveSeries(updated)
        }
    }

    private suspend fun <T> write(block: suspend () -> T): T = restoreLock.withLock { db.withTransaction { block() } }

    private fun List<TransferGroupEntity>.legIds(): Set<String> = flatMap {
        listOf(it.outTransactionId, it.inTransactionId)
    }.toSet()

    private fun RecurringCandidate.toEntity(existing: RecurringSeriesEntity?) = RecurringSeriesEntity(
        existing?.id ?: UUID.randomUUID().toString(),
        merchantKey,
        expectedAmountMinor,
        cadenceDays,
        lastOccurredAt.toString(),
        nextDueDate.toString(),
        existing?.status ?: RecurringStatus.SUGGESTED
    )
}
