package app.finanzas.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.finanzas.AppContainer
import app.finanzas.FinanzasApp
import app.finanzas.capture.CaptureRoute
import app.finanzas.capture.EnrolledSource
import app.finanzas.capture.PlatformState
import app.finanzas.capture.SmsHistoryImportResult
import app.finanzas.capture.SmsHistoryImporter
import app.finanzas.capture.SmsHistoryPreview
import app.finanzas.capture.SmsHistoryResult
import app.finanzas.capture.SmsSenderCandidate
import app.finanzas.capture.UnrecognizedSms
import app.finanzas.data.AppSettings
import app.finanzas.data.Diagnostics
import app.finanzas.data.EnrollResult
import app.finanzas.data.SourcesState
import app.finanzas.domain.BillDate
import app.finanzas.domain.UserOptions
import app.finanzas.parser.AmountFormat
import app.finanzas.parser.ParserInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AppUiState(
    val settings: AppSettings,
    val sources: SourcesState,
    val diagnostics: Diagnostics,
    val platform: PlatformState,
    val parserVersion: String
)

data class SmsHistoryUiState(
    val busy: Boolean = false,
    val candidates: List<SmsSenderCandidate> = emptyList(),
    val preview: SmsHistoryPreview? = null,
    val result: SmsHistoryImportResult? = null,
    val errorCode: String? = null,
    val merchantsFilled: Int? = null,
    val months: Int = SmsHistoryImporter.HISTORY_MAX_MONTHS,
    val unrecognized: List<UnrecognizedSms>? = null
)

// Screen intents share lifecycle and action state.
@Suppress("TooManyFunctions")
class AppViewModel(private val container: AppContainer) : ViewModel() {
    /** Unsaved forms survive the lock screen here, never on disk. */
    val forms = FormMemory()

    private val platform = MutableStateFlow<PlatformState?>(null)
    private val _enrollResult = MutableStateFlow<EnrollResult?>(null)
    val enrollResult: StateFlow<EnrollResult?> = _enrollResult.asStateFlow()
    private val _history = MutableStateFlow(SmsHistoryUiState())
    val history: StateFlow<SmsHistoryUiState> = _history.asStateFlow()
    private val _billSaveFailed = MutableStateFlow(false)
    val billSaveFailed = _billSaveFailed.asStateFlow()
    val spending = container.spending.snapshot

    suspend fun saveOptions(options: UserOptions): Boolean {
        if (!container.settings.saveOptions(options)) return false
        setHistoryMonths(options.historyMonths)
        container.payroll.sync()
        container.spending.sync()
        return true
    }

    /** Null while loading; screens show a progress indicator, never fake zeros. */
    val uiState: StateFlow<AppUiState?> = combine(
        container.settings.settings,
        container.sources.state,
        container.diagnostics.state,
        platform.filterNotNull()
    ) { settings, sources, diagnostics, platformState ->
        AppUiState(settings, sources, diagnostics, platformState, ParserInfo.VERSION)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    init {
        container.appScope.launch {
            setHistoryMonths(container.settings.settings.first().options.historyMonths)
            if (!container.settings.defaultRulesSeeded()) {
                container.automation.seedDefaultRules()
                // Once: older imports lack the merchant that the starter rules match on.
                container.smsHistory.fillMerchants()
                container.settings.markDefaultRulesSeeded()
            }
            container.automation.categorizeUncategorized()
        }
    }

    fun refreshPlatform(state: PlatformState) {
        platform.value = state
        container.appScope.launch {
            container.payroll.sync()
            container.spending.sync()
        }
        viewModelScope.launch {
            if (state.smsReceiveGranted) container.settings.markSmsGranted()
            if (state.notificationAccess) container.settings.markNotificationEnabled()
        }
        if (state.smsReadGranted) catchUpSms()
    }

    /** Silent inbox catch-up on resume, throttled; runs in the app scope so it survives navigation. */
    private fun catchUpSms() {
        val now = System.currentTimeMillis()
        if (_history.value.busy || now - lastCatchUpMs < CATCH_UP_INTERVAL_MS) return
        lastCatchUpMs = now
        container.appScope.launch {
            container.smsHistory.catchUp(now)
            container.automation.categorizeUncategorized()
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            if (container.database.accounts().countActiveOwned() > 0) container.settings.completeOnboarding()
        }
    }

    /** Uses the app scope: saving the form or leaving Resumen must not cancel it. */
    fun completePayroll() {
        container.appScope.launch { container.payroll.complete() }
    }

    fun completeBill(bill: BillDate) {
        container.appScope.launch { _billSaveFailed.value = !container.payroll.completeBill(bill) }
    }

    fun clearBillError() {
        _billSaveFailed.value = false
    }

    fun onReminderPermissionAnswered() {
        container.appScope.launch {
            container.settings.markReminderPermissionAsked()
            container.payroll.sync()
        }
    }

    fun enroll(route: CaptureRoute, key: String, label: String, bankId: String?, format: AmountFormat?) {
        viewModelScope.launch { _enrollResult.value = container.sources.enroll(route, key, label, bankId, format) }
    }

    fun clearEnrollResult() {
        _enrollResult.value = null
    }

    fun removeSource(source: EnrolledSource) {
        viewModelScope.launch { container.sources.remove(source) }
    }

    fun updateSource(source: EnrolledSource, label: String, bankId: String?, format: AmountFormat?) {
        viewModelScope.launch { _enrollResult.value = container.sources.update(source, label, bankId, format) }
    }

    fun setDiscovery(enabled: Boolean) {
        viewModelScope.launch { container.sources.setDiscovery(enabled) }
    }

    fun discoverSmsSenders() {
        if (_history.value.busy) return
        viewModelScope.launch {
            _history.value = _history.value.copy(busy = true, errorCode = null)
            _history.value = when (val result = container.smsHistory.discover()) {
                is SmsHistoryResult.Ok -> _history.value.copy(busy = false, candidates = result.value)
                is SmsHistoryResult.Failed -> _history.value.copy(busy = false, errorCode = result.code)
            }
        }
    }

    fun prepareSmsImport() {
        if (_history.value.busy) return
        viewModelScope.launch {
            _history.value = _history.value.copy(busy = true, preview = null, result = null, errorCode = null)
            _history.value = when (val result = container.smsHistory.preview(_history.value.months)) {
                is SmsHistoryResult.Ok -> _history.value.copy(busy = false, preview = result.value)
                is SmsHistoryResult.Failed -> _history.value.copy(busy = false, errorCode = result.code)
            }
        }
    }

    fun setHistoryMonths(months: Int) {
        if (_history.value.busy) return
        _history.value = _history.value.copy(
            months = months.coerceIn(1, SmsHistoryImporter.HISTORY_MAX_MONTHS),
            preview = null
        )
    }

    fun showUnrecognizedSms() {
        if (_history.value.busy) return
        viewModelScope.launch {
            _history.value = _history.value.copy(busy = true, errorCode = null, unrecognized = null)
            _history.value = when (val result = container.smsHistory.unrecognized(_history.value.months)) {
                is SmsHistoryResult.Ok -> _history.value.copy(busy = false, unrecognized = result.value)
                is SmsHistoryResult.Failed -> _history.value.copy(busy = false, errorCode = result.code)
            }
        }
    }

    fun fillMerchants() {
        if (_history.value.busy) return
        viewModelScope.launch {
            _history.value = _history.value.copy(busy = true, errorCode = null, merchantsFilled = null)
            val outcome = container.smsHistory.fillMerchants()
            container.automation.categorizeUncategorized()
            when (val result = outcome) {
                is SmsHistoryResult.Ok ->
                    _history.value =
                        _history.value.copy(busy = false, merchantsFilled = result.value)
                is SmsHistoryResult.Failed ->
                    _history.value =
                        _history.value.copy(busy = false, errorCode = result.code)
            }
        }
    }

    fun hideUnrecognizedSms() {
        _history.value = _history.value.copy(unrecognized = null)
    }

    /** Runs in the app scope: leaving the screen does not cut the import short. */
    fun importSmsHistory() {
        val preview = _history.value.preview ?: return
        if (_history.value.busy) return
        container.appScope.launch {
            _history.value = _history.value.copy(busy = true, errorCode = null)
            val outcome = container.smsHistory.import(preview)
            container.automation.categorizeUncategorized()
            _history.value = when (val result = outcome) {
                is SmsHistoryResult.Ok -> _history.value.copy(busy = false, preview = null, result = result.value)
                is SmsHistoryResult.Failed -> _history.value.copy(busy = false, preview = null, errorCode = result.code)
            }
        }
    }

    fun cancelSmsImport() {
        _history.value = _history.value.copy(preview = null)
    }

    private var lastCatchUpMs = 0L

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L
        private const val CATCH_UP_INTERVAL_MS = 15L * 60 * 1000

        val Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as FinanzasApp
                AppViewModel(app.container)
            }
        }
    }
}
