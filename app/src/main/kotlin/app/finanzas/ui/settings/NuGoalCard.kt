package app.finanzas.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import app.finanzas.R
import app.finanzas.data.db.NuGoalEntity
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.Money
import app.finanzas.domain.NuPlan
import app.finanzas.domain.NuSavings
import app.finanzas.parser.ManualAmount
import app.finanzas.ui.components.WarningBanner
import app.finanzas.ui.ledger.AccountView
import app.finanzas.ui.ledger.DateDialog
import app.finanzas.ui.ledger.PickerButton
import app.finanzas.ui.planning.PlanningAction
import app.finanzas.ui.theme.LocalSpacing
import java.time.LocalDate

@Composable
fun NuGoalCard(
    view: AccountView,
    today: LocalDate,
    action: PlanningAction?,
    onSave: (NuGoalEntity?) -> Unit,
    onClear: () -> Unit
) {
    val goal = view.goal
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val busy = action == PlanningAction.BUSY
    val cancel = {
        editing = false
        deleting = false
        onClear()
    }
    LaunchedEffect(action) {
        if (action == PlanningAction.SAVED) {
            editing = false
            deleting = false
        }
    }
    if (goal == null) {
        TextButton(enabled = !busy, onClick = { editing = true }) { Text(stringResource(R.string.nu_goal)) }
    } else {
        Card(Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(LocalSpacing.current.l),
                verticalArrangement = Arrangement.spacedBy(LocalSpacing.current.s)
            ) {
                GoalProjection(view, goal, today)
                FlowRow {
                    TextButton(enabled = !busy, onClick = { editing = true }) {
                        Text(stringResource(R.string.nu_goal_edit))
                    }
                    TextButton(enabled = !busy, onClick = { deleting = true }) {
                        Text(stringResource(R.string.nu_goal_delete))
                    }
                }
            }
        }
    }
    if (editing) GoalDialog(view, today, action, onSave, cancel)
    if (deleting) {
        AlertDialog(
            onDismissRequest = { if (!busy) cancel() },
            title = { Text(stringResource(R.string.nu_goal_confirm)) },
            text = { if (action == PlanningAction.ERROR) WarningBanner(stringResource(R.string.nu_save_error)) },
            confirmButton = {
                TextButton(enabled = !busy, onClick = { onSave(null) }) {
                    Text(stringResource(R.string.nu_goal_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = cancel) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun GoalProjection(view: AccountView, goal: NuGoalEntity, today: LocalDate) {
    val target = LocalDate.parse(goal.targetDate)
    val plan = NuPlan.project(goal, view.positions, today)
    val type = MaterialTheme.typography
    var expanded by remember(goal) { mutableStateOf(false) }
    Text(stringResource(R.string.nu_goal_title, LedgerTime.displayDate(target)), style = type.titleMedium)
    if (today > target) {
        Text(stringResource(R.string.nu_goal_passed))
        return
    }
    if (plan == null || NuSavings.breakdown(view.balanceMinor, view.positions)?.available == null) {
        WarningBanner(stringResource(R.string.nu_goal_adjust))
        return
    }
    Text(stringResource(R.string.nu_goal_value, Money.format(plan.capital)), style = type.titleLarge)
    Text(
        stringResource(
            R.string.nu_goal_count,
            plan.contributions.size,
            Money.format(goal.monthlyMinor),
            Money.format(plan.added)
        ),
        style = type.bodyMedium
    )
    Text(stringResource(R.string.nu_goal_note), style = type.bodySmall)
    TextButton(onClick = { expanded = !expanded }) {
        Text(stringResource(if (expanded) R.string.nu_goal_hide else R.string.nu_goal_show))
    }
    if (expanded) {
        val margin = app.finanzas.ui.theme.LocalOptions.current.marginDays.toLong()
        Text(stringResource(R.string.nu_goal_cutoff, LedgerTime.displayDate(NuPlan.cutoff(target, margin))))
        Text(stringResource(R.string.nu_goal_terms), style = type.bodySmall)
        val deposits = view.positions.filter { it.maturity != null }
        if (deposits.isNotEmpty()) Text(stringResource(R.string.nu_goal_reinvest), style = type.titleMedium)
        deposits.forEach { row ->
            val due = LocalDate.parse(row.maturity)
            Text(stringResource(R.string.nu_goal_from, row.name, LedgerTime.displayDate(due)), style = type.titleSmall)
            if (due > target) {
                WarningBanner(stringResource(R.string.nu_goal_late))
            } else {
                TermSuggestion(maxOf(due, today), target, row.amountMinor)
            }
        }
        if (plan.contributions.isNotEmpty()) {
            HorizontalDivider()
            Text(stringResource(R.string.nu_goal_contribute), style = type.titleMedium)
            plan.contributions.forEach { date ->
                Text(LedgerTime.displayDate(date), style = type.titleSmall)
                TermSuggestion(date, target, goal.monthlyMinor)
            }
        }
    }
}

@Composable
private fun TermSuggestion(start: LocalDate, target: LocalDate, amount: Long) {
    val margin = app.finanzas.ui.theme.LocalOptions.current.marginDays.toLong()
    val days = NuPlan.exampleTerm(start, target, amount, margin)
    val suggestion = if (days == null) {
        stringResource(R.string.nu_goal_liquid)
    } else {
        stringResource(R.string.nu_goal_simulate, days, LedgerTime.displayDate(start.plusDays(days)))
    }
    Text(suggestion, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun GoalDialog(
    view: AccountView,
    today: LocalDate,
    action: PlanningAction?,
    onSave: (NuGoalEntity) -> Unit,
    cancel: () -> Unit
) {
    val goal = view.goal
    var amount by remember { mutableStateOf(goal?.monthlyMinor?.let(Money::editable).orEmpty()) }
    var first by remember { mutableStateOf(goal?.firstDate?.let(LocalDate::parse) ?: today) }
    var target by remember { mutableStateOf(goal?.targetDate?.let(LocalDate::parse) ?: today.plusYears(1)) }
    var pickingFirst by remember { mutableStateOf<Boolean?>(null) }
    val busy = action == PlanningAction.BUSY
    val minor = ManualAmount.toMinorUnits(amount) ?: 0L
    val next = NuGoalEntity(view.account.id, first.toString(), target.toString(), minor)
    val valid = NuPlan.valid(next) && target >= today && NuPlan.project(next, view.positions, today) != null
    AlertDialog(
        onDismissRequest = { if (!busy) cancel() },
        title = { Text(stringResource(R.string.nu_goal)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text(stringResource(R.string.nu_goal_monthly)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                PickerButton(stringResource(R.string.nu_goal_first), LedgerTime.displayDate(first), false, "") {
                    pickingFirst = true
                }
                PickerButton(stringResource(R.string.nu_goal_target), LedgerTime.displayDate(target), false, "") {
                    pickingFirst = false
                }
                if (!valid && amount.isNotBlank()) WarningBanner(stringResource(R.string.nu_goal_error))
                if (action == PlanningAction.ERROR) WarningBanner(stringResource(R.string.nu_save_error))
            }
        },
        confirmButton = {
            TextButton(enabled = valid && !busy, onClick = { onSave(next) }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = cancel) { Text(stringResource(R.string.cancel)) }
        }
    )
    pickingFirst?.let { start ->
        DateDialog(if (start) first else target, { if (start) first = it else target = it }) { pickingFirst = null }
    }
}
