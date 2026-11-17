package app.finanzas.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class RecurringOccurrence(
    val merchant: String?,
    val description: String?,
    val date: LocalDate,
    val amountMinor: Long,
    val scheduledBill: Boolean = false,
    val accountId: String? = null
)

data class RecurringCandidate(
    val merchantKey: String,
    val expectedAmountMinor: Long,
    val cadenceDays: Int,
    val lastOccurredAt: LocalDate
) {
    val nextDueDate: LocalDate get() = lastOccurredAt.plusDays(cadenceDays.toLong())
}

object RecurringPayments {
    const val MIN_CADENCE = 26
    const val MAX_CADENCE = 35
    const val UNKNOWN_BILL_PREFIX = "FACTURA PROGRAMADA|"
    private const val ORDINARY_MINIMUM = 3
    private const val AMOUNT_VARIATION_FACTOR = 10L

    fun detect(rows: List<RecurringOccurrence>, dismissedKeys: Set<String> = emptySet()): List<RecurringCandidate> =
        rows.filter { it.amountMinor > 0 }.mapNotNull { row -> key(row)?.let { it to row } }
            .groupBy({ it.first }, { it.second })
            .filterKeys { it !in dismissedKeys }
            .mapNotNull { (key, occurrences) -> candidate(key, occurrences) }
            .sortedBy { it.merchantKey }

    private fun key(row: RecurringOccurrence): String? =
        normalizePlanningText(row.merchant) ?: normalizePlanningText(row.description)
            ?: row.accountId?.takeIf { row.scheduledBill }?.let { UNKNOWN_BILL_PREFIX + it }

    fun validKey(value: String, accountIds: Set<String>): Boolean = if (value.startsWith(UNKNOWN_BILL_PREFIX)) {
        value.removePrefix(UNKNOWN_BILL_PREFIX) in accountIds
    } else {
        normalizePlanningText(value) == value
    }

    private fun candidate(key: String, occurrences: List<RecurringOccurrence>): RecurringCandidate? {
        val ordered = occurrences.sortedBy { it.date }
        val hasScheduledPair = ordered.count { it.scheduledBill } >= 2
        if (ordered.size < ORDINARY_MINIMUM && !hasScheduledPair) return null
        val intervals = ordered.zipWithNext { first, second ->
            ChronoUnit.DAYS.between(first.date, second.date)
        }.sorted()
        val low = intervals[(intervals.size - 1) / 2]
        val high = intervals[intervals.size / 2]
        val doubledMedian = low + high
        if (doubledMedian !in (MIN_CADENCE * 2L)..(MAX_CADENCE * 2L)) return null
        val amounts = ordered.map { it.amountMinor }.sorted()
        val spread = amounts.last() - amounts.first()
        val amountFits = spread <= amounts.first() / AMOUNT_VARIATION_FACTOR
        return RecurringCandidate(key, median(amounts), median(intervals).toInt(), ordered.last().date)
            .takeIf { amountFits }
    }

    private fun median(sorted: List<Long>): Long {
        val low = sorted[(sorted.size - 1) / 2]
        val high = sorted[sorted.size / 2]
        return low + (high - low) / 2
    }
}
