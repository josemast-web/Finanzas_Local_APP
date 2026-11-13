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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import app.finanzas.domain.ChartMovement
import app.finanzas.domain.ExpenseChartData
import app.finanzas.domain.ExpenseCharts
import app.finanzas.domain.Money
import app.finanzas.ui.components.SectionHeader
import app.finanzas.ui.theme.LocalSemanticColors
import app.finanzas.ui.theme.LocalSpacing
import java.time.YearMonth

@Composable
fun ExpenseChartsSection(month: YearMonth, rows: List<TransactionRow>, categories: List<CategoryEntity>) {
    var parentId by remember(month) { mutableStateOf<String?>(null) }
    val byId = categories.associateBy { it.id }
    val data = remember(month, rows, categories, parentId) {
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
            }
        )
    }
    SectionHeader(stringResource(R.string.charts_title))
    when {
        data == null -> Text(stringResource(R.string.chart_unavailable))
        data.totalMinor == 0L -> Text(stringResource(R.string.chart_empty))
        else -> {
            DailyChart(data)
            if (parentId !=
                null
            ) {
                androidx.compose.material3.TextButton(onClick = {
                    parentId = null
                }) { Text(stringResource(R.string.chart_back)) }
            }
            CategoryChart(data, categories) { id ->
                if (id != null && categories.any { it.parentId == id }) parentId = id
            }
        }
    }
}

@Composable
private fun DailyChart(data: ExpenseChartData) {
    val spacing = LocalSpacing.current
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val max = data.dailyMinor.maxOrNull() ?: 0L
    val description = stringResource(R.string.chart_access_days, data.dailyMinor.size, Money.format(data.totalMinor))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(spacing.l), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            Text(stringResource(R.string.chart_daily), style = MaterialTheme.typography.titleMedium)
            Canvas(
                Modifier.fillMaxWidth().height(120.dp)
                    .semantics { contentDescription = description }
            ) {
                drawLine(gridColor, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                drawLine(gridColor, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 1.dp.toPx())
                val path = Path()
                data.dailyMinor.forEachIndexed { index, value ->
                    val x = size.width * index / (data.dailyMinor.size - 1).coerceAtLeast(1)
                    val y = size.height * (1f - ExpenseCharts.basisPoints(value, max) / 10_000f)
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, lineColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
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
private fun CategoryChart(data: ExpenseChartData, categories: List<CategoryEntity>, onCategory: (String?) -> Unit) {
    val spacing = LocalSpacing.current
    val semantic = LocalSemanticColors.current
    val palette = data.slices.mapIndexed { index, slice ->
        categories.firstOrNull {
            it.id == slice.categoryId
        }?.colorKey?.let { key ->
            semantic.chart[app.finanzas.domain.CategoryStyle.colors.indexOf(key).coerceAtLeast(0)]
        }
            ?: semantic.chart[index]
    }
    val categoryNames = categories.associateBy({ it.id }, { it.name })
    val noCategory = stringResource(R.string.no_category)
    val other = stringResource(R.string.chart_other)
    val description = stringResource(R.string.chart_access_categories, data.slices.size, Money.format(data.totalMinor))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(spacing.l), verticalArrangement = Arrangement.spacedBy(spacing.m)) {
            Text(stringResource(R.string.chart_categories), style = MaterialTheme.typography.titleMedium)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Canvas(
                    Modifier.size(164.dp).semantics {
                        contentDescription = description
                    }
                ) {
                    var start = -90f
                    data.slices.forEachIndexed { index, slice ->
                        val sweep = if (index == data.slices.lastIndex) {
                            270f - start
                        } else {
                            360f * ExpenseCharts.basisPoints(slice.amountMinor, data.totalMinor) / 10_000f
                        }
                        drawArc(
                            color = palette[index],
                            startAngle = start,
                            sweepAngle = sweep,
                            useCenter = true
                        )
                        start += sweep
                    }
                }
            }
            data.slices.forEachIndexed { index, slice ->
                Row(
                    modifier = Modifier.clickable { onCategory(slice.categoryId) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.s)
                ) {
                    Box(Modifier.size(12.dp).background(palette[index], MaterialTheme.shapes.small))
                    Text(
                        if (slice.other) other else slice.categoryId?.let(categoryNames::get) ?: noCategory,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        Money.format(slice.amountMinor),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                    )
                }
            }
        }
    }
}
