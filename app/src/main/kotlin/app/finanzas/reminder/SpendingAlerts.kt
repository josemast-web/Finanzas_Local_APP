package app.finanzas.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.provider.Settings
import androidx.core.app.NotificationCompat
import app.finanzas.MainActivity
import app.finanzas.R
import app.finanzas.data.SettingsRepository
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.MonthSummary
import app.finanzas.domain.Movement
import app.finanzas.domain.SpendingSnapshot
import app.finanzas.domain.SummaryCalculator
import app.finanzas.domain.decide
import app.finanzas.security.AppLog
import app.finanzas.security.DiagnosticCode
import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SpendingAlerts(
    private val context: Context,
    private val db: FinanzasDatabase,
    private val settings: SettingsRepository
) {
    private val lock = Mutex()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val current = MutableStateFlow<SpendingSnapshot?>(null)
    val snapshot = current.asStateFlow()

    fun start(scope: CoroutineScope) {
        val sound = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        val channel = NotificationChannel(
            CHANNEL,
            context.getString(R.string.limit_channel),
            NotificationManager.IMPORTANCE_HIGH
        )
        channel.setSound(Settings.System.DEFAULT_NOTIFICATION_URI, sound)
        manager.createNotificationChannel(channel)
        scope.launch { db.transactions().watchLedger().collect { sync() } }
        scope.launch {
            while (isActive) {
                val now = LedgerTime.nowLocal()
                delay(Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay()).toMillis() + 1)
                sync()
            }
        }
    }

    suspend fun sync() = lock.withLock {
        val today = LocalDate.now(LedgerTime.ZONE)
        val limits = settings.settings.first().options.spending
        val start = limits.start(today)
        val rows = db.transactions().observeRange(
            LedgerTime.toStorage(start.atStartOfDay()),
            LedgerTime.toStorage(today.plusDays(1).atStartOfDay())
        ).first()
        val summary = SummaryCalculator.compute(
            rows.map {
                val tx = it.tx
                Movement(tx.type, tx.amountMinor, tx.status, tx.categoryId, tx.excludeFromReports)
            }
        )
        if (summary !is MonthSummary.Ok) {
            current.value = null
            return@withLock
        }
        val next = SpendingSnapshot(start, summary.expenseMinor, limits)
        current.value = next
        val record = settings.alertRecord()
        val decision = next.decide(record)
        if (!limits.enabled || record?.key != next.key || next.level == 0) manager.cancel(NOTICE)
        if (decision.next != record && (!decision.notify || post(next.level))) {
            settings.recordAlert(decision.next)
        }
    }

    private fun post(level: Int): Boolean {
        val enabled = manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
        if (!enabled) return false
        val intent = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val open = PendingIntent.getActivity(
            context,
            NOTICE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_payroll)
            .setContentTitle(context.getString(R.string.limit_notice, level))
            .setContentText(context.getString(R.string.limit_detail))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        return try {
            manager.notify(NOTICE, notification)
            true
        } catch (_: SecurityException) {
            AppLog.error(DiagnosticCode.REMINDER_BLOCKED)
            false
        }
    }

    companion object {
        const val CHANNEL = "monthly_spending"
        private const val NOTICE = 401
    }
}
