package app.finanzas.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import app.finanzas.R
import app.finanzas.data.db.NuPositionEntity
import app.finanzas.data.db.TransactionRow
import app.finanzas.domain.BillDate
import app.finanzas.domain.BillState
import app.finanzas.domain.CalendarDay
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.Money
import app.finanzas.domain.MonthSummary
import app.finanzas.domain.ServiceBill
import app.finanzas.domain.calendarWeeks
import app.finanzas.ui.components.BillRow
import app.finanzas.ui.components.MonthHeader
import app.finanzas.ui.components.TransactionRowItem
import app.finanzas.ui.components.WarningBanner
import app.finanzas.ui.components.bogotaToday
import app.finanzas.ui.components.icon
import app.finanzas.ui.components.label
import app.finanzas.ui.theme.LocalSemanticColors
import app.finanzas.ui.theme.LocalSpacing
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

@Composable
fun MovementViewSwitch(mode: Int, onChange: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        val labels = listOf(R.string.view_list, R.string.view_calendar, R.string.view_payees)
        labels.forEachIndexed { index, label ->
            SegmentedButton(
                selected = mode == index,
                onClick = { onChange(index) },
                shape = SegmentedButtonDefaults.itemShape(index, labels.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.primary,
                    activeContentColor = MaterialTheme.colorScheme.onPrimary
                ),
                icon = {}
            ) { Text(stringResource(label)) }
        }
    }
}

@Composable
fun MovementCalendar(
    month: MonthState,
    bills: Map<ServiceBill, BillState>,
    positions: List<NuPositionEntity>,
    onBillDone: (BillDate) -> Unit,
    onShift: (Long) -> Unit,
    onOpen: (String) -> Unit
) {
    val today = bogotaToday()
    val spacing = LocalSpacing.current
    val weeks = remember(month, positions, bills) {
        calendarWeeks(month.month, month.rows, positions, bills) { it.tx.occurredAt }
    }
    var selected by rememberSaveable(month.month) { mutableLongStateOf(today.toEpochDay()) }
    val day = weeks.flatten().firstOrNull { it?.date?.toEpochDay() == selected }
    LazyColumn(
        contentPadding = PaddingValues(bottom = spacing.xxxl * 2),
        verticalArrangement = Arrangement.spacedBy(spacing.s)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { MonthHeader(month.month, onShift) }
                TextButton(onClick = {
                    val offset = ChronoUnit.MONTHS.between(month.month, YearMonth.from(today))
                    if (offset != 0L) onShift(offset)
                    selected = today.toEpochDay()
                }) { Text(stringResource(R.string.calendar_today)) }
            }
            CalendarTotals(month.summary)
        }
        item {
            CalendarGrid(weeks, today, day?.date) { selected = it.toEpochDay() }
        }
        if (day == null) {
            item { Text(stringResource(R.string.calendar_select), style = MaterialTheme.typography.bodyMedium) }
        } else {
            item {
                Text(LedgerTime.displayDate(day.date), style = MaterialTheme.typography.titleMedium)
                day.bills.forEach { bill -> BillRow(bill, bills.getValue(bill.service), today, onBillDone) }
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
            items(day.rows, key = {
                it.tx.id
            }) { row -> TransactionRowItem(row, showDate = false) { onOpen(row.tx.id) } }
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
    val spacing = LocalSpacing.current
    val expense = Money.netExpense(summary.expenseMinor)
    if (expense == null) {
        WarningBanner(stringResource(R.string.summary_overflow))
        return
    }
    val items = listOf(
        Triple(R.string.calendar_income, "+" + Money.format(summary.incomeMinor), semantic.income),
        Triple(R.string.calendar_expense, expense, semantic.expense)
    )
    val stacked = LocalDensity.current.fontScale > 1.25f || items.any { it.second.length > 15 }

    @Composable
    fun Metric(index: Int, modifier: Modifier) {
        val (title, value, color) = items[index]
        Surface(modifier, shape = MaterialTheme.shapes.medium, color = color.copy(alpha = 0.08f)) {
            Column(Modifier.padding(spacing.m)) {
                Text(stringResource(title), style = MaterialTheme.typography.labelMedium, color = color)
                Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
            }
        }
    }
    if (stacked) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            items.indices.forEach { Metric(it, Modifier.fillMaxWidth()) }
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
            items.indices.forEach { Metric(it, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun CalendarGrid(
    weeks: List<List<CalendarDay<TransactionRow>?>>,
    today: LocalDate,
    selected: LocalDate?,
    onSelect: (LocalDate) -> Unit
) {
    val spacing = LocalSpacing.current
    val locale = remember { Locale.forLanguageTag("es-CO") }
    Card(Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = spacing.s)) {
            // 44dp wide cells let seven days fit a 360dp phone without scrolling; height stays 48dp.
            val cell = (spacing.xxxl - spacing.xs) * maxOf(1f, LocalDensity.current.fontScale / 1.5f)
            val width = maxOf(maxWidth, cell * 7)
            Column(Modifier.horizontalScroll(rememberScrollState()).width(width)) {
                Row {
                    DayOfWeek.values().forEach { weekday ->
                        Text(
                            weekday.getDisplayName(TextStyle.SHORT, locale).trimEnd('.'),
                            modifier = Modifier.weight(1f).padding(vertical = spacing.xs),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                weeks.forEach { week ->
                    Row {
                        week.forEach { day ->
                            if (day == null) {
                                Spacer(Modifier.weight(1f))
                            } else {
                                CalendarCell(
                                    day,
                                    day.date == today,
                                    day.date == selected,
                                    Modifier.weight(1f),
                                    onSelect
                                )
                            }
                        }
                    }
                }
            }
        }
        Text(
            stringResource(R.string.calendar_legend),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = spacing.m, end = spacing.m, bottom = spacing.m)
        )
    }
}

@Composable
private fun CalendarCell(
    day: CalendarDay<TransactionRow>,
    today: Boolean,
    selected: Boolean,
    modifier: Modifier,
    onSelect: (LocalDate) -> Unit
) {
    val spacing = LocalSpacing.current
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val count = day.rows.size
    val service = day.bills.firstOrNull()?.service
    val description = listOfNotNull(
        stringResource(R.string.calendar_today).takeIf { today },
        LedgerTime.displayDate(day.date),
        pluralStringResource(R.plurals.calendar_count, count, count),
        stringResource(R.string.nu_position_cdt).takeIf { day.maturities.isNotEmpty() },
        day.bills.map { stringResource(it.service.label()) }.joinToString(", ").ifEmpty { null }
    ).joinToString(", ")
    val tint = if (selected) colors.onPrimary else colors.primary
    val background = when {
        selected -> colors.primary
        service != null || day.maturities.isNotEmpty() -> LocalSemanticColors.current.heroStart
        else -> colors.surface
    }
    Column(
        modifier.heightIn(min = spacing.xxxl)
            .clip(shape)
            .background(background)
            .then(if (today) Modifier.border(spacing.xs / 2, colors.primary, shape) else Modifier)
            .selectable(selected) { onSelect(day.date) }
            .clearAndSetSemantics { contentDescription = description }
            .padding(vertical = spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            day.date.dayOfMonth.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (today || selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) colors.onPrimary else colors.onSurface
        )
        if (day.maturities.isNotEmpty()) {
            Text(stringResource(R.string.nu_position_cdt), style = MaterialTheme.typography.labelSmall, color = tint)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
            if (service != null) Icon(painterResource(service.icon()), null, Modifier.size(spacing.l), tint)
            if (day.bills.size > 1) Text("+", color = tint, style = MaterialTheme.typography.labelSmall)
            if (count > 0) {
                Text(
                    count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = tint
                )
            }
        }
    }
}
