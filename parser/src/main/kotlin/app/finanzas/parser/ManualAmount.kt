package app.finanzas.parser

/**
 * Strict parser for amounts typed by the owner (es-CO): digits with optional "." grouping and
 * up to two decimals after ",". Same rules as message templates; no rounding or truncation.
 */
object ManualAmount {
    private const val MAX_INPUT_LENGTH = 32

    fun toMinorUnits(input: String): Long? {
        val text = input.trim()
        if (text.isEmpty() || text.length > MAX_INPUT_LENGTH) return null
        val value = AmountNormalizer.toMinorUnits("$$text", AmountFormat.CO) ?: return null
        return value.takeIf { it > 0 }
    }
}
