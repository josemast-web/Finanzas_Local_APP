package app.finanzas.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.finanzas.FinanzasApp
import kotlinx.coroutines.launch

/** Not exported. Restores all monthly alarms after a reboot, update or clock change. */
class PayrollReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        val container = (context.applicationContext as FinanzasApp).container
        val pending = goAsync()
        container.appScope.launch {
            try {
                container.payroll.sync()
                container.spending.sync()
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val ACTIONS = setOf(
            PayrollReminders.ACTION_REMIND,
            PayrollReminders.ACTION_BILL,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED
        )
    }
}
