package app.finanzas.parser

/**
 * Additional Bancolombia SMS structures reviewed on the owner's phone (2026-12). Every raw
 * shape is rebuilt into an existing canonical sentence. Names, keys, references, merchants
 * outside the merchant field and full account numbers stay transient. Footers may vary but
 * never contain a currency marker or a security code, so a second amount or an OTP
 * cannot be read by mistake.
 */
internal object BancolombiaVariants {
    private const val AMT_US = "\\$[ \\t]?[0-9](?:[0-9.,]*[0-9])?"
    private const val AMT_ANY = "(?:\\$|COP)[ \\t]*[0-9](?:[0-9.,]*[0-9])?"
    private const val DMY = "[0-9]{2}/[0-9]{2}/(?:[0-9]{4}|[0-9]{2})"
    private const val YMD = "[0-9]{4}/[0-9]{2}/[0-9]{2}"
    private const val DATE = "(?<date>$DMY|$YMD)"
    private const val TIME = "(?<time>[0-9]{1,2}:[0-9]{2}(?::[0-9]{2})?)"
    private const val SRC = "\\*{0,2}(?<src>[0-9X]{4,34})"
    private const val DST = "\\*{0,2}(?<dst>[0-9X]{4,34})"
    private const val ACCT = "\\*{0,2}(?<acct>[0-9]{4})"
    private const val NAME = "[^$\\n]{1,120}?"
    private const val FIRST = "[\\p{L}][\\p{L} .'-]{0,40},?"
    private const val KEY = "[^ $]{1,60}"
    private const val MERCHANT = "(?<merchant>[\\p{L}0-9][\\p{L}0-9 .,&'()/#*:+_-]{0,119}?)"
    private const val NO_CODE = "(?![^$]*\\b(?:c[o\\u00f3]digo|clave|OTP)\\b[^$0-9]{0,20}[0-9]{4,8}\\b)"
    private const val FOOTER = "$NO_CODE(?:[.,]?(?:[ \\t]+[^$]{0,200})?)"
    private const val BANK = "^Bancolombia:?[ \\t]+"

    private fun rx(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

    /** Outgoing transfers: canonical transfer sentence (expense by owner rule). */
    private val transfers = listOf(
        rx(
            "${BANK}le informa Transferencia por (?<amount>$AMT_US) desde cta $SRC a cta $DST\\.[ \\t]+" +
                "$DATE[ \\t]+$TIME$FOOTER$"
        ),
        rx(
            "${BANK}Transferiste (?<amount>$AMT_US)(?: por QR)? (?:desde|de) tu cuenta $SRC (?:a )?la cuenta $DST,?" +
                " el $DATE (?:a las )?$TIME$FOOTER$"
        ),
        rx(
            "$BANK(?:$FIRST )?transferiste (?<amount>$AMT_US) a la llave $KEY desde tu cuenta $SRC a (?<payee>$NAME)" +
                " el $DATE (?:a las )?$TIME$FOOTER$"
        ),
        rx(
            "$BANK(?:$FIRST )?transferiste (?<amount>$AMT_US) de tu producto $SRC a la llave $KEY" +
                "(?: de (?<payee>$NAME))?" +
                " el $DATE (?:a las )?$TIME$FOOTER$"
        ),
        rx(
            "$BANK(?:$FIRST )?pagaste (?<amount>$AMT_US) por codigo QR desde tu cuenta $SRC a la llave $KEY" +
                " el $DATE (?:a las )?$TIME$FOOTER$"
        ),
        rx(
            "^Realizaste una transferencia con QR por (?<amount>$AMT_US),? desde cta $SRC a cta $DST\\.[ \\t]+" +
                "$DATE[ \\t]+$TIME$FOOTER$"
        )
    )

    /** Button payment to a merchant: canonical payment sentence. */
    private val buttonPayment = rx(
        "${BANK}Transferiste (?<amount>$AMT_US) por Boton Bancolombia a $MERCHANT desde (?:tu )?producto " +
            "\\*?(?<src>[0-9]{4})\\.?[ \\t]+(?:el[ \\t]+)?$DATE[ \\t]+$TIME$FOOTER$"
    )

    /** Older debit purchase wording: canonical debit purchase sentence (CO amount format). */
    private val debitPurchase = rx(
        "${BANK}le informa Compra por (?<amount>$AMT_ANY) en $MERCHANT[ \\t]+$TIME\\.[ \\t]+" +
            "(?<date>[0-9]{2}/[0-9]{2}/[0-9]{4})[ \\t]+T\\.Deb[ \\t]+\\*(?<card>[0-9]{4})$FOOTER$"
    )

    /** Income structures: canonical income sentence; owner confirmation is always required. */
    private val incomes = listOf(
        rx(
            "${BANK}te informa recepcion transferencia de $NAME por (?<amount>$AMT_US) en la cuenta $ACCT\\.?" +
                "[ \\t]+$DATE[ \\t]+$TIME$FOOTER$"
        ),
        rx(
            "${BANK}le informa recepcion de pago de $NAME por (?<amount>$AMT_US) en su cuenta [\\p{L}]+\\.?" +
                "[ \\t]+$TIME[ \\t]+$DATE$FOOTER$"
        ),
        rx(
            "${BANK}le informa un Pago de Nomina de $NAME por (?<amount>$AMT_US) en su cuenta [\\p{L} ]{1,20}?\\.?" +
                "[ \\t]+$TIME[ \\t]+$DATE$FOOTER$"
        ),
        rx(
            "${BANK}Recibiste un pago de Nomina de $NAME por (?<amount>$AMT_US) en tu cuenta(?: de [\\p{L}]+| $ACCT)" +
                " el $DATE (?:a las )?$TIME$FOOTER$"
        ),
        rx("${BANK}Recibiste (?<amount>$AMT_US) por QR de $NAME en tu cuenta $ACCT el $DATE (?:a las )?$TIME$FOOTER$"),
        rx(
            "${BANK}Recibiste una transferencia por (?<amount>$AMT_US) de $NAME en tu cuenta $ACCT,?" +
                " el $DATE (?:a las )?$TIME$FOOTER$"
        ),
        rx(
            "${BANK}Recibiste una consignacion por (?<amount>$AMT_US) desde el corresponsal $NAME,?" +
                " el $DATE (?:a las )?$TIME$FOOTER$"
        ),
        rx(
            "$BANK(?:$FIRST )?recibiste una transferencia de $NAME por (?<amount>$AMT_US) en tu cuenta $ACCT" +
                "(?: conectada a la llave $KEY)? el $DATE (?:a las )?$TIME$FOOTER$"
        ),
        rx(
            "^Recibiste una transferencia con QR de $NAME por (?<amount>$AMT_US) en la cta $ACCT\\.[ \\t]+" +
                "$DATE[ \\t]+$TIME$FOOTER$"
        )
    )

    /** Service notices without money movement. They are discarded and never stored. */
    private val notices = listOf(
        rx("$BANK(?:Encendiste|Apagaste) tu tarjeta (?:d[eé]bito|cr[eé]dito) \\*[0-9]{4}\\b[^$]*$"),
        rx("$BANK(?:Genial\\.[ \\t]+)?actualizaste (?:tus|los) topes\\b[^$]*$"),
        rx("${BANK}Listo\\.[ \\t]+Te identificaste\\b[^$]*$"),
        rx("$BANK(?:(?:Listo|Muy bien)[.,][ \\t]+)?Inscribiste\\b[^$]*$"),
        rx("${BANK}Programaste la factura\\b[^$]*$"),
        rx("${BANK}Tu tarjeta (?:d[eé]bito|cr[eé]dito)[^$]{0,40} esta por vencer\\b[^$]*$"),
        rx("${BANK}le informa que realizo una inscripcion\\b[^$]*$")
    )

    fun isServiceNotice(input: String): Boolean = notices.any { it.matches(input) }

    fun income(input: String): SanitizationResult.Sanitized? {
        val match = incomes.firstNotNullOfOrNull { it.matchEntire(input) } ?: return null
        val amount = match.text("amount").replace(" ", "")
        val acct = match.opt("acct")?.let { " *$it" }.orEmpty()
        val date = dmy(match.text("date"))
        return sanitized("Bancolombia: Recibiste $amount en tu cuenta$acct el $date a las ${match.text("time")}")
    }

    fun transfer(input: String): SanitizationResult.Sanitized? {
        val match = transfers.firstNotNullOfOrNull { it.matchEntire(input) } ?: return null
        val src = match.text("src")
        val dst = match.opt("dst")
        if (!TransferTemplate.sourceIdentifier.matches(src)) return null
        if (dst != null && !TransferTemplate.sourceIdentifier.matches(dst)) return null
        val target = dst?.let { "la cuenta *${mask(it)}" } ?: "una llave"
        return sanitized(
            "Bancolombia: Transferiste ${match.text("amount").replace(" ", "")} desde tu cuenta *${mask(src)} " +
                "a $target el ${dmy(match.text("date"))} a las ${match.text("time")}",
            merchant = TransferPayee.abbreviate(match.opt("payee"))
        )
    }

    fun payment(input: String): SanitizationResult.Sanitized? {
        val match = buttonPayment.matchEntire(input) ?: return null
        return sanitized(
            "Bancolombia: Pagaste ${match.text("amount").replace(" ", "")} desde tu producto *${match.text("src")} " +
                "el ${dmy(match.text("date"))} ${match.text("time")}",
            merchant = MerchantName.normalize(match.opt("merchant"))
        )
    }

    fun purchase(input: String): SanitizationResult.Sanitized? {
        val match = debitPurchase.matchEntire(input) ?: return null
        return sanitized(
            "Bancolombia: Compraste ${match.text("amount")} con tu T.Deb *${match.text("card")} " +
                "el ${match.text("date")} a las ${match.text("time")}",
            merchant = MerchantName.normalize(match.opt("merchant"))
        )
    }

    private fun sanitized(body: String, merchant: String? = null) =
        SanitizationResult.Sanitized(body, merchant = merchant)

    /** A group that a given variant does not declare reads as absent. */
    private fun MatchResult.opt(name: String): String? = runCatching { groups[name]?.value }.getOrNull()

    private fun MatchResult.text(name: String): String = opt(name).orEmpty()

    private fun mask(value: String): String = "X".repeat(value.length - SUFFIX) + value.takeLast(SUFFIX)

    /** Reorders yyyy/MM/dd to dd/MM/yyyy; digits are kept, never guessed. */
    private fun dmy(date: String): String = ymd.replace(date, "\${d}/\${m}/\${y}")

    private val ymd = Regex("^(?<y>[0-9]{4})/(?<m>[0-9]{2})/(?<d>[0-9]{2})$")
    private const val SUFFIX = 4
}
