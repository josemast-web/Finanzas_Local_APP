package app.finanzas.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.finanzas.R
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.NuPositionEntity
import app.finanzas.data.db.RecurringSeriesEntity
import app.finanzas.data.db.TagEntity
import app.finanzas.data.db.TransactionRow
import app.finanzas.data.db.TransactionTagEntity
import app.finanzas.domain.BillDate
import app.finanzas.domain.BillState
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.MovementFilter
import app.finanzas.domain.MovementSearch
import app.finanzas.domain.ServiceBill
import app.finanzas.domain.SwipeReviewPolicy
import app.finanzas.ui.components.EmptyState
import app.finanzas.ui.components.GroupedRow
import app.finanzas.ui.components.LoadingContent
import app.finanzas.ui.components.LocalBottomBarSpace
import app.finanzas.ui.components.MonthHeader
import app.finanzas.ui.components.TransactionRowItem
import app.finanzas.ui.theme.LocalSpacing
import kotlinx.coroutines.flow.Flow

/** Movimientos: month list with local search and an optional category filter. */
@Composable
fun MovementsScreen(
    month: MonthState?,
    payeeContent: @Composable () -> Unit,
    positions: List<NuPositionEntity>,
    bills: Map<ServiceBill, BillState>,
    onBillDone: (BillDate) -> Unit,
    categoryFilter: String?,
    categoryName: String?,
    onClearFilter: () -> Unit,
    onShiftMonth: (Long) -> Unit,
    onOpen: (String) -> Unit,
    categories: List<CategoryEntity>,
    series: List<RecurringSeriesEntity>?,
    onSetCategory: (Set<String>, String?) -> Unit,
    onConfirmOne: (String) -> Unit,
    onIgnore: (String) -> Unit,
    allRows: Flow<List<TransactionRow>>,
    accounts: List<AccountEntity>,
    tags: List<TagEntity>,
    tagLinks: List<TransactionTagEntity>,
    onExclude: (Set<String>, Boolean) -> Unit,
    onTag: (Set<String>, String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = LocalSpacing.current
    var query by rememberSaveable { mutableStateOf("") }
    var saved by rememberSaveable { mutableStateOf(FilterChoice().encode()) }
    val choice = FilterChoice.decode(saved)
    val setChoice: (FilterChoice) -> Unit = { saved = it.encode() }
    var chosen by remember { mutableStateOf(emptySet<String>()) }
    var picking by remember { mutableStateOf(false) }
    var tagging by remember { mutableStateOf(false) }
    val initial = app.finanzas.ui.theme.LocalOptions.current.movementView
    var mode by rememberSaveable(categoryFilter, initial) { mutableIntStateOf(initial) }
    val everything = if (choice.allMonths) allRows.collectAsStateWithLifecycle(null).value else month?.rows
    val filter = MovementFilter(
        query = query,
        categoryIds = categoryFilter?.let { id ->
            if (id == NO_CATEGORY) {
                setOf(null)
            } else {
                categories.filter { it.parentId == id }.map { it.id }.toSet<String?>() + id
            }
        },
        accountId = choice.accountId,
        type = choice.type,
        status = choice.status,
        excludedOnly = choice.excludedOnly,
        taggedIds = choice.tagId?.let { tag -> tagLinks.filter { it.tagId == tag }.map { it.transactionId }.toSet() }
    )
    val rows = remember(everything, filter) { MovementSearch.apply(everything.orEmpty(), filter) }
    // Never act on rows that a new month, search or filter took off the screen.
    val visible = remember(rows) { rows.map { it.tx.id }.toSet() }
    val selected = chosen.intersect(visible)
    LaunchedEffect(visible) { chosen = chosen.intersect(visible) }
    BackHandler(enabled = selected.isNotEmpty()) { chosen = emptySet() }
    Column(modifier.fillMaxSize().padding(horizontal = spacing.screenPadding)) {
        if (month == null) {
            LoadingContent()
            return@Column
        }
        if (categoryFilter == null && selected.isEmpty()) {
            MovementViewSwitch(mode) { mode = it }
            if (mode == 2) {
                payeeContent()
                return@Column
            }
            if (mode == 1) {
                MovementCalendar(month, bills, positions, categories, series, onBillDone, onShiftMonth, onOpen)
                return@Column
            }
        }
        if (!choice.allMonths) MonthHeader(month.month, onShiftMonth)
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
        MovementFilters(choice, accounts, tags, setChoice)
        if (everything == null) {
            LoadingContent()
            return@Column
        }
        if (selected.isNotEmpty()) {
            SelectionBar(
                count = selected.size,
                onSelectAll = { chosen = visible },
                onCategory = { picking = true },
                onConfirm = null,
                onClear = { chosen = emptySet() },
                onExclude = { excluded ->
                    onExclude(selected, excluded)
                    chosen = emptySet()
                },
                onTag = if (tags.isEmpty()) null else ({ tagging = true })
            )
        } else if (rows.isNotEmpty()) {
            GestureHelp()
        }
        if (rows.isEmpty()) {
            NoMovements(
                filtered =
                filter.copy(categoryIds = null).narrowed || (categoryFilter != null && everything.isNotEmpty()),
                allMonths = choice.allMonths,
                onAllMonths = { setChoice(choice.copy(allMonths = true)) },
                onClear = {
                    query = ""
                    setChoice(FilterChoice())
                    if (categoryFilter != null) onClearFilter()
                }
            )
        }
        val days = remember(rows) { rows.groupBy { LedgerTime.fromStorage(it.tx.occurredAt).toLocalDate() } }
        LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomBarSpace.current + spacing.l)) {
            days.forEach { (day, dayRows) ->
                item(key = "day-$day") {
                    Text(
                        LedgerTime.displayDate(day),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = spacing.m, bottom = spacing.xs).semantics { heading() }
                    )
                }
                itemsIndexed(dayRows, key = { _, row -> row.tx.id }) { index, row ->
                    val id = row.tx.id
                    GroupedRow(index, dayRows.size) {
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
                                onLongClick = { chosen = selected.toggle(id) },
                                showDate = false
                            ) {
                                if (selected.isEmpty()) onOpen(id) else chosen = selected.toggle(id)
                            }
                        }
                    }
                }
            }
        }
    }
    if (tagging) {
        TagBulkDialog(tags, onApply = { tag, assigned ->
            onTag(selected, tag, assigned)
            chosen = emptySet()
            tagging = false
        }) { tagging = false }
    }
    if (picking) {
        CategoryPickerDialog(
            categories = categories,
            onPick = { categoryId ->
                onSetCategory(selected, categoryId)
                chosen = emptySet()
                picking = false
            },
            onDismiss = { picking = false }
        )
    }
}

/** An empty month and a search without matches need different advice. */
@Composable
private fun NoMovements(filtered: Boolean, allMonths: Boolean, onAllMonths: () -> Unit, onClear: () -> Unit) {
    if (!filtered) {
        EmptyState(stringResource(R.string.home_empty_title), stringResource(R.string.movements_empty))
        return
    }
    val title = if (allMonths) R.string.movements_no_match else R.string.movements_no_match_month
    EmptyState(stringResource(title), stringResource(R.string.movements_no_match_body)) {
        if (!allMonths) {
            TextButton(onClick = onAllMonths) { Text(stringResource(R.string.search_all_months)) }
        }
        TextButton(onClick = onClear) { Text(stringResource(R.string.filters_clear)) }
    }
}

/** Sentinel used when the Resumen breakdown opens movements without a category. */
const val NO_CATEGORY = "__none__"
private const val MAX_QUERY = 60
