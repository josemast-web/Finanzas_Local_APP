package app.finanzas.data

import androidx.room.withTransaction
import app.finanzas.data.db.DecisionChoice
import app.finanzas.data.db.DecisionEntity
import app.finanzas.data.db.DecisionTarget
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.TransactionEntity
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Owner-only reversals. Each one adds a decision; earlier decisions are never removed. */
class UndoRepository(
    private val db: FinanzasDatabase,
    private val restoreLock: Mutex,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() }
) {
    /** Ignores several messages in one write; undo and restore stay individual decisions. */
    suspend fun ignoreRawMessages(rawIds: Collection<String>): LedgerResult = write {
        rawIds.distinct().forEach { decideRaw(it, DecisionChoice.IGNORE) }
        LedgerResult.Ok
    }

    /** Owner-only recovery of ignored messages. Capture and reprocessing never call this. */
    suspend fun restoreRawMessages(rawIds: Collection<String>): LedgerResult = write {
        val ignored = rawIds.distinct().filter { db.decisions().lastRawChoice(it) == DecisionChoice.IGNORE }
        ignored.forEach { decideRaw(it, DecisionChoice.EDIT, RESTORED) }
        if (ignored.isEmpty()) LedgerResult.Invalid("NOT_FOUND") else LedgerResult.Ok
    }

    /**
     * Owner-only recovery of an ignored or deleted movement, with both transfer legs together.
     * [LedgerStatus.PENDING] rows keep their reason when discarded, so the reason tells which
     * status to return to. The earlier decision stays in the history.
     */
    suspend fun restore(id: String): LedgerResult = write {
        val current = db.transactions().get(id) ?: return@write LedgerResult.Invalid("NOT_FOUND")
        val group = current.transferGroupId?.let { db.decisions().groupById(it) }
        val rows = (group?.let { listOf(it.outTransactionId, it.inTransactionId) } ?: listOf(id))
            .mapNotNull { db.transactions().get(it) }
        if (rows.any { it.status !in DISCARDED }) return@write LedgerResult.Invalid("UNDO_STALE")
        rows.forEach { tx ->
            val status = if (tx.pendingReason == null) LedgerStatus.CONFIRMED else LedgerStatus.PENDING
            val revision = tx.revision + 1
            db.transactions().update(tx.copy(status = status, revision = revision, updatedAtMs = clock()))
            decide(DecisionTarget.TRANSACTION, tx.id, DecisionChoice.EDIT, revision, RESTORED)
        }
        LedgerResult.Ok
    }

    /** Returns just-confirmed movements to Pending. Skips any row changed after that confirmation. */
    suspend fun undoConfirm(before: List<TransactionEntity>): LedgerResult = write {
        val undone = before.count { old ->
            val current = db.transactions().get(old.id)
            val untouched = current != null &&
                old.status == LedgerStatus.PENDING &&
                current.status == LedgerStatus.CONFIRMED &&
                current.revision == old.revision + 1
            if (untouched) {
                val revision = current.revision + 1
                db.transactions().update(
                    current.copy(
                        accountId = old.accountId,
                        status = old.status,
                        pendingReason = old.pendingReason,
                        revision = revision,
                        updatedAtMs = clock()
                    )
                )
                decide(DecisionTarget.TRANSACTION, old.id, DecisionChoice.EDIT, revision, "UNDO_CONFIRM")
            }
            untouched
        }
        if (undone == before.size) LedgerResult.Ok else LedgerResult.Invalid("UNDO_STALE")
    }

    private suspend fun <T> write(block: suspend () -> T): T = restoreLock.withLock { db.withTransaction { block() } }

    private suspend fun decide(
        target: DecisionTarget,
        id: String,
        choice: DecisionChoice,
        revision: Int,
        reason: String?
    ) {
        db.decisions().insert(DecisionEntity(newId(), target, id, choice, reason, revision, clock()))
    }

    private suspend fun decideRaw(rawId: String, choice: DecisionChoice, reason: String? = null) =
        decide(DecisionTarget.RAW_MESSAGE, rawId, choice, db.decisions().lastRawRevision(rawId) + 1, reason)

    private companion object {
        const val RESTORED = "RESTORED"
        val DISCARDED = setOf(LedgerStatus.IGNORED, LedgerStatus.DELETED)
    }
}
