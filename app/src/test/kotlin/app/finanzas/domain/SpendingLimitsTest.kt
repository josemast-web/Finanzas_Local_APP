package app.finanzas.domain

import app.finanzas.data.OptionsCodec
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SpendingLimitsTest {
    private val date = LocalDate.of(2027, 1, 1)
    private val limits = SpendingLimits()

    // UI-12: the bar shows money spent against the next limit, not the number of limits crossed.
    @Test
    fun progressMeasuresTheNextLimit() {
        val own = limits.copy(levels = listOf(1_000L, 2_000L, 4_000L))
        fun at(total: Long) = SpendingSnapshot(date, total, own)
        assertEquals(5_000, at(500).progressBasisPoints)
        assertEquals(1_000L, at(500).target)
        assertEquals(10_000, at(1_000).progressBasisPoints)
        assertEquals(7_500, at(1_500).progressBasisPoints)
        assertEquals(4_000L, at(9_000).target)
        assertEquals(10_000, at(9_000).progressBasisPoints)
        assertEquals(0, at(-300).progressBasisPoints)
    }

    @Test
    fun baselineIsQuietAndOnlyStrictCrossingsRingOnce() {
        val first = SpendingSnapshot(date, limits.levels.first(), limits)
        assertEquals(0, first.level)
        val baseline = first.decide(null)
        assertFalse(baseline.notify)
        val crossed = first.copy(total = first.total + 1)
        assertFalse(crossed.decide(null).notify)
        val sent = crossed.decide(baseline.next)
        assertTrue(sent.notify)
        assertEquals(1, sent.next.level)
        val reduced = first.copy(total = -100L).decide(sent.next)
        assertFalse(crossed.decide(reduced.next).notify)
        val high = first.copy(total = limits.levels.last() + 1)
        val jump = high.decide(sent.next)
        assertEquals(3, jump.next.level)
        assertTrue(jump.notify)
        assertFalse(high.decide(jump.next).notify)
        assertTrue(crossed.copy(start = date.plusMonths(1)).decide(jump.next).notify)
        assertFalse(high.copy(limits = limits.copy(enabled = false)).decide(sent.next).notify)
        val lower = limits.copy(levels = listOf(1L, 2L, 3L))
        assertFalse(high.copy(limits = lower).decide(sent.next).notify)
    }

    @Test
    fun preferencesValidateAndRoundTrip() {
        val pay = MonthlyTime(31, LocalTime.of(12, 15), false, 4444L)
        val value = UserOptions(Appearance.LIGHT, true, 2, 3, 20, pay)
        assertEquals(value, OptionsCodec.decode(OptionsCodec.encode(value)))
        assertEquals(UserOptions(), OptionsCodec.decode("broken"))
        assertFalse(limits.copy(levels = listOf(2L, 2L, 3L)).valid())
        assertFalse(value.copy(marginDays = -1).valid())
        assertFalse(pay.copy(day = 32).valid())
        assertFalse(pay.copy(expectedMinor = 0L).valid())
    }

    @Test
    fun shortMonthsCollisionsAndDisabledReminders() {
        val month = YearMonth.of(2028, 2)
        val rule = MonthlyTime(31, LocalTime.of(15, 40))
        val due = month.atEndOfMonth().atTime(rule.time)
        assertEquals(due, rule.next(due.minusMinutes(1)))
        assertEquals(month.plusMonths(1).atEndOfMonth().atTime(rule.time), rule.next(due))
        assertEquals(month.atEndOfMonth(), limits.copy(startDay = 31).start(month.plusMonths(1).atDay(1)))
        val states = ServiceBill.entries.associateWith { BillState(timing = rule) }
        val days = calendarWeeks(month, emptyList<String>(), schedules = states) { it }.flatten().filterNotNull()
        assertEquals(3, days.last().bills.size)
        val disabled = rule.copy(enabled = false)
        assertEquals(null, ServiceBill.WATER.toNotify(due, BillState(timing = disabled)))
        assertEquals(null, PayrollReminder.toNotify(due, null, null, disabled))
        assertEquals(month, PayrollReminder.toNotify(due, null, null, rule))
        assertEquals(60L, NuPlan.exampleTerm(date, date.plusDays(60), 10_000_000L, 0))
    }
}
