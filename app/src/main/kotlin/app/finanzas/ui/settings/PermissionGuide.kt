package app.finanzas.ui.settings

import android.Manifest
import android.app.NotificationManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.finanzas.R
import app.finanzas.capture.PlatformCapture
import app.finanzas.reminder.PayrollReminders
import app.finanzas.ui.AppUiState
import app.finanzas.ui.theme.LocalSemanticColors
import app.finanzas.ui.theme.LocalSpacing

private fun NotificationManager.remindersAllowed(): Boolean = areNotificationsEnabled() &&
    listOf(
        PayrollReminders.CHANNEL_ID,
        PayrollReminders.BILL_CHANNEL_ID,
        app.finanzas.reminder.SpendingAlerts.CHANNEL
    ).none {
        getNotificationChannel(it)?.importance == NotificationManager.IMPORTANCE_NONE
    }

@Composable
fun PermissionGuide(app: AppUiState, refresh: () -> Unit, onCapture: () -> Unit, onSources: () -> Unit) {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(NotificationManager::class.java) }
    var reminders by remember { mutableStateOf(manager.remindersAllowed()) }
    LifecycleResumeEffect(manager) {
        reminders = manager.remindersAllowed()
        onPauseOrDispose { }
    }
    val state = app.platform
    val grants = listOf(state.smsReceiveGranted, state.smsReadGranted, reminders, state.notificationAccess)
    val enabled = grants.count { it }
    val spacing = LocalSpacing.current
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(spacing.screenPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.m)
    ) {
        Text(
            stringResource(R.string.permissions_count, enabled, grants.size),
            style = MaterialTheme.typography.titleLarge
        )
        LinearProgressIndicator(progress = { enabled.toFloat() / grants.size }, modifier = Modifier.fillMaxWidth())
        Text(stringResource(R.string.permissions_intro), style = MaterialTheme.typography.bodyMedium)
        SmsSteps(app, refresh)
        ReminderStep(reminders) {
            reminders = manager.remindersAllowed()
            refresh()
        }
        AccessStep(R.string.perm_listener, R.string.perm_listener_body, state.notificationAccess) {
            TextButton(onClick = { PlatformCapture.openNotificationAccess(context) }) {
                Text(stringResource(R.string.capture_notification_open))
            }
            if (!state.notificationAccess) {
                Text(stringResource(R.string.capture_restricted_explain), style = MaterialTheme.typography.bodySmall)
            }
        }
        BackgroundSteps(app)
        Text(stringResource(R.string.perm_system), style = MaterialTheme.typography.bodySmall)
        FlowRow {
            TextButton(onClick = onSources) { Text(stringResource(R.string.settings_sources)) }
            TextButton(onClick = onCapture) { Text(stringResource(R.string.settings_capture)) }
            TextButton(onClick = { PlatformCapture.openAppDetails(context) }) {
                Text(stringResource(R.string.capture_open_app_settings))
            }
        }
    }
}

@Composable
private fun SmsSteps(app: AppUiState, refresh: () -> Unit) {
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    val state = app.platform
    AccessStep(R.string.perm_sms, R.string.perm_sms_body, state.smsReceiveGranted) {
        if (!state.smsReceiveGranted) {
            OutlinedButton(onClick = { request.launch(Manifest.permission.RECEIVE_SMS) }) {
                Text(stringResource(R.string.perm_request))
            }
        }
    }
    AccessStep(R.string.perm_history, R.string.perm_history_body, state.smsReadGranted) {
        if (!state.smsReadGranted) {
            OutlinedButton(onClick = { request.launch(Manifest.permission.READ_SMS) }) {
                Text(stringResource(R.string.perm_request))
            }
        }
    }
}

@Composable
private fun ReminderStep(allowed: Boolean, refresh: () -> Unit) {
    val context = LocalContext.current
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    AccessStep(R.string.perm_alerts, R.string.perm_alerts_body, allowed) {
        FlowRow {
            if (!allowed &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
            ) {
                OutlinedButton(onClick = { request.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                    Text(stringResource(R.string.perm_request))
                }
            }
            TextButton(onClick = { PlatformCapture.openReminderSettings(context) }) {
                Text(stringResource(R.string.bill_settings))
            }
        }
    }
}

@Composable
private fun BackgroundSteps(app: AppUiState) {
    val context = LocalContext.current
    Text(stringResource(R.string.perm_background), style = MaterialTheme.typography.titleMedium)
    AccessStep(R.string.perm_battery, R.string.perm_battery_body, app.platform.batteryOptimizationExempt) {
        TextButton(onClick = { PlatformCapture.openBatterySettings(context) }) {
            Text(stringResource(R.string.capture_battery_open))
        }
    }
    if (Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true)) {
        AccessStep(R.string.perm_autostart, R.string.perm_autostart_body, null) {
            TextButton(onClick = { PlatformCapture.openAutostart(context) }) {
                Text(stringResource(R.string.capture_autostart_open))
            }
        }
    }
}

@Composable
private fun AccessStep(title: Int, body: Int, allowed: Boolean?, action: @Composable ColumnScope.() -> Unit) {
    val spacing = LocalSpacing.current
    val color = if (allowed == true) LocalSemanticColors.current.income else LocalSemanticColors.current.transfer
    val status = when (allowed) {
        true -> R.string.perm_ready
        false -> R.string.perm_review
        null -> R.string.perm_manual
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(spacing.l), verticalArrangement = Arrangement.spacedBy(spacing.s)) {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.s)) {
                Icon(if (allowed == true) Icons.Outlined.CheckCircle else Icons.Outlined.Info, null, tint = color)
                Text(stringResource(status), style = MaterialTheme.typography.labelLarge, color = color)
            }
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(body), style = MaterialTheme.typography.bodyMedium)
            action()
        }
    }
}
