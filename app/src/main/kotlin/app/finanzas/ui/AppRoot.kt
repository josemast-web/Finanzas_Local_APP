package app.finanzas.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import app.finanzas.ui.ledger.ActionResult
import app.finanzas.ui.ledger.LedgerViewModel
import app.finanzas.ui.onboarding.OnboardingScreen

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
    val stack = RouteCodec.decode(stackText)
    val current = stack.last()
    val nav = Navigator(stack) { stackText = RouteCodec.encode(it) }
    val sharedLast4 = stringResource(R.string.account_shared_last4)

    // A result belongs to the screen that produced it; clear it when the route changes.
    LaunchedEffect(current) { ledgerVm.clearResult() }

    LaunchedEffect(result) {
        when (val r = result) {
            ActionResult.Saved, ActionResult.SavedSharedLast4 -> {
                saving = false
                ledgerVm.clearResult()
                if (current.isPayrollForm()) appVm.completePayroll()
                if (current.dest in POP_ON_SAVE) nav.pop()
                if (r == ActionResult.SavedSharedLast4) snackbar.showSnackbar(sharedLast4)
            }
            is ActionResult.Failed -> {
                saving = false
                if (current.dest !in
                    POP_ON_SAVE
                ) {
                    snackbar.showSnackbar(resources.getString(R.string.error_save, r.code))
                }
            }
            is ActionResult.Bulk -> {
                ledgerVm.clearResult()
                snackbar.showSnackbar(
                    resources.getString(
                        if (r.confirm) R.string.bulk_confirm_result else R.string.bulk_result,
                        r.changed,
                        r.total
                    )
                )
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
            OnboardingScreen(
                accounts = accountViews?.map { it.account },
                sources = state.sources.enrolled,
                notificationAccess = state.platform.notificationAccess,
                errorCode = (result as? ActionResult.Failed)?.code,
                onSave = { ledgerVm.saveAccount(null, it) },
                onContinue = appVm::completeOnboarding,
                onOpenNotificationSettings = { PlatformCapture.openNotificationAccess(context) }
            )
        else -> {
            PayrollPermission(state.settings.reminderPermissionAsked, appVm::onReminderPermissionAnswered)
            BackHandler(enabled = stack.size > 1 || current.dest != Dest.HOME) {
                if (stack.size > 1) nav.pop() else nav.reset(Dest.HOME)
            }
            Scaffold(
                topBar = {
                    AppTopBar(
                        title = stringResource(titleFor(current)),
                        onBack = if (stack.size > 1) nav::pop else null
                    )
                },
                bottomBar = {
                    NavigationBar {
                        tabs.forEach { tab ->
                            NavigationBarItem(
                                selected = stack.first().dest == tab.dest,
                                onClick = { nav.reset(tab.dest) },
                                icon = { TabIcon(tab, pending?.count ?: 0) },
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
                Box(Modifier.padding(padding)) {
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

private val POP_ON_SAVE = setOf(Dest.FORM, Dest.ACCOUNT_FORM, Dest.DETAIL)
