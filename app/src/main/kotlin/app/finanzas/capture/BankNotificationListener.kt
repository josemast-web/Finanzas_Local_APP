package app.finanzas.capture

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.finanzas.FinanzasApp
import kotlinx.coroutines.launch

/**
 * Notification listener (exported=false, BIND_NOTIFICATION_LISTENER_SERVICE). Phase 0 records the
 * posting package, times and the text in memory; only sanitized evidence is stored.
 * getActiveNotifications() is not used as a history source (docs/03).
 */
class BankNotificationListener : NotificationListenerService() {
    private val container get() = (applicationContext as FinanzasApp).container

    override fun onListenerConnected() {
        val now = System.currentTimeMillis()
        container.appScope.launch { container.captureRecorder.onListenerState(true, now) }
    }

    override fun onListenerDisconnected() {
        val now = System.currentTimeMillis()
        container.appScope.launch { container.captureRecorder.onListenerState(false, now) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val posted = sbn ?: return
        val pkg = posted.packageName ?: return
        if (pkg == packageName) return
        val notification = posted.notification ?: return
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        // Text stays in memory. A redacted notification (Android 15 OTP) has no text and is never guessed.
        val extras = notification.extras
        val texts = NotificationTextExtractor.extractCandidates(extras)
        val key = posted.key.orEmpty()
        val postTimeMs = posted.postTime
        val captureTimeMs = System.currentTimeMillis()
        container.appScope.launch {
            container.captureRecorder.onNotification(pkg, texts, postTimeMs, captureTimeMs, key)
        }
    }
}
