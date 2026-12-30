package app.finanzas.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.finanzas.R
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.NuPositionEntity
import app.finanzas.data.db.RecurringSeriesEntity
import app.finanzas.data.db.TransactionRow
import app.finanzas.domain.BillDate
import app.finanzas.domain.BillState
import app.finanzas.domain.CalendarDay
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.Money
import app.finanzas.domain.MonthSummary
import app.finanzas.domain.PlannedPayments
import app.finanzas.domain.ServiceBill
import app.finanzas.domain.calendarWeeks
import app.finanzas.domain.daySummary
import app.finanzas.domain.hasDayTotal
import app.finanzas.ui.components.BillRow
import app.finanzas.ui.components.FlowTotals
import app.finanzas.ui.components.FlowValue
import app.finanzas.ui.components.LocalBottomBarSpace
import app.finanzas.ui.components.PillSwitch
import app.finanzas.ui.components.RowGroup
import app.finanzas.ui.components.TransactionRowItem
import app.finanzas.ui.components.WarningBanner
import app.finanzas.ui.components.bogotaToday
import app.finanzas.ui.theme.LocalSemanticColors
import app.finanzas.ui.theme.LocalSpacing
import java.time.YearMonth
import java.time.temporal.ChronoUnit

@Composable
fun MovementViewSwitch(mode: Int, onChange: (Int) -> Unit) {
    val labels = listOf(R.string.view_list, R.string.view_calendar, R.string.view_payees).map { stringResource(it) }
    PillSwitch(labels, mode, onChange = onChange)
}

@Composable
fun MovementCalendar(
    month: MonthState,
    bills: Map<ServiceBill, BillState>,
    positions: List<NuPositionEntity>,
    categories: List<CategoryEntity>,
    series: List<RecurringSeriesEntity>?,
    onBillDone: (BillDate) -> Unit,
    onShift: (Long) -> Unit,
    onOpen: (String) -> Unit
) {
    val today = bogotaToday()
    val spacing = LocalSpacing.current
    val weeks = remember(month, positions, bills) {
        calendarWeeks(month.month, month.rows, positions, bills) { it.tx.occurredAt }
    }
    // Until the series load, a total would silently miss payments.
    val planned = remember(month.month, today, bills, series) {
        series?.let { PlannedPayments.forMonth(month.month, today, bills, it) }
    }
    val plannedByDay = remember(planned) { planned.orEmpty().groupBy { it.date } }
    val byId = remember(categories) { categories.associateBy { it.id } }
    var selected by rememberSaveable(month.month) { mutableLongStateOf(today.toEpochDay()) }
    val day = weeks.flatten().firstOrNull { it?.date?.toEpochDay() == selected }
    LazyColumn(
        contentPadding = PaddingValues(bottom = LocalBottomBarSpace.current + spacing.l),
        verticalArrangement = Arrangement.spacedBy(spacing.s)
    ) {
        item(key = "totals") {
            CalendarTotals(month.summary)
        }
        if (planned != null &&
            PlannedPayments.covers(month.month, today)
        ) {
            item(key = "planned") { PlannedCard(planned) }
        }
        // A stable key keeps the turn running when the planned card above appears or leaves.
        item(key = "sheet") {
            CalendarSheet(
                page = SheetPage(month.month, weeks, plannedByDay),
                categories = byId,
                today = today,
                selected = day?.date,
                onShift = onShift,
                onToday = {
                    val offset = ChronoUnit.MONTHS.between(month.month, YearMonth.from(today))
                    if (offset != 0L) onShift(offset)
                    selected = today.toEpochDay()
                },
                onSelect = { selected = it.toEpochDay() }
            )
        }
        if (day == null) {
            item { Text(stringResource(R.string.calendar_select), style = MaterialTheme.typography.bodyMedium) }
        } else {
            item {
                DayHeading(day)
                day.bills.forEach { bill -> BillRow(bill, bills.getValue(bill.service), today, onBillDone) }
                plannedByDay[day.date].orEmpty().filter { it.service == null }.forEach { PlannedLine(it) }
                day.maturities.forEach {
                    Text(
                        stringResource(R.string.calendar_cdt, it.name, Money.format(it.amountMinor)),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (day.rows.isEmpty()) {
                    Text(
                        stringResource(R.string.calendar_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (day.rows.isNotEmpty()) item { DayRows(day.rows, onOpen) }
        }
    }
}

@Composable
private fun CalendarTotals(summary: MonthSummary) {
    if (summary !is MonthSummary.Ok) {
        WarningBanner(stringResource(R.string.summary_overflow))
        return
    }
    val semantic = LocalSemanticColors.current
    val expense = Money.netExpense(summary.expenseMinor)
    if (expense == null) {
        WarningBanner(stringResource(R.string.summary_overflow))
        return
    }
    FlowTotals(
        listOf(
            FlowValue(R.string.calendar_income, "+" + Money.format(summary.incomeMinor), semantic.income),
            FlowValue(R.string.calendar_expense, expense, semantic.expense)
        )
    )
}

/** Day name and its confirmed result. Unconfirmed money is never part of the figure. */
@Composable
private fun DayHeading(day: CalendarDay<TransactionRow>) {
    val spacing = LocalSpacing.current
    val txs = day.rows.map { it.tx }
    val total = if (!hasDayTotal(txs)) {
        null
    } else {
        (daySummary(txs) as? MonthSummary.Ok)?.netMinor?.let { Money.netExpense(-it) }
            ?: stringResource(R.string.hero_balance_unavailable)
    }
    FlowRow(
        Modifier.fillMaxWidth().padding(top = spacing.s, bottom = spacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            LedgerTime.displayDay(day.date),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() }
        )
        if (total != null) {
            val spoken = stringResource(R.string.calendar_day_total, total)
            Text(
                total,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.semantics { contentDescription = spoken }
            )
        }
    }
    if (total != null && txs.any { it.status == LedgerStatus.PENDING }) {
        Text(
            stringResource(R.string.calendar_day_pending),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DayRows(rows: List<TransactionRow>, onOpen: (String) -> Unit) {
    RowGroup(rows) { row -> TransactionRowItem(row, showDate = false) { onOpen(row.tx.id) } }
}
