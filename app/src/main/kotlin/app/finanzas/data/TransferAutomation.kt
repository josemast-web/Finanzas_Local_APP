package app.finanzas.data

import app.finanzas.data.db.DecisionChoice
import app.finanzas.data.db.DecisionEntity
import app.finanzas.data.db.DecisionTarget
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.Origin
import app.finanzas.data.db.PendingReason
import app.finanzas.data.db.RejectedTransferPairEntity
import app.finanzas.data.db.TransactionEntity
import app.finanzas.data.db.TransferGroupEntity
import app.finanzas.data.db.TransferState
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.TransferCandidate
import app.finanzas.domain.TransferPair
import app.finanzas.domain.TransferProposals
import app.finanzas.parser.TxType
import java.util.UUID

/** Called inside the capture/write transaction. Proposals never confirm either leg. */
internal class TransferAutomation(private val db: FinanzasDatabase) {
    suspend fun search(): Int {
        val all = db.backup().transactions()
        val accounts = db.backup().accounts().filter {
            it.owned && it.currency == "COP" && !it.archived
        }.map { it.id }.toSet()
        val rows = eligible(all, accounts)
        val candidates = rows.map {
            TransferCandidate(
                it.id,
                checkNotNull(it.accountId),
                it.type in OUT,
                it.amountMinor,
                LedgerTime.fromStorage(it.occurredAt)
            )
        }
        val rejected = db.automation().rejections().map { TransferPair(it.outId, it.inId) }.toSet()
        val result = TransferProposals.find(candidates, rejected)
        val byId = rows.associateBy { it.id }
        val now = System.currentTimeMillis()
        result.ambiguousIds.forEach { id ->
            val tx = byId.getValue(id)
            db.transactions().update(
                tx.copy(
                    status = LedgerStatus.PENDING,
                    pendingReason = PendingReason.NEEDS_CLASSIFICATION,
                    revision = tx.revision + 1,
                    updatedAtMs = now
                )
            )
        }
        result.pairs.forEach { pair ->
            val id = UUID.randomUUID().toString()
            db.decisions().insertTransferGroup(
                TransferGroupEntity(id, pair.outId, pair.inId, TransferState.PROPOSED, now)
            )
            listOf(pair.outId, pair.inId).forEach { txId ->
                db.transactions().update(byId.getValue(txId).copy(transferGroupId = id, updatedAtMs = now))
            }
        }
        return result.pairs.size
    }

    private suspend fun eligible(all: List<TransactionEntity>, accounts: Set<String>): List<TransactionEntity> {
        val protected = db.backup().overrides().map { it.transactionId }.toSet() +
            db.backup().decisions().filter {
                it.reason?.startsWith("RULE:") != true &&
                    it.reason?.startsWith("TRANSFER_REJECTED:") != true &&
                    it.targetKind == DecisionTarget.TRANSACTION
            }.map { it.targetId }.toSet()
        val excluded = protected + db.classifications().splits().map { it.transactionId }
        val evidenceIds = db.backup().evidence().map { it.transactionId }.toSet()
        return all.filter {
            it.origin != Origin.MANUAL &&
                it.id in evidenceIds &&
                it.accountId in accounts &&
                it.transferGroupId == null &&
                it.id !in excluded &&
                it.status in setOf(LedgerStatus.PENDING, LedgerStatus.CONFIRMED) &&
                it.type in DIRECTIONS
        }
    }

    suspend fun decide(id: String, confirm: Boolean): Boolean {
        val group = db.decisions().groupById(id)?.takeIf { it.state == TransferState.PROPOSED } ?: return false
        val rows =
            listOfNotNull(db.transactions().get(group.outTransactionId), db.transactions().get(group.inTransactionId))
        if (rows.size != 2) return false
        val out = rows[0]
        val inn = rows[1]
        val eligible = rows.all {
            it.status in setOf(LedgerStatus.PENDING, LedgerStatus.CONFIRMED) && it.transferGroupId == id
        }
        val allowed = !confirm || validConfirmation(out, inn)
        if (!eligible || !allowed) return false
        val now = System.currentTimeMillis()
        if (confirm) {
            db.automation().confirmProposal(id)
        } else {
            db.automation().reject(RejectedTransferPairEntity(out.id, inn.id, now))
            db.automation().deleteProposal(id)
        }
        rows.forEach { tx -> applyDecision(tx, id, confirm, tx.id == out.id, now) }
        return true
    }

    private suspend fun validConfirmation(out: TransactionEntity, inn: TransactionEntity): Boolean {
        if (out.amountMinor != inn.amountMinor || out.accountId == inn.accountId) return false
        return listOf(out, inn).all { tx ->
            db.accounts().get(tx.accountId.orEmpty())?.let { it.owned && it.currency == "COP" } == true
        }
    }

    private suspend fun applyDecision(
        tx: TransactionEntity,
        id: String,
        confirm: Boolean,
        outgoing: Boolean,
        now: Long
    ) {
        val type = if (outgoing) TxType.TRANSFER_OUT else TxType.TRANSFER_IN
        db.transactions().update(
            tx.copy(
                type = if (confirm) type else tx.type,
                status = if (confirm) LedgerStatus.CONFIRMED else tx.status,
                pendingReason = if (confirm) null else tx.pendingReason,
                transferGroupId = if (confirm) id else null,
                categoryId = if (confirm) null else tx.categoryId,
                note = tx.note.takeUnless { confirm && it == app.finanzas.domain.ExpenseCategoryNote.TEXT },
                revision = tx.revision + 1,
                updatedAtMs = now
            )
        )
        db.decisions().insert(
            DecisionEntity(
                UUID.randomUUID().toString(),
                DecisionTarget.TRANSACTION,
                tx.id,
                if (confirm) DecisionChoice.CONFIRM else DecisionChoice.EDIT,
                if (confirm) "TRANSFER_CONFIRMED:$id" else "TRANSFER_REJECTED:$id",
                tx.revision + 1,
                now
            )
        )
    }

    companion object {
        private val OUT = setOf(TxType.EXPENSE, TxType.TRANSFER_OUT)
        private val DIRECTIONS = OUT + setOf(TxType.INCOME, TxType.TRANSFER_IN)
    }
}
