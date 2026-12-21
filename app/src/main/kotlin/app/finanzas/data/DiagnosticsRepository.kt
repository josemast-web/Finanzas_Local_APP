package app.finanzas.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import app.finanzas.capture.CaptureRoute
import app.finanzas.capture.IngestOutcome
import app.finanzas.domain.CounterBatch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Counters and timestamps only: no bodies, identifiers or amounts (docs/03 Local diagnostics). */
data class RouteDiagnostics(
    val enrolledCount: Int,
    val unknownCount: Int,
    val lastEnrolledCaptureMs: Long?,
    val lastEnrolledSourceMs: Long?,
    val contentAbsentCount: Int
)

/** Pipeline outcome counters (codes only). */
data class PipelineCounters(
    val otpDiscarded: Int,
    val duplicates: Int,
    val metadataOnly: Int,
    val pending: Int,
    val confirmed: Int,
    val lastImportMs: Long?
)

data class Diagnostics(
    val lastBackupMs: Long?,
    val lastRestoreMs: Long?,
    val pipeline: PipelineCounters,
    val sms: RouteDiagnostics,
    val notification: RouteDiagnostics,
    val listenerConnected: Boolean,
    val listenerLastConnectedMs: Long?,
    val listenerLastDisconnectedMs: Long?
)

class DiagnosticsRepository(private val store: DataStore<Preferences>, private val processStartMs: Long) {
    /** Every app's notifications pass here; writing each one would rewrite the store thousands of times. */
    private val unknownNotifications = CounterBatch(UNKNOWN_BATCH)

    val state: Flow<Diagnostics> = store.safeData().map { prefs ->
        Diagnostics(
            lastBackupMs = prefs[LAST_BACKUP],
            lastRestoreMs = prefs[LAST_RESTORE],
            pipeline = PipelineCounters(
                otpDiscarded = prefs[OTP_DISCARDED] ?: 0,
                duplicates = prefs[DUPLICATES] ?: 0,
                metadataOnly = prefs[METADATA_ONLY] ?: 0,
                pending = prefs[STORED_PENDING] ?: 0,
                confirmed = prefs[STORED_CONFIRMED] ?: 0,
                lastImportMs = prefs[LAST_IMPORT]
            ),
            sms = routeOf(prefs, CaptureRoute.SMS),
            notification = routeOf(prefs, CaptureRoute.NOTIFICATION),
            listenerConnected = prefs[LISTENER_CONNECTED] == true &&
                (prefs[LISTENER_LAST_CONNECTED] ?: 0L) >= processStartMs,
            listenerLastConnectedMs = prefs[LISTENER_LAST_CONNECTED],
            listenerLastDisconnectedMs = prefs[LISTENER_LAST_DISCONNECTED]
        )
    }

    /** contentPresent is only meaningful for notifications; pass null for SMS. */
    suspend fun recordCapture(
        route: CaptureRoute,
        enrolled: Boolean,
        captureMs: Long,
        sourceMs: Long?,
        contentPresent: Boolean?
    ): Boolean {
        val keys = RouteKeys.of(route)
        val unknown = if (!enrolled && route == CaptureRoute.NOTIFICATION) unknownNotifications.add() else 1
        if (unknown == 0) return true
        return store.safeEdit { prefs ->
            if (enrolled) {
                prefs[keys.enrolledCount] = prefs[keys.enrolledCount].incrementSaturating()
                prefs[keys.lastEnrolledCapture] = captureMs
                if (sourceMs != null) prefs[keys.lastEnrolledSource] = sourceMs
                if (contentPresent == false) prefs[keys.contentAbsent] = prefs[keys.contentAbsent].incrementSaturating()
            } else {
                prefs[keys.unknownCount] = prefs[keys.unknownCount].incrementSaturating(unknown)
            }
        }
    }

    suspend fun recordOutcome(outcome: IngestOutcome, atMs: Long = System.currentTimeMillis()): Boolean {
        val key = when (outcome) {
            IngestOutcome.IGNORED -> return true
            IngestOutcome.DISCARDED_OTP -> OTP_DISCARDED
            IngestOutcome.DUPLICATE -> DUPLICATES
            IngestOutcome.STORED_METADATA -> METADATA_ONLY
            IngestOutcome.STORED_PENDING -> STORED_PENDING
            IngestOutcome.STORED_CONFIRMED -> STORED_CONFIRMED
        }
        return store.safeEdit { prefs ->
            prefs[key] = prefs[key].incrementSaturating()
            if (key != OTP_DISCARDED && key != DUPLICATES) prefs[LAST_IMPORT] = atMs
        }
    }

    /** End of the last completed inbox read; base of the silent catch-up window. */
    suspend fun lastHistoryScanMs(): Long? = store.safeData().first()[LAST_HISTORY_SCAN]

    suspend fun recordHistoryScan(atMs: Long): Boolean = store.safeEdit { it[LAST_HISTORY_SCAN] = atMs }

    /** Recorded only after a verified success (docs/12 F10/F11). */
    suspend fun recordBackup(atMs: Long): Boolean = store.safeEdit { it[LAST_BACKUP] = atMs }

    suspend fun recordRestore(atMs: Long): Boolean = store.safeEdit { it[LAST_RESTORE] = atMs }

    suspend fun recordListener(connected: Boolean, atMs: Long): Boolean = store.safeEdit { prefs ->
        prefs[LISTENER_CONNECTED] = connected
        if (connected) prefs[LISTENER_LAST_CONNECTED] = atMs else prefs[LISTENER_LAST_DISCONNECTED] = atMs
    }

    private fun routeOf(prefs: Preferences, route: CaptureRoute): RouteDiagnostics {
        val keys = RouteKeys.of(route)
        return RouteDiagnostics(
            enrolledCount = prefs[keys.enrolledCount] ?: 0,
            unknownCount = prefs[keys.unknownCount] ?: 0,
            lastEnrolledCaptureMs = prefs[keys.lastEnrolledCapture],
            lastEnrolledSourceMs = prefs[keys.lastEnrolledSource],
            contentAbsentCount = prefs[keys.contentAbsent] ?: 0
        )
    }

    private class RouteKeys(prefix: String) {
        val enrolledCount = intPreferencesKey("${prefix}_enrolled_count")
        val unknownCount = intPreferencesKey("${prefix}_unknown_count")
        val lastEnrolledCapture = longPreferencesKey("${prefix}_last_enrolled_capture_ms")
        val lastEnrolledSource = longPreferencesKey("${prefix}_last_enrolled_source_ms")
        val contentAbsent = intPreferencesKey("${prefix}_content_absent_count")

        companion object {
            private val sms = RouteKeys("sms")
            private val notification = RouteKeys("ntf")

            fun of(route: CaptureRoute): RouteKeys = when (route) {
                CaptureRoute.SMS -> sms
                CaptureRoute.NOTIFICATION -> notification
            }
        }
    }

    private companion object {
        const val UNKNOWN_BATCH = 50
        val LISTENER_CONNECTED = booleanPreferencesKey("listener_connected")
        val LISTENER_LAST_CONNECTED = longPreferencesKey("listener_last_connected_ms")
        val LISTENER_LAST_DISCONNECTED = longPreferencesKey("listener_last_disconnected_ms")
        val OTP_DISCARDED = intPreferencesKey("otp_discarded")
        val DUPLICATES = intPreferencesKey("duplicates")
        val METADATA_ONLY = intPreferencesKey("metadata_only")
        val STORED_PENDING = intPreferencesKey("stored_pending")
        val STORED_CONFIRMED = intPreferencesKey("stored_confirmed")
        val LAST_IMPORT = longPreferencesKey("last_import_ms")
        val LAST_HISTORY_SCAN = longPreferencesKey("last_history_scan_ms")
        val LAST_BACKUP = longPreferencesKey("last_backup_ms")
        val LAST_RESTORE = longPreferencesKey("last_restore_ms")
    }
}
