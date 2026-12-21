package app.finanzas.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import app.finanzas.security.AppLog
import app.finanzas.security.DiagnosticCode
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch

// One DataStore instance per file and process. Files live in private app storage, excluded from backup.
internal val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")
internal val Context.sourcesStore: DataStore<Preferences> by preferencesDataStore(name = "sources")
internal val Context.diagnosticsStore: DataStore<Preferences> by preferencesDataStore(name = "diagnostics")

/** Read failures map to an approved code and an empty snapshot; nothing is invented. */
internal fun DataStore<Preferences>.safeData(): Flow<Preferences> = data.catch { e ->
    if (e is IOException) {
        AppLog.error(DiagnosticCode.STORAGE_READ_FAILED)
        emit(emptyPreferences())
    } else {
        throw e
    }
}

/** Returns false on an I/O failure; the exception is never logged. */
internal suspend fun DataStore<Preferences>.safeEdit(transform: (MutablePreferences) -> Unit): Boolean = try {
    edit { transform(it) }
    true
} catch (e: IOException) {
    AppLog.error(DiagnosticCode.STORAGE_WRITE_FAILED)
    false
}

/** Saturating increment for diagnostic counters; [by] is never negative. */
internal fun Int?.incrementSaturating(by: Int = 1): Int {
    val value = this ?: 0
    return if (value <= Int.MAX_VALUE - by) value + by else Int.MAX_VALUE
}
