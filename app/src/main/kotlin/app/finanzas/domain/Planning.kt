package app.finanzas.domain

import app.finanzas.data.db.BudgetEntity
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.TransactionEntity
import app.finanzas.data.db.TransactionSplitEntity
import app.finanzas.parser.TxType
import java.time.LocalDate
import java.time.YearMonth

enum class BudgetStatus { NORMAL, WARNING, OVER }

data class BudgetProgress(
    val budget: BudgetEntity,
    val categoryName: String,
    val spentMinor: Long?,
    val dailyAllowanceMinor: Long?,
    val status: BudgetStatus?
)

object BudgetCalculator {
    private const val WARNING_DIVISOR = 5L

    fun progress(
        today: LocalDate,
        budgets: List<BudgetEntity>,
        categories: List<CategoryEntity>,
        movements: List<TransactionEntity>,
        splits: List<TransactionSplitEntity>,
        transferLegIds: Set<String>
    ): List<BudgetProgress> {
        val month = YearMonth.from(today)
        val splitGroups = splits.groupBy { it.transactionId }
        val byCategory = movements.asSequence()
            .filter { it.id !in transferLegIds && it.status == LedgerStatus.CONFIRMED && it.type == TxType.EXPENSE }
            .filter { YearMonth.from(LedgerTime.fromStorage(it.occurredAt)) == month }
            .flatMap { reportLines(it, splitGroups[it.id].orEmpty()) }
            .groupBy { it.categoryId }
        val days = month.lengthOfMonth() - today.dayOfMonth + 1L
        val byId = categories.associateBy { it.id }
        val children = categories.filter { it.parentId != null }.groupBy { it.parentId }
        return budgets.filter { it.active }.mapNotNull { budget ->
            val category = byId[budget.categoryId] ?: return@mapNotNull null
            val ids = listOf(category.id) + children[category.id].orEmpty().map { it.id }
            val lines = ids.flatMap { byCategory[it].orEmpty() }
            summarize(budget, category.name, lines, days)
        }
    }

    private fun summarize(
        budget: BudgetEntity,
        name: String,
        lines: List<TransactionEntity>,
        days: Long
    ): BudgetProgress {
        val spent = try {
            lines.fold(0L) { sum, row -> Math.addExact(sum, row.amountMinor) }
        } catch (_: ArithmeticException) {
            return BudgetProgress(budget, name, null, null, null)
        }
        val limit = budget.monthlyLimitMinor
        val warningAt = limit - limit / WARNING_DIVISOR
        val status = when {
            spent >= limit -> BudgetStatus.OVER
            spent >= warningAt -> BudgetStatus.WARNING
            else -> BudgetStatus.NORMAL
        }
        return BudgetProgress(budget, name, spent, (limit - spent).coerceAtLeast(0L) / days, status)
    }
}
