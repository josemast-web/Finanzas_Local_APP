package app.finanzas.domain

import app.finanzas.parser.TxType

/** es-CO money display from Long minor units, independent of device locale (docs/11 section 5, D15). */
object Money {
    private const val MINOR_PER_UNIT = 100L
    private const val GROUP = 3

    /** "$ 1.234.567" or "$ 1.234.567,50" (minor digits only when nonzero). */
    fun format(minor: Long): String {
        require(minor >= 0) { "NEGATIVE_AMOUNT" }
        val whole = minor / MINOR_PER_UNIT
        val cents = minor % MINOR_PER_UNIT
        val grouped = whole.toString().reversed().chunked(GROUP).joinToString(".").reversed()
        return if (cents == 0L) "$ $grouped" else "$ $grouped,${cents.toString().padStart(2, '0')}"
    }

    /** Sign comes from the movement type, never from the stored amount. */
    fun signed(type: TxType, minor: Long): String = when (type) {
        TxType.EXPENSE -> "-" + format(minor)
        TxType.INCOME, TxType.REFUND -> "+" + format(minor)
        TxType.TRANSFER_OUT, TxType.TRANSFER_IN, TxType.ADJUSTMENT -> format(minor)
    }

    /** Same es-CO text the amount field accepts ("12.000" or "12.000,50"), used to prefill edits. */
    /** Net expense: refunds above expenses turn it into money back, shown with a plus sign. */
    fun netExpense(minor: Long): String? = when {
        minor == Long.MIN_VALUE -> null
        minor > 0 -> "-" + format(minor)
        minor < 0 -> "+" + format(-minor)
        else -> format(0)
    }

    fun editable(minor: Long): String = format(minor).removePrefix("$ ")

    /** Text for TalkBack: plain digits are read as words by the screen reader. */
    fun spoken(minor: Long): String {
        val whole = minor / MINOR_PER_UNIT
        val cents = minor % MINOR_PER_UNIT
        return if (cents == 0L) "$whole pesos" else "$whole pesos con $cents centavos"
    }
}
