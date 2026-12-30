package app.finanzas.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.finanzas.domain.AlertRecord
import app.finanzas.domain.BillDate
import app.finanzas.domain.BillState
import app.finanzas.domain.ServiceBill
import app.finanzas.domain.UserOptions
import java.time.YearMonth
import java.time.format.DateTimeParseException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class AppSettings(
    val onboardingDone: Boolean,
    val smsEverGranted: Boolean,
    val notificationEverEnabled: Boolean,
    val payrollDoneMonth: YearMonth?,
    val payrollNotifiedMonth: YearMonth?,
    val reminderPermissionAsked: Boolean,
    val bills: Map<ServiceBill, BillState>,
    val options: UserOptions = UserOptions()
)

class SettingsRepository(private val store: DataStore<Preferences>) {
    val settings: Flow<AppSettings> = store.safeData().map { prefs ->
        val options = OptionsCodec.decode(prefs[OPTIONS])
        AppSettings(
            onboardingDone = prefs[ONBOARDING_DONE] ?: false,
            smsEverGranted = prefs[SMS_EVER_GRANTED] ?: false,
            notificationEverEnabled = prefs[NOTIFICATION_EVER_ENABLED] ?: false,
            payrollDoneMonth = prefs[PAYROLL_DONE_MONTH].toYearMonth(),
            payrollNotifiedMonth = prefs[PAYROLL_NOTIFIED_MONTH].toYearMonth(),
            reminderPermissionAsked = prefs[REMINDER_PERMISSION_ASKED] ?: false,
            bills = ServiceBill.entries.associateWith { service ->
                BillState(
                    prefs[doneKey(service)].toYearMonth(),
                    prefs[sentKey(service)].toYearMonth(),
                    options.services.getValue(service)
                )
            },
            options = options
        )
    }

    suspend fun completeOnboarding(): Boolean = store.safeEdit { it[ONBOARDING_DONE] = true }

    suspend fun markSmsGranted(): Boolean = store.safeEdit { it[SMS_EVER_GRANTED] = true }

    suspend fun markNotificationEnabled(): Boolean = store.safeEdit { it[NOTIFICATION_EVER_ENABLED] = true }

    suspend fun markPayrollDone(month: YearMonth): Boolean =
        store.safeEdit { it[PAYROLL_DONE_MONTH] = month.toString() }

    suspend fun markPayrollNotified(month: YearMonth): Boolean =
        store.safeEdit { it[PAYROLL_NOTIFIED_MONTH] = month.toString() }

    suspend fun markReminderPermissionAsked(): Boolean = store.safeEdit { it[REMINDER_PERMISSION_ASKED] = true }

    suspend fun markBillDone(bill: BillDate): Boolean =
        store.safeEdit { it[doneKey(bill.service)] = bill.month.toString() }

    suspend fun markBillNotified(bill: BillDate): Boolean =
        store.safeEdit { it[sentKey(bill.service)] = bill.month.toString() }

    /** An unreadable value counts as absent: the reminder may repeat, but is never lost. */
    private fun String?.toYearMonth(): YearMonth? = try {
        this?.let(YearMonth::parse)
    } catch (e: DateTimeParseException) {
        null
    }

    suspend fun defaultRulesSeeded(): Boolean = store.safeData().first()[DEFAULT_RULES_SEEDED] ?: false

    suspend fun markDefaultRulesSeeded(): Boolean = store.safeEdit { it[DEFAULT_RULES_SEEDED] = true }

    suspend fun saveOptions(value: UserOptions): Boolean =
        value.valid() && store.safeEdit { it[OPTIONS] = OptionsCodec.encode(value) }

    suspend fun alertRecord(): AlertRecord? {
        val prefs = store.safeData().first()
        val key = prefs[ALERT_KEY] ?: return null
        val level = prefs[ALERT_LEVEL]?.toIntOrNull() ?: return null
        return AlertRecord(key, level)
    }

    suspend fun recordAlert(value: AlertRecord): Boolean = store.safeEdit {
        it[ALERT_KEY] = value.key
        it[ALERT_LEVEL] = value.level.toString()
    }

    private companion object {
        val OPTIONS = stringPreferencesKey("user_preferences_v1")
        val ALERT_KEY = stringPreferencesKey("spending_cycle")
        val ALERT_LEVEL = stringPreferencesKey("spending_highest")
        fun doneKey(service: ServiceBill) = stringPreferencesKey("bill_${service.name}_done")

        fun sentKey(service: ServiceBill) = stringPreferencesKey("bill_${service.name}_sent")

        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val SMS_EVER_GRANTED = booleanPreferencesKey("sms_ever_granted")
        val NOTIFICATION_EVER_ENABLED = booleanPreferencesKey("notification_ever_enabled")

        val PAYROLL_DONE_MONTH = stringPreferencesKey("payroll_done_month")
        val PAYROLL_NOTIFIED_MONTH = stringPreferencesKey("payroll_notified_month")
        val REMINDER_PERMISSION_ASKED = booleanPreferencesKey("reminder_permission_asked")

        /** Starter category rules are seeded once, so an owner deletion is respected. */
        val DEFAULT_RULES_SEEDED = booleanPreferencesKey("default_category_rules_v1")
    }
}
