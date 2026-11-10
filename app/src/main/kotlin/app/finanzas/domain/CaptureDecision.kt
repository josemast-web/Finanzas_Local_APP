package app.finanzas.domain

import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.PendingReason
import app.finanzas.data.db.TrustState
import app.finanzas.parser.TxType

/** Result of matching a parsed source-account suffix against owned accounts. */
sealed interface AccountMatch {
    data class Resolved(val accountId: String) : AccountMatch

    /** Zero or several accounts share the suffix: never pick the first one (docs/02). */
    data object Unresolved : AccountMatch
}

object AccountResolver {
    fun resolve(candidateIds: List<String>): AccountMatch =
        candidateIds.singleOrNull()?.let { AccountMatch.Resolved(it) } ?: AccountMatch.Unresolved
}

/** Visible note on automatically confirmed expenses until the owner assigns a category. */
object ExpenseCategoryNote {
    const val TEXT = "Falta asignar categoría"
}

data class CaptureOutcome(val status: LedgerStatus, val reason: PendingReason?)

/**
 * Status of a movement created from a parsed capture. A parser Success is not authentication
 * and not confirmation: anything uncertain stays Pending and outside confirmed totals.
 */
object CaptureDecision {
    fun decide(
        trust: TrustState,
        account: AccountMatch,
        type: TxType,
        hasSimilarMovement: Boolean,
        requiresReview: Boolean = false
    ): CaptureOutcome = when {
        trust != TrustState.ENROLLED_SOURCE -> CaptureOutcome(LedgerStatus.PENDING, PendingReason.UNKNOWN_SOURCE)
        account is AccountMatch.Unresolved -> CaptureOutcome(LedgerStatus.PENDING, PendingReason.UNRESOLVED_ACCOUNT)
        hasSimilarMovement -> CaptureOutcome(LedgerStatus.PENDING, PendingReason.POSSIBLE_DUPLICATE)
        type == TxType.INCOME -> CaptureOutcome(LedgerStatus.PENDING, PendingReason.INCOME_REVIEW)
        requiresReview -> CaptureOutcome(LedgerStatus.PENDING, PendingReason.NEEDS_CLASSIFICATION)
        // A transfer may be an own transfer or a payment to a third party: the owner decides.
        type == TxType.TRANSFER_OUT || type == TxType.TRANSFER_IN ->
            CaptureOutcome(LedgerStatus.PENDING, PendingReason.NEEDS_CLASSIFICATION)
        else -> CaptureOutcome(LedgerStatus.CONFIRMED, null)
    }

    /** Window for duplicate candidates around the bank time (docs/02 suggests 10 minutes). */
    const val SIMILAR_WINDOW_MINUTES = 10L
}
