package app.finanzas.ui.ledger

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.unit.dp
import app.finanzas.R
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.TagEntity
import app.finanzas.data.db.TransactionEntity
import app.finanzas.data.db.TransactionSplitEntity
import app.finanzas.parser.TxType
import app.finanzas.ui.components.CheckRow
import app.finanzas.ui.theme.LocalSpacing

@Composable
fun TagSelector(tags: List<TagEntity>, selected: Set<String>, onToggle: (String) -> Unit) {
    Text(stringResource(R.string.tags_title))
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(LocalSpacing.current.s)
    ) {
        tags.filter { !it.archived || it.id in selected }.forEach { tag ->
            FilterChip(
                selected = tag.id in selected,
                onClick = { onToggle(tag.id) },
                enabled =
                !tag.archived || tag.id in selected,
                label = { Text(tag.name) }
            )
        }
    }
}

@Composable
fun DetailClassification(
    tx: TransactionEntity,
    tags: List<TagEntity>,
    selected: Set<String>,
    splits: List<TransactionSplitEntity>,
    categories: List<CategoryEntity>,
    onExclude: (Boolean) -> Unit,
    onTag: (String, Boolean) -> Unit,
    onSplits: (List<TransactionSplitEntity>) -> Unit
) {
    var editing by remember { mutableStateOf(false) }
    Column {
        CheckRow(stringResource(R.string.exclude_reports), tx.excludeFromReports, onChange = onExclude)
        if (tags.any { !it.archived || it.id in selected }) TagSelector(tags, selected) { onTag(it, it !in selected) }
        if (tx.transferGroupId == null && tx.type !in setOf(TxType.TRANSFER_IN, TxType.TRANSFER_OUT)) {
            TextButton(onClick = { editing = true }) { Text(stringResource(R.string.split_edit)) }
        }
        splits.sortedBy { it.sortOrder }.forEach { line ->
            Text(
                (categories.firstOrNull { it.id == line.categoryId }?.name ?: stringResource(R.string.no_category)) +
                    ": " +
                    app.finanzas.domain.Money.format(line.amountMinor)
            )
        }
    }
    if (editing) {
        SplitEditor(tx, splits, categories, {
            onSplits(it)
            editing = false
        }) { editing = false }
    }
}

@Composable
fun TagBulkDialog(tags: List<TagEntity>, onApply: (String, Boolean) -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tags_title)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                tags.forEach { tag ->
                    Text(tag.name)
                    Row {
                        if (!tag.archived) {
                            TextButton(onClick = {
                                onApply(tag.id, true)
                            }) { Text(stringResource(R.string.tag_assign)) }
                        }
                        TextButton(onClick = { onApply(tag.id, false) }) { Text(stringResource(R.string.tag_remove)) }
                    }
                }
            }
        },
        confirmButton = {
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
