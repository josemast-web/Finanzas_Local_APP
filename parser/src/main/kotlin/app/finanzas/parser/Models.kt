package app.finanzas.parser

import java.time.LocalDateTime

enum class CaptureSource { SMS, NOTIFICATION, EMAIL }
enum class AmountFormat { US, CO, AUTO_STRICT }
enum class TxType { EXPENSE, INCOME, TRANSFER_OUT, TRANSFER_IN, REFUND, ADJUSTMENT }
enum class CounterpartyKind { ACCOUNT, PHONE, MERCHANT, UNKNOWN }

data class SanitizedMessage(
    val bankId: String,
    val source: CaptureSource,
    val body: String,
    val sourceTimestampMillis: Long,
    val capturedAtMillis: Long,
    val merchant: String? = null
) {
    init {
        require(body.length <= 16_000) { "INPUT_TOO_LARGE" }
        require(sourceTimestampMillis >= 0 && capturedAtMillis >= 0) { "INVALID_SOURCE_TIME" }
    }
}

data class ParsedTransaction(
    val bank: String,
    val type: TxType,
    val amountMinor: Long,
    val sourceAccountLast4: String?,
    val counterpartyLast4: String?,
    val counterpartyKind: CounterpartyKind,
    val occurredAt: LocalDateTime,
    val parserVersion: Int,
    val timeFromSource: Boolean = false,
    val requiresReview: Boolean = false,
    /** Owner-confirmed template: the movement type is certain and may be booked directly. */
    val deterministic: Boolean = false,
    /** Debit card suffix is distinct from the account suffix and needs an explicit owner mapping. */
    val sourceCardLast4: String? = null,
    val merchant: String? = null
)

enum class ParseFailure {
    UNSUPPORTED_BANK,
    UNMATCHED_PATTERN,
    UNSAFE_IDENTIFIER,
    INVALID_AMOUNT,
    INVALID_DATE,

    /** Known income notice without an amount; the owner completes it. */
    MISSING_AMOUNT
}

sealed interface ParseResult {
    data class Success(val transaction: ParsedTransaction) : ParseResult
    data class NotTransaction(val reasonCode: String) : ParseResult
    data class Failure(val reason: ParseFailure) : ParseResult
}

interface BankParser {
    val bankId: String
    val version: Int
    fun canHandle(message: SanitizedMessage): Boolean
    fun parse(message: SanitizedMessage): ParseResult
}
