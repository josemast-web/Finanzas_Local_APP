package app.finanzas.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.PendingReason
import app.finanzas.data.db.RawMessageEntity
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.SwipeReviewPolicy
import app.finanzas.ui.components.Labels
import app.finanzas.ui.components.LoadingContent
import app.finanzas.ui.components.SectionHeader
import app.finanzas.ui.components.TransactionRowItem
import app.finanzas.ui.theme.LocalSemanticColors
import app.finanzas.ui.theme.LocalSpacing

/** F06: candidates grouped by reason. Nothing here affects confirmed totals until confirmed. */
@Composable
fun PendingScreen(
    state: PendingState?,
    onOpen: (String) -> Unit,
    onCreateFromRaw: (RawMessageEntity) -> Unit,
    onIgnoreRaw: (RawMessageEntity) -> Unit,
    categories: List<CategoryEntity>,
    onSetCategory: (Set<String>, String?) -> Unit,
    onConfirmMany: (Set<String>) -> Unit,
    onIgnoreTransaction: (String) -> Unit,
    modifier: Modifier = Modifier,
    onIgnoreAllRaw: (List<RawMessageEntity>) -> Unit = { list -> list.forEach(onIgnoreRaw) },
    proposals: List<app.finanzas.data.db.TransferGroupEntity> = emptyList(),
    automationBusy: Boolean = false,
    automationError: Boolean = false,
    onDecideTransfer: (String, Boolean) -> Unit = { _, _ -> }
) {
    val spacing = LocalSpacing.current
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var showRaw by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }
    if (state == null) {
        LoadingContent(modifier)
        return
    }
    if (state.count == 0 && proposals.isEmpty()) {
        app.finanzas.ui.components.EmptyState(
            title = stringResource(R.string.pending_empty_title),
            body = stringResource(R.string.pending_empty),
            modifier = modifier
        )
        return
    }
    val grouped = state.transactions.groupBy { it.tx.pendingReason ?: PendingReason.NEEDS_CLASSIFICATION }
    LazyColumn(modifier.fillMaxSize().padding(horizontal = spacing.screenPadding)) {
        if (automationError) {
            item(key = "automation-error") {
                Text(stringResource(R.string.automation_failed), color = MaterialTheme.colorScheme.error)
            }
        }
        if (proposals.isNotEmpty()) {
            item(key = "transfer-title") { SectionHeader(stringResource(R.string.transfer_proposals)) }
            items(proposals, key = { "proposal-" + it.id }) { group ->
                TransferProposalCard(group, onOpen, automationBusy, onDecideTransfer)
            }
        }
        if (state.transactions.isNotEmpty()) {
            item(key = "selection") {
                if (selected.isNotEmpty()) {
                    SelectionBar(
                        count = selected.size,
                        onSelectAll = { selected = state.transactions.map { it.tx.id }.toSet() },
                        onCategory = { picking = true },
                        onConfirm = {
                            onConfirmMany(selected)
                            selected = emptySet()
                        },
                        onClear = { selected = emptySet() }
                    )
                } else {
                    Column {
                        Text(
                            stringResource(R.string.bulk_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            stringResource(R.string.swipe_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        PendingReason.entries.forEach { reason ->
            val rows = grouped[reason].orEmpty()
            if (rows.isNotEmpty()) {
                item(key = "h-" + reason.name) { SectionHeader(stringResource(Labels.reason(reason))) }
                items(rows, key = { it.tx.id }) { row ->
                    val id = row.tx.id
                    SwipeGestureRow(
                        canConfirm = selected.isEmpty() &&
                            SwipeReviewPolicy.canConfirm(
                                row.tx.status,
                                row.tx.pendingReason,
                                row.tx.type,
                                row.tx.accountId,
                                row.tx.transferGroupId
                            ),
                        canIgnore = selected.isEmpty() && SwipeReviewPolicy.canIgnore(row.tx.status, row.tx.origin),
                        onConfirm = { onConfirmMany(setOf(id)) },
                        onIgnore = { onIgnoreTransaction(id) }
                    ) {
                        TransactionRowItem(
                            row = row,
                            selected = if (selected.isEmpty()) null else id in selected,
                            onLongClick = { selected = selected.toggle(id) }
                        ) {
                            if (selected.isEmpty()) {
                                onOpen(id)
                            } else {
                                selected = selected.toggle(id)
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
        if (state.rawMessages.isNotEmpty()) {
            item(key = "h-raw") {
                UnrecognizedHeader(
                    count = state.rawMessages.size,
                    expanded = showRaw,
                    onToggle = { showRaw = !showRaw },
                    onIgnoreAll = { onIgnoreAllRaw(state.rawMessages) }
                )
            }
        }
        if (showRaw) {
            items(state.rawMessages, key = { it.id }) { raw ->
                SwipeGestureRow(
                    canConfirm = false,
                    canIgnore = selected.isEmpty(),
                    onConfirm = {},
                    onIgnore = { onIgnoreRaw(raw) }
                ) {
                    RawItem(raw, { onCreateFromRaw(raw) }, { onIgnoreRaw(raw) })
                }
            }
        }
    }
    if (picking) {
        CategoryPickerDialog(
            categories = categories,
            onPick = { categoryId ->
                onSetCategory(selected, categoryId)
                selected = emptySet()
                picking = false
            },
            onDismiss = { picking = false }
        )
    }
}

/**
 * Messages from enrolled senders that no template recognized (often promotions). They are
 * collapsed by default so they do not bury real movements; the owner can ignore all at once.
 */
@Composable
private fun UnrecognizedHeader(count: Int, expanded: Boolean, onToggle: () -> Unit, onIgnoreAll: () -> Unit) {
    val spacing = LocalSpacing.current
    var askIgnore by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.padding(vertical = spacing.s),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(spacing.m), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text(
                androidx.compose.ui.res.pluralStringResource(R.plurals.pending_unrecognized_title, count, count),
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                stringResource(R.string.pending_unrecognized_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row {
                val toggle = if (expanded) R.string.pending_unrecognized_hide else R.string.pending_unrecognized_show
                TextButton(onClick = onToggle) { Text(stringResource(toggle)) }
                TextButton(onClick = { askIgnore = true }) {
                    Text(stringResource(R.string.pending_unrecognized_ignore_all))
                }
            }
        }
    }
    if (askIgnore) {
        IgnoreConfirmDialog(onDismiss = { askIgnore = false }) {
            askIgnore = false
            onIgnoreAll()
        }
    }
}

/** Metadata-only item: source, time and reason only; the original body was never stored. */
@Composable
private fun RawItem(raw: RawMessageEntity, onCreate: () -> Unit, onIgnore: () -> Unit) {
    val spacing = LocalSpacing.current
    var askIgnore by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.padding(vertical = spacing.xs),
        colors = CardDefaults.cardColors(containerColor = LocalSemanticColors.current.pending.copy(alpha = 0.10f))
    ) {
        Column(Modifier.padding(spacing.m), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            raw.pendingReason?.let {
                Text(stringResource(Labels.reason(it)), style = MaterialTheme.typography.titleSmall)
            }
            Text(
                LedgerTime.display(LedgerTime.fromEpochMillis(raw.capturedAtMs)) + " - " + raw.sourceKind.name +
                    (raw.sourceKey?.let { " - $it" } ?: ""),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                raw.sanitizedBody ?: stringResource(R.string.evidence_unavailable),
                style = MaterialTheme.typography.bodyMedium
            )
            Row {
                TextButton(onClick = onCreate) { Text(stringResource(R.string.pending_create_manual)) }
                TextButton(onClick = { askIgnore = true }) { Text(stringResource(R.string.ignore)) }
            }
        }
    }
    if (askIgnore) {
        IgnoreConfirmDialog(onDismiss = { askIgnore = false }) {
            askIgnore = false
            onIgnore()
        }
    }
}
