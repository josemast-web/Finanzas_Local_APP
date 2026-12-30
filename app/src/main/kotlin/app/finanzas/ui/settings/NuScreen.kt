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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import app.finanzas.data.db.NuKind
import app.finanzas.data.db.NuPositionEntity
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.Money
import app.finanzas.domain.NuSavings
import app.finanzas.parser.ManualAmount
import app.finanzas.ui.components.SectionCard
import app.finanzas.ui.components.WarningBanner
import app.finanzas.ui.components.bogotaToday
import app.finanzas.ui.ledger.AccountView
import app.finanzas.ui.ledger.DateDialog
import app.finanzas.ui.ledger.PickerButton
import app.finanzas.ui.planning.PlanningAction
import app.finanzas.ui.theme.LocalSemanticColors
import app.finanzas.ui.theme.LocalSpacing
import java.time.LocalDate
import java.util.UUID

@Composable
fun NuCard(view: AccountView, onOpen: ((String) -> Unit)? = null) {
    val spacing = LocalSpacing.current
    val totals = NuSavings.breakdown(view.balanceMinor, view.positions)
    val today = bogotaToday()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(spacing.l), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            Text(stringResource(R.string.nu_heading, view.account.label), style = MaterialTheme.typography.titleMedium)
            val total = view.balanceMinor
            if (total == null || total == Long.MIN_VALUE || totals == null) {
                WarningBanner(stringResource(R.string.account_balance_error))
            } else {
                val signed = if (total < 0) "-" + Money.format(-total) else Money.format(total)
                NuValue(R.string.nu_total, signed)
                if (view.positions.isEmpty()) {
                    Text(stringResource(R.string.nu_empty), style = MaterialTheme.typography.bodyMedium)
                } else {
                    HorizontalDivider()
                    if (totals.available != null) {
                        NuValue(R.string.nu_available, Money.format(totals.available))
                    } else {
                        WarningBanner(stringResource(R.string.nu_review))
                    }
                    NuValue(R.string.nu_cdt, Money.format(totals.cdt))
                    NuValue(R.string.nu_pockets, Money.format(totals.pockets))
                    val next = view.positions.firstOrNull { it.maturity != null }
                    if (next?.maturity != null) {
                        Text(
                            stringResource(R.string.nu_next, next.name, maturityLabel(next.maturity, today)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (next.maturity <= today.toString()) {
                                LocalSemanticColors.current.pending
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                }
            }
            if (onOpen != null) {
                TextButton(onClick = { onOpen(view.account.id) }) { Text(stringResource(R.string.nu_manage)) }
            }
        }
    }
}

@Composable
private fun NuValue(label: Int, value: String) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"))
    }
}

@Composable
private fun maturityLabel(value: String, today: LocalDate): String {
    val date = LocalDate.parse(value)
    return when {
        date == today -> stringResource(R.string.nu_due_today)
        date < today -> stringResource(R.string.nu_matured, LedgerTime.displayDate(date))
        else -> stringResource(R.string.nu_due, LedgerTime.displayDate(date))
    }
}

private data class Editor(val kind: NuKind, val original: NuPositionEntity? = null)

@Composable
fun NuScreen(
    view: AccountView?,
    action: PlanningAction?,
    onChange: (NuPositionEntity?, NuPositionEntity?) -> Unit,
    onGoal: (String, NuGoalEntity?) -> Unit,
    onClear: () -> Unit
) {
    if (view == null || !NuSavings.isNu(view.account) || view.account.archived) {
        WarningBanner(stringResource(R.string.nu_unavailable))
        return
    }
    val spacing = LocalSpacing.current
    val today = bogotaToday()
    var editing by remember(view.account.id) { mutableStateOf<Editor?>(null) }
    var removing by remember(view.account.id) { mutableStateOf<NuPositionEntity?>(null) }
    val busy = action == PlanningAction.BUSY
    LaunchedEffect(action) {
        if (action == PlanningAction.SAVED) {
            editing = null
            removing = null
            onClear()
        }
    }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(spacing.screenPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.m)
    ) {
        NuCard(view)
        NuGoalCard(view, today, action, { onGoal(view.account.id, it) }, onClear)
        Text(stringResource(R.string.nu_explain), style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
            Button(enabled = !busy, onClick = { editing = Editor(NuKind.CDT) }) {
                Text(stringResource(R.string.nu_add_cdt))
            }
            OutlinedButton(enabled = !busy, onClick = { editing = Editor(NuKind.POCKET) }) {
                Text(stringResource(R.string.nu_add_pocket))
            }
        }
        view.positions.forEach { row ->
            SectionCard(row.name) {
                val kind = row.maturity?.let { maturityLabel(it, today) } ?: stringResource(R.string.nu_position_pocket)
                NuValue(
                    if (row.kind == NuKind.CDT) R.string.nu_position_cdt else R.string.nu_position_pocket,
                    Money.format(row.amountMinor)
                )
                if (row.maturity != null) Text(kind, style = MaterialTheme.typography.bodyMedium)
                FlowRow {
                    TextButton(enabled = !busy, onClick = { editing = Editor(row.kind, row) }) {
                        Text(stringResource(R.string.edit))
                    }
                    TextButton(enabled = !busy, onClick = { removing = row }) {
                        Text(stringResource(R.string.nu_release))
                    }
                }
            }
        }
    }
    editing?.let { editor ->
        PositionDialog(view, editor, action, { onChange(editor.original, it) }) {
            editing = null
            onClear()
        }
    }
    removing?.let { row ->
        val cancel = {
            removing = null
            onClear()
        }
        AlertDialog(
            onDismissRequest = { if (!busy) cancel() },
            title = { Text(stringResource(R.string.nu_remove_title, row.name)) },
            text = {
                Column {
                    Text(stringResource(R.string.nu_remove_detail, Money.format(row.amountMinor)))
                    if (action == PlanningAction.ERROR) WarningBanner(stringResource(R.string.nu_save_error))
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = { onChange(row, null) }) {
                    Text(stringResource(R.string.nu_release), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = cancel) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun PositionDialog(
    view: AccountView,
    editor: Editor,
    action: PlanningAction?,
    onSave: (NuPositionEntity) -> Unit,
    onCancel: () -> Unit
) {
    val original = editor.original
    val isCdt = editor.kind == NuKind.CDT
    val busy = action == PlanningAction.BUSY
    val id = remember { original?.id ?: UUID.randomUUID().toString() }
    val defaultName = if (isCdt) stringResource(R.string.nu_position_cdt) else ""
    var name by remember { mutableStateOf(original?.name ?: defaultName) }
    var amount by remember { mutableStateOf(original?.amountMinor?.let(Money::editable).orEmpty()) }
    var date by remember { mutableStateOf(original?.maturity?.let(LocalDate::parse)) }
    var picking by remember { mutableStateOf(false) }
    val value = ManualAmount.toMinorUnits(amount)
    val remaining = NuSavings.breakdown(view.balanceMinor, view.positions.filterNot { it.id == id })?.available
    val tooMuch = value != null &&
        (remaining == null || value > remaining) &&
        (original == null || value >= original.amountMinor)
    val valid = NuSavings.validName(name.trim()) && value != null && !tooMuch && (!isCdt || date != null)
    AlertDialog(
        onDismissRequest = { if (!busy) onCancel() },
        title = { Text(stringResource(if (isCdt) R.string.nu_position_cdt else R.string.nu_position_pocket)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(LocalSpacing.current.s)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.nu_name)) },
                    singleLine = true,
                    isError = name.isNotEmpty() && !NuSavings.validName(name.trim()),
                    supportingText = { Text(stringResource(R.string.nu_name_hint)) }
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text(stringResource(R.string.field_amount)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    isError = amount.isNotBlank() && (value == null || tooMuch),
                    supportingText = {
                        if (tooMuch) {
                            Text(stringResource(R.string.nu_exceeded))
                        } else if (amount.isNotBlank() && value == null) {
                            Text(stringResource(R.string.error_amount))
                        }
                    }
                )
                if (isCdt) {
                    PickerButton(
                        stringResource(R.string.nu_maturity),
                        date?.let(LedgerTime::displayDate),
                        false,
                        ""
                    ) { picking = true }
                }
                if (action == PlanningAction.ERROR) WarningBanner(stringResource(R.string.nu_save_error))
            }
        },
        confirmButton = {
            Button(enabled = valid && !busy, onClick = {
                if (value != null) {
                    onSave(NuPositionEntity(id, view.account.id, editor.kind, name.trim(), value, date?.toString()))
                }
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        }
    )
    if (picking) DateDialog(date ?: LedgerTime.nowLocal().toLocalDate(), { date = it }) { picking = false }
}
