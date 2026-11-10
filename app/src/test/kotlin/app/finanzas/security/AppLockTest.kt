package app.finanzas.security

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AppLockTest {
    @Test
    fun relocksAfterFiveMinutes() {
        assertFalse(AppLock.shouldRelock(0, AppLock.TIMEOUT_MS - 1))
        assertTrue(AppLock.shouldRelock(0, AppLock.TIMEOUT_MS))
    }

    @Test
    fun startsLockedAndUnlocks() {
        val lock = AppLock { 0L }
        assertTrue(lock.locked.value)
        lock.unlock()
        assertFalse(lock.locked.value)
    }
}
