package app.finanzas.parser

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class BancolombiaParser(private val amountFormat: AmountFormat) : BankParser {
    override val bankId = "bancolombia"
    override val version = ParserInfo.BANCOLOMBIA_TRANSFER_OUT_VERSION

    override fun canHandle(message: SanitizedMessage): Boolean =
        message.bankId == bankId && message.body.startsWith("Bancolombia:", ignoreCase = true)

    override fun parse(message: SanitizedMessage): ParseResult {
        if (!canHandle(message)) return ParseResult.Failure(ParseFailure.UNSUPPORTED_BANK)
        if (message.body == BancolombiaIncomeTemplate.INTERNATIONAL_SAFE) {
            return ParseResult.Failure(ParseFailure.MISSING_AMOUNT)
        }
        BancolombiaIncomeTemplate.sanitized.matchEntire(message.body)?.let { return parseIncome(it, message) }
        return if (BancolombiaPaymentTemplate.sanitized.matches(message.body)) {
            if (message.source == CaptureSource.SMS) {
                parsePayment(message.body).withMerchant(message.merchant)
            } else {
                ParseResult.Failure(ParseFailure.UNSUPPORTED_BANK)
            }
        } else if (BancolombiaDebitPurchaseTemplate.sanitized.matches(message.body) &&
            message.source == CaptureSource.SMS
        ) {
            parseDebitPurchase(message.body).withMerchant(message.merchant)
        } else if (BancolombiaScheduledBillTemplate.sanitized.matches(message.body) &&
            message.source == CaptureSource.SMS
        ) {
            parseScheduledBill(message).withMerchant(message.merchant)
        } else {
            val transfer = parseTransfer(message.body)
            if (message.source == CaptureSource.SMS && message.body.contains(" a una llave ", ignoreCase = true)) {
                transfer.withMerchant(TransferPayee.checked(message.merchant))
            } else {
                transfer
            }
        }
    }

    @Suppress("ReturnCount")
    private fun parseTransfer(body: String): ParseResult {
        val match = TransferTemplate.sanitizedPattern.matchEntire(body)
            ?: return ParseResult.Failure(ParseFailure.UNMATCHED_PATTERN)
        val src = match.groups["src"]?.value
            ?: return ParseResult.Failure(ParseFailure.UNMATCHED_PATTERN)
        // A null destination is a Bre-B key transfer; the key itself is never stored.
        val dst = match.groups["dst"]?.value
        if (!TransferTemplate.safeIdentifier.matches(src) ||
            (dst != null && !TransferTemplate.safeIdentifier.matches(dst))
        ) {
            return ParseResult.Failure(ParseFailure.UNSAFE_IDENTIFIER)
        }
        val amount = match.groups["amount"]?.value?.let {
            AmountNormalizer.toMinorUnits(it, amountFormat)
        } ?: return ParseResult.Failure(ParseFailure.INVALID_AMOUNT)
        if (amount <= 0) return ParseResult.Failure(ParseFailure.INVALID_AMOUNT)
        val date = match.groups["date"]?.value
            ?: return ParseResult.Failure(ParseFailure.INVALID_DATE)
        val time = match.groups["time"]?.value
            ?: return ParseResult.Failure(ParseFailure.INVALID_DATE)
        val occurredAt = DateNormalizer.parse(date, time)
            ?: return ParseResult.Failure(ParseFailure.INVALID_DATE)
        return ParseResult.Success(
            ParsedTransaction(
                bank = "Bancolombia",
                // Owner rule: every outgoing Bancolombia transfer is an expense.
                type = TxType.EXPENSE,
                amountMinor = amount,
                sourceAccountLast4 = src.takeLast(4),
                counterpartyLast4 = dst?.takeLast(4),
                counterpartyKind = CounterpartyKind.UNKNOWN,
                occurredAt = occurredAt,
                parserVersion = version,
                deterministic = true
            )
        )
    }

    private fun parsePayment(body: String): ParseResult {
        val match = BancolombiaPaymentTemplate.sanitized.matchEntire(body)
            ?: return ParseResult.Failure(ParseFailure.UNMATCHED_PATTERN)
        val rawAmount = match.groups["amount"]?.value
            ?: return ParseResult.Failure(ParseFailure.INVALID_AMOUNT)
        val amount = AmountNormalizer.toMinorUnits(rawAmount, amountFormat)
            ?: return ParseResult.Failure(ParseFailure.INVALID_AMOUNT)
        if (amount <= 0) return ParseResult.Failure(ParseFailure.INVALID_AMOUNT)
        val src = match.groups["src"]?.value
            ?: return ParseResult.Failure(ParseFailure.UNSAFE_IDENTIFIER)
        val date = match.groups["date"]?.value
            ?: return ParseResult.Failure(ParseFailure.INVALID_DATE)
        val time = match.groups["time"]?.value
            ?: return ParseResult.Failure(ParseFailure.INVALID_DATE)
        val occurredAt = DateNormalizer.parse(date, time)
            ?: return ParseResult.Failure(ParseFailure.INVALID_DATE)
        return ParseResult.Success(
            ParsedTransaction(
                bank = "Bancolombia",
                type = TxType.EXPENSE,
                amountMinor = amount,
                sourceAccountLast4 = src,
                counterpartyLast4 = null,
                counterpartyKind = CounterpartyKind.MERCHANT,
                occurredAt = occurredAt,
                parserVersion = version,
                deterministic = true
            )
        )
    }

    private fun parseDebitPurchase(body: String): ParseResult {
        val match = BancolombiaDebitPurchaseTemplate.sanitized.matchEntire(body)
            ?: return ParseResult.Failure(ParseFailure.UNMATCHED_PATTERN)
        val amount = match.groups["amount"]?.value?.let { AmountNormalizer.toMinorUnits(it, AmountFormat.CO) }
            ?: return ParseResult.Failure(ParseFailure.INVALID_AMOUNT)
        if (amount <= 0) return ParseResult.Failure(ParseFailure.INVALID_AMOUNT)
        val card = match.groups["card"]?.value ?: return ParseResult.Failure(ParseFailure.UNSAFE_IDENTIFIER)
        val date = match.groups["date"]?.value ?: return ParseResult.Failure(ParseFailure.INVALID_DATE)
        val time = match.groups["time"]?.value ?: return ParseResult.Failure(ParseFailure.INVALID_DATE)
        val occurredAt = DateNormalizer.parse(date, time)
            ?: return ParseResult.Failure(ParseFailure.INVALID_DATE)
        return ParseResult.Success(
            ParsedTransaction(
                bank = "Bancolombia", type = TxType.EXPENSE, amountMinor = amount,
                sourceAccountLast4 = null, counterpartyLast4 = null,
                counterpartyKind = CounterpartyKind.MERCHANT, occurredAt = occurredAt,
                parserVersion = version, deterministic = true, sourceCardLast4 = card
            )
        )
    }

    private fun parseScheduledBill(message: SanitizedMessage): ParseResult {
        val match = BancolombiaScheduledBillTemplate.sanitized.matchEntire(message.body)
            ?: return ParseResult.Failure(ParseFailure.UNMATCHED_PATTERN)
        val amount = match.groups["amount"]?.value?.let { AmountNormalizer.toMinorUnits(it, AmountFormat.CO) }
            ?: return ParseResult.Failure(ParseFailure.INVALID_AMOUNT)
        if (amount <= 0) return ParseResult.Failure(ParseFailure.INVALID_AMOUNT)
        val src = match.groups["src"]?.value ?: return ParseResult.Failure(ParseFailure.UNSAFE_IDENTIFIER)
        val date = match.groups["date"]?.value ?: return ParseResult.Failure(ParseFailure.INVALID_DATE)
        val bankDate = DateNormalizer.parse(date, "0:00")?.toLocalDate()
            ?: return ParseResult.Failure(ParseFailure.INVALID_DATE)
        val sourceTime = Instant.ofEpochMilli(message.sourceTimestampMillis)
            .atZone(ZoneId.of("America/Bogota")).toLocalTime().withNano(0)
        return ParseResult.Success(
            ParsedTransaction(
                bank = "Bancolombia", type = TxType.EXPENSE, amountMinor = amount,
                sourceAccountLast4 = src, counterpartyLast4 = null,
                counterpartyKind = CounterpartyKind.MERCHANT,
                occurredAt = LocalDateTime.of(bankDate, sourceTime),
                parserVersion = version, timeFromSource = true, deterministic = true
            )
        )
    }

    /** "Recibiste": income to the named own account; bank time when present, else SMS time. */
    private fun parseIncome(match: MatchResult, message: SanitizedMessage): ParseResult {
        val raw = match.groups["amount"]?.value ?: return ParseResult.Failure(ParseFailure.INVALID_AMOUNT)
        val amount = AmountNormalizer.toMinorUnits(raw, amountFormat)
            ?: return ParseResult.Failure(ParseFailure.INVALID_AMOUNT)
        if (amount <= 0) return ParseResult.Failure(ParseFailure.INVALID_AMOUNT)
        val date = match.groups["date"]?.value
        val time = match.groups["time"]?.value
        val bankTime = if (date != null && time != null) {
            DateNormalizer.parse(date, time) ?: return ParseResult.Failure(ParseFailure.INVALID_DATE)
        } else {
            null
        }
        val occurredAt = bankTime ?: Instant.ofEpochMilli(message.sourceTimestampMillis)
            .atZone(ZoneId.of("America/Bogota")).toLocalDateTime()
        return ParseResult.Success(
            ParsedTransaction(
                bank = "Bancolombia",
                type = TxType.INCOME,
                amountMinor = amount,
                sourceAccountLast4 = match.groups["acct"]?.value,
                counterpartyLast4 = null,
                counterpartyKind = CounterpartyKind.UNKNOWN,
                occurredAt = occurredAt,
                parserVersion = version,
                timeFromSource = bankTime == null,
                requiresReview = true
            )
        )
    }
}

private fun ParseResult.withMerchant(merchant: String?): ParseResult = when (this) {
    is ParseResult.Success -> copy(transaction = transaction.copy(merchant = MerchantName.normalize(merchant)))
    else -> this
}
