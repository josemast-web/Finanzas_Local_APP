package app.finanzas.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

/** Monthly payroll reminder rules (docs/12 F19). Reminds only; it never creates income. */
object PayrollReminder {
    const val PAY_DAY = 30
    const val WINDOW_DAYS = 10L
    val NOTIFY_TIME: LocalTime = LocalTime.of(16, 0)

    val defaultTime: MonthlyTime get() = MonthlyTime(PAY_DAY, NOTIFY_TIME)

    /** Day 30, or the last day of a shorter month (February). */
    fun dueDate(month: YearMonth): LocalDate = month.atDay(minOf(PAY_DAY, month.lengthOfMonth()))

    /** Due date still waiting for the owner, or null when done, not due yet or past the window. */
    fun pending(today: LocalDate, doneMonth: YearMonth?, rule: MonthlyTime = defaultTime): LocalDate? {
        if (!rule.enabled) return null
        val thisMonth = YearMonth.from(today)
        val due = rule.due(thisMonth).takeIf { !today.isBefore(it) } ?: rule.due(thisMonth.minusMonths(1))
        val expired = today.isAfter(due.plusDays(WINDOW_DAYS))
        val done = doneMonth != null && !YearMonth.from(due).isAfter(doneMonth)
        return due.takeUnless { expired || done }
    }

    /** Month to notify now; at most one notification per month, never before [NOTIFY_TIME]. */
    fun toNotify(
        now: LocalDateTime,
        doneMonth: YearMonth?,
        notifiedMonth: YearMonth?,
        rule: MonthlyTime = defaultTime
    ): YearMonth? {
        val due = pending(now.toLocalDate(), doneMonth, rule) ?: return null
        val month = YearMonth.from(due)
        val alreadyNotified = notifiedMonth != null && !month.isAfter(notifiedMonth)
        return month.takeUnless { alreadyNotified || now.isBefore(due.atTime(rule.time)) }
    }

    /** First reminder time strictly after [now]. */
    fun nextAlarm(now: LocalDateTime, rule: MonthlyTime = defaultTime): LocalDateTime = rule.next(now)
}
