package app.finanzas.ui.ledger

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.finanzas.R
import app.finanzas.domain.LedgerTime
import app.finanzas.ui.components.EmptyState
import app.finanzas.ui.components.GroupedRow
import app.finanzas.ui.components.Labels
import app.finanzas.ui.components.LoadingContent
import app.finanzas.ui.components.SectionHeader
import app.finanzas.ui.components.TransactionRowItem
import app.finanzas.ui.theme.LocalSpacing

/** Ignored items stay out of totals until the owner restores one explicitly. */
@Composable
fun IgnoredScreen(
    state: IgnoredState?,
    onOpen: (String) -> Unit,
    onRestore: (String) -> Unit,
    onRestoreRaw: (String) -> Unit
) {
    if (state == null) {
        LoadingContent()
        return
    }
    if (state.transactions.isEmpty() && state.rawMessages.isEmpty()) {
        EmptyState(stringResource(R.string.ignored_title), stringResource(R.string.ignored_empty))
        return
    }
    val spacing = LocalSpacing.current
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = spacing.screenPadding)) {
        if (state.transactions.isNotEmpty()) {
            item(key = "title-movements") {
                SectionHeader(stringResource(R.string.ignored_movements), Modifier.padding(vertical = spacing.xs))
            }
            itemsIndexed(state.transactions, key = { _, row -> row.tx.id }) { index, row ->
                GroupedRow(index, state.transactions.size) {
                    val target =
                        if (row.tx.pendingReason == null) R.string.ignored_to_confirmed else R.string.ignored_to_pending
                    TransactionRowItem(row) { onOpen(row.tx.id) }
                    Text(
                        stringResource(target),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = spacing.l)
                    )
                    TextButton(onClick = { onRestore(row.tx.id) }) { Text(stringResource(R.string.ignored_restore)) }
                }
            }
        }
        if (state.rawMessages.isNotEmpty()) {
            item(key = "title-messages") {
                SectionHeader(stringResource(R.string.ignored_messages), Modifier.padding(vertical = spacing.xs))
            }
            itemsIndexed(state.rawMessages, key = { _, raw -> "raw-" + raw.id }) { index, raw ->
                GroupedRow(index, state.rawMessages.size) {
                    ListItem(
                        headlineContent = {
                            Text(raw.sanitizedBody ?: stringResource(R.string.evidence_unavailable))
                        },
                        supportingContent = {
                            Column {
                                Text(
                                    stringResource(Labels.source(raw.sourceKind)) + " · " +
                                        LedgerTime.display(LedgerTime.fromEpochMillis(raw.capturedAtMs))
                                )
                                TextButton(onClick = { onRestoreRaw(raw.id) }) {
                                    Text(stringResource(R.string.ignored_restore))
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}
