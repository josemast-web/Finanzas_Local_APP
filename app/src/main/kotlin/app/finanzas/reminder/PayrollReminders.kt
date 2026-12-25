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
import app.finanzas.domain.PayrollReminder
import app.finanzas.util.BogotaTime
import java.time.LocalDateTime
import java.time.YearMonth
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Local payroll reminder: one inexact alarm and one notification per month (docs/12 F19).
 * The notification carries no amount, account or bank data.
 */
class PayrollReminders(private val context: Context, private val settings: SettingsRepository) {
    private val lock = Mutex()

    /** Shows a due reminder once and schedules the next one. Safe to call repeatedly. */
    suspend fun sync() = lock.withLock {
        val now = LocalDateTime.now(BogotaTime.ZONE)
        val state = settings.settings.first()
        val month = PayrollReminder.toNotify(now, state.payrollDoneMonth, state.payrollNotifiedMonth)
        // Without permission the month stays unmarked, so a later grant can still notify.
        if (month != null && show()) settings.markPayrollNotified(month)
        schedule(PayrollReminder.nextAlarm(now))
    }

    /** The owner registered the income or said it is already registered. */
    suspend fun complete() = lock.withLock {
        val today = LocalDateTime.now(BogotaTime.ZONE).toLocalDate()
        val due = PayrollReminder.pending(today, settings.settings.first().payrollDoneMonth)
        if (due != null && settings.markPayrollDone(YearMonth.from(due))) {
            context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        }
    }

    private fun schedule(at: LocalDateTime) {
        val intent = Intent(context, PayrollReminderReceiver::class.java).setAction(ACTION_REMIND)
        // Inexact on purpose: no exact-alarm permission is needed for a day-level reminder.
        context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            at.atZone(BogotaTime.ZONE).toInstant().toEpochMilli(),
            PendingIntent.getBroadcast(context, 0, intent, PENDING_FLAGS)
        )
    }

    private fun show(): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return false
        // High importance shows the reminder over the current screen.
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.payroll_channel),
                NotificationManager.IMPORTANCE_HIGH
            )
        )
        // Same intent as the launcher icon: resumes the existing task behind the app lock.
        val open = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        manager.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_payroll)
                .setContentTitle(context.getString(R.string.payroll_notification_title))
                .setContentText(context.getString(R.string.payroll_notification_text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(PendingIntent.getActivity(context, 0, open, PENDING_FLAGS))
                .setAutoCancel(true)
                .build()
        )
        return true
    }

    companion object {
        const val ACTION_REMIND = "app.finanzas.action.PAYROLL_REMINDER"
        private const val CHANNEL_ID = "payroll_reminder"
        private const val NOTIFICATION_ID = 30
        private const val PENDING_FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
