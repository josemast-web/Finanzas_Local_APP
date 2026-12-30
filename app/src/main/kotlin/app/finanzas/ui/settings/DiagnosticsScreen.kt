package app.finanzas.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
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
import app.finanzas.R
import app.finanzas.data.RouteDiagnostics
import app.finanzas.ui.AppUiState
import app.finanzas.ui.DeviceSecurity
import app.finanzas.ui.components.InfoRow
import app.finanzas.ui.components.SectionCard
import app.finanzas.ui.theme.LocalSpacing
import app.finanzas.util.BogotaTime

/** F12 (Phase 0 fields plus pipeline counters): approved fields only; "never"/"not tested" instead of empty values. */
@Composable
fun DiagnosticsScreen(state: AppUiState) {
    val d = state.diagnostics
    run {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(LocalSpacing.current.screenPadding),
            verticalArrangement = Arrangement.spacedBy(LocalSpacing.current.m)
        ) {
            SectionCard(stringResource(R.string.diag_section_permissions), gap = LocalSpacing.current.xs) {
                InfoRow(stringResource(R.string.diag_sms_permission), grantedText(state.platform.smsReceiveGranted))
                InfoRow(stringResource(R.string.diag_sms_read_permission), grantedText(state.platform.smsReadGranted))
                InfoRow(
                    stringResource(R.string.diag_notification_access),
                    grantedText(state.platform.notificationAccess)
                )
                InfoRow(
                    stringResource(R.string.diag_listener),
                    stringResource(if (d.listenerConnected) R.string.value_connected else R.string.value_disconnected)
                )
                InfoRow(stringResource(R.string.diag_listener_last_connected), timeOrNever(d.listenerLastConnectedMs))
                InfoRow(
                    stringResource(R.string.diag_listener_last_disconnected),
                    timeOrNever(d.listenerLastDisconnectedMs)
                )
            }
            SectionCard(stringResource(R.string.diag_section_sms), gap = LocalSpacing.current.xs) {
                RouteRows(d.sms, showContentAbsent = false)
            }
            SectionCard(stringResource(R.string.diag_section_notification), gap = LocalSpacing.current.xs) {
                RouteRows(d.notification, showContentAbsent = true)
            }
            SectionCard(stringResource(R.string.diag_section_pipeline), gap = LocalSpacing.current.xs) {
                val p = d.pipeline
                InfoRow(stringResource(R.string.diag_last_import), timeOrNever(p.lastImportMs))
                InfoRow(stringResource(R.string.diag_stored_confirmed), p.confirmed.toString())
                InfoRow(stringResource(R.string.diag_stored_pending), p.pending.toString())
                InfoRow(stringResource(R.string.diag_metadata_only), p.metadataOnly.toString())
                InfoRow(stringResource(R.string.diag_duplicates), p.duplicates.toString())
                InfoRow(stringResource(R.string.diag_otp), p.otpDiscarded.toString())
            }
            SectionCard(stringResource(R.string.diag_section_other), gap = LocalSpacing.current.xs) {
                val secure = DeviceSecurity.isDeviceSecure(LocalContext.current)
                InfoRow(
                    stringResource(R.string.diag_secure_lock),
                    stringResource(if (secure) R.string.diag_secure_yes else R.string.diag_secure_no)
                )
                InfoRow(stringResource(R.string.diag_parser_version), state.parserVersion)
                InfoRow(stringResource(R.string.diag_last_backup), timeOrNever(d.lastBackupMs))
                InfoRow(stringResource(R.string.diag_last_restore), timeOrNever(d.lastRestoreMs))
                CopySummary(state, secure)
            }
        }
    }
}

/** Copies approved codes and counts only (docs/12 F12 step 3). No bodies, amounts or identifiers. */
@Composable
private fun CopySummary(state: AppUiState, secure: Boolean) {
    val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
    var copied by remember { mutableStateOf(false) }
    val d = state.diagnostics
    val p = d.pipeline
    val text = listOf(
        "parser=${state.parserVersion}",
        "sms_receive_permission=${state.platform.smsReceiveGranted}",
        "sms_read_permission=${state.platform.smsReadGranted}",
        "notification_access=${state.platform.notificationAccess}",
        "listener_connected=${d.listenerConnected}",
        "sms_enrolled=${d.sms.enrolledCount} sms_unknown=${d.sms.unknownCount}",
        "ntf_enrolled=${d.notification.enrolledCount} ntf_unknown=${d.notification.unknownCount}",
        "ntf_no_content=${d.notification.contentAbsentCount}",
        "confirmed=${p.confirmed} pending=${p.pending} metadata_only=${p.metadataOnly}",
        "duplicates=${p.duplicates} otp_discarded=${p.otpDiscarded}",
        "secure_lock=$secure"
    ).joinToString("\n")
    TextButton(onClick = {
        clipboard?.setPrimaryClip(ClipData.newPlainText("diagnostics", text))
        copied = true
    }) { Text(stringResource(R.string.diag_copy)) }
    if (copied) Text(stringResource(R.string.diag_copied), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun RouteRows(route: RouteDiagnostics, showContentAbsent: Boolean) {
    InfoRow(stringResource(R.string.diag_enrolled_count), route.enrolledCount.toString())
    InfoRow(
        stringResource(R.string.diag_last_enrolled),
        route.lastEnrolledCaptureMs?.let(BogotaTime::format) ?: stringResource(R.string.value_not_tested)
    )
    InfoRow(stringResource(R.string.diag_unknown_count), route.unknownCount.toString())
    if (showContentAbsent) {
        InfoRow(stringResource(R.string.diag_content_absent), route.contentAbsentCount.toString())
    }
}

@Composable
private fun grantedText(granted: Boolean): String =
    stringResource(if (granted) R.string.value_granted else R.string.value_denied)

@Composable
private fun timeOrNever(ms: Long?): String = ms?.let(BogotaTime::format) ?: stringResource(R.string.value_never)
