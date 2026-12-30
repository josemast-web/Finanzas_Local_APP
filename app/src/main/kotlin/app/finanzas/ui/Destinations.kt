package app.finanzas.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.finanzas.R
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.PendingReason
import app.finanzas.data.db.RawMessageEntity
import app.finanzas.data.db.TransactionRow
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.NuSavings
import app.finanzas.parser.TxType
import app.finanzas.ui.components.LoadingContent
import app.finanzas.ui.components.bogotaToday
import app.finanzas.ui.home.HomeScreen
import app.finanzas.ui.ledger.DetailClassification
import app.finanzas.ui.ledger.IgnoredScreen
import app.finanzas.ui.ledger.LedgerViewModel
import app.finanzas.ui.ledger.MovementDetailScreen
import app.finanzas.ui.ledger.MovementFormScreen
import app.finanzas.ui.ledger.MovementsScreen
import app.finanzas.ui.ledger.NO_CATEGORY
import app.finanzas.ui.ledger.PayeesScreen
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
import app.finanzas.ui.settings.EmailImportScreen
import app.finanzas.ui.settings.NuScreen
import app.finanzas.ui.settings.PermissionGuide
import app.finanzas.ui.settings.PreferencesScreen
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
    val listState = rememberSaveableStateHolder()
    LaunchedEffect(route.dest) { planning.clearResult() }
    when (route.dest) {
        Dest.HOME -> HomeScreen(
            app = app,
            spending = appVm.spending.collectAsStateWithLifecycle().value,
            onPreferences = { nav.push(Route(Dest.PREFERENCES)) },
            month = month,
            accounts = accounts,
            categories = categories.orEmpty(),
            onShiftMonth = ledgerVm::shiftMonth,
            onAddMovement = { nav.push(Route(Dest.FORM)) },
            onSetupCapture = { nav.push(Route(Dest.CAPTURE)) },
            onBackup = { nav.push(Route(Dest.BACKUP)) },
            onRegisterPayroll = { nav.push(payrollFormRoute(System.currentTimeMillis())) },
            onPayrollDone = appVm::completePayroll,
            onBillDone = appVm::completeBill,
            onNu = { nav.push(Route(Dest.NU, it)) },
            onCategory = { nav.reset(Dest.MOVEMENTS, it ?: NO_CATEGORY) },
            onReview = { nav.reset(Dest.PENDING) },
            planning = {
                val progress by planning.progress.collectAsStateWithLifecycle()
                val upcoming by planning.upcoming.collectAsStateWithLifecycle()
                PlanningCards(progress, upcoming, visible = true)
            }
        )
        Dest.MOVEMENTS -> listState.SaveableStateProvider("movements") {
            val links by ledgerVm.tagLinks.collectAsStateWithLifecycle()
            val series by planning.series.collectAsStateWithLifecycle()
            MovementsScreen(
                series = series,
                month = month,
                payeeContent = {
                    val today = bogotaToday()
                    val flow = remember(today, ledgerVm) { ledgerVm.payees(today) }
                    val rows by flow.collectAsStateWithLifecycle(initialValue = null)
                    PayeesScreen(rows) { nav.push(Route(Dest.DETAIL, it)) }
                },
                bills = app.settings.bills,
                positions = accounts.orEmpty().filter { NuSavings.isNu(it.account) && !it.account.archived }
                    .flatMap { it.positions },
                onBillDone = appVm::completeBill,
                categoryFilter = route.arg,
                categoryName = categories?.firstOrNull { it.id == route.arg }?.name,
                onClearFilter = { nav.reset(Dest.MOVEMENTS) },
                onShiftMonth = ledgerVm::shiftMonth,
                onOpen = { nav.push(Route(Dest.DETAIL, it)) },
                categories = categories.orEmpty(),
                onSetCategory = { ids, categoryId -> ledgerVm.bulkCategory(ids, categoryId) },
                onConfirmOne = ledgerVm::confirm,
                onIgnore = { id -> ledgerVm.discard(id, false) },
                allRows = ledgerVm.activeRows,
                accounts = accounts.orEmpty().map { it.account },
                tags = tags,
                tagLinks = links.orEmpty(),
                onExclude = ledgerVm::exclude,
                onTag = ledgerVm::assignTag
            )
        }
        Dest.PENDING -> PendingScreen(
            state = pending,
            onOpen = { nav.push(Route(Dest.DETAIL, it)) },
            onCreateFromRaw = { nav.push(Route(Dest.FORM, rawFormArg(it))) },
            onIgnoreRaw = { raws -> ledgerVm.ignoreRaw(raws.map { it.id }) },
            categories = categories.orEmpty(),
            onSetCategory = { ids, categoryId -> ledgerVm.bulkCategory(ids, categoryId) },
            onConfirmMany = ledgerVm::confirmMany,
            onIgnoreTransaction = { id -> ledgerVm.discard(id, false) },
            proposals = proposals, automationBusy = automationBusy, automationError = automationError,
            onDecideTransfer = ledgerVm.automation::decide,
            onSearchTransfers = ledgerVm.automation::search,
            onIgnored = { nav.push(Route(Dest.IGNORED)) }
        )
        Dest.IGNORED -> IgnoredScreen(
            ledgerVm.ignored.collectAsStateWithLifecycle().value,
            onOpen = { nav.push(Route(Dest.DETAIL, it)) },
            onRestore = ledgerVm::restoreIgnored,
            onRestoreRaw = ledgerVm::restoreIgnoredRaw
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
        Dest.EMAIL_IMPORT -> EmailImportScreen()
        Dest.SETTINGS -> SettingsScreen(onOpen = { nav.push(Route(it)) })
        Dest.DETAIL -> DetailRoute(route, ledgerVm, nav, categories.orEmpty())
        Dest.FORM -> FormRoute(route, ledgerVm, accounts?.map { it.account }, categories, saving, errorCode, onSubmit)
        Dest.ACCOUNTS -> AccountsScreen(
            accounts,
            onOpen = { nav.push(Route(Dest.ACCOUNT_FORM, it)) },
            onNu = { nav.push(Route(Dest.NU, it)) }
        )
        Dest.NU -> {
            val action by planning.action.collectAsStateWithLifecycle()
            NuScreen(
                accounts?.firstOrNull { it.account.id == route.arg },
                action,
                planning::changePosition,
                planning::goal,
                planning::clearResult
            )
        }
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
                    saving = saving,
                    onSave = {
                        onSubmit()
                        ledgerVm.saveAccount(existing?.id, it)
                    },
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
        Dest.PREFERENCES -> PreferencesScreen(app.settings.options, appVm::saveOptions)
        Dest.PERMISSIONS -> PermissionGuide(
            app,
            refresh,
            onCapture = { nav.push(Route(Dest.CAPTURE)) },
            onSources = { nav.push(Route(Dest.SOURCES)) }
        )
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
                onFillMerchants = appVm::fillMerchants,
                onGuide = { nav.push(Route(Dest.PERMISSIONS)) }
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
private fun DetailRoute(route: Route, ledgerVm: LedgerViewModel, nav: Navigator, categories: List<CategoryEntity>) {
    val id = route.arg ?: return
    val rowFlow = remember(id) { ledgerVm.row(id) }
    val evidenceFlow = remember(id) { ledgerVm.evidence(id) }
    val row by rowFlow.collectAsStateWithLifecycle(initialValue = null)
    val evidence by evidenceFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val tags by ledgerVm.tags.collectAsStateWithLifecycle()
    val links by ledgerVm.tagLinks.collectAsStateWithLifecycle()
    val splits by ledgerVm.splits.collectAsStateWithLifecycle()
    MovementDetailScreen(
        row = row,
        evidence = evidence,
        onEdit = { confirm -> nav.push(Route(Dest.FORM, id, confirm)) },
        onConfirm = { ledgerVm.confirm(id) },
        onDiscard = { delete -> ledgerVm.discard(id, delete) },
        onRestore = { ledgerVm.restoreIgnored(id) },
        classification = {
            row?.let { shown ->
                DetailClassification(
                    tx = shown.tx,
                    tags = tags,
                    selected = links.orEmpty().filter { it.transactionId == id }.map { it.tagId }.toSet(),
                    splits = splits.filter { it.transactionId == id },
                    categories = categories,
                    onExclude = { ledgerVm.exclude(setOf(id), it) },
                    onTag = { tag, assigned -> ledgerVm.assignTag(setOf(id), tag, assigned) },
                    onSplits = { ledgerVm.saveSplits(id, it) }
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
    val tags by ledgerVm.tags.collectAsStateWithLifecycle()
    val links by ledgerVm.tagLinks.collectAsStateWithLifecycle()
    val waiting = (editId != null && row == null) || accounts == null
    val tagLinks = links
    // The form reads its starting values once, so every source must be loaded first.
    if (waiting || categories == null || tagLinks == null) {
        LoadingContent()
        return
    }
    MovementFormScreen(
        existing = row?.tx,
        initialTime = initialTime,
        initialType = initialType,
        accounts = accounts,
        categories = categories,
        saving = saving,
        tags = tags,
        existingTagIds = tagLinks.filter { it.transactionId == editId }.map { it.tagId }.toSet(),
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
