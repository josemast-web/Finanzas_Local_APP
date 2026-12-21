package app.finanzas.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import app.finanzas.capture.CaptureRoute
import app.finanzas.capture.PlatformCapture
import app.finanzas.capture.RouteStates
import kotlinx.coroutines.delay

/** Notification access and an enrolled app exist, but this process has no bound listener. */
fun AppUiState.notificationStalled(): Boolean = RouteStates.notificationStalled(
    accessEnabled = platform.notificationAccess,
    listenerConnected = diagnostics.listenerConnected,
    hasEnrolledSource = sources.enrolled.any { it.route == CaptureRoute.NOTIFICATION }
)

/**
 * Tries to reconnect a stalled listener once per [resumeCount] (docs/13 FS-25). A connection
 * cancels the remaining steps. It never grants access and cannot override an OEM autostart block.
 */
@Composable
fun ListenerRecovery(app: AppUiState, resumeCount: Int) {
    val context = LocalContext.current
    val stalled = app.notificationStalled()
    LaunchedEffect(stalled, resumeCount) {
        if (!stalled) return@LaunchedEffect
        delay(STEP_MS)
        PlatformCapture.requestRebind(context)
        delay(STEP_MS)
        PlatformCapture.refreshListenerComponent(context)
    }
}

private const val STEP_MS = 3_000L
