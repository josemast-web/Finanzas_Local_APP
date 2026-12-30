package app.finanzas.ui.planning

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import app.finanzas.ui.components.GroupedRow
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
        contentPadding = PaddingValues(vertical = spacing.s)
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
        item {
            SectionHeader(
                stringResource(R.string.statement_matched, review.matched.size),
                Modifier.padding(vertical = spacing.xs)
            )
        }
        itemsIndexed(review.matched) { index, match ->
            GroupedRow(index, review.matched.size) {
                ListItem(headlineContent = {
                    LineText(match.line)
                }, supportingContent = { MovementText(match.movement) })
            }
        }
        item {
            SectionHeader(
                stringResource(R.string.statement_missing_app, review.missingInApp.size),
                Modifier.padding(vertical = spacing.xs)
            )
            if (review.missingInApp.isNotEmpty()) Text(stringResource(R.string.statement_select_create))
        }
        itemsIndexed(review.missingInApp, key = { _, line -> line.row }) { index, line ->
            GroupedRow(index, review.missingInApp.size) {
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
        }
        item {
            SectionHeader(
                stringResource(R.string.statement_missing_csv, review.missingInStatement.size),
                Modifier.padding(vertical = spacing.xs)
            )
        }
        itemsIndexed(review.missingInStatement) { index, movement ->
            GroupedRow(index, review.missingInStatement.size) {
                ListItem(headlineContent = { MovementText(movement) })
            }
        }
        item {
            SectionHeader(
                stringResource(R.string.statement_amount_mismatch, review.amountMismatches.size),
                Modifier.padding(vertical = spacing.xs)
            )
        }
        itemsIndexed(review.amountMismatches) { index, match ->
            GroupedRow(index, review.amountMismatches.size) {
                ListItem(headlineContent = {
                    LineText(match.line)
                }, supportingContent = { MovementText(match.movement) })
            }
        }
        if (review.needsReview.isNotEmpty()) {
            item {
                SectionHeader(
                    stringResource(R.string.statement_needs_review, review.needsReview.size),
                    Modifier.padding(vertical = spacing.xs)
                )
                Text(stringResource(R.string.statement_needs_review_help))
            }
            itemsIndexed(review.needsReview) { index, line ->
                GroupedRow(index, review.needsReview.size) { ListItem(headlineContent = { LineText(line) }) }
            }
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
