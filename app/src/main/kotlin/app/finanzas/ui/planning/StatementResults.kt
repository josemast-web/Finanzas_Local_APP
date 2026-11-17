package app.finanzas.ui.planning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ListItem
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
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.Money
import app.finanzas.domain.StatementLine
import app.finanzas.domain.StatementMovement
import app.finanzas.domain.StatementReview
import app.finanzas.ui.components.SectionHeader
import app.finanzas.ui.components.WarningBanner
import app.finanzas.ui.theme.LocalSpacing
import java.time.LocalDate

@Composable
internal fun StatementResults(
    review: StatementReview,
    period: ClosedRange<LocalDate>,
    state: StatementUi,
    onSave: (Set<Int>) -> Unit,
    onDiscard: () -> Unit
) {
    val spacing = LocalSpacing.current
    var selected by remember(review, state.error) { mutableStateOf(emptySet<Int>()) }
    var confirming by remember(review) { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = spacing.screenPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.s)
    ) {
        item {
            Text(
                stringResource(
                    R.string.statement_period,
                    LedgerTime.displayDate(period.start),
                    LedgerTime.displayDate(period.endInclusive)
                )
            )
        }
        state.error?.let { item { WarningBanner(statementErrorText(it)) } }
        item { SectionHeader(stringResource(R.string.statement_matched, review.matched.size)) }
        items(review.matched) {
            ListItem(headlineContent = { LineText(it.line) }, supportingContent = { MovementText(it.movement) })
        }
        item {
            SectionHeader(stringResource(R.string.statement_missing_app, review.missingInApp.size))
            if (review.missingInApp.isNotEmpty()) Text(stringResource(R.string.statement_select_create))
        }
        items(review.missingInApp, key = { it.row }) { line ->
            ListItem(
                headlineContent = { LineText(line) },
                trailingContent = {
                    Checkbox(
                        checked = line.row in selected,
                        enabled = !state.busy,
                        onCheckedChange = { selected = if (it) selected + line.row else selected - line.row }
                    )
                }
            )
        }
        item { SectionHeader(stringResource(R.string.statement_missing_csv, review.missingInStatement.size)) }
        items(review.missingInStatement) { ListItem(headlineContent = { MovementText(it) }) }
        item { SectionHeader(stringResource(R.string.statement_amount_mismatch, review.amountMismatches.size)) }
        items(review.amountMismatches) {
            ListItem(headlineContent = { LineText(it.line) }, supportingContent = { MovementText(it.movement) })
        }
        if (review.needsReview.isNotEmpty()) {
            item {
                SectionHeader(stringResource(R.string.statement_needs_review, review.needsReview.size))
                Text(stringResource(R.string.statement_needs_review_help))
            }
            items(review.needsReview) { ListItem(headlineContent = { LineText(it) }) }
        }
        item {
            Button(enabled = !state.busy, onClick = {
                confirming = true
            }) { Text(stringResource(R.string.statement_save)) }
            TextButton(enabled = !state.busy, onClick = onDiscard) { Text(stringResource(R.string.cancel)) }
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.statement_save)) },
            text = { Text(stringResource(R.string.statement_confirm_help, selected.size)) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    onSave(selected)
                }) { Text(stringResource(R.string.confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun LineText(line: StatementLine) {
    val amount = (if (line.debit) "−" else "+") + Money.format(line.amountMinor)
    Text(
        stringResource(
            R.string.statement_line,
            line.row,
            LedgerTime.displayDate(line.date),
            amount,
            line.description.orEmpty()
        )
    )
}

@Composable
private fun MovementText(movement: StatementMovement) {
    val amount = (if (movement.debit) "−" else "+") + Money.format(movement.amountMinor)
    Text(stringResource(R.string.statement_movement, LedgerTime.displayDate(movement.date), amount))
}
