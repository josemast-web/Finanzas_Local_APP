package app.finanzas.parser

sealed interface SanitizationResult {
    data class Sanitized(val body: String, val sanitizerVersion: Int = 3, val merchant: String? = null) :
        SanitizationResult
    data class Dropped(val reasonCode: String) : SanitizationResult
    data class MetadataOnly(val reasonCode: String) : SanitizationResult
}

internal object TransferTemplate {
    // A known template, not a general bank-message filter.
    private const val core =
        """^(?:Bancolombia:[ \t]+)?Transferiste[ \t]+(?<amount>(?:\$|COP)[ \t]*[0-9.,]+)""" +
            """[ \t]+desde tu cuenta[ \t]+\*(?<src>[0-9X]{4,34})""" +
            """[ \t]+a la cuenta[ \t]+\*(?<dst>[0-9X]{4,34})""" +
            """[ \t]+el[ \t]+(?<date>[0-9]{2}/[0-9]{2}/(?:[0-9]{4}|[0-9]{2}))""" +
            """[ \t]+a las[ \t]+(?<time>[0-9]{1,2}:[0-9]{2})"""

    /** Canonical evidence; a Bre-B key destination is stored only as "una llave". */
    val sanitizedPattern = Regex(
        """^Bancolombia:[ \t]+Transferiste[ \t]+(?<amount>(?:\$|COP)[ \t]*[0-9.,]+)""" +
            """[ \t]+desde tu cuenta[ \t]+\*(?<src>[0-9X]{4,34})""" +
            """[ \t]+a (?:la cuenta[ \t]+\*(?<dst>[0-9X]{4,34})|una llave)""" +
            """[ \t]+el[ \t]+(?<date>[0-9]{2}/[0-9]{2}/(?:[0-9]{4}|[0-9]{2}))""" +
            """[ \t]+a las[ \t]+(?<time>[0-9]{1,2}:[0-9]{2}(?::[0-9]{2})?)$""",
        RegexOption.IGNORE_CASE
    )
    val pattern = Regex(
        core + """(?:\.?""" +
            """(?:[ \t]+\u00bf?Dudas\?[ \t]+Ll[a\u00e1]manos al[ \t]+[0-9 +()-]{5,25}\.""" +
            """[ \t]+Estamos cerca\.)?|\.[ \t]+Con[ \t]+(?:Bre-b|llaves)[ \t]+es de una y gratis\.""" +
            """[ \t]+Dudas al[ \t]+[0-9]{7,20}\.)$""",
        RegexOption.IGNORE_CASE
    )
    val safeIdentifier = Regex("""^(?:[0-9]{4}|X{1,30}[0-9]{4})$""")
    val sourceIdentifier = Regex("""^(?:[0-9]{4,34}|X{1,30}[0-9]{4})$""")
}

object MessageMasker {
    /** Reason for a recognized notice without money movement (card on/off, limits, sign-in). */
    const val SERVICE_NOTICE = "SERVICE_NOTICE"

    /** Explicitly reviewed fixture export only; never used by sanitize or financial parsing. */
    fun maskForFixture(body: String): FixtureBody? = FixtureMask.mask(body)

    private val knownOtp = Regex(
        """^Bancolombia:[ \t]+Tu[ \t]+(?:c[o\u00f3]digo de seguridad|clave din[a\u00e1]mica|OTP)""" +
            """[ \t]+(?:es[ \t]+)?[0-9]{4,8}\.?(?:[ \t]+No lo compartas\.)?$""",
        RegexOption.IGNORE_CASE
    )

    fun sanitize(body: String): SanitizationResult {
        if (body.length > 16_000) return SanitizationResult.MetadataOnly("INPUT_TOO_LARGE")
        val input = body.trim().replace(Regex("""\s+"""), " ")
        if (knownOtp.matches(input)) return SanitizationResult.Dropped("SECURITY_ONLY")
        if (BancolombiaVariants.isServiceNotice(input)) return SanitizationResult.Dropped(SERVICE_NOTICE)
        return recognized(input) ?: transfer(input)
    }

    private fun recognized(input: String): SanitizationResult.Sanitized? = BancolombiaVariants.income(input)
        ?: BancolombiaIncomeTemplate.sanitize(input)
        ?: payment(input)
        ?: additionalExpense(input)
        ?: BancolombiaVariants.payment(input)
        ?: BancolombiaVariants.purchase(input)

    @Suppress("ReturnCount")
    private fun transfer(input: String): SanitizationResult {
        val match = TransferTemplate.pattern.matchEntire(input)
            ?: return BancolombiaVariants.transfer(input) ?: SanitizationResult.MetadataOnly("UNSUPPORTED_SANITIZER")
        val src = match.groups["src"]?.value
            ?: return SanitizationResult.MetadataOnly("MISSING_FIELD")
        val dst = match.groups["dst"]?.value
            ?: return SanitizationResult.MetadataOnly("MISSING_FIELD")
        if (!TransferTemplate.sourceIdentifier.matches(src) ||
            !TransferTemplate.sourceIdentifier.matches(dst)
        ) {
            return SanitizationResult.MetadataOnly("INVALID_IDENTIFIER")
        }
        val amount = match.groups["amount"]?.value
            ?: return SanitizationResult.MetadataOnly("MISSING_FIELD")
        val date = match.groups["date"]?.value
            ?: return SanitizationResult.MetadataOnly("MISSING_FIELD")
        val time = match.groups["time"]?.value
            ?: return SanitizationResult.MetadataOnly("MISSING_FIELD")
        val safe = "Bancolombia: Transferiste $amount desde tu cuenta *${mask(src)} " +
            "a la cuenta *${mask(dst)} el $date a las $time"
        return SanitizationResult.Sanitized(safe)
    }

    private fun mask(value: String): String = "X".repeat(value.length - 4) + value.takeLast(4)

    private fun additionalExpense(input: String): SanitizationResult.Sanitized? =
        debitPurchase(input) ?: scheduledBill(input)

    private fun payment(input: String): SanitizationResult.Sanitized? {
        val rawMatch = BancolombiaPaymentTemplate.raw.matchEntire(input)
        val match = rawMatch
            ?: BancolombiaPaymentTemplate.sanitized.matchEntire(input)
            ?: return null
        val amount = match.groups["amount"]?.value.orEmpty()
        val src = match.groups["src"]?.value.orEmpty()
        val date = match.groups["date"]?.value.orEmpty()
        val time = match.groups["time"]?.value.orEmpty()
        return SanitizationResult.Sanitized(
            "Bancolombia: Pagaste $amount desde tu producto *$src el $date $time",
            merchant = MerchantName.normalize(rawMatch?.groups?.get("merchant")?.value)
        )
    }

    private fun debitPurchase(input: String): SanitizationResult.Sanitized? {
        val rawMatch = BancolombiaDebitPurchaseTemplate.raw.matchEntire(input)
        val match = rawMatch
            ?: BancolombiaDebitPurchaseTemplate.sanitized.matchEntire(input)
            ?: return null
        val amount = match.groups["amount"]?.value.orEmpty()
        val card = match.groups["card"]?.value.orEmpty()
        val date = match.groups["date"]?.value.orEmpty()
        val time = match.groups["time"]?.value.orEmpty()
        return SanitizationResult.Sanitized(
            "Bancolombia: Compraste $amount con tu T.Deb *$card el $date a las $time",
            merchant = MerchantName.normalize(rawMatch?.groups?.get("merchant")?.value)
        )
    }

    private fun scheduledBill(input: String): SanitizationResult.Sanitized? {
        val rawMatch = BancolombiaScheduledBillTemplate.raw.matchEntire(input)
        val match = rawMatch
            ?: BancolombiaScheduledBillTemplate.sanitized.matchEntire(input)
            ?: return null
        val amount = match.groups["amount"]?.value.orEmpty()
        val src = match.groups["src"]?.value.orEmpty()
        val date = match.groups["date"]?.value.orEmpty()
        return SanitizationResult.Sanitized(
            "Bancolombia: Factura Programada $amount desde Aho*$src el $date",
            merchant = MerchantName.normalize(rawMatch?.groups?.get("merchant")?.value)
        )
    }
}
