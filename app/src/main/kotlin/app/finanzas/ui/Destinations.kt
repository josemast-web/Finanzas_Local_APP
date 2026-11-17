package app.finanzas.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.finanzas.R
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.PendingReason
import app.finanzas.data.db.RawMessageEntity
import app.finanzas.data.db.TransactionRow
import app.finanzas.domain.LedgerTime
import app.finanzas.parser.TxType
import app.finanzas.ui.components.LoadingContent
import app.finanzas.ui.home.HomeScreen
import app.finanzas.ui.ledger.LedgerViewModel
import app.finanzas.ui.ledger.MovementDetailScreen
import app.finanzas.ui.ledger.MovementFormScreen
import app.finanzas.ui.ledger.MovementsScreen
import app.finanzas.ui.ledger.NO_CATEGORY
import app.finanzas.ui.ledger.PendingScreen
import app.finanzas.ui.planning.BudgetsScreen
import app.finanzas.ui.planning.PlanningCards
import app.finanzas.ui.planning.PlanningViewModel
import app.finanzas.ui.planning.RecurringScreen
import app.finanzas.ui.planning.StatementScreen
import app.finanzas.ui.settings.AccountFormScreen
import app.finanzas.ui.settings.AccountsScreen
import app.finanzas.ui.settings.BackupScreen
import app.finanzas.ui.settings.CaptureScreen
import app.finanzas.ui.settings.CategoriesScreen
import app.finanzas.ui.settings.DiagnosticsScreen
import app.finanzas.ui.settings.RulesScreen
import app.finanzas.ui.settings.SettingsScreen
import app.finanzas.ui.settings.SourcesScreen
import app.finanzas.ui.settings.TagsScreen

/** Renders one route. Screens are stateless; state and actions come from the two ViewModels. */
@Composable
fun Destination(
    route: Route,
    app: AppUiState,
    appVm: AppViewModel,
    ledgerVm: LedgerViewModel,
    nav: Navigator,
    saving: Boolean,
    errorCode: String?,
    onSubmit: () -> Unit,
    refresh: () -> Unit
) {
    val proposals by ledgerVm.automation.proposals.collectAsStateWithLifecycle()
    val automationError by ledgerVm.automation.error.collectAsStateWithLifecycle()
    val automationBusy by ledgerVm.automation.busy.collectAsStateWithLifecycle()
    val month by ledgerVm.monthState.collectAsStateWithLifecycle()
    val accounts by ledgerVm.accounts.collectAsStateWithLifecycle()
    val categories by ledgerVm.categories.collectAsStateWithLifecycle()
    val pending by ledgerVm.pending.collectAsStateWithLifecycle()
    val tags by ledgerVm.tags.collectAsStateWithLifecycle()
    val links by ledgerVm.tagLinks.collectAsStateWithLifecycle()
    val shortcut by ledgerVm.ruleShortcut.collectAsStateWithLifecycle()
    shortcut?.let { id ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { ledgerVm.ruleShortcut.value = null },
            title = {
                androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.rule_from_movement))
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    ledgerVm.ruleShortcut.value = null
                    ledgerVm.automation.fromMovement(id)
                    nav.push(Route(Dest.RULES))
                }) { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.rule_add)) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { ledgerVm.ruleShortcut.value = null }) {
                    androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.cancel))
                }
            }
        )
    }
    val planning: PlanningViewModel = viewModel(factory = PlanningViewModel.Factory)
    LaunchedEffect(route.dest) { planning.clearResult() }
    when (route.dest) {
        Dest.HOME -> HomeScreen(
            app = app,
            month = month,
            accounts = accounts,
            categories = categories.orEmpty(),
            onShiftMonth = ledgerVm::shiftMonth,
            onAddMovement = { nav.push(Route(Dest.FORM)) },
            onSetupCapture = { nav.push(Route(Dest.CAPTURE)) },
            onCategory = { nav.reset(Dest.MOVEMENTS, it ?: NO_CATEGORY) },
            planning = { visible ->
                val budgets by planning.progress.collectAsStateWithLifecycle()
                val upcoming by planning.upcoming.collectAsStateWithLifecycle()
                PlanningCards(budgets, upcoming, visible)
            }
        )
        Dest.MOVEMENTS -> MovementsScreen(
            month = month,
            categoryFilter = route.arg,
            categoryName = categories?.firstOrNull { it.id == route.arg }?.name,
            onClearFilter = { nav.reset(Dest.MOVEMENTS) },
            onShiftMonth = ledgerVm::shiftMonth,
            onOpen = { nav.push(Route(Dest.DETAIL, it)) },
            categories = categories.orEmpty(),
            onSetCategory = { ids, categoryId -> ledgerVm.bulkCategory(ids, categoryId) },
            onConfirmOne = { id -> ledgerVm.bulk(setOf(id), true) { confirmMany(listOf(id)) } },
            onIgnore = { id -> ledgerVm.discard(id, false) },
            tags = tags, tagLinks = links,
            onExclude = ledgerVm::exclude,
            onTag = ledgerVm::assignTag
        )
        Dest.PENDING -> PendingScreen(
            state = pending,
            onOpen = { nav.push(Route(Dest.DETAIL, it)) },
            onCreateFromRaw = { nav.push(Route(Dest.FORM, rawFormArg(it))) },
            onIgnoreRaw = { ledgerVm.ignoreRaw(it.id) },
            categories = categories.orEmpty(),
            onSetCategory = { ids, categoryId -> ledgerVm.bulkCategory(ids, categoryId) },
            onConfirmMany = { ids -> ledgerVm.bulk(ids, true) { confirmMany(ids) } },
            onIgnoreTransaction = { id -> ledgerVm.discard(id, false) },
            tags = tags, onExclude = ledgerVm::exclude, onTag = ledgerVm::assignTag,
            proposals = proposals, automationBusy = automationBusy, automationError = automationError,
            onSearchTransfers = ledgerVm.automation::search,
            onDecideTransfer = ledgerVm.automation::decide
        )
        Dest.RULES -> RulesScreen(
            ledgerVm.automation,
            categories.orEmpty(),
            tags,
            accounts.orEmpty().map {
                it.account
            }
        )
        Dest.BUDGETS -> {
            val budgets by planning.budgets.collectAsStateWithLifecycle()
            val action by planning.action.collectAsStateWithLifecycle()
            BudgetsScreen(budgets, categories.orEmpty(), action, planning::budget)
        }
        Dest.RECURRING -> {
            val series by planning.series.collectAsStateWithLifecycle()
            val action by planning.action.collectAsStateWithLifecycle()
            RecurringScreen(series, action, planning::series)
        }
        Dest.STATEMENT -> StatementScreen(accounts.orEmpty().map { it.account }.filter { it.owned && !it.archived })
        Dest.SETTINGS -> SettingsScreen(onOpen = { nav.push(Route(it)) })
        Dest.DETAIL -> DetailRoute(route, ledgerVm, nav)
        Dest.FORM -> FormRoute(route, ledgerVm, accounts?.map { it.account }, categories, saving, errorCode, onSubmit)
        Dest.ACCOUNTS -> AccountsScreen(accounts, onOpen = { nav.push(Route(Dest.ACCOUNT_FORM, it)) })
        Dest.ACCOUNT_FORM -> {
            val list = accounts
            if (list == null) {
                LoadingContent()
            } else {
                val view = list.firstOrNull { it.account.id == route.arg }
                val existing = view?.account
                AccountFormScreen(
                    existing = existing,
                    existingCards = view?.debitCardLast4s.orEmpty(),
                    errorCode = errorCode,
                    onSave = { ledgerVm.saveAccount(existing?.id, it) },
                    onArchive = { archived ->
                        existing?.let { ledgerVm.setAccountArchived(it.id, archived) }
                        nav.pop()
                    }
                )
            }
        }
        Dest.CATEGORIES -> CategoriesScreen(
            categories,
            ledgerVm::createCategory,
            ledgerVm::setCategoryArchived,
            ledgerVm::updateCategory
        )
        Dest.TAGS -> TagsScreen(tags, ledgerVm::saveTag)
        Dest.CAPTURE -> {
            val history by appVm.history.collectAsStateWithLifecycle()
            CaptureScreen(
                state = app,
                history = history,
                onRefresh = refresh,
                onPreviewImport = appVm::prepareSmsImport,
                onConfirmImport = appVm::importSmsHistory,
                onCancelImport = appVm::cancelSmsImport,
                onSelectMonths = appVm::setHistoryMonths,
                onShowUnrecognized = appVm::showUnrecognizedSms,
                onHideUnrecognized = appVm::hideUnrecognizedSms,
                onFillMerchants = appVm::fillMerchants
            )
        }
        Dest.SOURCES -> {
            val enrollResult by appVm.enrollResult.collectAsStateWithLifecycle()
            val history by appVm.history.collectAsStateWithLifecycle()
            SourcesScreen(
                sources = app.sources,
                enrollResult = enrollResult,
                onEnroll = appVm::enroll,
                onClearResult = appVm::clearEnrollResult,
                onRemove = appVm::removeSource,
                onUpdate = appVm::updateSource,
                onSetDiscovery = appVm::setDiscovery,
                history = history,
                onDiscoverSms = appVm::discoverSmsSenders
            )
        }
        Dest.DIAGNOSTICS -> DiagnosticsScreen(state = app)
        Dest.BACKUP -> BackupScreen()
    }
}

@Composable
private fun DetailRoute(route: Route, ledgerVm: LedgerViewModel, nav: Navigator) {
    val id = route.arg ?: return
    val rowFlow = remember(id) { ledgerVm.row(id) }
    val evidenceFlow = remember(id) { ledgerVm.evidence(id) }
    val row by rowFlow.collectAsStateWithLifecycle(initialValue = null)
    val evidence by evidenceFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val tags by ledgerVm.tags.collectAsStateWithLifecycle()
    val links by ledgerVm.tagLinks.collectAsStateWithLifecycle()
    val splits by ledgerVm.splits.collectAsStateWithLifecycle()
    val categories by ledgerVm.categories.collectAsStateWithLifecycle()
    MovementDetailScreen(
        row = row,
        evidence = evidence,
        onEdit = { confirm -> nav.push(Route(Dest.FORM, id, confirm)) },
        onConfirm = { ledgerVm.confirm(id) },
        onDiscard = { delete -> ledgerVm.discard(id, delete) },
        classification = {
            androidx.compose.material3.TextButton(onClick = {
                ledgerVm.automation.fromMovement(id)
                nav.push(Route(Dest.RULES))
            }) { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.rule_from_movement)) }
            row?.tx?.let { tx ->
                app.finanzas.ui.ledger.DetailClassification(
                    tx,
                    tags,
                    links.filter {
                        it.transactionId == id
                    }.map { it.tagId }.toSet(),
                    splits.filter {
                        it.transactionId ==
                            id
                    },
                    categories.orEmpty(),
                    { ledgerVm.exclude(setOf(id), it) },
                    { tagId, assigned -> ledgerVm.assignTag(setOf(id), tagId, assigned) },
                    { ledgerVm.saveSplits(id, it) }
                )
            }
        }
    )
}

@Composable
private fun FormRoute(
    route: Route,
    ledgerVm: LedgerViewModel,
    accounts: List<AccountEntity>?,
    categories: List<CategoryEntity>?,
    saving: Boolean,
    errorCode: String?,
    onSubmit: () -> Unit
) {
    val arg = route.arg
    val editId = arg?.takeIf { !it.startsWith(RAW_PREFIX) }
    // raw:<epochMs>[:<rawId>[:<TYPE>]] - IDs and dates only, never message content.
    val rawParts = arg?.takeIf { it.startsWith(RAW_PREFIX) }?.removePrefix(RAW_PREFIX)?.split(":").orEmpty()
    val initialTime = rawParts.getOrNull(0)?.toLongOrNull()?.let(LedgerTime::fromEpochMillis)
    val fromRawId = rawParts.getOrNull(1)?.ifEmpty { null }
    val initialType = rawParts.getOrNull(2)?.let { name -> TxType.entries.firstOrNull { it.name == name } }
    val rowFlow = remember(editId) { editId?.let(ledgerVm::row) }
    val row: TransactionRow? = rowFlow?.collectAsStateWithLifecycle(initialValue = null)?.value
    val waitingForRow = editId != null && row == null
    if (accounts == null || categories == null || waitingForRow) {
        LoadingContent()
        return
    }
    val tags by ledgerVm.tags.collectAsStateWithLifecycle()
    val links by ledgerVm.tagLinks.collectAsStateWithLifecycle()
    MovementFormScreen(
        existing = row?.tx,
        initialTime = initialTime,
        initialType = initialType,
        accounts = accounts,
        categories = categories,
        saving = saving,
        tags = tags,
        existingTagIds = links.filter { it.transactionId == editId }.map { it.tagId }.toSet(),
        errorCode = errorCode,
        onSave = { input ->
            onSubmit()
            if (editId == null) ledgerVm.create(input, fromRawId) else ledgerVm.edit(editId, input, route.flag)
        }
    )
}

/** Form argument for completing a Pending evidence item; income notices open as income. */
private fun rawFormArg(raw: RawMessageEntity): String {
    val type = if (raw.pendingReason == PendingReason.INCOME_AMOUNT_MISSING) TxType.INCOME.name else ""
    return RAW_PREFIX + raw.sourceTimestampMs + ":" + raw.id + ":" + type
}
