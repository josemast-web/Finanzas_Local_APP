package app.finanzas.security

import android.util.Log
import app.finanzas.BuildConfig

/** Approved ASCII diagnostic codes. Logs never carry bodies, identifiers, amounts or Throwables. */
enum class DiagnosticCode {
    CAPTURE_UNAVAILABLE,
    SOURCE_NOT_ENROLLED,
    SANITIZATION_UNSUPPORTED,
    PARSER_FAILED,
    BACKUP_FAILED,
    RESTORE_FAILED,
    MIGRATION_FAILED,
    CAPTURE_SMS_OBSERVED,
    CAPTURE_NOTIFICATION_OBSERVED,
    LISTENER_CONNECTED,
    LISTENER_DISCONNECTED,
    STORAGE_READ_FAILED,
    STORAGE_WRITE_FAILED,
    SETTINGS_SCREEN_UNAVAILABLE,
    REMINDER_BLOCKED,
    OTP_DISCARDED,
    SERVICE_NOTICE_DISCARDED,
    KEY_UNAVAILABLE,
    KEY_EPOCH_CREATED,
    AUTH_FAILED
}

object AppLog {
    fun debug(code: DiagnosticCode) {
        if (BuildConfig.DEBUG) Log.d("Finanzas", code.name)
    }

    fun error(code: DiagnosticCode) {
        if (BuildConfig.DEBUG) Log.e("Finanzas", code.name)
    }
}
