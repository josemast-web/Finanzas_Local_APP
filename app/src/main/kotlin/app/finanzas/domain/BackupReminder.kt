package app.finanzas.domain

/** Reminder only: a due backup never blocks the app or changes data (docs/12 F08). */
enum class BackupReminder {
    NONE,
    NEVER,
    STALE;

    companion object {
        const val MAX_AGE_DAYS = 30
        private const val MAX_AGE_MS = MAX_AGE_DAYS * 24L * 60 * 60 * 1000

        /** [lastBackupMs] is recorded only after a verified backup. */
        fun of(lastBackupMs: Long?, nowMs: Long): BackupReminder = when {
            lastBackupMs == null -> NEVER
            nowMs - lastBackupMs >= MAX_AGE_MS -> STALE
            else -> NONE
        }
    }
}
