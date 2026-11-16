package app.finanzas.ui.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.finanzas.AppContainer
import app.finanzas.FinanzasApp
import app.finanzas.data.AccountInput
import app.finanzas.data.AccountSaveResult
import app.finanzas.data.LedgerRepository
import app.finanzas.data.LedgerResult
import app.finanzas.data.MovementInput
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.CategoryKind
import app.finanzas.data.db.RawMessageEntity
import app.finanzas.data.db.TransactionRow
import app.finanzas.domain.AccountBalance
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.MonthSummary
import app.finanzas.domain.Movement
import app.finanzas.domain.SummaryCalculator
import app.finanzas.domain.TimedMovement
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MonthState(
    val month: YearMonth,
    val rows: List<TransactionRow>,
    val summary: MonthSummary,
    val reportRows: List<TransactionRow> = rows
)

data class PendingState(
    val transactions: List<TransactionRow>,
    val rawMessages: List<RawMessageEntity>,
    val proposedGroups: List<app.finanzas.data.db.TransferGroupEntity> = emptyList()
) {
    val count: Int get() = transactions.size + rawMessages.size + proposedGroups.count { group ->
        transactions.none { it.tx.id in setOf(group.outTransactionId, group.inTransactionId) }
    }
}

data class AccountView(val account: AccountEntity, val balanceMinor: Long?, val debitCardLast4s: List<String>)

/** One-shot result shown by the screen that triggered it, then cleared. */
sealed interface ActionResult {
    data object Saved : ActionResult

    data object SavedSharedLast4 : ActionResult

    data class Failed(val code: String) : ActionResult

    /** Bulk action: [changed] of [total] selected movements were updated. */
    data class Bulk(val changed: Int, val total: Int, val confirm: Boolean) : ActionResult
}

@OptIn(ExperimentalCoroutinesApi::class)
// Screen intents share lifecycle and action state.
@Suppress("TooManyFunctions")
class LedgerViewModel(private val c: AppContainer) : ViewModel() {
    val automation = app.finanzas.ui.settings.AutomationViewModel(c, viewModelScope)
    private val selectedMonth = MutableStateFlow(YearMonth.now(LedgerTime.ZONE))
    private val _result = MutableStateFlow<ActionResult?>(null)
    val result: StateFlow<ActionResult?> = _result.asStateFlow()

    val monthState: StateFlow<MonthState?> = selectedMonth.flatMapLatest { month ->
        val (from, to) = LedgerTime.monthRange(month)
        val transactions = c.database.transactions().observeRange(from, to)
        val allocations = c.database.classifications().observeSplits()
        combine(transactions, allocations, c.categories.categories) { rows, splits, categories ->
            monthProjection(month, rows, splits, categories)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    private fun monthProjection(
        month: YearMonth,
        rows: List<TransactionRow>,
        splits: List<app.finanzas.data.db.TransactionSplitEntity>,
        categories: List<CategoryEntity>
    ): MonthState {
        val byId = categories.associateBy { it.id }
        val reports = rows.flatMap { row ->
            app.finanzas.domain.reportLines(row.tx, splits).map { row.copy(tx = it) }
        }
        val grouped = reports.map { row ->
            val parent = byId[row.tx.categoryId]?.parentId ?: row.tx.categoryId
            row.copy(tx = row.tx.copy(categoryId = parent))
        }
        return MonthState(month, rows, SummaryCalculator.compute(grouped.map { it.toMovement() }), reports)
    }

    val pending: StateFlow<PendingState?> = combine(
        c.database.transactions().observePending(),
        c.database.evidence().observePendingRaw(),
        c.database.automation().observeProposals()
    ) { tx, raw, groups -> PendingState(tx, raw, groups) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    val accounts: StateFlow<List<AccountView>?> = combine(
        c.accounts.accounts,
        c.database.transactions().observeConfirmedWithAccount(),
        c.database.accounts().observeDebitCards()
    ) { accounts, txs, cards ->
        val byAccount = txs.groupBy { it.accountId }
        val cardsByAccount = cards.groupBy { it.accountId }
        accounts.map { a ->
            AccountView(
                a,
                AccountBalance.estimate(
                    a.openingBalanceMinor,
                    a.openingAt,
                    byAccount[a.id].orEmpty().map {
                        TimedMovement(it.occurredAt, it.type, it.amountMinor)
                    }
                ),
                cardsByAccount[a.id].orEmpty().map { it.last4 }.sorted()
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    val categories: StateFlow<List<CategoryEntity>?> =
        c.categories.categories.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    val tags = c.database.classifications().observeTags().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_MS),
        emptyList()
    )
    val tagLinks = c.database.classifications().observeLinks().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_MS),
        emptyList()
    )
    val splits = c.database.classifications().observeSplits().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_MS),
        emptyList()
    )

    fun saveTag(id: String?, name: String, archived: Boolean = false) {
        viewModelScope.launch {
            _result.value =
                if (c.classifications.saveTag(
                        id,
                        name,
                        archived
                    )
                ) {
                    ActionResult.Saved
                } else {
                    ActionResult.Failed("TAG_NAME")
                }
        }
    }

    fun exclude(ids: Set<String>, excluded: Boolean) {
        viewModelScope.launch {
            _result.value =
                ActionResult.Bulk(c.classifications.exclude(ids, excluded), ids.size, false)
        }
    }

    fun assignTag(ids: Set<String>, tagId: String, assigned: Boolean) {
        viewModelScope.launch {
            _result.value =
                ActionResult.Bulk(c.classifications.assignTag(ids, tagId, assigned), ids.size, false)
        }
    }

    fun saveSplits(id: String, lines: List<app.finanzas.data.db.TransactionSplitEntity>) = launchLedger {
        c.classifications.saveSplits(id, lines)
    }

    fun updateCategory(category: CategoryEntity) {
        viewModelScope.launch {
            _result.value =
                if (c.categories.update(category)) ActionResult.Saved else ActionResult.Failed("CATEGORY_TREE")
        }
    }

    fun row(id: String): Flow<TransactionRow?> = c.database.transactions().observeRow(id)

    fun evidence(id: String): Flow<List<RawMessageEntity>> = c.database.evidence().observeEvidenceFor(id)

    fun shiftMonth(delta: Long) {
        selectedMonth.value = selectedMonth.value.plusMonths(delta)
    }

    fun clearResult() {
        _result.value = null
    }

    fun create(input: MovementInput, fromRawId: String? = null) =
        launchLedger { c.ledger.createManual(input, fromRawId) }

    fun edit(id: String, input: MovementInput, confirm: Boolean) = launchLedger { c.ledger.edit(id, input, confirm) }

    fun confirm(id: String) = launchLedger { c.ledger.confirm(id) }

    fun discard(id: String, delete: Boolean) = launchLedger { c.ledger.discard(id, delete) }

    fun ignoreRaw(id: String) = launchLedger { c.ledger.ignoreRawMessage(id) }

    val ruleShortcut = MutableStateFlow<String?>(null)
    fun bulkCategory(ids: Set<String>, categoryId: String?) {
        viewModelScope.launch {
            val changed = c.ledger.setCategory(ids, categoryId)
            _result.value = ActionResult.Bulk(changed, ids.size, false)
            ruleShortcut.value = ids.firstOrNull { id ->
                val tx = c.database.transactions().get(id)
                tx?.merchant != null && tx.categoryId == categoryId && categoryId != null
            }
        }
    }

    fun bulk(ids: Set<String>, confirm: Boolean, op: suspend LedgerRepository.() -> Int) {
        viewModelScope.launch { _result.value = ActionResult.Bulk(c.ledger.op(), ids.size, confirm) }
    }

    fun saveAccount(id: String?, input: AccountInput) {
        viewModelScope.launch {
            _result.value = when (val r = c.accounts.save(id, input)) {
                is AccountSaveResult.Saved -> {
                    c.smsHistory.reclassifyPending()
                    if (r.sharedLast4) ActionResult.SavedSharedLast4 else ActionResult.Saved
                }
                is AccountSaveResult.Invalid -> ActionResult.Failed(r.code)
            }
        }
    }

    fun setAccountArchived(id: String, archived: Boolean) {
        viewModelScope.launch { c.accounts.setArchived(id, archived) }
    }

    fun createCategory(name: String, kind: CategoryKind, colorKey: String, iconKey: String, parentId: String?) {
        viewModelScope.launch {
            _result.value =
                if (c.categories.create(
                        name,
                        kind,
                        colorKey,
                        iconKey,
                        parentId
                    )
                ) {
                    ActionResult.Saved
                } else {
                    ActionResult.Failed("NAME")
                }
        }
    }

    fun setCategoryArchived(category: CategoryEntity, archived: Boolean) {
        viewModelScope.launch { c.categories.setArchived(category, archived) }
    }

    private fun launchLedger(block: suspend () -> LedgerResult) {
        viewModelScope.launch {
            _result.value = when (val r = block()) {
                LedgerResult.Ok -> ActionResult.Saved
                is LedgerResult.Invalid -> ActionResult.Failed(r.code)
            }
        }
    }

    companion object {
        private const val STOP_MS = 5_000L

        val Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as FinanzasApp
                LedgerViewModel(app.container)
            }
        }
    }
}

fun TransactionRow.toMovement() = Movement(tx.type, tx.amountMinor, tx.status, tx.categoryId, tx.excludeFromReports)
