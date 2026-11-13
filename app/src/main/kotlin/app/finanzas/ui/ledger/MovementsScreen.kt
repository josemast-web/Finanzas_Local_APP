package app.finanzas.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.finanzas.R
import app.finanzas.data.db.CategoryEntity
import app.finanzas.domain.Money
import app.finanzas.domain.SwipeReviewPolicy
import app.finanzas.ui.components.LoadingContent
import app.finanzas.ui.components.MonthHeader
import app.finanzas.ui.components.TransactionRowItem
import app.finanzas.ui.theme.LocalSpacing
import java.util.Locale

/** Movimientos: month list with local search and an optional category filter. */
@Composable
fun MovementsScreen(
    month: MonthState?,
    categoryFilter: String?,
    categoryName: String?,
    onClearFilter: () -> Unit,
    onShiftMonth: (Long) -> Unit,
    onOpen: (String) -> Unit,
    categories: List<CategoryEntity>,
    onSetCategory: (Set<String>, String?) -> Unit,
    onConfirmOne: (String) -> Unit,
    onIgnore: (String) -> Unit,
    modifier: Modifier = Modifier,
    tags: List<app.finanzas.data.db.TagEntity> = emptyList(),
    tagLinks: List<app.finanzas.data.db.TransactionTagEntity> = emptyList(),
    onExclude: (Set<String>, Boolean) -> Unit = { _, _ -> },
    onTag: (Set<String>, String, Boolean) -> Unit = { _, _, _ -> }
) {
    val spacing = LocalSpacing.current
    var excludedOnly by rememberSaveable { mutableStateOf(false) }
    var tagFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var tagging by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var picking by remember { mutableStateOf(false) }
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }
    Column(modifier.fillMaxSize().padding(horizontal = spacing.screenPadding)) {
        if (month == null) {
            LoadingContent()
            return@Column
        }
        MonthHeader(month.month, onShiftMonth)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(MAX_QUERY) },
            label = { Text(stringResource(R.string.search)) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (categoryFilter != null) {
            AssistChip(
                onClick = onClearFilter,
                label = {
                    Text(
                        stringResource(
                            R.string.filter_category,
                            categoryName ?: stringResource(R.string.no_category)
                        )
                    )
                },
                trailingIcon = {
                    Text(stringResource(R.string.clear_filter), style = MaterialTheme.typography.labelSmall)
                }
            )
        }
        androidx.compose.material3.FilterChip(selected = excludedOnly, onClick = {
            excludedOnly = !excludedOnly
        }, label = { Text(stringResource(R.string.filter_excluded)) })
        TagSelector(tags, setOfNotNull(tagFilter)) { tagFilter = if (tagFilter == it) null else it }
        val needle = query.trim().lowercase(Locale.ROOT)
        val rows = month.rows.filter { row ->
            (!excludedOnly || row.tx.excludeFromReports) &&
                (tagFilter == null || tagLinks.any { it.transactionId == row.tx.id && it.tagId == tagFilter }) &&
                (
                    categoryFilter == null ||
                        row.tx.categoryId == categoryFilter.takeUnless { it == NO_CATEGORY } ||
                        categories.any { it.id == row.tx.categoryId && it.parentId == categoryFilter }
                    ) &&
                (
                    needle.isEmpty() ||
                        listOfNotNull(
                            row.categoryName,
                            row.accountLabel,
                            row.tx.note,
                            row.tx.merchant,
                            Money.format(row.tx.amountMinor)
                        )
                            .any { it.lowercase(Locale.ROOT).contains(needle) }
                    )
        }
        if (selected.isNotEmpty()) {
            SelectionBar(
                count = selected.size,
                onSelectAll = { selected = rows.map { it.tx.id }.toSet() },
                onCategory = { picking = true },
                onConfirm = null,
                onClear = { selected = emptySet() },
                onExclude = {
                    onExclude(selected, it)
                    selected = emptySet()
                },
                onTag = { tagging = true }
            )
        } else if (rows.isNotEmpty()) {
            Text(
                stringResource(R.string.bulk_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (rows.any { SwipeReviewPolicy.canIgnore(it.tx.status, it.tx.origin) }) {
            Text(
                stringResource(R.string.swipe_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (rows.isEmpty()) {
            Text(
                stringResource(R.string.movements_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = spacing.l)
            )
        }
        LazyColumn {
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
                    onConfirm = { onConfirmOne(id) },
                    onIgnore = { onIgnore(id) }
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
    if (tagging) {
        TagBulkDialog(tags, { id, assigned ->
            onTag(selected, id, assigned)
            tagging = false
            selected = emptySet()
        }) {
            tagging =
                false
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

/** Sentinel used when the Resumen breakdown opens movements without a category. */
const val NO_CATEGORY = "__none__"
private const val MAX_QUERY = 60
