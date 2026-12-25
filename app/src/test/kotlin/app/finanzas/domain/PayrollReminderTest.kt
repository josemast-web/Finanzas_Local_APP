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
    fun notifiesOncePerMonthFromNine() {
        val nine = payDay.atTime(9, 0)
        assertNull(PayrollReminder.toNotify(nine.minusMinutes(1), null, null))
        assertEquals(december, PayrollReminder.toNotify(nine, null, november))
        assertNull(PayrollReminder.toNotify(nine, null, december))
        assertNull(PayrollReminder.toNotify(nine, december, null))
        // The phone was off on day 30.
        assertEquals(december, PayrollReminder.toNotify(LocalDateTime.of(2027, 1, 2, 7, 0), null, null))
    }

    @Test
    fun nextAlarmIsStrictlyInTheFuture() {
        val nine = payDay.atTime(9, 0)
        assertEquals(nine, PayrollReminder.nextAlarm(LocalDateTime.of(2026, 12, 25, 12, 0)))
        assertEquals(LocalDateTime.of(2027, 1, 30, 9, 0), PayrollReminder.nextAlarm(nine))
        assertEquals(
            LocalDateTime.of(2027, 2, 28, 9, 0),
            PayrollReminder.nextAlarm(LocalDateTime.of(2027, 1, 31, 8, 0))
        )
    }
}
