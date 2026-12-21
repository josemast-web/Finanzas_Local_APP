package app.finanzas.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class BackupReminderTest {
    private val now = 1_800_000_000_000L
    private val limit = BackupReminder.MAX_AGE_DAYS * 86_400_000L

    @Test
    fun missingBackupIsReported() {
        assertEquals(BackupReminder.NEVER, BackupReminder.of(null, now))
    }

    @Test
    fun backupBecomesStaleExactlyAtTheLimit() {
        assertEquals(BackupReminder.NONE, BackupReminder.of(now, now))
        assertEquals(BackupReminder.NONE, BackupReminder.of(now - limit + 1, now))
        assertEquals(BackupReminder.STALE, BackupReminder.of(now - limit, now))
    }
}
