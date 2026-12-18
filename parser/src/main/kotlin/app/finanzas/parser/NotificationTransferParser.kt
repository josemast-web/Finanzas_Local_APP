package app.finanzas.parser

import java.time.Instant
import java.time.ZoneId

/**
 * Nequi and Nu notifications. Two screenshot-derived outgoing formats are matched exactly; other
 * wordings are matched by an action verb plus exactly one currency amount (synthetic coverage,
 * not verified bank formats). Only the action and the amount are retained; recipient, merchant,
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
    private val anyAmount = Regex("\\$ ?[0-9](?:[0-9.,]{0,20}[0-9])?")
    private val sent = Regex(
        "\\b(?:enviaste|le enviaste|env[ií]o (?:de plata )?exitoso|transferiste|transferencia exitosa)\\b",
        RegexOption.IGNORE_CASE
    )
    private val received = Regex(
        "\\b(?:recibiste|te (?:envi[oó]|enviaron|lleg[oó])|te llegaron|lleg[oó] plata)\\b",
        RegexOption.IGNORE_CASE
    )
    private val paid = Regex(
        "\\b(?:pagaste|compraste|compra (?:aprobada|exitosa|realizada)|pago (?:exitoso|aprobado))\\b",
        RegexOption.IGNORE_CASE
    )

    /** Failed, requested, scheduled or promotional wording never becomes a movement. */
    private val excluded = Regex(
        "\\b(?:no (?:fue|se pudo|pudimos)|rechaz|fall[oó]|declinad|cancelad|reversad|te (?:pidi[oó]|cobr)|" +
            "solicit|programad|pendiente|hasta|gana|recarga|c[oó]digo|clave|OTP)",
        RegexOption.IGNORE_CASE
    )

    /** A standalone 6-8 digit run may be a security code or reference: never parse around it. */
    private val codeLike = Regex("(?<![0-9.,$])[0-9]{6,8}(?![0-9.,])")

    private val safe = Regex("^(?:Nequi|Nu): (?:Envio de plata exitoso|Enviaste|Recibiste|Pagaste) \\$[0-9.,]+$")

    fun isSafeEvidence(bankId: String, body: String): Boolean =
        bankId in setOf("nequi", "nu") && safe.matches(body) && body.startsWith(prefix(bankId))

    fun sanitize(bankId: String, body: String): SanitizationResult {
        if (body.length > MAX_BODY) return SanitizationResult.MetadataOnly("INPUT_TOO_LARGE")
        if (bankId !in setOf("nequi", "nu")) return SanitizationResult.MetadataOnly("UNSUPPORTED_SANITIZER")
        val input = normalize(body)
        val exact = when (bankId) {
            "nequi" -> nequi.matchEntire(input)
            else -> nu.matchEntire(input)
        }
        if (exact != null) {
            val action = if (bankId == "nequi") "Envio de plata exitoso" else "Enviaste"
            return SanitizationResult.Sanitized("${prefix(bankId)} $action ${exact.groupValues[1].replace(" ", "")}")
        }
        return generic(bankId, input) ?: SanitizationResult.MetadataOnly("UNSUPPORTED_SANITIZER")
    }

    @Suppress("ReturnCount")
    private fun generic(bankId: String, input: String): SanitizationResult.Sanitized? {
        if (excluded.containsMatchIn(input)) return null
        val amounts = anyAmount.findAll(input).map { it.value.replace(" ", "") }.distinct().toList()
        val value = amounts.singleOrNull() ?: return null
        if (codeLike.containsMatchIn(anyAmount.replace(input, ""))) return null
        val actions = listOfNotNull(
            "Enviaste".takeIf { sent.containsMatchIn(input) },
            "Recibiste".takeIf { received.containsMatchIn(input) },
            "Pagaste".takeIf { paid.containsMatchIn(input) }
        )
        val action = actions.singleOrNull() ?: return null
        return SanitizationResult.Sanitized("${prefix(bankId)} $action $value")
    }

    private fun prefix(bankId: String) = if (bankId == "nequi") "Nequi:" else "Nu:"

    private fun normalize(body: String): String = body.replace("\r\n", "\n").replace('\r', '\n')
        .lines().map { it.replace(spaces, " ").trim() }.filter { it.isNotEmpty() }.joinToString("\n")
}

class NotificationTransferParser(override val bankId: String, private val amountFormat: AmountFormat) : BankParser {
    override val version = 2
    private val safe = when (bankId) {
        "nequi" -> Regex("^Nequi: (Envio de plata exitoso|Enviaste|Recibiste|Pagaste) (\\$[0-9.,]+)$")
        "nu" -> Regex("^Nu: (Enviaste|Recibiste|Pagaste) (\\$[0-9.,]+)$")
        else -> error("UNSUPPORTED_BANK")
    }

    override fun canHandle(message: SanitizedMessage): Boolean =
        message.source == CaptureSource.NOTIFICATION && message.bankId == bankId

    override fun parse(message: SanitizedMessage): ParseResult {
        if (!canHandle(message)) return ParseResult.Failure(ParseFailure.UNSUPPORTED_BANK)
        val match = safe.matchEntire(message.body) ?: return ParseResult.Failure(ParseFailure.UNMATCHED_PATTERN)
        val minor = AmountNormalizer.toMinorUnits(match.groupValues[2], amountFormat)
            ?: return ParseResult.Failure(ParseFailure.INVALID_AMOUNT)
        if (minor <= 0) return ParseResult.Failure(ParseFailure.INVALID_AMOUNT)
        val type = when (match.groupValues[1]) {
            "Recibiste" -> TxType.INCOME
            "Pagaste" -> TxType.EXPENSE
            else -> TxType.TRANSFER_OUT
        }
        val occurredAt = Instant.ofEpochMilli(message.sourceTimestampMillis)
            .atZone(ZoneId.of("America/Bogota")).toLocalDateTime()
        return ParseResult.Success(
            ParsedTransaction(
                bank = if (bankId == "nequi") "Nequi" else "Nu",
                type = type,
                amountMinor = minor,
                sourceAccountLast4 = null,
                counterpartyLast4 = null,
                counterpartyKind = if (type == TxType.EXPENSE) CounterpartyKind.MERCHANT else CounterpartyKind.UNKNOWN,
                occurredAt = occurredAt,
                parserVersion = version,
                timeFromSource = true,
                // Generic wordings are synthetic coverage: the owner confirms payments and income.
                requiresReview = type != TxType.TRANSFER_OUT
            )
        )
    }
}
