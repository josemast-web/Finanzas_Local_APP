package app.finanzas.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

/** Monthly payroll reminder rules (docs/12 F19). Reminds only; it never creates income. */
object PayrollReminder {
    const val PAY_DAY = 30
    const val WINDOW_DAYS = 10L
    val NOTIFY_TIME: LocalTime = LocalTime.of(9, 0)

    /** Day 30, or the last day of a shorter month (February). */
    fun dueDate(month: YearMonth): LocalDate = month.atDay(minOf(PAY_DAY, month.lengthOfMonth()))

    /** Due date still waiting for the owner, or null when done, not due yet or past the window. */
    fun pending(today: LocalDate, doneMonth: YearMonth?): LocalDate? {
        val thisMonth = YearMonth.from(today)
        val due = dueDate(thisMonth).takeIf { !today.isBefore(it) } ?: dueDate(thisMonth.minusMonths(1))
        val expired = today.isAfter(due.plusDays(WINDOW_DAYS))
        val done = doneMonth != null && !YearMonth.from(due).isAfter(doneMonth)
        return due.takeUnless { expired || done }
    }

    /** Month to notify now; at most one notification per month, never before [NOTIFY_TIME]. */
    fun toNotify(now: LocalDateTime, doneMonth: YearMonth?, notifiedMonth: YearMonth?): YearMonth? {
        val due = pending(now.toLocalDate(), doneMonth) ?: return null
        val month = YearMonth.from(due)
        val alreadyNotified = notifiedMonth != null && !month.isAfter(notifiedMonth)
        return month.takeUnless { alreadyNotified || now.isBefore(due.atTime(NOTIFY_TIME)) }
    }

    /** First reminder time strictly after [now]. */
    fun nextAlarm(now: LocalDateTime): LocalDateTime {
        val month = YearMonth.from(now)
        val current = dueDate(month).atTime(NOTIFY_TIME)
        return if (current.isAfter(now)) current else dueDate(month.plusMonths(1)).atTime(NOTIFY_TIME)
    }
}
