package app.finanzas.ui.planning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import app.finanzas.R
import app.finanzas.data.db.BudgetEntity
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.CategoryKind
import app.finanzas.data.db.RecurringSeriesEntity
import app.finanzas.data.db.RecurringStatus
import app.finanzas.domain.BudgetProgress
import app.finanzas.domain.BudgetStatus
import app.finanzas.domain.CategoryStyle
import app.finanzas.domain.ExpenseCharts
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.Money
import app.finanzas.domain.RecurringPayments
import app.finanzas.ui.components.GroupedRow
import app.finanzas.ui.components.IconTile
import app.finanzas.ui.components.LoadingContent
import app.finanzas.ui.components.SectionHeader
import app.finanzas.ui.components.WarningBanner
import app.finanzas.ui.components.categoryColor
import app.finanzas.ui.components.categoryIcon
import app.finanzas.ui.theme.LocalSemanticColors
import app.finanzas.ui.theme.LocalSpacing
import java.time.LocalDate

@Composable
fun BudgetsScreen(
    budgets: List<BudgetEntity>?,
    categories: List<CategoryEntity>,
    action: PlanningAction?,
    onSave: (String, String?, Boolean) -> Unit
) {
    if (budgets == null) {
        LoadingContent()
        return
    }
    val spacing = LocalSpacing.current
    val existing = budgets.associateBy { it.categoryId }
    val eligible = categories.filter { it.kind != CategoryKind.INCOME && (!it.archived || it.id in existing) }
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    val busy = action == PlanningAction.BUSY
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = spacing.screenPadding)) {
        item { PlanningFeedback(action) }
        if (eligible.isEmpty()) item { Text(stringResource(R.string.budget_empty)) }
        itemsIndexed(eligible, key = { _, category -> category.id }) { index, category ->
            val row = existing[category.id]
            val parent = categories.firstOrNull { it.id == category.parentId }
            GroupedRow(index, eligible.size) {
                ListItem(
                    leadingContent = {
                        IconTile(
                            categoryIcon(CategoryStyle.iconOf(category)),
                            categoryColor(CategoryStyle.colorOf(category))
                        )
                    },
                    headlineContent = { Text(parent?.let { "${it.name} / ${category.name}" } ?: category.name) },
                    supportingContent = {
                        Text(
                            when {
                                row == null -> stringResource(R.string.budget_unset)
                                !row.active -> stringResource(
                                    R.string.budget_inactive,
                                    Money.format(row.monthlyLimitMinor)
                                )
                                else -> Money.format(row.monthlyLimitMinor)
                            }
                        )
                    },
                    trailingContent = {
                        if (category.archived) {
                            if (row?.active == true) {
                                TextButton(enabled = !busy, onClick = { onSave(category.id, null, false) }) {
                                    Text(stringResource(R.string.budget_deactivate))
                                }
                            }
                        } else {
                            TextButton(enabled = !busy, onClick = { editing = category }) {
                                Text(stringResource(if (row == null) R.string.budget_set else R.string.edit))
                            }
                        }
                    }
                )
            }
        }
    }
    editing?.let { category ->
        BudgetDialog(category, existing[category.id], onDismiss = { editing = null }) { amount, active ->
            onSave(category.id, amount, active)
            editing = null
        }
    }
}

@Composable
private fun BudgetDialog(
    category: CategoryEntity,
    current: BudgetEntity?,
    onDismiss: () -> Unit,
    onSave: (String?, Boolean) -> Unit
) {
    var text by remember {
        mutableStateOf(current?.let { Money.editable(it.monthlyLimitMinor) }.orEmpty())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(category.name) },
        text = {
            OutlinedTextField(
                text,
                { text = it },
                label = { Text(stringResource(R.string.budget_limit)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(
                enabled = app.finanzas.parser.ManualAmount.toMinorUnits(text) != null,
                onClick = { onSave(text, true) }
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            if (current?.active == true) {
                TextButton(onClick = { onSave(null, false) }) { Text(stringResource(R.string.budget_deactivate)) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        }
    )
}

@Composable
fun RecurringScreen(
    series: List<RecurringSeriesEntity>?,
    action: PlanningAction?,
    onDecision: (String, RecurringStatus) -> Unit
) {
    if (series == null) {
        LoadingContent()
        return
    }
    val spacing = LocalSpacing.current
    val suggested = series.filter { it.status == RecurringStatus.SUGGESTED }
    val active = series.filter { it.status == RecurringStatus.ACTIVE }
    var dismissing by remember { mutableStateOf<RecurringSeriesEntity?>(null) }
    val busy = action == PlanningAction.BUSY
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = spacing.screenPadding)) {
        item { PlanningFeedback(action) }
        item { SectionHeader(stringResource(R.string.recurring_suggestions), Modifier.padding(vertical = spacing.xs)) }
        if (suggested.isEmpty()) item { Text(stringResource(R.string.recurring_empty)) }
        itemsIndexed(suggested, key = { _, row -> row.id }) { index, row ->
            GroupedRow(index, suggested.size) {
                Column(Modifier.fillMaxWidth().padding(horizontal = spacing.l, vertical = spacing.m)) {
                    RecurringDetails(row)
                    Button(enabled = !busy, onClick = { onDecision(row.id, RecurringStatus.ACTIVE) }) {
                        Text(stringResource(R.string.recurring_activate))
                    }
                    TextButton(enabled = !busy, onClick = {
                        dismissing = row
                    }) { Text(stringResource(R.string.recurring_dismiss)) }
                }
            }
        }
        item { SectionHeader(stringResource(R.string.recurring_active), Modifier.padding(vertical = spacing.xs)) }
        if (active.isEmpty()) item { Text(stringResource(R.string.recurring_no_active)) }
        itemsIndexed(active, key = { _, row -> row.id }) { index, row ->
            GroupedRow(index, active.size) {
                Column(Modifier.fillMaxWidth().padding(horizontal = spacing.l, vertical = spacing.m)) {
                    RecurringDetails(row)
                    TextButton(enabled = !busy, onClick = {
                        dismissing = row
                    }) { Text(stringResource(R.string.recurring_dismiss)) }
                }
            }
        }
    }
    dismissing?.let { row ->
        AlertDialog(
            onDismissRequest = { dismissing = null },
            title = { Text(stringResource(R.string.recurring_dismiss)) },
            text = { Text(stringResource(R.string.recurring_confirm_dismiss, recurringLabel(row.merchantKey))) },
            confirmButton = {
                TextButton(onClick = {
                    dismissing = null
                    onDecision(row.id, RecurringStatus.DISMISSED)
                }) { Text(stringResource(R.string.confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { dismissing = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
fun PlanningCards(budgets: List<BudgetProgress>?, upcoming: List<RecurringSeriesEntity>, visible: Boolean) {
    if (!visible) return
    val spacing = LocalSpacing.current
    if (!budgets.isNullOrEmpty()) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(spacing.l), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
                SectionHeader(stringResource(R.string.budget_current))
                budgets.forEach { BudgetProgressLine(it) }
            }
        }
    }
    if (upcoming.isNotEmpty()) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(spacing.l), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
                SectionHeader(stringResource(R.string.recurring_upcoming))
                upcoming.forEach { RecurringDetails(it) }
            }
        }
    }
}

@Composable
private fun BudgetProgressLine(progress: BudgetProgress) {
    Text(progress.categoryName, style = MaterialTheme.typography.titleSmall)
    val spent = progress.spentMinor
    val daily = progress.dailyAllowanceMinor
    if (spent == null || daily == null) {
        Text(stringResource(R.string.summary_overflow))
        return
    }
    val semantic = LocalSemanticColors.current
    val (label, color) = when (progress.status) {
        BudgetStatus.WARNING -> R.string.budget_warning to semantic.pending
        BudgetStatus.OVER -> R.string.budget_over to semantic.expense
        else -> R.string.budget_normal to MaterialTheme.colorScheme.primary
    }
    val limit = progress.budget.monthlyLimitMinor
    val basis = ExpenseCharts.basisPoints(spent.coerceAtMost(limit), limit)
    Text(
        stringResource(R.string.budget_progress, Money.format(spent), Money.format(limit), stringResource(label)),
        color = color
    )
    LinearProgressIndicator(progress = { basis / 10_000f }, modifier = Modifier.fillMaxWidth(), color = color)
    Text(stringResource(R.string.budget_daily, Money.format(daily)))
}

@Composable
private fun RecurringDetails(row: RecurringSeriesEntity) {
    Text(recurringLabel(row.merchantKey), style = MaterialTheme.typography.titleSmall)
    Text(
        stringResource(
            R.string.recurring_details,
            LedgerTime.displayDate(LocalDate.parse(row.nextDueDate)),
            Money.format(row.expectedAmountMinor)
        )
    )
}

@Composable
fun recurringLabel(merchantKey: String): String = if (merchantKey.startsWith(RecurringPayments.UNKNOWN_BILL_PREFIX)) {
    stringResource(R.string.recurring_unknown_bill)
} else {
    merchantKey
}

@Composable
private fun PlanningFeedback(action: PlanningAction?) {
    when (action) {
        PlanningAction.ERROR -> WarningBanner(stringResource(R.string.planning_error))
        PlanningAction.SAVED -> Text(stringResource(R.string.planning_saved))
        PlanningAction.BUSY, null -> Unit
    }
}
