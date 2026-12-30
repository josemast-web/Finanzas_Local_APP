package app.finanzas.capture

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.finanzas.security.AppLog
import app.finanzas.security.DiagnosticCode

/** Actual OS permission/listener state, re-read on every resume (docs/12 F02 step 4). */
data class PlatformState(
    val smsReceiveGranted: Boolean,
    val smsReadGranted: Boolean,
    val notificationAccess: Boolean,
    val batteryOptimizationExempt: Boolean
)

object PlatformCapture {
    fun read(context: Context): PlatformState = PlatformState(
        smsReceiveGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) ==
            PackageManager.PERMISSION_GRANTED,
        smsReadGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
            PackageManager.PERMISSION_GRANTED,
        notificationAccess = NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(context.packageName),
        batteryOptimizationExempt = context.getSystemService(PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(context.packageName) == true
    )

    private fun listenerComponent(context: Context) = ComponentName(context, BankNotificationListener::class.java)

    fun openNotificationAccess(context: Context) {
        val detail = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(
                    Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    listenerComponent(context).flattenToString()
                )
        } else {
            null
        }
        if (detail == null || !start(context, detail)) {
            start(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
    }

    fun openSpendingSound(context: Context) {
        val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, app.finanzas.reminder.SpendingAlerts.CHANNEL)
        if (!start(context, intent)) openReminderSettings(context)
    }

    fun openReminderSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        if (!start(context, intent)) openAppDetails(context)
    }

    fun openAppDetails(context: Context) {
        start(
            context,
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        )
    }

    /** Xiaomi's optional autostart page; unsupported devices fall back to app settings. */
    fun openAutostart(context: Context) {
        val xiaomi = Intent().setComponent(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
        )
        if (!start(context, xiaomi)) openAppDetails(context)
    }

    fun openBatterySettings(context: Context) {
        if (!start(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) openAppDetails(context)
    }

    /** Asks the system to rebind a disconnected listener (docs/13 FS-02). */
    fun requestRebind(context: Context) {
        NotificationListenerService.requestRebind(listenerComponent(context))
    }

    /**
     * requestRebind can be a no-op when the system, not the app, dropped the listener. Toggling our
     * own component makes the system re-evaluate it; the owner's notification access is not changed.
     */
    fun refreshListenerComponent(context: Context) {
        val component = listenerComponent(context)
        val packages = context.packageManager
        try {
            packages.setComponentEnabledSetting(
                component,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        } finally {
            packages.setComponentEnabledSetting(
                component,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
        }
    }

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        AppLog.error(DiagnosticCode.SETTINGS_SCREEN_UNAVAILABLE)
        false
    } catch (e: SecurityException) {
        AppLog.error(DiagnosticCode.SETTINGS_SCREEN_UNAVAILABLE)
        false
    }
}
