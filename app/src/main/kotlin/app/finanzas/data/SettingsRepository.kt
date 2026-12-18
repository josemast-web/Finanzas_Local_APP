package app.finanzas.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class AppSettings(val onboardingDone: Boolean, val smsEverGranted: Boolean, val notificationEverEnabled: Boolean)

class SettingsRepository(private val store: DataStore<Preferences>) {
    val settings: Flow<AppSettings> = store.safeData().map { prefs ->
        AppSettings(
            onboardingDone = prefs[ONBOARDING_DONE] ?: false,
            smsEverGranted = prefs[SMS_EVER_GRANTED] ?: false,
            notificationEverEnabled = prefs[NOTIFICATION_EVER_ENABLED] ?: false
        )
    }

    suspend fun completeOnboarding(): Boolean = store.safeEdit { it[ONBOARDING_DONE] = true }

    suspend fun markSmsGranted(): Boolean = store.safeEdit { it[SMS_EVER_GRANTED] = true }

    suspend fun markNotificationEnabled(): Boolean = store.safeEdit { it[NOTIFICATION_EVER_ENABLED] = true }

    suspend fun defaultRulesSeeded(): Boolean = store.safeData().first()[DEFAULT_RULES_SEEDED] ?: false

    suspend fun markDefaultRulesSeeded(): Boolean = store.safeEdit { it[DEFAULT_RULES_SEEDED] = true }

    private companion object {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val SMS_EVER_GRANTED = booleanPreferencesKey("sms_ever_granted")
        val NOTIFICATION_EVER_ENABLED = booleanPreferencesKey("notification_ever_enabled")

        /** Starter category rules are seeded once, so an owner deletion is respected. */
        val DEFAULT_RULES_SEEDED = booleanPreferencesKey("default_category_rules_v1")
    }
}
