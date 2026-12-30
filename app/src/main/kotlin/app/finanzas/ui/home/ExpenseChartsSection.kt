package app.finanzas.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.finanzas.R
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.TransactionRow
import app.finanzas.domain.CategoryStyle
import app.finanzas.domain.ChartMovement
import app.finanzas.domain.ExpenseChartData
import app.finanzas.domain.ExpenseCharts
import app.finanzas.domain.ExpenseSlice
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.Money
import app.finanzas.ui.components.SectionHeader
import app.finanzas.ui.components.bogotaToday
import app.finanzas.ui.theme.LocalSemanticColors
import app.finanzas.ui.theme.LocalSpacing
import java.time.YearMonth

/**
 * Gross expenses by day and category. The legend is the only category list: a parent opens its
 * subcategories, "Otras" opens the full list and any other row opens its movements.
 */
@Composable
fun ExpenseChartsSection(
    month: YearMonth,
    rows: List<TransactionRow>,
    categories: List<CategoryEntity>,
    netExpenseMinor: Long,
    onCategory: (String?) -> Unit
) {
    var parentId by rememberSaveable(month.toString()) { mutableStateOf<String?>(null) }
    var showAll by rememberSaveable(month.toString()) { mutableStateOf(false) }
    val byId = categories.associateBy { it.id }
    val data = remember(month, rows, categories, parentId, showAll) {
        ExpenseCharts.build(
            month,
            rows.filter { row ->
                parentId == null ||
                    row.tx.categoryId == parentId ||
                    byId[row.tx.categoryId]?.parentId == parentId
            }.map { row ->
                ChartMovement(
                    row.tx.occurredAt,
                    row.tx.type,
                    row.tx.status,
                    if (parentId == null) byId[row.tx.categoryId]?.parentId ?: row.tx.categoryId else row.tx.categoryId,
                    row.tx.amountMinor,
                    row.tx.excludeFromReports
                )
            },
            if (showAll) Int.MAX_VALUE else DEFAULT_SLICES
        )
    }
    SectionHeader(stringResource(R.string.charts_title))
    when {
        data == null -> Text(stringResource(R.string.chart_unavailable))
        data.totalMinor == 0L -> Text(stringResource(R.string.chart_empty))
        else -> {
            val parent = parentId?.let(byId::get)
            val refunds = data.totalMinor - netExpenseMinor
            if (parent == null && refunds > 0) {
                Text(
                    stringResource(R.string.chart_gross, Money.format(refunds)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            DailyChart(month, data)
            if (parent != null) {
                TextButton(onClick = { parentId = null }) { Text(stringResource(R.string.chart_back)) }
                TextButton(onClick = { onCategory(parent.id) }) {
                    Text(stringResource(R.string.chart_open_parent, parent.name))
                }
            }
            CategoryChart(
                data,
                categories,
                opensChildren = { id -> parentId == null && id != null && categories.any { it.parentId == id } },
                onSlice = { slice, children ->
                    when {
                        slice.other -> showAll = true
                        children -> {
                            parentId = slice.categoryId
                            showAll = false
                        }
                        else -> onCategory(slice.categoryId)
                    }
                }
            )
            if (showAll && data.slices.size > DEFAULT_SLICES) {
                TextButton(onClick = { showAll = false }) { Text(stringResource(R.string.chart_less)) }
            }
        }
    }
}

@Composable
private fun DailyChart(month: YearMonth, data: ExpenseChartData) {
    val spacing = LocalSpacing.current
    // Not primary: a green line would read as income.
    val lineColor = LocalSemanticColors.current.chart.first()
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val today = bogotaToday()
    // Days that have not happened are not zero-expense days.
    val days = if (month == YearMonth.from(today)) data.dailyMinor.take(today.dayOfMonth) else data.dailyMinor
    val max = data.dailyMinor.maxOrNull() ?: 0L
    val peakDay = LedgerTime.displayDate(month.atDay(data.dailyMinor.indexOf(max) + 1))
    val description =
        stringResource(R.string.chart_access_days, Money.format(data.totalMinor), Money.format(max), peakDay)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(spacing.l), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            Text(stringResource(R.string.chart_daily), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.chart_peak, Money.format(max), peakDay),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Canvas(
                Modifier.fillMaxWidth().height(120.dp)
                    .semantics { contentDescription = description }
            ) {
                listOf(0f, size.height / 2f, size.height).forEach { y ->
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                }
                val path = Path()
                var last = Offset.Zero
                days.forEachIndexed { index, value ->
                    val x = size.width * index / (data.dailyMinor.size - 1).coerceAtLeast(1)
                    val y = size.height * (1f - ExpenseCharts.basisPoints(value, max) / 10_000f)
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    last = Offset(x, y)
                }
                drawPath(path, lineColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                drawCircle(lineColor, 4.dp.toPx(), last)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.chart_day, 1), style = MaterialTheme.typography.bodySmall)
                Text(
                    stringResource(R.string.chart_day, data.dailyMinor.size),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun CategoryChart(
    data: ExpenseChartData,
    categories: List<CategoryEntity>,
    opensChildren: (String?) -> Boolean,
    onSlice: (ExpenseSlice, Boolean) -> Unit
) {
    val spacing = LocalSpacing.current
    val colors = LocalSemanticColors.current.chart
    val separator = MaterialTheme.colorScheme.surface
    val byId = categories.associateBy { it.id }
    val preferred = data.slices.map { slice ->
        byId[slice.categoryId]?.let {
            CategoryStyle.colors.indexOf(CategoryStyle.colorOf(it)).takeIf { index ->
                index >=
                    0
            }
        }
    }
    val palette = ExpenseCharts.distinctColors(preferred, colors.size).map(colors::get)
    val noCategory = stringResource(R.string.no_category)
    val other = stringResource(R.string.chart_other)
    val description = stringResource(R.string.chart_access_categories, data.slices.size, Money.format(data.totalMinor))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(spacing.l), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text(stringResource(R.string.chart_categories), style = MaterialTheme.typography.titleMedium)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(164.dp).semantics { contentDescription = description }) {
                    var start = -90f
                    data.slices.forEachIndexed { index, slice ->
                        val sweep = if (index == data.slices.lastIndex) {
                            270f - start
                        } else {
                            360f * ExpenseCharts.basisPoints(slice.amountMinor, data.totalMinor) / 10_000f
                        }
                        drawArc(palette[index], start, sweep, useCenter = true)
                        if (data.slices.size > 1) {
                            drawArc(separator, start, sweep, useCenter = true, style = Stroke(2.dp.toPx()))
                        }
                        start += sweep
                    }
                }
            }
            data.slices.forEachIndexed { index, slice ->
                val children = !slice.other && opensChildren(slice.categoryId)
                val action = when {
                    slice.other -> R.string.chart_open_all
                    children -> R.string.chart_open_children
                    else -> R.string.chart_open_movements
                }
                val share = ExpenseCharts.basisPoints(slice.amountMinor, data.totalMinor) / 100
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .heightIn(min = spacing.xxxl)
                        .clickable(onClickLabel = stringResource(action)) { onSlice(slice, children) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.s)
                ) {
                    Box(Modifier.size(12.dp).background(palette[index], MaterialTheme.shapes.small))
                    Text(
                        if (slice.other) other else byId[slice.categoryId]?.name ?: noCategory,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        stringResource(R.string.chart_share, Money.format(slice.amountMinor), share),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                    )
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private const val DEFAULT_SLICES = 5
