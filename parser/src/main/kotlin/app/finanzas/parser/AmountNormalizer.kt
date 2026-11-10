package app.finanzas.parser

object AmountNormalizer {
    private val currencyToken = Regex("""^(?:\$[ \t]*|COP[ \t]*)([0-9.,]+)$""")
    private val us = Regex("""^(?:[0-9]+|[1-9][0-9]{0,2}(?:,[0-9]{3})+)(?:\.[0-9]{1,2})?$""")
    private val co = Regex("""^(?:[0-9]+|[1-9][0-9]{0,2}(?:\.[0-9]{3})+)(?:,[0-9]{1,2})?$""")
    private val ambiguous = Regex("""^[0-9]+[.,][0-9]{3}$""")

    fun toMinorUnits(raw: String, format: AmountFormat): Long? {
        if (raw.length > 96) return null
        val digits = currencyToken.matchEntire(raw.trim())?.groupValues?.get(1) ?: return null
        return when (format) {
            AmountFormat.US -> parse(digits, us, ',', '.')
            AmountFormat.CO -> parse(digits, co, '.', ',')
            AmountFormat.AUTO_STRICT -> {
                if (ambiguous.matches(digits)) return null
                val candidates = listOfNotNull(
                    parse(digits, us, ',', '.'),
                    parse(digits, co, '.', ',')
                ).distinct()
                candidates.singleOrNull()
            }
        }
    }

    private fun parse(value: String, pattern: Regex, grouping: Char, decimal: Char): Long? {
        if (!pattern.matches(value)) return null
        val canonical = value.replace(grouping.toString(), "")
        val parts = canonical.split(decimal)
        val whole = parts[0].toLongOrNull() ?: return null
        val fraction = parts.getOrNull(1)?.padEnd(2, '0')?.toLongOrNull() ?: 0L
        return try {
            Math.addExact(Math.multiplyExact(whole, 100L), fraction)
        } catch (_: ArithmeticException) {
            null
        }
    }
}
