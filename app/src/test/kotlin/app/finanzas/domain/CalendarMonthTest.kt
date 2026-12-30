package app.finanzas.domain

import app.finanzas.data.db.NuKind
import app.finanzas.data.db.NuPositionEntity
import java.time.YearMonth
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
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
}
