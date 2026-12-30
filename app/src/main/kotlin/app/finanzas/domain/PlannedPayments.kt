package app.finanzas.domain

import app.finanzas.data.db.RecurringSeriesEntity
import app.finanzas.data.db.RecurringStatus
import java.time.LocalDate
import java.time.YearMonth

/** An expected payment. It is never ledger evidence and never enters a confirmed total. */
data class PlannedPayment(
    val date: LocalDate,
    /** Null when nobody has set or observed an amount; it is reported, never assumed. */
    val amountMinor: Long?,
    val service: ServiceBill? = null,
    val seriesKey: String? = null
)

data class PlannedTotal(
    /** Null when checked arithmetic failed. */
    val knownMinor: Long?,
    val withoutAmount: Int
)

/** Unpaid services and active recurring payments of one month. */
object PlannedPayments {
    /** Recurring dates are estimates, so nothing is projected past the next month. */
    fun covers(month: YearMonth, today: LocalDate): Boolean {
        val current = YearMonth.from(today)
        return month == current || month == current.plusMonths(1)
    }

    fun forMonth(
        month: YearMonth,
        today: LocalDate,
        schedules: Map<ServiceBill, BillState>,
        series: List<RecurringSeriesEntity>
    ): List<PlannedPayment> {
        if (!covers(month, today)) return emptyList()
        val active = series.filter { it.status == RecurringStatus.ACTIVE }
        // The same provider can be a service and a detected series; it is one payment.
        val byService = active.mapNotNull { row -> serviceOf(row.merchantKey)?.let { it to row } }.toMap()
        val services = ServiceBill.entries.mapNotNull { service ->
            service(service, schedules[service] ?: BillState(), byService[service], month, today)
        }
        val recurring = active.filter { serviceOf(it.merchantKey) == null }.mapNotNull { recurring(it, month, today) }
        return (services + recurring).sortedWith(compareBy({ it.date }, { it.service }, { it.seriesKey }))
    }

    fun total(payments: List<PlannedPayment>): PlannedTotal = PlannedTotal(
        AccountBalance.total(payments.mapNotNull { it.amountMinor }),
        payments.count {
            it.amountMinor ==
                null
        }
    )

    private fun service(
        service: ServiceBill,
        state: BillState,
        matched: RecurringSeriesEntity?,
        month: YearMonth,
        today: LocalDate
    ): PlannedPayment? {
        val timing = state.timing ?: service.defaultTime
        val due = service.due(month, timing)
        val open = if (month == YearMonth.from(today)) service.upcoming(today, state) == due else !state.answered(month)
        // A confirmed payment to the provider this month settles it even without "Ya pague".
        val settled = matched != null && YearMonth.from(LocalDate.parse(matched.lastOccurredAt)) == month
        if (!open || settled) return null
        return PlannedPayment(due.date, timing.expectedMinor ?: matched?.expectedAmountMinor, service)
    }

    private fun recurring(row: RecurringSeriesEntity, month: YearMonth, today: LocalDate): PlannedPayment? {
        val next = LocalDate.parse(row.nextDueDate)
        // Past the same grace period as services, the series is late or over: stop expecting it.
        if (next.plusDays(ServiceBill.GRACE_DAYS) < today) return null
        val date = listOf(next, next.plusDays(row.cadenceDays.toLong())).firstOrNull { YearMonth.from(it) == month }
        return date?.let { PlannedPayment(it, row.expectedAmountMinor, seriesKey = row.merchantKey) }
    }

    private fun serviceOf(merchantKey: String): ServiceBill? = when (PayeeBrand.identify(merchantKey)) {
        PayeeBrand.TRIPLE_A -> ServiceBill.WATER
        PayeeBrand.TIGO -> ServiceBill.WIFI
        PayeeBrand.AIR_E -> ServiceBill.ELECTRICITY
        else -> null
    }
}
