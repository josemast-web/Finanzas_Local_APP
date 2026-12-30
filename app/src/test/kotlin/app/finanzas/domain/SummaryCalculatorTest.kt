package app.finanzas.domain

import app.finanzas.data.db.LedgerStatus
import app.finanzas.parser.TxType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

// LED-01 (partial) and LED-02: accounting policy and checked arithmetic.
class SummaryCalculatorTest {
    private fun m(type: TxType, amount: Long, status: LedgerStatus = LedgerStatus.CONFIRMED, cat: String? = "c1") =
        Movement(type, amount, status, cat)

    @Test
    fun onlyConfirmedAffectTotalsAndPendingIsSeparate() {
        val s = SummaryCalculator.compute(
            listOf(
                m(TxType.INCOME, 500_000),
                m(TxType.EXPENSE, 200_000),
                m(TxType.EXPENSE, 50_000, LedgerStatus.PENDING),
                m(TxType.EXPENSE, 70_000, LedgerStatus.IGNORED),
                m(TxType.EXPENSE, 80_000, LedgerStatus.DELETED)
            )
        ) as MonthSummary.Ok
        assertEquals(500_000, s.incomeMinor)
        assertEquals(200_000, s.expenseMinor)
        assertEquals(300_000, s.netMinor)
        assertEquals(1, s.pendingCount)
        assertEquals(50_000, s.pendingOutMinor)
        assertEquals(0, s.pendingInMinor)
    }

    // LED-08: income and expense waiting for review are never added together.
    @Test
    fun pendingIncomeAndExpenseStayApart() {
        val s = SummaryCalculator.compute(
            listOf(
                m(TxType.INCOME, 900_000, LedgerStatus.PENDING),
                m(TxType.REFUND, 10_000, LedgerStatus.PENDING),
                m(TxType.EXPENSE, 50_000, LedgerStatus.PENDING),
                m(TxType.TRANSFER_OUT, 5_000, LedgerStatus.PENDING, cat = null)
            )
        ) as MonthSummary.Ok
        assertEquals(910_000, s.pendingInMinor)
        assertEquals(55_000, s.pendingOutMinor)
        assertEquals(4, s.pendingCount)
        assertEquals(0, s.netMinor)
    }

    @Test
    fun refundReducesExpenseAndTransfersAreExcluded() {
        val s = SummaryCalculator.compute(
            listOf(
                m(TxType.EXPENSE, 100_000),
                m(TxType.REFUND, 30_000),
                m(TxType.TRANSFER_OUT, 999_000, cat = null),
                m(TxType.TRANSFER_IN, 999_000, cat = null),
                m(TxType.ADJUSTMENT, 5_000, cat = null)
            )
        ) as MonthSummary.Ok
        assertEquals(0, s.incomeMinor)
        assertEquals(70_000, s.expenseMinor)
        assertEquals(listOf(CategoryTotal("c1", 70_000)), s.byCategory)
    }

    @Test
    fun overflowIsControlled() {
        val s = SummaryCalculator.compute(listOf(m(TxType.INCOME, Long.MAX_VALUE), m(TxType.INCOME, 1)))
        assertEquals(MonthSummary.Overflow, s)
    }

    @Test
    fun balanceUsesDirectionsAndChecksOverflow() {
        assertEquals(
            1_000 + 500 - 200 + 50 - 300 + 10,
            SummaryCalculator.balance(
                1_000,
                listOf(
                    TxType.INCOME to 500L,
                    TxType.EXPENSE to 200L,
                    TxType.REFUND to 50L,
                    TxType.TRANSFER_OUT to 300L,
                    TxType.TRANSFER_IN to 10L
                )
            )
        )
        assertNull(SummaryCalculator.balance(Long.MAX_VALUE, listOf(TxType.INCOME to 1L)))
    }
}
