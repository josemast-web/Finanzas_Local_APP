package app.finanzas.security

import javax.crypto.spec.SecretKeySpec
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// Ported from reference/tests/SecurityTests.kt. Synthetic key and values only.
class EventIdentityTest {
    private val key = SecretKeySpec(ByteArray(32) { 1 }, "HmacSHA256")

    private fun fp(
        source: String = "SMS",
        sender: String = "TEST",
        time: Long = 1,
        locator: String = "row-1",
        scope: String = "slot-1",
        body: String = "synthetic"
    ) = EventIdentity.fingerprint(key, source, sender, time, locator, scope, body)

    @Test
    fun stableAndSeparated() {
        assertEquals(fp(), fp())
        assertNotEquals(fp(), fp(source = "NOTIFICATION"))
        assertNotEquals(fp(), fp(locator = "row-2"))
        assertNotEquals(fp(), fp(time = 2))
        assertNotEquals(fp(), fp(body = "other-synthetic"))
        assertNotEquals(fp(), fp(scope = "slot-2"))
        assertNotEquals(fp(locator = "a", scope = "bc"), fp(locator = "ab", scope = "c"))
    }

    @Test
    fun keyEpochChangesFingerprint() {
        val otherKey = SecretKeySpec(ByteArray(32) { 2 }, "HmacSHA256")
        assertNotEquals(fp(), EventIdentity.fingerprint(otherKey, "SMS", "TEST", 1, "row-1", "slot-1", "synthetic"))
    }

    @Test
    fun validatesInput() {
        assertThrows(IllegalArgumentException::class.java) { fp(source = "INVALID") }
        assertThrows(IllegalArgumentException::class.java) { fp(body = "x".repeat(16001)) }
    }
}
