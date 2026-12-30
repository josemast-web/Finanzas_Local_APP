package app.finanzas.ui.ledger

import app.finanzas.data.db.TransactionRow
import app.finanzas.domain.CalendarDay
import app.finanzas.domain.PlannedPayment
import java.time.LocalDate
import java.time.YearMonth

/** What a sheet draws. A turning sheet keeps its own month while the next one appears. */
data class SheetPage(
    val month: YearMonth,
    val weeks: List<List<CalendarDay<TransactionRow>?>>,
    val planned: Map<LocalDate, List<PlannedPayment>>
)
