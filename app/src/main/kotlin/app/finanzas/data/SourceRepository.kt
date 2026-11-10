package app.finanzas.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import app.finanzas.capture.CaptureRoute
import app.finanzas.capture.EnrolledSource
import app.finanzas.capture.InstalledBankApps
import app.finanzas.capture.SourceCodec
import app.finanzas.capture.SourceRules
import app.finanzas.capture.SupportedBanks
import app.finanzas.parser.AmountFormat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class SourcesState(
    val enrolled: List<EnrolledSource>,
    val smsCandidates: List<String>,
    val notificationCandidates: List<String>,
    val hiddenSmsCandidates: Int,
    val discoveryEnabled: Boolean
)

enum class EnrollResult { ADDED, INVALID_KEY, INVALID_LABEL, INVALID_BANK, DUPLICATE, WRITE_FAILED }

/** Enrolled sources and discovery candidates (docs/12 F03). */
class SourceRepository(private val store: DataStore<Preferences>) {
    val state: Flow<SourcesState> = store.safeData().map { prefs ->
        SourcesState(
            enrolled = decodeAll(prefs).sortedWith(compareBy({ it.route }, { it.label })),
            smsCandidates = prefs[SMS_CANDIDATES].orEmpty().sorted(),
            notificationCandidates = prefs[NOTIFICATION_CANDIDATES].orEmpty().sorted(),
            hiddenSmsCandidates = prefs[HIDDEN_SMS_COUNT] ?: 0,
            discoveryEnabled = prefs[DISCOVERY] ?: false
        )
    }

    suspend fun enroll(
        route: CaptureRoute,
        rawKey: String,
        rawLabel: String,
        bankId: String?,
        amountFormat: AmountFormat?
    ): EnrollResult {
        val key = SourceRules.normalizeKey(route, rawKey)
        val label = SourceRules.sanitizeLabel(rawLabel)
        val validation = when {
            !SourceRules.isValidKey(route, key) -> EnrollResult.INVALID_KEY
            label == null -> EnrollResult.INVALID_LABEL
            !validBank(route, bankId, amountFormat) -> EnrollResult.INVALID_BANK
            else -> null
        }
        if (validation != null) return validation
        var result = EnrollResult.ADDED
        val written = store.safeEdit { prefs ->
            if (decodeAll(prefs).any { it.route == route && it.key == key }) {
                result = EnrollResult.DUPLICATE
            } else {
                prefs[ENROLLED] =
                    prefs[ENROLLED].orEmpty() +
                    SourceCodec.encode(EnrolledSource(route, key, label.orEmpty(), bankId, amountFormat))
                val candidates = candidatesKey(route)
                prefs[candidates] = prefs[candidates].orEmpty() - key
            }
        }
        return if (written) result else EnrollResult.WRITE_FAILED
    }

    /** One-time setup; later manual removal remains an owner decision. */
    suspend fun enrollInstalledBankApps(installedPackages: Set<String>): Boolean = store.safeEdit { prefs ->
        if (prefs[INSTALLED_APPS_CHECKED] == true) return@safeEdit
        val existing = decodeAll(prefs).map { it.route to it.key }.toSet()
        val defaults = InstalledBankApps.observedSms + InstalledBankApps.known.filter { it.key in installedPackages }
        val additions = defaults.filter { (it.route to it.key) !in existing }
        prefs[ENROLLED] = prefs[ENROLLED].orEmpty() + additions.map(SourceCodec::encode)
        prefs[INSTALLED_APPS_CHECKED] = true
    }

    suspend fun update(
        source: EnrolledSource,
        rawLabel: String,
        bankId: String?,
        amountFormat: AmountFormat?
    ): EnrollResult {
        val label = SourceRules.sanitizeLabel(rawLabel) ?: return EnrollResult.INVALID_LABEL
        if (!validBank(source.route, bankId, amountFormat)) return EnrollResult.INVALID_BANK
        var found = false
        val written = store.safeEdit { prefs ->
            prefs[ENROLLED] = prefs[ENROLLED].orEmpty().map { stored ->
                val decoded = SourceCodec.decode(stored)
                if (decoded?.route == source.route && decoded.key == source.key) {
                    found = true
                    SourceCodec.encode(decoded.copy(label = label, bankId = bankId, amountFormat = amountFormat))
                } else {
                    stored
                }
            }.toSet()
        }
        return if (written && found) EnrollResult.ADDED else EnrollResult.WRITE_FAILED
    }

    suspend fun remove(source: EnrolledSource): Boolean = store.safeEdit { prefs ->
        prefs[ENROLLED] = prefs[ENROLLED].orEmpty().filterNot { stored ->
            SourceCodec.decode(stored)?.let { it.route == source.route && it.key == source.key } ?: false
        }.toSet()
    }

    /** Disabling discovery clears all candidates (minimal retention). */
    suspend fun setDiscovery(enabled: Boolean): Boolean = store.safeEdit { prefs ->
        prefs[DISCOVERY] = enabled
        if (!enabled) {
            prefs.remove(SMS_CANDIDATES)
            prefs.remove(NOTIFICATION_CANDIDATES)
            prefs.remove(HIDDEN_SMS_COUNT)
        }
    }

    /**
     * Atomically checks enrollment and, in discovery mode, records an unenrolled key as a
     * candidate. Returns null (unknown) when the store cannot be written: fail closed.
     */
    suspend fun classify(route: CaptureRoute, key: String): EnrolledSource? {
        var enrolled: EnrolledSource? = null
        val written = store.safeEdit { prefs ->
            enrolled = decodeAll(prefs).firstOrNull { it.route == route && it.key == key }
            if (enrolled == null && prefs[DISCOVERY] == true) addCandidate(prefs, route, key)
        }
        return enrolled.takeIf { written }
    }

    private fun addCandidate(prefs: MutablePreferences, route: CaptureRoute, key: String) {
        if (route == CaptureRoute.SMS && !SourceRules.isStorableSmsCandidate(key)) {
            prefs[HIDDEN_SMS_COUNT] = prefs[HIDDEN_SMS_COUNT].incrementSaturating()
            return
        }
        val candidates = candidatesKey(route)
        val current = prefs[candidates].orEmpty()
        if (key !in current && current.size < SourceRules.MAX_CANDIDATES) prefs[candidates] = current + key
    }

    private fun decodeAll(prefs: Preferences): List<EnrolledSource> =
        prefs[ENROLLED].orEmpty().mapNotNull(SourceCodec::decode)

    private fun validBank(route: CaptureRoute, bankId: String?, format: AmountFormat?): Boolean =
        (bankId == null && format == null) ||
            (bankId == SupportedBanks.BANCOLOMBIA && format != null) ||
            (
                route == CaptureRoute.NOTIFICATION &&
                    bankId in setOf(SupportedBanks.NEQUI, SupportedBanks.NU) &&
                    format == AmountFormat.CO
                )

    private fun candidatesKey(route: CaptureRoute) = when (route) {
        CaptureRoute.SMS -> SMS_CANDIDATES
        CaptureRoute.NOTIFICATION -> NOTIFICATION_CANDIDATES
    }

    private companion object {
        val ENROLLED = stringSetPreferencesKey("enrolled_sources")
        val SMS_CANDIDATES = stringSetPreferencesKey("sms_candidates")
        val NOTIFICATION_CANDIDATES = stringSetPreferencesKey("notification_candidates")
        val HIDDEN_SMS_COUNT = intPreferencesKey("hidden_sms_candidates")
        val DISCOVERY = booleanPreferencesKey("discovery_enabled")
        val INSTALLED_APPS_CHECKED = booleanPreferencesKey("installed_apps_checked")
    }
}
