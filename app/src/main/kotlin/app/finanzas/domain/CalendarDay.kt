package app.finanzas.domain

import app.finanzas.data.db.NuPositionEntity
import java.time.LocalDate
import java.time.YearMonth

/** Monday-first grid. Null cells only pad complete weeks, never represent an adjacent month. */
data class CalendarDay<T>(
    val date: LocalDate,
    val rows: List<T>,
    val bills: List<BillDate>,
    val maturities: List<NuPositionEntity>
)

fun <T> calendarWeeks(
    month: YearMonth,
    rows: List<T>,
    positions: List<NuPositionEntity> = emptyList(),
    schedules: Map<ServiceBill, BillState> = emptyMap(),
    occurredAt: (T) -> String
): List<List<CalendarDay<T>?>> {
    val byDate = rows.groupBy { LedgerTime.fromStorage(occurredAt(it)).toLocalDate() }
    val maturities = positions.groupBy { it.maturity }
    val leading = month.atDay(1).dayOfWeek.value - 1
    val days = mutableListOf<CalendarDay<T>?>()
    repeat(leading) { days.add(null) }
    for (number in 1..month.lengthOfMonth()) {
        val date = month.atDay(number)
        val bills = ServiceBill.entries.map { it.due(month, schedules[it]?.timing ?: it.defaultTime) }
            .filter { it.date == date }
        days.add(CalendarDay(date, byDate[date].orEmpty(), bills, maturities[date.toString()].orEmpty()))
    }
    while (days.size % WEEK_SIZE != 0) days.add(null)
    return days.chunked(WEEK_SIZE)
}

private const val WEEK_SIZE = 7
