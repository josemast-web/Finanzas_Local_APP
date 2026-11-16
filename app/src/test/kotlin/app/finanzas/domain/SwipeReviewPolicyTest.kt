package app.finanzas.domain

import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.Origin
import app.finanzas.data.db.PendingReason
import app.finanzas.parser.TxType
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SwipeReviewPolicyTest {
    @Test
    fun accountAndDuplicateReviewCannotConfirmWithGesture() {
        assertTrue(
            SwipeReviewPolicy.canConfirm(LedgerStatus.PENDING, PendingReason.INCOME_REVIEW, TxType.INCOME, "a1", null)
        )
        assertFalse(
            SwipeReviewPolicy.canConfirm(LedgerStatus.PENDING, PendingReason.INCOME_REVIEW, TxType.INCOME, null, null)
        )
        assertFalse(
            SwipeReviewPolicy.canConfirm(
                LedgerStatus.PENDING,
                PendingReason.POSSIBLE_DUPLICATE,
                TxType.EXPENSE,
                "a1",
                null
            )
        )
        assertFalse(
            SwipeReviewPolicy.canConfirm(
                LedgerStatus.PENDING,
                PendingReason.NEEDS_CLASSIFICATION,
                TxType.TRANSFER_OUT,
                "a1",
                null
            )
        )
        assertFalse(
            SwipeReviewPolicy.canConfirm(LedgerStatus.CONFIRMED, PendingReason.INCOME_REVIEW, TxType.INCOME, "a1", null)
        )
    }

    @Test
    fun proposedGroupRequiresPairDecision() {
        assertFalse(
            SwipeReviewPolicy.canConfirm(
                LedgerStatus.PENDING,
                PendingReason.INCOME_REVIEW,
                TxType.INCOME,
                "a1",
                "proposal"
            )
        )
    }

    @Test
    fun ignoreGestureAppliesOnlyToCapturedRows() {
        assertTrue(SwipeReviewPolicy.canIgnore(LedgerStatus.CONFIRMED, Origin.CAPTURED))
        assertTrue(SwipeReviewPolicy.canIgnore(LedgerStatus.PENDING, Origin.IMPORTED))
        assertFalse(SwipeReviewPolicy.canIgnore(LedgerStatus.CONFIRMED, Origin.MANUAL))
    }
}
