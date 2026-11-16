package app.finanzas.domain

import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.Origin
import app.finanzas.data.db.PendingReason
import app.finanzas.parser.TxType

/** Gestures are shortcuts only for decisions that do not need account or duplicate review. */
object SwipeReviewPolicy {
    fun canConfirm(
        status: LedgerStatus,
        reason: PendingReason?,
        type: TxType,
        accountId: String?,
        transferGroupId: String?
    ): Boolean = status == LedgerStatus.PENDING &&
        reason in setOf(PendingReason.INCOME_REVIEW, PendingReason.IMPORTED_REVIEW) &&
        accountId != null &&
        transferGroupId == null &&
        !TransferPairing.requiresPair(type, transferGroupId)

    fun canIgnore(status: LedgerStatus, origin: Origin): Boolean =
        origin != Origin.MANUAL && status in setOf(LedgerStatus.PENDING, LedgerStatus.CONFIRMED)
}
