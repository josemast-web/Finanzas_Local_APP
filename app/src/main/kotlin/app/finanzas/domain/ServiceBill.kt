package app.finanzas.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

private const val WATER_DAY = 5
private const val WIFI_DAY = 19
private const val ELECTRICITY_DAY = 25

/** Fixed owner reminders, independent of detected recurring expenses and the ledger. */
enum class ServiceBill(val day: Int) {
    WATER(WATER_DAY),
    WIFI(WIFI_DAY),
    ELECTRICITY(ELECTRICITY_DAY);

    val defaultTime: MonthlyTime get() = MonthlyTime(day, NOTIFY_TIME)

    fun due(month: YearMonth, timing: MonthlyTime = defaultTime): BillDate = BillDate(this, timing.due(month))

    fun nextAlarm(now: LocalDateTime, timing: MonthlyTime = defaultTime): LocalDateTime = timing.next(now)

    fun toNotify(now: LocalDateTime, state: BillState): BillDate? {
        val timing = state.timing ?: defaultTime
        if (!timing.enabled) return null
        val bill = due(YearMonth.from(now), timing)
        return bill.takeIf {
            it.inWindow(now.toLocalDate()) &&
                !now.isBefore(it.date.atTime(timing.time)) &&
                !state.answered(it.month) &&
                !state.notified(it.month)
        }
    }

    fun upcoming(today: LocalDate, state: BillState): BillDate {
        val timing = state.timing ?: defaultTime
        val current = due(YearMonth.from(today), timing)
        return if (state.answered(current.month) || today > current.date.plusDays(GRACE_DAYS)) {
            due(current.month.plusMonths(1), timing)
        } else {
            current
        }
    }

    companion object {
        // Service reminders never carry over into the next month.
        const val GRACE_DAYS = 3L
        val NOTIFY_TIME: LocalTime = LocalTime.of(10, 0)
    }
}

data class BillState(val done: YearMonth? = null, val sent: YearMonth? = null, val timing: MonthlyTime? = null) {
    fun answered(month: YearMonth): Boolean = done != null && month <= done

    fun notified(month: YearMonth): Boolean = sent != null && month <= sent
}

data class BillDate(val service: ServiceBill, val date: LocalDate) {
    val month: YearMonth get() = YearMonth.from(date)

    fun inWindow(today: LocalDate): Boolean = today in date..date.plusDays(ServiceBill.GRACE_DAYS)
}
