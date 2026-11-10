package app.finanzas.parser

import java.time.Instant
import java.time.ZoneId

/**
 * Two screenshot-derived outgoing notification formats. Only the amount is retained; recipient,
 * destination bank and free text never leave memory. Whitespace and line endings are normalized
 * so small rendering differences (CRLF, double spaces, missing title line) still match.
 */
object NotificationTransferMasker {
    private const val MAX_BODY = 16_000
    private const val amount = "\\$ ?[0-9][0-9.,]{0,20}"
    private val nequi = Regex(
        "^(?:Env[ií]o de plata exitoso\\n)?Te contamos que el env[ií]o de plata por ($amount) fue exitoso\\.?" +
            "(?: [^\\n]{0,300})?$",
        RegexOption.IGNORE_CASE
    )
    private val nu = Regex(
        "^Enviaste ($amount)\\nLe enviaste a [\\p{L}* .'-]{1,80} en su (?:cuenta|llave|bolsillo)" +
            "(?: de [\\p{L}0-9 .&-]{1,60})?\\.?$",
        RegexOption.IGNORE_CASE
    )
    private val spaces = Regex("[ \\t\\u00a0]+")
    private val safeNequi = Regex("^Nequi: Envio de plata exitoso (\\$[0-9.,]+)$")
    private val safeNu = Regex("^Nu: Enviaste (\\$[0-9.,]+)$")

    fun isSafeEvidence(bankId: String, body: String): Boolean = when (bankId) {
        "nequi" -> safeNequi.matches(body)
        "nu" -> safeNu.matches(body)
        else -> false
    }

    fun sanitize(bankId: String, body: String): SanitizationResult {
        if (body.length > MAX_BODY) return SanitizationResult.MetadataOnly("INPUT_TOO_LARGE")
        val input = normalize(body)
        val match = when (bankId) {
            "nequi" -> nequi.matchEntire(input)
            "nu" -> nu.matchEntire(input)
            else -> null
        } ?: return SanitizationResult.MetadataOnly("UNSUPPORTED_SANITIZER")
        val prefix = if (bankId == "nequi") "Nequi: Envio de plata exitoso" else "Nu: Enviaste"
        return SanitizationResult.Sanitized("$prefix ${match.groupValues[1].replace(" ", "")}")
    }

    private fun normalize(body: String): String = body.replace("\r\n", "\n").replace('\r', '\n')
        .lines().map { it.replace(spaces, " ").trim() }.filter { it.isNotEmpty() }.joinToString("\n")
}

class NotificationTransferParser(override val bankId: String, private val amountFormat: AmountFormat) : BankParser {
    override val version = 1
    private val safe = when (bankId) {
        "nequi" -> Regex("^Nequi: Envio de plata exitoso (\\$[0-9.,]+)$")
        "nu" -> Regex("^Nu: Enviaste (\\$[0-9.,]+)$")
        else -> error("UNSUPPORTED_BANK")
    }

    override fun canHandle(message: SanitizedMessage): Boolean =
        message.source == CaptureSource.NOTIFICATION && message.bankId == bankId

    override fun parse(message: SanitizedMessage): ParseResult {
        if (!canHandle(message)) return ParseResult.Failure(ParseFailure.UNSUPPORTED_BANK)
        val rawAmount = safe.matchEntire(message.body)?.groupValues?.get(1)
            ?: return ParseResult.Failure(ParseFailure.UNMATCHED_PATTERN)
        val minor = AmountNormalizer.toMinorUnits(rawAmount, amountFormat)
            ?: return ParseResult.Failure(ParseFailure.INVALID_AMOUNT)
        if (minor <= 0) return ParseResult.Failure(ParseFailure.INVALID_AMOUNT)
        val occurredAt = Instant.ofEpochMilli(message.sourceTimestampMillis)
            .atZone(ZoneId.of("America/Bogota")).toLocalDateTime()
        return ParseResult.Success(
            ParsedTransaction(
                bank = if (bankId == "nequi") "Nequi" else "Nu",
                type = TxType.TRANSFER_OUT,
                amountMinor = minor,
                sourceAccountLast4 = null,
                counterpartyLast4 = null,
                counterpartyKind = CounterpartyKind.UNKNOWN,
                occurredAt = occurredAt,
                parserVersion = version,
                timeFromSource = true
            )
        )
    }
}
