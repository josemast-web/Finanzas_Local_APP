package app.finanzas.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

enum class Appearance { SYSTEM, LIGHT, DARK }

data class MonthlyTime(
    val day: Int,
    val time: LocalTime,
    val enabled: Boolean = true,
    val expectedMinor: Long? = null
) {
    fun due(month: YearMonth): LocalDate = month.atDay(day.coerceAtMost(month.lengthOfMonth()))

    fun next(now: LocalDateTime): LocalDateTime {
        val month = YearMonth.from(now)
        val due = due(month).atTime(time)
        return if (now < due) due else due(month.plusMonths(1)).atTime(time)
    }

    fun valid(): Boolean = day in 1..LAST_DAY &&
        time.second == 0 &&
        time.nano == 0 &&
        (expectedMinor == null || expectedMinor > 0)

    companion object {
        const val LAST_DAY = 31
    }
}

data class UserOptions(
    val appearance: Appearance = Appearance.SYSTEM,
    val hideFigures: Boolean = false,
    val movementView: Int = 0,
    val historyMonths: Int = 6,
    val marginDays: Int = 7,
    val salary: MonthlyTime = MonthlyTime(PayrollReminder.PAY_DAY, PayrollReminder.NOTIFY_TIME),
    val services: Map<ServiceBill, MonthlyTime> = ServiceBill.entries.associateWith { it.defaultTime },
    val spending: SpendingLimits = SpendingLimits()
) {
    fun valid(): Boolean = movementView in 0..2 &&
        historyMonths in HISTORY &&
        marginDays in 0..MAX_MARGIN &&
        salary.valid() &&
        ServiceBill.entries.all { services[it]?.valid() == true } &&
        spending.valid()

    companion object {
        val HISTORY = listOf(1, 3, 6)
        const val MAX_MARGIN = 90
    }
}

data class SpendingLimits(
    val enabled: Boolean = true,
    val startDay: Int = 1,
    val levels: List<Long> = listOf(FIRST_MINOR, SECOND_MINOR, THIRD_MINOR)
) {
    fun valid(): Boolean = startDay in 1..MonthlyTime.LAST_DAY &&
        levels.size == LEVEL_COUNT &&
        levels.all { it > 0L } &&
        levels.zipWithNext().all { (a, b) -> a < b }

    fun start(today: LocalDate): LocalDate {
        val rule = MonthlyTime(startDay, LocalTime.MIDNIGHT)
        val month = YearMonth.from(today)
        val initial = rule.due(month)
        return if (initial > today) rule.due(month.minusMonths(1)) else initial
    }

    fun level(net: Long): Int = levels.count { net > it }

    fun key(): String = listOf(enabled, startDay, levels.joinToString(",")).joinToString("/")

    companion object {
        const val LEVEL_COUNT = 3
        private const val FIRST_MINOR = 100_000_000L
        private const val SECOND_MINOR = 150_000_000L
        private const val THIRD_MINOR = 200_000_000L
    }
}

data class SpendingSnapshot(val start: LocalDate, val total: Long, val limits: SpendingLimits) {
    val level: Int get() = limits.level(total)
    val key: String get() = limits.key() + "/" + start

    /** The limit the bar measures: the next one to cross, or the highest once all are crossed. */
    val target: Long get() = limits.levels.getOrElse(level) { limits.levels.last() }

    /** Spent share of [target], 0 to 10,000. Refunds above expenses count as zero. */
    val progressBasisPoints: Int get() = ExpenseCharts.basisPoints(total, target)
}

data class AlertRecord(val key: String, val level: Int)
data class AlertDecision(val next: AlertRecord, val notify: Boolean)

/** Never ring for the initial snapshot, an edited limit or a recrossing after a refund. */
fun SpendingSnapshot.decide(prior: AlertRecord?): AlertDecision {
    val samePeriod = prior?.key == key
    val previous = if (samePeriod) prior.level else 0
    val newLimit = prior == null || !prior.key.startsWith(limits.key() + "/")
    val next = AlertRecord(key, maxOf(level, previous))
    return AlertDecision(next, limits.enabled && !newLimit && level > previous)
}
