package app.finanzas.domain

import app.finanzas.data.db.LedgerStatus
import app.finanzas.parser.TxType

/** Minimal projection used by totals; keeps the calculator free of Room types. */
data class Movement(
    val type: TxType,
    val amountMinor: Long,
    val status: LedgerStatus,
    val categoryId: String?,
    val excludeFromReports: Boolean = false
)

data class CategoryTotal(val categoryId: String?, val expenseMinor: Long)

sealed interface MonthSummary {
    data class Ok(
        val incomeMinor: Long,
        val expenseMinor: Long,
        val netMinor: Long,
        val pendingCount: Int,
        /** Unconfirmed money in and out, never added together: a sum of both means nothing. */
        val pendingInMinor: Long,
        val pendingOutMinor: Long,
        val byCategory: List<CategoryTotal>
    ) : MonthSummary

    /** Checked arithmetic failed; never show a wrapped or rounded total (LED-02, FS-19). */
    data object Overflow : MonthSummary
}

/**
 * Accounting policy from docs/02 for the MVP. Only CONFIRMED rows affect totals.
 * Expense adds, refund reduces expense, income adds. Transfers and adjustments are excluded
 * from income/expense (they move money between owned accounts or correct balances).
 */
object SummaryCalculator {
    fun compute(movements: List<Movement>): MonthSummary = try {
        val acc = Accumulator()
        movements.forEach(acc::add)
        MonthSummary.Ok(
            incomeMinor = acc.income,
            expenseMinor = acc.expense,
            netMinor = Math.subtractExact(acc.income, acc.expense),
            pendingCount = acc.pendingCount,
            pendingInMinor = acc.pendingIn,
            pendingOutMinor = acc.pendingOut,
            byCategory = acc.byCategory.map { CategoryTotal(it.key, it.value) }.sortedByDescending { it.expenseMinor }
        )
    } catch (e: ArithmeticException) {
        MonthSummary.Overflow
    }

    private class Accumulator {
        var income = 0L
        var expense = 0L
        var pendingIn = 0L
        var pendingOut = 0L
        var pendingCount = 0
        val byCategory = linkedMapOf<String?, Long>()

        fun add(m: Movement) {
            if (m.excludeFromReports) return
            when (m.status) {
                LedgerStatus.CONFIRMED -> addConfirmed(m)
                LedgerStatus.PENDING -> {
                    pendingCount++
                    when (m.type) {
                        TxType.INCOME, TxType.REFUND, TxType.TRANSFER_IN ->
                            pendingIn = Math.addExact(pendingIn, m.amountMinor)
                        TxType.EXPENSE, TxType.TRANSFER_OUT -> pendingOut = Math.addExact(pendingOut, m.amountMinor)
                        TxType.ADJUSTMENT -> Unit
                    }
                }
                LedgerStatus.IGNORED, LedgerStatus.DELETED -> Unit
            }
        }

        private fun addConfirmed(m: Movement) {
            when (m.type) {
                TxType.INCOME -> income = Math.addExact(income, m.amountMinor)
                TxType.EXPENSE -> {
                    expense = Math.addExact(expense, m.amountMinor)
                    byCategory[m.categoryId] = Math.addExact(byCategory[m.categoryId] ?: 0L, m.amountMinor)
                }
                TxType.REFUND -> {
                    expense = Math.subtractExact(expense, m.amountMinor)
                    byCategory[m.categoryId] = Math.subtractExact(byCategory[m.categoryId] ?: 0L, m.amountMinor)
                }
                TxType.TRANSFER_OUT, TxType.TRANSFER_IN, TxType.ADJUSTMENT -> Unit
            }
        }
    }

    /** Estimated balance from the opening balance and confirmed movements (not a bank balance). */
    fun balance(openingMinor: Long, movements: List<Pair<TxType, Long>>): Long? = try {
        movements.fold(openingMinor) { acc, (type, amount) ->
            when (type) {
                TxType.INCOME, TxType.REFUND, TxType.TRANSFER_IN -> Math.addExact(acc, amount)
                TxType.EXPENSE, TxType.TRANSFER_OUT -> Math.subtractExact(acc, amount)
                TxType.ADJUSTMENT -> Math.addExact(acc, amount)
            }
        }
    } catch (e: ArithmeticException) {
        null
    }
}
