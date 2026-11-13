package app.finanzas.parser

/** Bounded templates only; merchant is separate from evidence, and bill reference stays transient. */
internal object BancolombiaDebitPurchaseTemplate {
    private const val amount = "(?:\\$|COP)[ \\t]*[0-9.,]+"
    private const val merchant = "[\\p{L}0-9][\\p{L}0-9 .,&'()/#*:+_-]{0,119}"
    private const val date = "[0-9]{2}/[0-9]{2}/[0-9]{4}"
    private const val time = "[0-9]{1,2}:[0-9]{2}"
    private const val footer = "(?:\\.[ \\t]+(?:Si tienes dudas, encu[e\\u00e9]ntranos aqu[i\\u00ed]:|" +
        "\\u00bf?Dudas\\? Ll[a\\u00e1]manos al)[ \\t]+[0-9]{7,20}[ \\t]+o[ \\t]+" +
        "[0-9]{7,20}\\.[ \\t]+Estamos cerca\\.?|\\.)?"
    val raw = Regex(
        "^(?:Bancolombia:[ \\t]+)?Compraste[ \\t]+(?<amount>$amount)[ \\t]+en[ \\t]+(?<merchant>$merchant)" +
            "[ \\t]+con tu T\\.Deb[ \\t]+\\*(?<card>[0-9]{4}),[ \\t]+el[ \\t]+" +
            "(?<date>$date)[ \\t]+a las[ \\t]+(?<time>$time)$footer$",
        RegexOption.IGNORE_CASE
    )
    val sanitized = Regex(
        "^Bancolombia:[ \\t]+Compraste[ \\t]+(?<amount>$amount)[ \\t]+con tu T\\.Deb" +
            "[ \\t]+\\*(?<card>[0-9]{4})[ \\t]+el[ \\t]+(?<date>$date)" +
            "[ \\t]+a las[ \\t]+(?<time>$time)$",
        RegexOption.IGNORE_CASE
    )
}

internal object BancolombiaScheduledBillTemplate {
    private const val amount = "(?:\\$|COP)[ \\t]*[0-9.,]+"
    private const val merchant = "[\\p{L}0-9][\\p{L}0-9 .,&'()/#*:+_-]{0,119}"
    private const val date = "[0-9]{2}/[0-9]{2}/[0-9]{4}"
    private const val footer = "(?:\\.[ \\t]+Inquietudes[ \\t]+[0-9]{7,20}/[0-9]{7,20}\\.|\\.)?"
    val raw = Regex(
        "^Bancolombia[ \\t]+informa pago Factura Programada[ \\t]+(?<merchant>$merchant)" +
            "[ \\t]+Ref[ \\t]+[0-9]{1,24}[ \\t]+por[ \\t]+(?<amount>$amount)" +
            "[ \\t]+desde[ \\t]+Aho\\*(?<src>[0-9]{4})\\.[ \\t]+(?<date>$date)$footer$",
        RegexOption.IGNORE_CASE
    )
    val sanitized = Regex(
        "^Bancolombia:[ \\t]+Factura Programada[ \\t]+(?<amount>$amount)" +
            "[ \\t]+desde[ \\t]+Aho\\*(?<src>[0-9]{4})[ \\t]+el[ \\t]+(?<date>$date)$",
        RegexOption.IGNORE_CASE
    )
}
