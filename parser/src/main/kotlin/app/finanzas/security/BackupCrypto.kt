package app.finanzas.security

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object BackupCrypto {
    const val MAX_PLAINTEXT_BYTES = 32 * 1024 * 1024
    const val HEADER_BYTES = 38
    private const val TAG_BYTES = 16
    private const val ITERATIONS = 600_000
    private val magic = byteArrayOf(70, 90, 66, 75)
    private val random = SecureRandom()

    fun encrypt(plain: ByteArray, password: CharArray): ByteArray {
        require(plain.size <= MAX_PLAINTEXT_BYTES) { "BACKUP_TOO_LARGE" }
        require(password.size in 16..1024) { "INVALID_PASSWORD_LENGTH" }
        val salt = ByteArray(16).also(random::nextBytes)
        val nonce = ByteArray(12).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER_BYTES)
            .put(magic).put(1.toByte()).put(1.toByte()).putInt(ITERATIONS)
            .put(salt).put(nonce).array()
        val encrypted = crypt(Cipher.ENCRYPT_MODE, plain, password, salt, nonce, ITERATIONS, header)
        return header + encrypted
    }

    fun decrypt(data: ByteArray, password: CharArray): ByteArray {
        require(data.size in (HEADER_BYTES + TAG_BYTES)..(HEADER_BYTES + TAG_BYTES + MAX_PLAINTEXT_BYTES)) {
            "INVALID_BACKUP_LENGTH"
        }
        require(password.size in 1..1024) { "INVALID_PASSWORD_LENGTH" }
        val header = data.copyOfRange(0, HEADER_BYTES)
        val buffer = ByteBuffer.wrap(header)
        val foundMagic = ByteArray(4).also(buffer::get)
        require(foundMagic.contentEquals(magic)) { "INVALID_BACKUP_MAGIC" }
        require(buffer.get().toInt() == 1) { "UNSUPPORTED_ENVELOPE_VERSION" }
        require(buffer.get().toInt() == 1) { "UNSUPPORTED_KDF" }
        val iterations = buffer.int
        require(iterations in ITERATIONS..1_000_000) { "INVALID_KDF_COST" }
        val salt = ByteArray(16).also(buffer::get)
        val nonce = ByteArray(12).also(buffer::get)
        val ciphertext = data.copyOfRange(HEADER_BYTES, data.size)
        return crypt(Cipher.DECRYPT_MODE, ciphertext, password, salt, nonce, iterations, header)
    }

    private fun crypt(
        mode: Int,
        input: ByteArray,
        password: CharArray,
        salt: ByteArray,
        nonce: ByteArray,
        iterations: Int,
        header: ByteArray
    ): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        val keyBytes = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(mode, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, nonce))
            cipher.updateAAD(header)
            return cipher.doFinal(input)
        } finally {
            keyBytes.fill(0)
        }
    }
}
