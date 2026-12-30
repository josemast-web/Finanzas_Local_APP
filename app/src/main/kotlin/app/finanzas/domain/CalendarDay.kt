package app.finanzas.domain

import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.NuPositionEntity
import app.finanzas.data.db.TransactionEntity
import app.finanzas.parser.TxType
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

/** The movement that represents a day: confirmed first, then expenses, then the largest amount. */
fun dayFace(rows: List<TransactionEntity>): TransactionEntity? = rows.minWithOrNull(
    compareByDescending<TransactionEntity> { it.status == LedgerStatus.CONFIRMED }
        .thenBy { it.excludeFromReports }
        .thenByDescending { it.type == TxType.EXPENSE }
        .thenByDescending { it.amountMinor }
        .thenBy { it.id }
)

/** Same policy as the month: Pending, transfers, adjustments and excluded rows stay out. */
fun daySummary(rows: List<TransactionEntity>): MonthSummary = SummaryCalculator.compute(
    rows.map { Movement(it.type, it.amountMinor, it.status, it.categoryId, it.excludeFromReports) }
)

/** Whether a day total says anything: a day with only transfers or Pending has none. */
fun hasDayTotal(rows: List<TransactionEntity>): Boolean = rows.any {
    it.status == LedgerStatus.CONFIRMED &&
        !it.excludeFromReports &&
        it.type in setOf(TxType.EXPENSE, TxType.INCOME, TxType.REFUND)
}

private const val WEEK_SIZE = 7
