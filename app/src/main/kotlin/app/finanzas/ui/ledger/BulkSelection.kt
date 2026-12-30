package app.finanzas.ui.ledger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.finanzas.R
import app.finanzas.data.db.CategoryEntity
import app.finanzas.ui.theme.LocalSpacing

/** Selected movement IDs; held in memory only (IDs, never message content). */
fun Set<String>.toggle(id: String): Set<String> = if (id in this) this - id else this + id

/** Bar shown while movements are selected. [onConfirm] is offered only where it applies (Pendientes). */
@Composable
fun SelectionBar(
    count: Int,
    onSelectAll: () -> Unit,
    onCategory: () -> Unit,
    onConfirm: (() -> Unit)?,
    onClear: () -> Unit,
    onExclude: ((Boolean) -> Unit)? = null,
    onTag: (() -> Unit)? = null
) {
    val spacing = LocalSpacing.current
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(vertical = spacing.xs)
    ) {
        Column(Modifier.padding(horizontal = spacing.s, vertical = spacing.xs)) {
            Text(stringResource(R.string.selected_count, count), style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                TextButton(onClick = onSelectAll) { Text(stringResource(R.string.bulk_select_all)) }
                TextButton(onClick = onCategory) { Text(stringResource(R.string.bulk_category)) }
                onExclude?.let { action ->
                    TextButton(onClick = { action(true) }) { Text(stringResource(R.string.exclude_reports)) }
                    TextButton(onClick = { action(false) }) { Text(stringResource(R.string.include_reports)) }
                }
                onTag?.let { TextButton(onClick = it) { Text(stringResource(R.string.tags_title)) } }
                onConfirm?.let { TextButton(onClick = it) { Text(stringResource(R.string.confirm)) } }
                TextButton(onClick = onClear) { Text(stringResource(R.string.cancel)) }
            }
        }
    }
}

/** Category picker for a bulk change; "Sin categoria" clears it. */
@Composable
fun CategoryPickerDialog(categories: List<CategoryEntity>, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bulk_category_title)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.no_category)) },
                    modifier = Modifier.clickable { onPick(null) }
                )
                categories.filter { !it.archived }.forEach { category ->
                    ListItem(
                        headlineContent = { Text(category.name) },
                        modifier = Modifier.clickable { onPick(category.id) }
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
