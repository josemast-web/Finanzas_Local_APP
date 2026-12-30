package app.finanzas.reminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import app.finanzas.MainActivity
import app.finanzas.R
import app.finanzas.data.SettingsRepository
import app.finanzas.domain.BillDate
import app.finanzas.domain.PayrollReminder
import app.finanzas.domain.ServiceBill
import app.finanzas.security.AppLog
import app.finanzas.security.DiagnosticCode
import app.finanzas.util.BogotaTime
import java.time.LocalDateTime
import java.time.YearMonth
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Local monthly alarms (F19, F20). Each reminder has its own alarm and notification ID.
 * Scheduling and answering share a lock so a stale alarm cannot reopen an answered month.
 */
class PayrollReminders(private val context: Context, private val settings: SettingsRepository) {
    private val lock = Mutex()

    /** Shows a due reminder once and schedules the next one. Safe to call repeatedly. */
    suspend fun sync() = lock.withLock {
        val now = LocalDateTime.now(BogotaTime.ZONE)
        val state = settings.settings.first()
        val salary = state.options.salary
        val month = PayrollReminder.toNotify(now, state.payrollDoneMonth, state.payrollNotifiedMonth, salary)
        // Without permission the month stays unmarked, so a later grant can still notify.
        schedule(PayrollReminder.nextAlarm(now, salary), ACTION_REMIND, 0, salary.enabled)
        if (month != null && show(NOTIFICATION_ID, R.string.payroll_notification_title)) {
            settings.markPayrollNotified(month)
        }
        for (service in ServiceBill.entries) {
            val timing = state.options.services.getValue(service)
            schedule(service.nextAlarm(now, timing), ACTION_BILL, service.day, timing.enabled)
            val bill = service.toNotify(now, state.bills.getValue(service)) ?: continue
            if (show(service.day, service.notificationTitle())) settings.markBillNotified(bill)
        }
    }

    /** The owner registered the income or said it is already registered. */
    suspend fun complete() = lock.withLock {
        val today = LocalDateTime.now(BogotaTime.ZONE).toLocalDate()
        val state = settings.settings.first()
        val due = PayrollReminder.pending(today, state.payrollDoneMonth, state.options.salary)
        if (due != null && settings.markPayrollDone(YearMonth.from(due))) {
            context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        }
    }

    suspend fun completeBill(bill: BillDate): Boolean = lock.withLock {
        val today = LocalDateTime.now(BogotaTime.ZONE).toLocalDate()
        val state = settings.settings.first().bills.getValue(bill.service)
        if (bill != bill.service.upcoming(today, state) || bill.month != YearMonth.from(today)) {
            return@withLock false
        }
        val saved = settings.markBillDone(bill)
        if (saved) context.getSystemService(NotificationManager::class.java).cancel(bill.service.day)
        saved
    }

    private fun ServiceBill.notificationTitle(): Int = when (this) {
        ServiceBill.WATER -> R.string.bill_water_notification
        ServiceBill.WIFI -> R.string.bill_wifi_notification
        ServiceBill.ELECTRICITY -> R.string.bill_power_notification
    }

    private fun schedule(at: LocalDateTime, action: String, requestCode: Int, enabled: Boolean) {
        val intent = Intent(context, PayrollReminderReceiver::class.java).setAction(action)
        val operation = PendingIntent.getBroadcast(context, requestCode, intent, PENDING_FLAGS)
        if (!enabled) {
            context.getSystemService(AlarmManager::class.java).cancel(operation)
            val id = if (requestCode == 0) NOTIFICATION_ID else requestCode
            context.getSystemService(NotificationManager::class.java).cancel(id)
            return
        }
        // Inexact on purpose: no exact-alarm permission is needed for a day-level reminder.
        context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            at.atZone(BogotaTime.ZONE).toInstant().toEpochMilli(),
            operation
        )
    }

    private fun show(id: Int, title: Int): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return false
        val payroll = id == NOTIFICATION_ID
        val channel = if (payroll) CHANNEL_ID else BILL_CHANNEL_ID
        val name = if (payroll) R.string.payroll_channel else R.string.bill_channel
        val body = if (payroll) R.string.payroll_notification_text else R.string.bill_notification_text
        manager.createNotificationChannel(
            NotificationChannel(channel, context.getString(name), NotificationManager.IMPORTANCE_HIGH)
        )
        if (manager.getNotificationChannel(channel)?.importance == NotificationManager.IMPORTANCE_NONE) return false
        // Same intent as the launcher icon: resumes the existing task behind the app lock.
        val open = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_payroll)
            .setContentTitle(context.getString(title))
            .setContentText(context.getString(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(PendingIntent.getActivity(context, 0, open, PENDING_FLAGS))
            .setAutoCancel(true)
            .build()
        return try {
            manager.notify(id, notification)
            true
        } catch (e: SecurityException) {
            AppLog.error(DiagnosticCode.REMINDER_BLOCKED)
            false
        }
    }

    companion object {
        const val ACTION_REMIND = "app.finanzas.action.PAYROLL_REMINDER"
        const val ACTION_BILL = "app.finanzas.action.BILL_REMINDER"
        const val BILL_CHANNEL_ID = "bill_reminders"
        const val CHANNEL_ID = "payroll_reminder"
        private const val NOTIFICATION_ID = 30
        private const val PENDING_FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
