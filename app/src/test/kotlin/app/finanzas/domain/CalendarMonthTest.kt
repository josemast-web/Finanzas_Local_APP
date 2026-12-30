package app.finanzas.domain

import app.finanzas.backup.Samples
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.NuKind
import app.finanzas.data.db.NuPositionEntity
import app.finanzas.parser.TxType
import java.time.LocalDate
import java.time.YearMonth
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CalendarMonthTest {
    @Test
    fun mondayFirstGridIncludesLeapDaysAndPadsLastWeek() {
        val feb = YearMonth.of(2028, 2)
        val weeks = calendarWeeks(feb, emptyList<String>()) { it }
        assertNull(weeks.first().first())
        assertEquals(feb.atDay(1), weeks.first()[1]?.date)
        assertEquals(feb.atDay(29), weeks.last()[1]?.date)
        assertEquals(List(5) { 7 }, weeks.map { it.size })
        assertEquals(29, weeks.flatten().filterNotNull().size)
        assertNull(weeks.last().last())
        val six = calendarWeeks(YearMonth.of(2026, 11), emptyList<String>()) { it }
        assertEquals(6, six.size)
        assertEquals(1, six.first().last()?.date?.dayOfMonth)
    }

    @Test
    fun keepsDailyMovementsSeparateFromBillsAndNeverCountsPadding() {
        val rows = listOf("2027-01-05T23:59:59", "2027-01-05T00:00", "2027-01-06T00:00", "2026-12-05T19:00")
        val cdt = NuPositionEntity("id", "a", NuKind.CDT, "Prueba", 100L, "2027-01-05")
        val days = calendarWeeks(YearMonth.of(2027, 1), rows, listOf(cdt)) { it }.flatten().filterNotNull()
        assertEquals(listOf(cdt), days[4].maturities)
        assertEquals(1, days.sumOf { it.maturities.size })
        assertEquals(rows.take(2), days[4].rows)
        assertEquals(ServiceBill.WATER, days[4].bills.single().service)
        assertEquals(listOf(rows[2]), days[5].rows)
        assertEquals(0, days[5].bills.size)
        assertEquals(0, days[18].rows.size)
        assertEquals(ServiceBill.entries.toList(), days.flatMap { it.bills }.map { it.service })
        assertEquals(3, days.sumOf { it.rows.size })
    }

    private fun tx(id: String, type: TxType, amount: Long) = Samples.tx(id, type, "a", amount = amount)

    @Test
    fun dayIsRepresentedByItsLargestConfirmedExpense() {
        val income = tx("i", TxType.INCOME, 900)
        val small = tx("s", TxType.EXPENSE, 100)
        val large = tx("l", TxType.EXPENSE, 300)
        val pending = tx("p", TxType.EXPENSE, 5_000).copy(status = LedgerStatus.PENDING)
        val excluded = tx("x", TxType.EXPENSE, 4_000).copy(excludeFromReports = true)
        assertEquals("l", dayFace(listOf(income, small, pending, excluded, large))?.id)
        assertEquals("i", dayFace(listOf(pending, income))?.id)
        assertEquals("p", dayFace(listOf(pending))?.id)
        assertEquals("a", dayFace(listOf(tx("b", TxType.EXPENSE, 1), tx("a", TxType.EXPENSE, 1)))?.id)
        assertNull(dayFace(emptyList()))
    }

    @Test
    fun dayTotalFollowsTheMonthPolicyAndReportsOverflow() {
        val rows = listOf(
            tx("i", TxType.INCOME, 900),
            tx("e", TxType.EXPENSE, 1_000),
            tx("r", TxType.REFUND, 50),
            tx("t", TxType.TRANSFER_OUT, 7_000),
            tx("p", TxType.EXPENSE, 8_000).copy(status = LedgerStatus.PENDING),
            tx("x", TxType.EXPENSE, 9_000).copy(excludeFromReports = true)
        )
        assertEquals(-50L, (daySummary(rows) as MonthSummary.Ok).netMinor)
        assertTrue(hasDayTotal(rows))
        assertFalse(hasDayTotal(rows.drop(3)))
        val huge = listOf(tx("1", TxType.EXPENSE, Long.MAX_VALUE), tx("2", TxType.EXPENSE, 1))
        assertEquals(MonthSummary.Overflow, daySummary(huge))
    }

    @Test
    fun dayHeadingNamesTheWeekday() {
        assertEquals("Lunes, 14 dic 2026", LedgerTime.displayDay(LocalDate.of(2026, 12, 14)))
    }
}
