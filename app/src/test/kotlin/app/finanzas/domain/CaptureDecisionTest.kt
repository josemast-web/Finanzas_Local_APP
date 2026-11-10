package app.finanzas.domain

import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.PendingReason
import app.finanzas.data.db.TrustState
import app.finanzas.parser.TxType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// CAP-05, DED-04 and docs/02 account resolution: uncertainty stays Pending.
class CaptureDecisionTest {
    private val resolved = AccountMatch.Resolved("a1")

    @Test
    fun accountResolutionNeverPicksFirstOfMany() {
        assertEquals(resolved, AccountResolver.resolve(listOf("a1")))
        assertEquals(AccountMatch.Unresolved, AccountResolver.resolve(emptyList()))
        assertEquals(AccountMatch.Unresolved, AccountResolver.resolve(listOf("a1", "a2")))
    }

    @Test
    fun unknownSourceIsPending() {
        val o = CaptureDecision.decide(TrustState.UNKNOWN_SOURCE, resolved, TxType.EXPENSE, false)
        assertEquals(CaptureOutcome(LedgerStatus.PENDING, PendingReason.UNKNOWN_SOURCE), o)
    }

    @Test
    fun unresolvedDuplicateAndTransferArePending() {
        assertEquals(
            PendingReason.UNRESOLVED_ACCOUNT,
            CaptureDecision.decide(TrustState.ENROLLED_SOURCE, AccountMatch.Unresolved, TxType.EXPENSE, false).reason
        )
        assertEquals(
            PendingReason.POSSIBLE_DUPLICATE,
            CaptureDecision.decide(TrustState.ENROLLED_SOURCE, resolved, TxType.EXPENSE, true).reason
        )
        assertEquals(
            PendingReason.NEEDS_CLASSIFICATION,
            CaptureDecision.decide(TrustState.ENROLLED_SOURCE, resolved, TxType.TRANSFER_OUT, false).reason
        )
    }

    @Test
    fun enrolledResolvedUniqueExpenseIsConfirmed() {
        assertEquals(
            CaptureOutcome(LedgerStatus.CONFIRMED, null),
            CaptureDecision.decide(TrustState.ENROLLED_SOURCE, resolved, TxType.EXPENSE, false)
        )
    }

    @Test
    fun ambiguousPaymentRequiresReviewEvenWithOneAccount() {
        assertEquals(
            CaptureOutcome(LedgerStatus.PENDING, PendingReason.NEEDS_CLASSIFICATION),
            CaptureDecision.decide(TrustState.ENROLLED_SOURCE, resolved, TxType.EXPENSE, false, requiresReview = true)
        )
    }
}
