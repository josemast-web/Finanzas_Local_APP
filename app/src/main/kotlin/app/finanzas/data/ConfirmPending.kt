package app.finanzas.data

import app.finanzas.data.db.DecisionChoice
import app.finanzas.data.db.DecisionEntity
import app.finanzas.data.db.DecisionTarget
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.LedgerStatus
import app.finanzas.domain.TransferPairing

/** Caller holds the restore lock and a Room transaction. */
internal suspend fun confirmPending(
    db: FinanzasDatabase,
    id: String,
    clock: () -> Long,
    newId: () -> String
): LedgerResult {
    val current = db.transactions().get(id) ?: return LedgerResult.Invalid("NOT_FOUND")
    if (current.status != LedgerStatus.PENDING) return LedgerResult.Invalid("NOT_PENDING")
    if (current.transferGroupId?.let { db.decisions().groupById(it)?.state } ==
        app.finanzas.data.db.TransferState.PROPOSED
    ) {
        return LedgerResult.Invalid("TRANSFER_PAIR_REQUIRED")
    }
    val accountId = current.accountId ?: run {
        val last4 = current.derivedAccountLast4 ?: return LedgerResult.Invalid("ACCOUNT_REQUIRED")
        val bankId = db.evidence().evidenceOf(id).singleOrNull()?.bankId
            ?: return LedgerResult.Invalid("ACCOUNT_REQUIRED")
        db.accounts().findOwnedByLast4(last4)
            .filter { it.bankId == null || it.bankId == bankId }
            .singleOrNull()?.id ?: return LedgerResult.Invalid("ACCOUNT_REQUIRED")
    }
    if (TransferPairing.requiresPair(current.type, current.transferGroupId)) {
        return LedgerResult.Invalid("TRANSFER_PAIR_REQUIRED")
    }
    val revision = current.revision + 1
    val now = clock()
    db.transactions().update(
        current.copy(
            accountId = accountId,
            status = LedgerStatus.CONFIRMED,
            pendingReason = null,
            revision = revision,
            updatedAtMs = now
        )
    )
    db.decisions().insert(
        DecisionEntity(newId(), DecisionTarget.TRANSACTION, id, DecisionChoice.CONFIRM, null, revision, now)
    )
    return LedgerResult.Ok
}
