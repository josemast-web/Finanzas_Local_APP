package app.finanzas

import android.content.Context
import app.finanzas.backup.BackupService
import app.finanzas.capture.CaptureRecorder
import app.finanzas.capture.FingerprintKeys
import app.finanzas.capture.IngestionPipeline
import app.finanzas.capture.InstalledBankApps
import app.finanzas.capture.PendingReclassifier
import app.finanzas.capture.SmsHistoryImporter
import app.finanzas.data.AccountRepository
import app.finanzas.data.CategoryRepository
import app.finanzas.data.DiagnosticsRepository
import app.finanzas.data.LedgerRepository
import app.finanzas.data.NuPositionRepository
import app.finanzas.data.SettingsRepository
import app.finanzas.data.SourceRepository
import app.finanzas.data.UndoRepository
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.diagnosticsStore
import app.finanzas.data.settingsStore
import app.finanzas.data.sourcesStore
import app.finanzas.reminder.PayrollReminders
import app.finanzas.reminder.SpendingAlerts
import app.finanzas.security.AppLock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

/** Manual dependency container (docs/15 R1): small graph, no code generation needed. */
class AppContainer(context: Context) {
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val database: FinanzasDatabase = FinanzasDatabase.build(context)
    val settings = SettingsRepository(context.settingsStore)
    val payroll = PayrollReminders(context, settings)
    val spending = SpendingAlerts(context, database, settings)
    val sources = SourceRepository(context.sourcesStore)
    val diagnostics = DiagnosticsRepository(context.diagnosticsStore, System.currentTimeMillis())
    private val restoreLock = Mutex()
    val planning = app.finanzas.data.PlanningRepository(database, restoreLock)
    internal val emailImport = app.finanzas.data.EmailImportRepository(database, restoreLock)
    val statements = app.finanzas.data.StatementRepository(database, restoreLock)
    val ledger = LedgerRepository(database, restoreLock)
    val undo = UndoRepository(database, restoreLock)
    val accounts = AccountRepository(database, restoreLock)
    val nu = NuPositionRepository(database, restoreLock)
    val categories = CategoryRepository(database, restoreLock)
    val automation = app.finanzas.data.AutomationRepository(database, restoreLock)
    val classifications = app.finanzas.data.ClassificationRepository(database, restoreLock)
    private val pipeline = IngestionPipeline(database, FingerprintKeys(database.keyEpochs()), restoreLock)
    val backup = BackupService(database, restoreLock, BuildConfig.VERSION_NAME)
    val captureRecorder = CaptureRecorder(sources, diagnostics, pipeline)
    val smsHistory = SmsHistoryImporter(
        context,
        sources,
        captureRecorder,
        diagnostics,
        PendingReclassifier(database, restoreLock),
        planning::detect
    )
    val appLock = AppLock()

    init {
        spending.start(appScope)
        appScope.launch { planning.detect() }
        appScope.launch { payroll.sync() }
        appScope.launch {
            if (BuildConfig.APPLICATION_ID == "app.finanzas" && !settings.settings.first().onboardingDone) {
                sources.enrollInstalledBankApps(InstalledBankApps.installed(context.packageManager))
            }
        }
    }
}
