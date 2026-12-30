package app.finanzas.ui.ledger

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.finanzas.R
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.TagEntity
import app.finanzas.parser.TxType
import app.finanzas.ui.components.ChoiceDialog
import app.finanzas.ui.components.Labels
import app.finanzas.ui.theme.LocalSpacing

private enum class Picking { ACCOUNT, TYPE, STATUS, TAG }

@Composable
fun MovementFilters(
    value: FilterChoice,
    accounts: List<AccountEntity>,
    tags: List<TagEntity>,
    onChange: (FilterChoice) -> Unit
) {
    var picking by remember { mutableStateOf<Picking?>(null) }
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(LocalSpacing.current.s)
    ) {
        Chip(stringResource(R.string.filter_all_months), value.allMonths) {
            onChange(value.copy(allMonths = !value.allMonths))
        }
        Chip(
            accounts.firstOrNull { it.id == value.accountId }?.label ?: stringResource(R.string.field_account),
            value.accountId != null
        ) { picking = Picking.ACCOUNT }
        Chip(stringResource(value.type?.let(Labels::type) ?: R.string.field_type), value.type != null) {
            picking = Picking.TYPE
        }
        Chip(stringResource(value.status?.let(Labels::status) ?: R.string.field_status), value.status != null) {
            picking = Picking.STATUS
        }
        if (tags.isNotEmpty()) {
            Chip(
                tags.firstOrNull { it.id == value.tagId }?.name ?: stringResource(R.string.filter_tag),
                value.tagId != null
            ) { picking = Picking.TAG }
        }
        Chip(stringResource(R.string.excluded_badge), value.excludedOnly) {
            onChange(value.copy(excludedOnly = !value.excludedOnly))
        }
    }
    val any = stringResource(R.string.filter_any)
    val close = { picking = null }
    val apply: (FilterChoice) -> Unit = {
        onChange(it)
        picking = null
    }
    when (picking) {
        Picking.ACCOUNT -> ChoiceDialog(
            stringResource(R.string.field_account),
            listOf<AccountEntity?>(null) + accounts,
            { it?.label ?: any },
            { apply(value.copy(accountId = it?.id)) },
            close
        )
        Picking.TYPE -> ChoiceDialog(
            stringResource(R.string.field_type),
            listOf<TxType?>(null) + TxType.entries.filter { it != TxType.ADJUSTMENT },
            { type -> type?.let { stringResource(Labels.type(it)) } ?: any },
            { apply(value.copy(type = it)) },
            close
        )
        Picking.STATUS -> ChoiceDialog(
            stringResource(R.string.field_status),
            listOf(null, LedgerStatus.CONFIRMED, LedgerStatus.PENDING),
            { status -> status?.let { stringResource(Labels.status(it)) } ?: any },
            { apply(value.copy(status = it)) },
            close
        )
        Picking.TAG -> ChoiceDialog(
            stringResource(R.string.filter_tag),
            listOf<TagEntity?>(null) + tags,
            { it?.name ?: any },
            { apply(value.copy(tagId = it?.id)) },
            close
        )
        null -> Unit
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

/** Gesture instructions on demand instead of two permanent lines above every list. */
@Composable
fun GestureHelp() {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text(stringResource(R.string.gesture_help)) }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(R.string.gesture_help)) },
            text = { Text(stringResource(R.string.bulk_hint) + "\n\n" + stringResource(R.string.swipe_hint)) },
            confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.ok)) } }
        )
    }
}
