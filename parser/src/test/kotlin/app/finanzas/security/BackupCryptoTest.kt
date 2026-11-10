package app.finanzas.security

import java.nio.ByteBuffer
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance

// Ported from reference/tests/SecurityTests.kt (BAK-01). Synthetic passphrase only.
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BackupCryptoTest {
    private val password = "synthetic-test-passphrase-only".toCharArray()
    private val plain = "{\"schemaVersion\":1,\"accounts\":[]}".toByteArray()
    private val encrypted = BackupCrypto.encrypt(plain, password)

    private fun mustFail(block: () -> Unit) {
        assertThrows(Exception::class.java) { block() }
    }

    private fun mutated(change: (ByteArray) -> Unit): ByteArray = encrypted.copyOf().also(change)

    @Test
    fun roundTrip() {
        assertArrayEquals(plain, BackupCrypto.decrypt(encrypted, password))
    }

    @Test
    fun randomSaltAndNonce() {
        val second = BackupCrypto.encrypt(plain, password)
        assertFalse(second.copyOfRange(10, 26).contentEquals(encrypted.copyOfRange(10, 26)))
        assertFalse(second.copyOfRange(26, 38).contentEquals(encrypted.copyOfRange(26, 38)))
    }

    @Test
    fun wrongPasswordAndTamperFail() {
        mustFail { BackupCrypto.decrypt(encrypted, "wrong-test-passphrase".toCharArray()) }
        mustFail { BackupCrypto.decrypt(mutated { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }, password) }
        mustFail { BackupCrypto.decrypt(mutated { ByteBuffer.wrap(it).putInt(6, 600_001) }, password) }
        mustFail { BackupCrypto.decrypt(encrypted.copyOf(20), password) }
    }

    @Test
    fun headerValidation() {
        mustFail { BackupCrypto.decrypt(mutated { it[4] = 2 }, password) }
        mustFail { BackupCrypto.decrypt(mutated { it[5] = 2 }, password) }
        mustFail { BackupCrypto.decrypt(mutated { ByteBuffer.wrap(it).putInt(6, Int.MAX_VALUE) }, password) }
        mustFail { BackupCrypto.decrypt(mutated { ByteBuffer.wrap(it).putInt(6, 1) }, password) }
        mustFail { BackupCrypto.decrypt(mutated { it[0] = 0 }, password) }
    }

    @Test
    fun sizeAndPasswordLimits() {
        mustFail { BackupCrypto.encrypt(ByteArray(BackupCrypto.MAX_PLAINTEXT_BYTES + 1), password) }
        mustFail { BackupCrypto.decrypt(ByteArray(BackupCrypto.MAX_PLAINTEXT_BYTES + 55), password) }
        mustFail { BackupCrypto.encrypt(plain, "short".toCharArray()) }
    }

    @Test
    fun callerPasswordPreserved() {
        BackupCrypto.encrypt(plain, password)
        assertEquals("synthetic-test-passphrase-only", String(password))
    }

    @AfterAll
    fun clear() {
        password.fill('\u0000')
        plain.fill(0)
    }
}
