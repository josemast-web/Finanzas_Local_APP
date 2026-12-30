package app.finanzas.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.finanzas.R
import app.finanzas.capture.PlatformCapture
import app.finanzas.ui.components.AppTopBar
import app.finanzas.ui.components.LoadingContent
import app.finanzas.ui.components.errorText
import app.finanzas.ui.ledger.ActionResult
import app.finanzas.ui.ledger.LedgerViewModel
import app.finanzas.ui.ledger.UndoToken
import app.finanzas.ui.onboarding.OnboardingScreen
import kotlinx.coroutines.launch

private data class Tab(val dest: Dest, val icon: ImageVector)

private val tabs = listOf(
    Tab(Dest.HOME, Icons.Outlined.Home),
    Tab(Dest.MOVEMENTS, Icons.AutoMirrored.Outlined.List),
    Tab(Dest.PENDING, Icons.Outlined.Warning),
    Tab(Dest.SETTINGS, Icons.Outlined.Settings)
)

/** Shell: onboarding, then bottom navigation with a saved back stack of IDs only. */
@Composable
fun AppRoot(
    appVm: AppViewModel = viewModel(factory = AppViewModel.Factory),
    ledgerVm: LedgerViewModel = viewModel(factory = LedgerViewModel.Factory)
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val refresh = { appVm.refreshPlatform(PlatformCapture.read(context)) }
    var resumeCount by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        refresh()
        resumeCount++
        onPauseOrDispose { }
    }
    val app by appVm.uiState.collectAsStateWithLifecycle()
    val pending by ledgerVm.pending.collectAsStateWithLifecycle()
    val accountViews by ledgerVm.accounts.collectAsStateWithLifecycle()
    val result by ledgerVm.result.collectAsStateWithLifecycle()
    var stackText by rememberSaveable { mutableStateOf(RouteCodec.encode(listOf(Route(Dest.HOME)))) }
    var saving by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    // Messages outlive the effect that shows them: clearing the result must not dismiss them.
    val messages = rememberCoroutineScope()
    val showMessage: (String, UndoToken?) -> Unit = { text, undo ->
        messages.launch {
            snackbar.currentSnackbarData?.dismiss()
            val answer = snackbar.showSnackbar(
                message = text,
                actionLabel = undo?.let { resources.getString(R.string.undo) },
                duration = if (undo == null) SnackbarDuration.Short else SnackbarDuration.Long
            )
            if (undo != null && answer == SnackbarResult.ActionPerformed) ledgerVm.undo(undo)
        }
    }
    val unsaved = remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf<(() -> Unit)?>(null) }
    val leave: (() -> Unit) -> Unit = { action -> if (unsaved.value) leaving = action else action() }
    val billFailed by appVm.billSaveFailed.collectAsStateWithLifecycle()
    LaunchedEffect(billFailed) {
        if (billFailed) {
            showMessage(resources.getString(R.string.bill_save_failed), null)
            appVm.clearBillError()
        }
    }
    val stack = RouteCodec.decode(stackText)
    val current = stack.last()
    val nav = Navigator(stack) { stackText = RouteCodec.encode(it) }
    val sharedLast4 = stringResource(R.string.account_shared_last4)

    // A result belongs to the screen that produced it; clear it when the route changes. Coming back
    // from the lock keeps it, so a form saved just before locking closes instead of saving twice.
    val routeKey = RouteCodec.encode(listOf(current))
    var resultRoute by rememberSaveable { mutableStateOf(routeKey) }
    LaunchedEffect(routeKey) {
        if (resultRoute != routeKey) {
            resultRoute = routeKey
            saving = false
            ledgerVm.clearResult()
            appVm.forms.clear()
            if (current.dest != Dest.RULES) ledgerVm.automation.cancelEdit()
        }
    }

    LaunchedEffect(result) {
        when (val r = result) {
            ActionResult.Saved, ActionResult.SavedSharedLast4 -> {
                saving = false
                ledgerVm.clearResult()
                if (current.isPayrollForm()) appVm.completePayroll()
                if (current.dest in POP_ON_SAVE) nav.pop()
                if (r == ActionResult.SavedSharedLast4) showMessage(sharedLast4, null)
            }
            is ActionResult.Failed -> {
                saving = false
                if (current.dest !in POP_ON_SAVE) showMessage(resources.errorText(r.code), null)
            }
            is ActionResult.Bulk -> {
                ledgerVm.clearResult()
                showMessage(
                    resources.getString(r.text, r.changed, r.total),
                    r.undo?.takeIf { it.confirmed.isNotEmpty() }
                )
            }
            is ActionResult.Decided -> {
                ledgerVm.clearResult()
                if (r.leaves && current.dest == Dest.DETAIL) nav.pop()
                showMessage(resources.getString(r.message), r.undo)
            }
            is ActionResult.Message -> {
                ledgerVm.clearResult()
                showMessage(resources.getString(r.text), null)
            }
            null -> Unit
        }
    }

    val state = app
    if (state != null) ListenerRecovery(state, resumeCount)
    when {
        state == null -> LoadingContent()
        accountViews == null -> LoadingContent()
        !state.settings.onboardingDone || accountViews.orEmpty().none { it.account.owned && !it.account.archived } ->
            KeepInMemory("onboarding", appVm.forms) {
                OnboardingScreen(
                    accounts = accountViews?.map { it.account },
                    sources = state.sources.enrolled,
                    notificationAccess = state.platform.notificationAccess,
                    errorCode = (result as? ActionResult.Failed)?.code,
                    onSave = {
                        ledgerVm.clearResult()
                        ledgerVm.saveAccount(null, it)
                    },
                    onContinue = appVm::completeOnboarding,
                    onOpenNotificationSettings = { PlatformCapture.openNotificationAccess(context) }
                )
            }
        else -> {
            PayrollPermission(state.settings.reminderPermissionAsked, appVm::onReminderPermissionAnswered)
            BackHandler(enabled = stack.size > 1 || current.dest != Dest.HOME) {
                leave { if (stack.size > 1) nav.pop() else nav.reset(Dest.HOME) }
            }
            Scaffold(
                topBar = {
                    AppTopBar(
                        title = stringResource(if (current.dest == Dest.HOME) R.string.app_name else titleFor(current)),
                        branded = current.dest == Dest.HOME,
                        onBack = if (stack.size > 1) ({ leave(nav::pop) }) else null
                    )
                },
                bottomBar = {
                    NavigationBar {
                        tabs.forEach { tab ->
                            NavigationBarItem(
                                selected = stack.first().dest == tab.dest,
                                onClick = { leave { nav.reset(tab.dest) } },
                                icon = { TabIcon(tab, pending?.actionable ?: 0) },
                                label = { Text(stringResource(tab.dest.title)) }
                            )
                        }
                    }
                },
                floatingActionButton = {
                    if (current.dest == Dest.MOVEMENTS || current.dest == Dest.HOME) {
                        FloatingActionButton(onClick = { nav.push(Route(Dest.FORM)) }) {
                            Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.cd_add_movement))
                        }
                    }
                },
                snackbarHost = { SnackbarHost(snackbar) }
            ) { padding ->
                val screen: @Composable () -> Unit = {
                    Destination(
                        route = current,
                        app = state,
                        appVm = appVm,
                        ledgerVm = ledgerVm,
                        nav = nav,
                        saving = saving,
                        errorCode = (result as? ActionResult.Failed)?.code,
                        onSubmit = {
                            saving = true
                            ledgerVm.clearResult()
                        },
                        refresh = refresh
                    )
                }
                Box(Modifier.padding(padding).consumeWindowInsets(padding).imePadding()) {
                    CompositionLocalProvider(LocalUnsavedChanges provides unsaved) {
                        if (current.dest in FORMS) KeepInMemory(routeKey, appVm.forms, screen) else screen()
                    }
                }
                leaving?.let { action ->
                    DiscardChangesDialog(onKeep = { leaving = null }) {
                        leaving = null
                        action()
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIcon(tab: Tab, pendingCount: Int) {
    if (tab.dest == Dest.PENDING && pendingCount > 0) {
        BadgedBox(badge = { Badge { Text(pendingCount.toString()) } }) { Icon(tab.icon, contentDescription = null) }
    } else {
        Icon(tab.icon, contentDescription = null)
    }
}

private fun titleFor(route: Route): Int = when {
    route.dest == Dest.FORM && route.arg != null && !route.arg.startsWith(RAW_PREFIX) ->
        if (route.flag) R.string.edit_and_confirm else R.string.edit_movement
    else -> route.dest.title
}

/** Stack operations; tabs reset the stack (docs/11 section 10). */
class Navigator(private val stack: List<Route>, private val set: (List<Route>) -> Unit) {
    fun push(route: Route) = set(stack + route)

    fun pop() = set(if (stack.size > 1) stack.dropLast(1) else stack)

    fun reset(dest: Dest, arg: String? = null) = set(listOf(Route(dest, arg)))
}

const val RAW_PREFIX = "raw:"

private val POP_ON_SAVE = setOf(Dest.FORM, Dest.ACCOUNT_FORM)
private val FORMS = setOf(Dest.FORM, Dest.ACCOUNT_FORM, Dest.PREFERENCES, Dest.RULES)
