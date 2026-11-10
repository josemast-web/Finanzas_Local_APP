package app.finanzas.capture

import androidx.room.withTransaction
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.LedgerStatus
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
                derivedAccountLast4 = parsed.sourceAccountLast4 ?: if (parsed.sourceCardLast4 != null) {
                    db.accounts().get(accountId)?.last4
                } else {
                    null
                },
                updatedAtMs = clock()
            )
        )
        return true
    }

    private suspend fun resolveAccount(parsed: ParsedTransaction, bankId: String?): String? {
        val cardLast4 = parsed.sourceCardLast4
        val accountLast4 = parsed.sourceAccountLast4
        val candidates = when {
            cardLast4 != null -> db.accounts().findOwnedByDebitCardLast4(cardLast4)
                .filter { it.bankId == bankId }
            accountLast4 != null -> db.accounts().findOwnedByLast4(accountLast4)
                .filter { it.bankId == null || it.bankId == bankId }
            else -> emptyList()
        }
        return candidates.singleOrNull()?.id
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
