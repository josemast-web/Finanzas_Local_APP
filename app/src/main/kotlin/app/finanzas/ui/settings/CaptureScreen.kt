package app.finanzas.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.finanzas.R
import app.finanzas.capture.PlatformCapture
import app.finanzas.capture.RouteState
import app.finanzas.capture.RouteStates
import app.finanzas.ui.AppUiState
import app.finanzas.ui.SmsHistoryUiState
import app.finanzas.ui.components.WarningBanner
import app.finanzas.ui.theme.LocalSemanticColors
import app.finanzas.ui.theme.LocalSpacing
import app.finanzas.util.BogotaTime

/** F02: each route shows its actual state; "observed" requires a real enrolled capture. */
@Composable
fun CaptureScreen(
    state: AppUiState,
    history: SmsHistoryUiState,
    onRefresh: () -> Unit,
    onPreviewImport: () -> Unit,
    onConfirmImport: () -> Unit,
    onCancelImport: () -> Unit,
    onSelectMonths: (Int) -> Unit,
    onShowUnrecognized: () -> Unit,
    onHideUnrecognized: () -> Unit,
    onFillMerchants: () -> Unit
) {
    val context = LocalContext.current
    val spacing = LocalSpacing.current
    val smsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { onRefresh() }
    val smsState = RouteStates.sms(state.platform.smsReceiveGranted, state.diagnostics.sms.lastEnrolledCaptureMs)
    val notificationState = RouteStates.notification(
        accessEnabled = state.platform.notificationAccess,
        listenerConnected = state.diagnostics.listenerConnected,
        lastEnrolledCaptureMs = state.diagnostics.notification.lastEnrolledCaptureMs
    )
    run {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(spacing.screenPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.l)
        ) {
            if (!RouteStates.isActive(smsState) && !RouteStates.isActive(notificationState)) {
                WarningBanner(stringResource(R.string.capture_none_active))
            }
            RouteCard(
                title = stringResource(R.string.capture_sms_title),
                explanation = stringResource(R.string.capture_sms_explain),
                state = smsState,
                lastCaptureMs = state.diagnostics.sms.lastEnrolledCaptureMs
            ) {
                if (!state.platform.smsReceiveGranted || !state.platform.smsReadGranted) {
                    Button(
                        onClick = {
                            smsLauncher.launch(arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = spacing.xxxl)
                    ) { Text(stringResource(R.string.capture_sms_request)) }
                }
                TextButton(onClick = { PlatformCapture.openAppDetails(context) }) {
                    Text(stringResource(R.string.capture_open_app_settings))
                }
                Text(
                    stringResource(
                        if (state.platform.smsReadGranted) {
                            R.string.capture_history_read_ready
                        } else {
                            R.string.capture_history_read_missing
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(stringResource(R.string.capture_history_period), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                    HISTORY_MONTH_OPTIONS.forEach { (months, label) ->
                        FilterChip(
                            selected = history.months == months,
                            onClick = { onSelectMonths(months) },
                            enabled = !history.busy,
                            label = { Text(stringResource(label)) }
                        )
                    }
                }
                Button(
                    onClick = onPreviewImport,
                    enabled = state.platform.smsReadGranted && !history.busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = spacing.xxxl)
                ) { Text(stringResource(R.string.capture_history_preview)) }
                TextButton(onClick = onFillMerchants, enabled = state.platform.smsReadGranted && !history.busy) {
                    Text(stringResource(R.string.fill_merchants))
                }
                history.merchantsFilled?.let { Text(stringResource(R.string.merchants_filled, it)) }
                history.result?.let { result ->
                    Text(
                        stringResource(
                            R.string.capture_history_result,
                            result.processed,
                            result.pending,
                            result.duplicates,
                            result.metadataOnly,
                            result.discarded,
                            result.confirmed
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                history.errorCode?.let { Text(historyErrorText(it)) }
                UnrecognizedSection(history, onShowUnrecognized, onHideUnrecognized)
            }
            RouteCard(
                title = stringResource(R.string.capture_notification_title),
                explanation = stringResource(R.string.capture_notification_explain),
                state = notificationState,
                lastCaptureMs = state.diagnostics.notification.lastEnrolledCaptureMs
            ) {
                if (notificationState == RouteState.ACTIVE_DISCONNECTED) {
                    Text(
                        stringResource(
                            R.string.capture_notification_disconnected_since,
                            state.diagnostics.listenerLastDisconnectedMs
                                ?.takeIf { it > (state.diagnostics.listenerLastConnectedMs ?: 0L) }
                                ?.let(BogotaTime::format) ?: stringResource(R.string.value_unknown)
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Button(
                        onClick = {
                            PlatformCapture.requestRebind(context)
                            PlatformCapture.refreshListenerComponent(context)
                            onRefresh()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = spacing.xxxl)
                    ) { Text(stringResource(R.string.capture_notification_rebind)) }
                }
                TextButton(onClick = { PlatformCapture.openNotificationAccess(context) }) {
                    Text(stringResource(R.string.capture_notification_open))
                }
            }
            Text(
                stringResource(R.string.capture_restricted_explain),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = { PlatformCapture.openAutostart(context) }) {
                Text(stringResource(R.string.capture_autostart_open))
            }
            TextButton(onClick = { PlatformCapture.openBatterySettings(context) }) {
                Text(stringResource(R.string.capture_battery_open))
            }
            Text(
                stringResource(
                    if (state.platform.batteryOptimizationExempt) {
                        R.string.capture_battery_exempt
                    } else {
                        R.string.capture_battery_optimized
                    }
                ),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                stringResource(R.string.capture_power_explain),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    history.preview?.let { preview ->
        AlertDialog(
            onDismissRequest = onCancelImport,
            title = { Text(stringResource(R.string.capture_history_preview)) },
            text = {
                Text(
                    stringResource(
                        R.string.capture_history_confirm_body,
                        preview.count,
                        preview.oldestMs?.let(BogotaTime::format) ?: stringResource(R.string.value_never),
                        preview.newestMs?.let(BogotaTime::format) ?: stringResource(R.string.value_never),
                        preview.cutoffMs.takeIf { it > 0 }?.let(BogotaTime::format)
                            ?: stringResource(R.string.capture_history_no_cutoff)
                    )
                )
            },
            confirmButton = {
                Button(onClick = onConfirmImport, enabled = preview.count > 0 && !history.busy) {
                    Text(stringResource(R.string.capture_history_import))
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelImport) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun RouteCard(
    title: String,
    explanation: String,
    state: RouteState,
    lastCaptureMs: Long?,
    actions: @Composable ColumnScope.() -> Unit
) {
    val spacing = LocalSpacing.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(spacing.l),
            verticalArrangement = Arrangement.spacedBy(spacing.s)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            RouteStateLine(state, lastCaptureMs)
            Text(
                explanation,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            actions()
        }
    }
}

/** State text always pairs an icon with its color (docs/11 section 15). */
@Composable
private fun RouteStateLine(state: RouteState, lastCaptureMs: Long?) {
    val semantic = LocalSemanticColors.current
    val (icon: ImageVector, tint, text) = when (state) {
        RouteState.NO_PERMISSION ->
            Triple(Icons.Outlined.Warning, semantic.pending, stringResource(R.string.state_no_permission))
        RouteState.ACTIVE_DISCONNECTED ->
            Triple(Icons.Outlined.Warning, semantic.pending, stringResource(R.string.state_disconnected))
        RouteState.ACTIVE_UNTESTED ->
            Triple(
                Icons.Outlined.Info,
                MaterialTheme.colorScheme.onSurfaceVariant,
                stringResource(R.string.state_untested)
            )
        RouteState.ACTIVE_OBSERVED -> Triple(
            Icons.Outlined.CheckCircle,
            semantic.success,
            stringResource(R.string.state_observed, lastCaptureMs?.let(BogotaTime::format).orEmpty())
        )
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(LocalSpacing.current.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint)
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

private val HISTORY_MONTH_OPTIONS = listOf(
    1 to R.string.capture_history_m1,
    3 to R.string.capture_history_m3,
    6 to R.string.capture_history_m6
)

/** On-demand list of masked bank SMS that matched no template; held in memory only. */
@Composable
private fun UnrecognizedSection(history: SmsHistoryUiState, onShow: () -> Unit, onHide: () -> Unit) {
    val items = history.unrecognized
    if (items == null) {
        TextButton(onClick = onShow, enabled = !history.busy) {
            Text(stringResource(R.string.capture_unrecognized_show))
        }
        return
    }
    Text(stringResource(R.string.capture_unrecognized_note), style = MaterialTheme.typography.bodySmall)
    if (items.isEmpty()) Text(stringResource(R.string.capture_unrecognized_empty))
    items.forEach { item ->
        Text(BogotaTime.format(item.receivedMs), style = MaterialTheme.typography.labelSmall)
        Text(item.maskedText, style = MaterialTheme.typography.bodySmall)
        FixtureExportButton(item.maskedText)
    }
    TextButton(onClick = onHide) { Text(stringResource(R.string.capture_unrecognized_hide)) }
}
