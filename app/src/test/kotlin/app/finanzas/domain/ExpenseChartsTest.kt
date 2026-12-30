package app.finanzas.domain

import app.finanzas.data.db.LedgerStatus
import app.finanzas.parser.TxType
import java.time.YearMonth
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ExpenseChartsTest {
    private val month = YearMonth.of(2026, 11)

    @Test
    fun chartsOnlyUseConfirmedExpensesAndKeepCategoriesExact() {
        val data = ExpenseCharts.build(
            month,
            listOf(
                entry(2, TxType.EXPENSE, LedgerStatus.CONFIRMED, "food", 12_000),
                entry(2, TxType.EXPENSE, LedgerStatus.CONFIRMED, null, 3_000),
                entry(3, TxType.EXPENSE, LedgerStatus.PENDING, "food", 90_000),
                entry(4, TxType.INCOME, LedgerStatus.CONFIRMED, null, 8_000),
                entry(5, TxType.TRANSFER_OUT, LedgerStatus.CONFIRMED, null, 7_000),
                entry(6, TxType.REFUND, LedgerStatus.CONFIRMED, "food", 1_000)
            )
        )
        assertEquals(15_000L, data?.totalMinor)
        assertEquals(15_000L, data?.dailyMinor?.get(1))
        assertEquals(0L, data?.dailyMinor?.get(2))
        assertEquals(listOf(ExpenseSlice("food", 12_000), ExpenseSlice(null, 3_000)), data?.slices)
    }

    @Test
    fun allCategoriesCanBeListedAndOnlyRealLeftoversAreGrouped() {
        val five = (1..5).map { entry(1, TxType.EXPENSE, LedgerStatus.CONFIRMED, "c$it", it * 100L) }
        assertEquals(false, ExpenseCharts.build(month, five)?.slices?.any { it.other })
        val six = five + entry(1, TxType.EXPENSE, LedgerStatus.CONFIRMED, "c6", 600)
        assertEquals(ExpenseSlice(null, 300, other = true), ExpenseCharts.build(month, six)?.slices?.last())
        assertEquals(6, ExpenseCharts.build(month, six, Int.MAX_VALUE)?.slices?.size)
    }

    @Test
    fun repeatedColorsMoveToFreeOnes() {
        assertEquals(listOf(2, 0, 1), ExpenseCharts.distinctColors(listOf(2, 2, null), 5))
        assertEquals(7, ExpenseCharts.distinctColors(List(7) { 0 }, 5).size)
    }

    @Test
    fun overflowHidesChartsAndLargeRatioIsBounded() {
        assertNull(
            ExpenseCharts.build(
                month,
                listOf(
                    entry(1, TxType.EXPENSE, LedgerStatus.CONFIRMED, null, Long.MAX_VALUE),
                    entry(2, TxType.EXPENSE, LedgerStatus.CONFIRMED, null, 1)
                )
            )
        )
        assertEquals(10_000, ExpenseCharts.basisPoints(Long.MAX_VALUE, Long.MAX_VALUE))
    }

    private fun entry(day: Int, type: TxType, status: LedgerStatus, category: String?, amount: Long) =
        ChartMovement("2026-11-${day.toString().padStart(2, '0')}T10:00", type, status, category, amount)
}
