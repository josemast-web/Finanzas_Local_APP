package app.finanzas.ui.components

import android.app.NotificationManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.finanzas.R
import app.finanzas.capture.PlatformCapture
import app.finanzas.domain.BillDate
import app.finanzas.domain.BillState
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.ServiceBill
import app.finanzas.reminder.PayrollReminders
import app.finanzas.ui.theme.LocalSemanticColors
import app.finanzas.ui.theme.LocalSpacing
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.delay

fun ServiceBill.label(): Int = when (this) {
    ServiceBill.WATER -> R.string.bill_water
    ServiceBill.WIFI -> R.string.bill_wifi
    ServiceBill.ELECTRICITY -> R.string.bill_power
}

fun ServiceBill.icon(): Int = when (this) {
    ServiceBill.WATER -> R.drawable.ic_bill_water
    ServiceBill.WIFI -> R.drawable.ic_bill_wifi
    ServiceBill.ELECTRICITY -> R.drawable.ic_bill_power
}

@Composable
fun bogotaToday(): LocalDate {
    var today by remember { mutableStateOf(LocalDate.now(LedgerTime.ZONE)) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now(LedgerTime.ZONE)
        onPauseOrDispose { }
    }
    LaunchedEffect(today) {
        val midnight = today.plusDays(1).atStartOfDay()
        delay(Duration.between(LedgerTime.nowLocal(), midnight).toMillis().coerceAtLeast(0L) + 1)
        today = LocalDate.now(LedgerTime.ZONE)
    }
    return today
}

@Composable
fun BillPayments(states: Map<ServiceBill, BillState>, onDone: (BillDate) -> Unit) {
    val today = bogotaToday()
    val context = LocalContext.current
    val spacing = LocalSpacing.current
    var blocked by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = manager.getNotificationChannel(PayrollReminders.BILL_CHANNEL_ID)
        blocked = !manager.areNotificationsEnabled() || channel?.importance == NotificationManager.IMPORTANCE_NONE
        onPauseOrDispose { }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = spacing.l, vertical = spacing.m)) {
            Text(stringResource(R.string.bill_schedule), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.bill_schedule_caption),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (blocked) {
                WarningBanner(
                    stringResource(R.string.bill_disabled),
                    Modifier.padding(top = spacing.s),
                    stringResource(R.string.bill_settings)
                ) { PlatformCapture.openAppDetails(context) }
            }
            ServiceBill.entries.map { it.upcoming(today, states.getValue(it)) }.sortedBy { it.date }
                .forEachIndexed { index, bill ->
                    if (index > 0) HorizontalDivider()
                    BillRow(bill, states.getValue(bill.service), today, onDone)
                }
        }
    }
}

@Composable
fun BillRow(bill: BillDate, state: BillState, today: LocalDate, onDone: (BillDate) -> Unit) {
    val spacing = LocalSpacing.current
    val name = stringResource(bill.service.label())
    val rule = state.timing ?: bill.service.defaultTime
    val amount = rule.expectedMinor?.let { " · " + app.finanzas.domain.Money.format(it) }.orEmpty()
    val whenText = if (rule.enabled) rule.time.toString() else stringResource(R.string.alarm_off)
    val date = LedgerTime.displayDate(bill.date) + " · " + whenText + amount
    val actionable = bill.month == YearMonth.from(today) && bill == bill.service.upcoming(today, state)
    val due = actionable && bill.inWindow(today)
    var confirming by remember(bill) { mutableStateOf(false) }
    val caption = when {
        state.done == bill.month -> stringResource(R.string.bill_paid, date)
        today == bill.date -> stringResource(R.string.bill_today, date)
        due -> stringResource(R.string.bill_late, date)
        else -> date
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = spacing.minRowHeight).padding(vertical = spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(spacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(bill.service.icon()), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleSmall)
            Text(
                caption,
                style = MaterialTheme.typography.bodySmall,
                color = if (due) LocalSemanticColors.current.pending else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (actionable) {
            TextButton(onClick = { confirming = true }) { Text(stringResource(R.string.bill_done)) }
        }
    }
    if (confirming && actionable) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.bill_confirm_title)) },
            text = { Text(stringResource(R.string.bill_confirm_detail, name, date)) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    onDone(bill)
                }) { Text(stringResource(R.string.bill_done)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}
