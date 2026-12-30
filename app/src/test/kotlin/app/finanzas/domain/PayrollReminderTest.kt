package app.finanzas.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PayrollReminderTest {
    private val november = YearMonth.of(2026, 11)
    private val december = YearMonth.of(2026, 12)
    private val payDay = LocalDate.of(2026, 12, 30)

    @Test
    fun dueOnDay30OrLastDayOfFebruary() {
        assertEquals(payDay, PayrollReminder.dueDate(december))
        assertEquals(LocalDate.of(2027, 2, 28), PayrollReminder.dueDate(YearMonth.of(2027, 2)))
        assertEquals(LocalDate.of(2028, 2, 29), PayrollReminder.dueDate(YearMonth.of(2028, 2)))
    }

    @Test
    fun noticeStaysThroughTheWindowAcrossTheYear() {
        assertNull(PayrollReminder.pending(payDay.minusDays(1), null))
        assertEquals(payDay, PayrollReminder.pending(payDay, null))
        assertEquals(payDay, PayrollReminder.pending(LocalDate.of(2027, 1, 9), null))
        assertNull(PayrollReminder.pending(LocalDate.of(2027, 1, 10), null))
    }

    @Test
    fun doneMonthHidesOnlyThatMonth() {
        assertNull(PayrollReminder.pending(payDay, december))
        assertEquals(payDay, PayrollReminder.pending(payDay, november))
    }

    @Test
    fun notifiesOncePerMonthFromFourPm() {
        val fourPm = payDay.atTime(16, 0)
        assertNull(PayrollReminder.toNotify(payDay.atTime(9, 0), null, null))
        assertNull(PayrollReminder.toNotify(fourPm.minusMinutes(1), null, null))
        assertEquals(december, PayrollReminder.toNotify(fourPm, null, november))
        assertNull(PayrollReminder.toNotify(fourPm, null, december))
        assertNull(PayrollReminder.toNotify(fourPm, december, null))
        // The phone was off on day 30.
        assertEquals(december, PayrollReminder.toNotify(LocalDateTime.of(2027, 1, 2, 7, 0), null, null))
    }

    @Test
    fun nextAlarmIsStrictlyInTheFuture() {
        val fourPm = payDay.atTime(16, 0)
        assertEquals(fourPm, PayrollReminder.nextAlarm(LocalDateTime.of(2026, 12, 30, 12, 0)))
        assertEquals(LocalDateTime.of(2027, 1, 30, 16, 0), PayrollReminder.nextAlarm(fourPm))
        assertEquals(
            LocalDateTime.of(2027, 2, 28, 16, 0),
            PayrollReminder.nextAlarm(LocalDateTime.of(2027, 1, 31, 8, 0))
        )
    }
}
