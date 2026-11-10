package app.finanzas.capture

import app.finanzas.parser.MessageMasker
import app.finanzas.parser.SanitizationResult

/** An enrolled-sender SMS that looks like money but matched no template. Display only. */
data class UnrecognizedSms(val receivedMs: Long, val maskedText: String)

/**
 * Builds the on-demand review list. Text is masked for the screen and never stored, logged or
 * placed in saved state. Security-code messages are skipped entirely.
 */
internal object UnrecognizedSmsFilter {
    const val MAX_ITEMS = 30
    private const val MAX_CHARS = 300
    private const val KEEP_DIGITS = 4
    private val money = Regex("""(?:\$|COP)\s?[0-9]""", RegexOption.IGNORE_CASE)
    private val security = Regex("""\b(?:clave|c[oó]digo|otp|contrase[nñ]a|token)\b""", RegexOption.IGNORE_CASE)
    private val longDigits = Regex("""[0-9]{5,}""")
    private val email = Regex("""\S+@\S+""")
    private val link = Regex("""(?:https?://|www\.)\S+""", RegexOption.IGNORE_CASE)

    fun accept(body: String): Boolean {
        if (!money.containsMatchIn(body) || security.containsMatchIn(body)) return false
        return MessageMasker.sanitize(body) is SanitizationResult.MetadataOnly
    }

    fun mask(body: String): String = body
        .replace(email, "[correo]")
        .replace(link, "[enlace]")
        .replace(longDigits) { "X".repeat(it.value.length - KEEP_DIGITS) + it.value.takeLast(KEEP_DIGITS) }
        .replace(Regex("""\s+"""), " ")
        .trim()
        .take(MAX_CHARS)
}
