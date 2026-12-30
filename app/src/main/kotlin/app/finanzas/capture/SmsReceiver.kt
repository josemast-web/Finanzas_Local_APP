package app.finanzas.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import app.finanzas.FinanzasApp
import kotlinx.coroutines.launch

/**
 * Exported receiver protected by BROADCAST_SMS. Multi-part bodies are joined in memory only and
 * handed to the pipeline; they are never logged or stored unsanitized.
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)?.filterNotNull().orEmpty()
        val first = parts.firstOrNull() ?: return
        val sender = first.originatingAddress
        val sourceTimeMs = first.timestampMillis
        val body = parts.joinToString(separator = "") { it.messageBody.orEmpty() }.take(MAX_BODY + 1)
        val scope = intent.getIntExtra(EXTRA_SUBSCRIPTION_INDEX, -1).toString()
        val captureTimeMs = System.currentTimeMillis()
        val container = (context.applicationContext as FinanzasApp).container
        val pending = goAsync()
        container.appScope.launch {
            try {
                container.captureRecorder.onSms(sender, body, sourceTimeMs, captureTimeMs, scope)
                container.spending.sync()
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val MAX_BODY = 16_000
        const val EXTRA_SUBSCRIPTION_INDEX = "android.telephony.extra.SUBSCRIPTION_INDEX"
    }
}
