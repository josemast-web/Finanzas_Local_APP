package app.finanzas.parser

/** Reviewed SMS payment: merchant is separate from evidence; support phone stays transient. */
internal object BancolombiaPaymentTemplate {
    private const val amount = "(?:\\$|COP)[ \\t]*[0-9.,]+"
    private const val date = "[0-9]{2}/[0-9]{2}/[0-9]{4}"
    private const val time = "[0-9]{1,2}:[0-9]{2}:[0-9]{2}"
    private const val merchant = "[\\p{L}0-9][\\p{L}0-9 .,&'()/#*:+_-]{0,119}"

    // Footer is optional; accent and opening question mark vary between devices.
    private const val footer = "(?:\\.[ \\t]+\\u00bf?Dudas\\?[ \\t]+Ll[a\\u00e1]manos al[ \\t]+[0-9 ]{7,20}" +
        "(?:[ \\t]+o[ \\t]+[0-9 ]{7,20})?\\." +
        "[ \\t]+Estamos cerca\\.?|\\.)?"

    val raw = Regex(
        "^(?:Bancolombia:[ \\t]+)?Pagaste[ \\t]+(?<amount>$amount)[ \\t]+a[ \\t]+(?<merchant>$merchant)" +
            "[ \\t]+desde tu producto[ \\t]+(?<src>[0-9]{4})[ \\t]+el[ \\t]+" +
            "(?<date>$date)[ \\t]+(?<time>$time)$footer$",
        RegexOption.IGNORE_CASE
    )
    val sanitized = Regex(
        "^Bancolombia:[ \\t]+Pagaste[ \\t]+(?<amount>$amount)[ \\t]+desde tu producto[ \\t]+" +
            "\\*(?<src>[0-9]{4})[ \\t]+el[ \\t]+(?<date>$date)[ \\t]+(?<time>$time)$",
        RegexOption.IGNORE_CASE
    )
}
