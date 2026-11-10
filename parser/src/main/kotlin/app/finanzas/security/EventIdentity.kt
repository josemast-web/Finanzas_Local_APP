package app.finanzas.security

import java.nio.ByteBuffer
import javax.crypto.Mac
import javax.crypto.SecretKey

object EventIdentity {
    // Pass an install-scoped key. Never log the input fields.
    fun fingerprint(
        key: SecretKey,
        source: String,
        sender: String,
        sourceTimestampMillis: Long,
        nativeLocator: String,
        subscriptionScope: String,
        originalBody: String
    ): String {
        require(source == "SMS" || source == "NOTIFICATION") { "INVALID_SOURCE" }
        require(sourceTimestampMillis >= 0) { "INVALID_SOURCE_TIME" }
        require(sender.length <= 256 && nativeLocator.length <= 512) { "INVALID_METADATA" }
        require(subscriptionScope.length <= 128 && originalBody.length <= 16_000) { "INPUT_TOO_LARGE" }
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(key)
        val fields = listOf(
            "finanzas/event/v1",
            source,
            sender,
            sourceTimestampMillis.toString(),
            nativeLocator,
            subscriptionScope,
            originalBody
        )
        for (field in fields) {
            val bytes = field.toByteArray(Charsets.UTF_8)
            try {
                mac.update(ByteBuffer.allocate(4).putInt(bytes.size).array())
                mac.update(bytes)
            } finally {
                bytes.fill(0)
            }
        }
        return "f1:" + mac.doFinal().joinToString("") { "%02x".format(it.toInt() and 255) }
    }
}
