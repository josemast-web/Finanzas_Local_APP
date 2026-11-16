package app.finanzas.parser

/** Export-only text. It is never valid ingestion evidence and cannot be constructed by :app. */
class FixtureBody internal constructor(val text: String)

internal object FixtureMask {
    private const val MAX_INPUT = 16_000
    private const val MAX_OUTPUT = 300
    private val security = Regex("""\b(?:clave|c[oó]digo|otp|contrase[nñ]a|token)\b""", RegexOption.IGNORE_CASE)
    private val email = Regex("""\S+@\S+""")
    private val link = Regex("""(?:[a-z][a-z0-9+.-]*://|www\.)\S+""", RegexOption.IGNORE_CASE)
    private val whitespace = Regex("""\s+""")

    fun mask(body: String): FixtureBody? {
        if (body.isBlank() || body.length > MAX_INPUT || security.containsMatchIn(body)) return null
        val redacted = body.replace(email, "[correo]").replace(link, "[enlace]")
        val text = buildString {
            redacted.codePoints().forEach { point ->
                if (Character.isDigit(point)) append('X') else appendCodePoint(point)
            }
        }.replace(whitespace, " ").trim().take(MAX_OUTPUT)
        return FixtureBody(text).takeIf { text.isNotBlank() }
    }
}
