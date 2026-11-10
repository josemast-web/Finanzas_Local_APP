package app.finanzas.capture

import androidx.room.withTransaction
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.Origin
import app.finanzas.data.db.TransactionEntity
import app.finanzas.data.db.TrustState
import app.finanzas.domain.CaptureDecision
import app.finanzas.domain.ExpenseCategoryNote
import app.finanzas.domain.LedgerTime
import app.finanzas.parser.AmountFormat
import app.finanzas.parser.BancolombiaParser
import app.finanzas.parser.CaptureSource
import app.finanzas.parser.ParseResult
import app.finanzas.parser.ParsedTransaction
import app.finanzas.parser.SanitizedMessage
import java.time.LocalDate
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Applies owner-confirmed SMS rules to Pending captured movements created under older rules.
 * Re-reads only the stored sanitized evidence (never the inbox). Touches a movement only if
 * the owner has not edited it, the current parser marks it deterministic, the account resolves
 * to one owned account, it is not a possible duplicate and (for imports) it is not before the
 * account's opening date. Everything else stays Pending.
 */
class PendingReclassifier(
    private val db: FinanzasDatabase,
    private val restoreLock: Mutex,
    private val clock: () -> Long = System::currentTimeMillis
) {
    suspend fun run(sources: List<EnrolledSource>): Int {
        val formats = sources.filter { it.route == CaptureRoute.SMS }
            .mapNotNull { source -> source.amountFormat?.let { source.key to it } }.toMap()
        if (formats.isEmpty()) return 0
        return restoreLock.withLock {
            db.withTransaction {
                val confirmed = db.transactions().pendingUntouchedCaptures().count { tx -> reclassify(tx, formats) }
                confirmed + db.transactions().annotateUncategorizedAutoExpenses(ExpenseCategoryNote.TEXT, clock())
            }
        }
    }

    @Suppress("ReturnCount")
    private suspend fun reclassify(tx: TransactionEntity, formats: Map<String, AmountFormat>): Boolean {
        val raw = db.evidence().evidenceOf(tx.id).singleOrNull() ?: return false
        val body = raw.sanitizedBody
        val format = raw.sourceKey?.let(formats::get)
        if (raw.sourceKind != CaptureSource.SMS || raw.trust != TrustState.ENROLLED_SOURCE) return false
        if (body == null || format == null) return false
        val message = SanitizedMessage(
            SupportedBanks.BANCOLOMBIA,
            CaptureSource.SMS,
            body,
            raw.sourceTimestampMs,
            raw.capturedAtMs
        )
        val parsed = (BancolombiaParser(format).parse(message) as? ParseResult.Success)?.transaction
            ?.takeIf { it.deterministic } ?: return false
        val accountId = tx.accountId ?: resolveAccount(parsed, raw.bankId) ?: return false
        if (tx.origin == Origin.IMPORTED && isBeforeOpening(accountId, parsed)) return false
        if (hasSimilar(tx.id, accountId, parsed)) return false
        val occurredAt = LedgerTime.toStoragePreservingSeconds(parsed.occurredAt)
        db.transactions().update(
            tx.copy(
                accountId = accountId,
                type = parsed.type,
                amountMinor = parsed.amountMinor,
                occurredAt = occurredAt,
                status = LedgerStatus.CONFIRMED,
                pendingReason = null,
                note = tx.note ?: ExpenseCategoryNote.TEXT,
                derivedAmountMinor = parsed.amountMinor,
                derivedType = parsed.type,
                derivedOccurredAt = occurredAt,
                derivedAccountLast4 = parsed.sourceAccountLast4,
                updatedAtMs = clock()
            )
        )
        return true
    }

    private suspend fun resolveAccount(parsed: ParsedTransaction, bankId: String?): String? {
        val last4 = parsed.sourceAccountLast4 ?: return null
        return db.accounts().findOwnedByLast4(last4)
            .filter { it.bankId == null || it.bankId == bankId }
            .singleOrNull()?.id
    }

    private suspend fun isBeforeOpening(accountId: String, parsed: ParsedTransaction): Boolean {
        val opening = db.accounts().get(accountId)?.openingDate
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return false
        return parsed.occurredAt.toLocalDate().isBefore(opening)
    }

    private suspend fun hasSimilar(excludeId: String, accountId: String, parsed: ParsedTransaction): Boolean =
        db.transactions().findSimilar(
            excludeId = excludeId,
            accountId = accountId,
            type = parsed.type,
            amountMinor = parsed.amountMinor,
            from = LedgerTime.toStorage(parsed.occurredAt.minusMinutes(CaptureDecision.SIMILAR_WINDOW_MINUTES)),
            to = LedgerTime.toStorage(parsed.occurredAt.plusMinutes(CaptureDecision.SIMILAR_WINDOW_MINUTES))
        ).isNotEmpty()
}
