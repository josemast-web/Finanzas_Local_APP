package app.finanzas.parser

/**
 * Owner-confirmed Bancolombia income structures. Any Bancolombia SMS that says "recibiste"
 * with an amount and "tu cuenta/tu producto *1234" is income; sender names, keys and phone
 * numbers never leave memory. The international-transfer notice carries no amount, so it is
 * kept as a fixed sentence and parsed as MISSING_AMOUNT for the owner to complete.
 */
internal object BancolombiaIncomeTemplate {
    private const val MAX_BODY = 1_000
    private const val amountText = "\\$ ?[0-9](?:[0-9.,]*[0-9])?"
    private const val dateText = "[0-9]{2}/[0-9]{2}/(?:[0-9]{4}|[0-9]{2})"
    private const val timeText = "[0-9]{1,2}:[0-9]{2}(?::[0-9]{2})?"

    const val INTERNATIONAL_SAFE = "Bancolombia: Transferencia internacional depositada"

    private val bank = Regex("^Bancolombia\\b", RegexOption.IGNORE_CASE)
    private val received = Regex("\\brecibiste\\b", RegexOption.IGNORE_CASE)
    private val amount = Regex(amountText)
    private val account = Regex("\\btu (?:cuenta|producto)[ \\t]+\\*{0,2}([0-9]{4})\\b", RegexOption.IGNORE_CASE)
    private val dateTime = Regex(
        "\\bel[ \\t]+($dateText)(?:[ \\t]+a las)?[ \\t]+($timeText)\\b",
        RegexOption.IGNORE_CASE
    )
    private val international = Regex(
        "^Bancolombia informa que la transferencia internacional fue depositada en tu cuenta " +
            "de manera exitosa\\.?(?:[ \\t].{0,200})?$",
        RegexOption.IGNORE_CASE
    )

    /** Parser-side shape of the sanitized income sentence. */
    val sanitized = Regex(
        "^Bancolombia: Recibiste (?<amount>$amountText) en tu cuenta(?: \\*(?<acct>[0-9]{4}))?" +
            "(?: el (?<date>$dateText) a las (?<time>$timeText))?$"
    )

    fun sanitize(input: String): SanitizationResult.Sanitized? {
        if (input.length > MAX_BODY) return null
        if (input == INTERNATIONAL_SAFE || international.matches(input)) {
            return SanitizationResult.Sanitized(INTERNATIONAL_SAFE)
        }
        if (!bank.containsMatchIn(input) || !received.containsMatchIn(input)) return null
        val value = amount.find(input)?.value?.replace(" ", "") ?: return null
        val last4 = account.find(input)?.groupValues?.get(1) ?: return null
        val whenText = dateTime.find(input)?.let { " el ${it.groupValues[1]} a las ${it.groupValues[2]}" }.orEmpty()
        return SanitizationResult.Sanitized("Bancolombia: Recibiste $value en tu cuenta *$last4$whenText")
    }
}
