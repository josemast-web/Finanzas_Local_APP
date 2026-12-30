package app.finanzas.parser

/**
 * Strict parser for amounts typed by the owner (es-CO): digits with optional "." grouping and
 * up to two decimals after ",". Same rules as message templates; no rounding or truncation.
 */
object ManualAmount {
    private const val MAX_INPUT_LENGTH = 32

    /** Movement amount: strictly positive. */
    fun toMinorUnits(input: String): Long? = parse(input)?.takeIf { it > 0 }

    /** Account balance: same rules, but zero is a valid balance. */
    fun toBalanceMinorUnits(input: String): Long? = parse(input)?.takeIf { it >= 0 }

    private fun parse(input: String): Long? {
        val text = input.trim()
        if (text.isEmpty() || text.length > MAX_INPUT_LENGTH) return null
        return AmountNormalizer.toMinorUnits("$$text", AmountFormat.CO)
    }
}
