package app.finanzas.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import app.finanzas.R
import app.finanzas.domain.BackupReminder
import app.finanzas.ui.AppUiState
import app.finanzas.ui.components.WarningBanner
import app.finanzas.ui.notificationStalled
import app.finanzas.util.BogotaTime
import kotlinx.coroutines.delay

/** Stopped notification capture (FS-25) and overdue backup (FS-29), each with a direct action. */
@Composable
fun HomeAlerts(app: AppUiState, onSetupCapture: () -> Unit, onBackup: () -> Unit) {
    val diagnostics = app.diagnostics
    // Leave time for the normal bind and for ListenerRecovery before warning.
    var bindGraceOver by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LISTENER_BIND_GRACE_MS)
        bindGraceOver = true
    }
    if (app.notificationStalled() && bindGraceOver) {
        WarningBanner(
            text = stringResource(
                R.string.banner_capture_stopped,
                diagnostics.listenerLastConnectedMs?.let(BogotaTime::format) ?: stringResource(R.string.value_unknown)
            ),
            actionLabel = stringResource(R.string.banner_capture_action),
            onAction = onSetupCapture
        )
    }
    val lastBackupMs = diagnostics.lastBackupMs
    val reminder = remember(lastBackupMs) { BackupReminder.of(lastBackupMs, System.currentTimeMillis()) }
    if (reminder != BackupReminder.NONE) {
        WarningBanner(
            text = if (lastBackupMs == null) {
                stringResource(R.string.banner_backup_never)
            } else {
                stringResource(R.string.banner_backup_stale, BogotaTime.format(lastBackupMs))
            },
            actionLabel = stringResource(R.string.banner_backup_action),
            onAction = onBackup
        )
    }
}

private const val LISTENER_BIND_GRACE_MS = 10_000L
