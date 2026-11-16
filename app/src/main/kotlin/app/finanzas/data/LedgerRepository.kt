package app.finanzas.data

import androidx.room.withTransaction
import app.finanzas.data.db.CategoryKind
import app.finanzas.data.db.DecisionChoice
import app.finanzas.data.db.DecisionEntity
import app.finanzas.data.db.DecisionTarget
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.Origin
import app.finanzas.data.db.TimeBasis
import app.finanzas.data.db.TransactionEntity
import app.finanzas.data.db.TransferGroupEntity
import app.finanzas.data.db.TransferState
import app.finanzas.data.db.UserOverrideEntity
import app.finanzas.domain.ExpenseCategoryNote
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.TransferPairPlan
import app.finanzas.domain.TransferPairing
import app.finanzas.parser.TxType
import java.time.LocalDateTime
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Values from the manual entry / edit form, already validated by the form layer. */
data class MovementInput(
    val type: TxType,
    val accountId: String,
    val toAccountId: String?,
    val amountMinor: Long,
    val occurredAt: LocalDateTime,
    val categoryId: String?,
    val note: String?,
    val merchant: String? = null,
    val tagIds: Set<String>? = null
)

sealed interface LedgerResult {
    data object Ok : LedgerResult

    data class Invalid(val code: String) : LedgerResult
}

/** Ledger writes. Every user choice is recorded as a decision; edits are recorded as overrides. */
class LedgerRepository(
    private val db: FinanzasDatabase,
    private val restoreLock: Mutex,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() }
) {
    /** [fromRawId]: a Pending evidence item this movement completes; it leaves Pending in the same write. */
    suspend fun createManual(input: MovementInput, fromRawId: String? = null): LedgerResult {
        validate(input, creating = true)?.let { return it }
        val now = clock()
        return write {
            validateAccounts(input)?.let { return@write it }
            validateMovementTags(db, input.tagIds, null)?.let { return@write it }
            if (input.type == TxType.TRANSFER_OUT) {
                val plan = TransferPairing.plan(input.type, input.accountId, input.toAccountId)
                    ?: return@write LedgerResult.Invalid("TRANSFER_ACCOUNTS")
                val outId = newId()
                val inId = newId()
                val groupId = newId()
                db.transactions().insert(manual(outId, input, TxType.TRANSFER_OUT, input.accountId, groupId, now))
                applyMovementTags(db, outId, input.tagIds)
                db.transactions().insert(manual(inId, input, TxType.TRANSFER_IN, plan.inAccountId, groupId, now))
                db.decisions().insertTransferGroup(
                    TransferGroupEntity(groupId, outId, inId, TransferState.CONFIRMED, now)
                )
            } else {
                val id = newId()
                db.transactions().insert(manual(id, input, input.type, input.accountId, null, now))
                applyMovementTags(db, id, input.tagIds)
            }
            fromRawId?.let { decide(DecisionTarget.RAW_MESSAGE, it, DecisionChoice.CONFIRM, 1) }
            LedgerResult.Ok
        }
    }

    /** Applies an edit; captured fields keep their derived originals and gain overrides. */
    suspend fun edit(id: String, input: MovementInput, confirm: Boolean): LedgerResult {
        validate(input, creating = false)?.let { return it }
        return write {
            val current = db.transactions().get(id) ?: return@write LedgerResult.Invalid("NOT_FOUND")
            if (current.transferGroupId != null) return@write LedgerResult.Invalid("TRANSFER_LEG")
            validateAccounts(input)?.let { return@write it }
            validateMovementTags(db, input.tagIds, id)?.let { return@write it }
            val pairing = TransferPairing.plan(input.type, input.accountId, input.toAccountId)
            if (pairing != null && !confirm && current.status != LedgerStatus.CONFIRMED) {
                return@write LedgerResult.Invalid("TRANSFER_PAIR_REQUIRED")
            }
            val now = clock()
            val revision = current.revision + 1
            val groupId = pairing?.let { newId() }
            val updated = edited(current, input, confirm, groupId, now)
            app.finanzas.domain.SplitPolicy.validate(updated, db.classifications().splitsFor(id))?.let {
                return@write LedgerResult.Invalid(it)
            }
            db.decisions().upsertOverride(UserOverrideEntity(id, "merchant", updated.merchant, revision, now))
            overrides(current, updated).forEach { (field, value) ->
                db.decisions().upsertOverride(UserOverrideEntity(id, field, value, revision, now))
            }
            db.transactions().update(updated)
            applyMovementTags(db, id, input.tagIds, revision, now)
            if (pairing != null) {
                insertCounterpart(id, input, pairing, checkNotNull(groupId), now)
            }
            decide(
                DecisionTarget.TRANSACTION,
                id,
                if (confirm) DecisionChoice.CONFIRM else DecisionChoice.EDIT,
                revision
            )
            LedgerResult.Ok
        }
    }

    suspend fun confirm(id: String): LedgerResult = write { confirmPending(db, id, clock, newId) }

    /** IGNORED or DELETED; both legs of a manual transfer change together. A tombstone stays. */
    suspend fun discard(id: String, delete: Boolean): LedgerResult = write {
        val current = db.transactions().get(id) ?: return@write LedgerResult.Invalid("NOT_FOUND")
        val group = current.transferGroupId?.let { db.decisions().groupById(it) }
        val ids = if (group?.state == TransferState.PROPOSED) {
            TransferAutomation(db).decide(group.id, false)
            listOf(id)
        } else {
            group?.let { listOf(it.outTransactionId, it.inTransactionId) } ?: listOf(id)
        }
        val status = if (delete) LedgerStatus.DELETED else LedgerStatus.IGNORED
        val choice = if (delete) DecisionChoice.DELETE else DecisionChoice.IGNORE
        ids.forEach { txId ->
            val tx = db.transactions().get(txId) ?: return@forEach
            val revision = tx.revision + 1
            db.transactions().update(tx.copy(status = status, revision = revision, updatedAtMs = clock()))
            decide(DecisionTarget.TRANSACTION, txId, choice, revision)
        }
        LedgerResult.Ok
    }

    /**
     * Same category on many movements. Transfer legs and movements whose type does not match
     * the category kind are skipped. Each change is an owner edit (override + decision).
     * Returns how many movements changed.
     */
    suspend fun setCategory(ids: Collection<String>, categoryId: String?): Int = write {
        val kind = categoryId?.let { id ->
            db.categories().get(id)?.takeUnless { it.archived }?.kind ?: return@write 0
        }
        ids.distinct().count { id ->
            val tx = db.transactions().get(id)
            val allowed = tx != null &&
                tx.transferGroupId == null &&
                tx.status in setOf(LedgerStatus.CONFIRMED, LedgerStatus.PENDING) &&
                tx.categoryId != categoryId &&
                (kind == null || kind in categoryKindsFor(tx.type))
            if (allowed) {
                val revision = tx.revision + 1
                val now = clock()
                db.decisions().upsertOverride(UserOverrideEntity(id, "categoryId", categoryId, revision, now))
                val note = if (categoryId != null && tx.note == ExpenseCategoryNote.TEXT) null else tx.note
                if (note != tx.note) {
                    db.decisions().upsertOverride(UserOverrideEntity(id, "note", null, revision, now))
                }
                db.transactions().update(
                    tx.copy(categoryId = categoryId, note = note, revision = revision, updatedAtMs = now)
                )
                decide(DecisionTarget.TRANSACTION, id, DecisionChoice.EDIT, revision)
            }
            allowed
        }
    }

    /** Confirms each movement independently; returns how many were confirmed. */
    suspend fun confirmMany(ids: Collection<String>): Int = write {
        ids.distinct().count { confirmPending(db, it, clock, newId) == LedgerResult.Ok }
    }

    suspend fun ignoreRawMessage(rawId: String): LedgerResult = write {
        decide(DecisionTarget.RAW_MESSAGE, rawId, DecisionChoice.IGNORE, 1)
        LedgerResult.Ok
    }

    private suspend fun <T> write(block: suspend () -> T): T = restoreLock.withLock { db.withTransaction { block() } }

    private suspend fun decide(target: DecisionTarget, id: String, choice: DecisionChoice, revision: Int) {
        db.decisions().insert(DecisionEntity(newId(), target, id, choice, null, revision, clock()))
    }

    /** Creating or classifying an own transfer requires a distinct counter-account. */
    private fun validate(input: MovementInput, creating: Boolean): LedgerResult.Invalid? = when {
        input.amountMinor <= 0 -> LedgerResult.Invalid("AMOUNT")
        input.type == TxType.ADJUSTMENT -> LedgerResult.Invalid("TYPE")
        creating && input.type == TxType.TRANSFER_IN -> LedgerResult.Invalid("TYPE")
        (input.type == TxType.TRANSFER_OUT || input.type == TxType.TRANSFER_IN) &&
            TransferPairing.plan(input.type, input.accountId, input.toAccountId) == null ->
            LedgerResult.Invalid("TRANSFER_ACCOUNTS")
        (input.note?.length ?: 0) > MAX_NOTE -> LedgerResult.Invalid("NOTE")
        else -> null
    }

    private suspend fun validateAccounts(input: MovementInput): LedgerResult.Invalid? {
        val source = db.accounts().get(input.accountId)
        if (source == null || !source.owned || source.currency != "COP") return LedgerResult.Invalid("ACCOUNT_REQUIRED")
        if (input.type == TxType.TRANSFER_OUT || input.type == TxType.TRANSFER_IN) {
            val other = input.toAccountId?.let { db.accounts().get(it) }
            if (other == null || !other.owned || other.currency != "COP") {
                return LedgerResult.Invalid("TRANSFER_ACCOUNTS")
            }
        }
        return null
    }

    private fun edited(
        current: TransactionEntity,
        input: MovementInput,
        confirm: Boolean,
        groupId: String?,
        now: Long
    ): TransactionEntity {
        val requestedMinute = LedgerTime.toStorage(input.occurredAt)
        val currentMinute = LedgerTime.toStorage(LedgerTime.fromStorage(current.occurredAt))
        val occurredAt = current.occurredAt.takeIf { requestedMinute == currentMinute } ?: requestedMinute
        val confirmed = confirm || groupId != null
        return current.copy(
            type = input.type,
            accountId = input.accountId,
            amountMinor = input.amountMinor,
            occurredAt = occurredAt,
            timeBasis = if (occurredAt == current.occurredAt) current.timeBasis else TimeBasis.MANUAL,
            categoryId = input.categoryId.takeIf { groupId == null },
            merchant = app.finanzas.parser.MerchantName.normalize(input.merchant),
            note = input.note.takeUnless { input.categoryId != null && it == ExpenseCategoryNote.TEXT },
            status = if (confirmed) LedgerStatus.CONFIRMED else current.status,
            pendingReason = if (confirmed) null else current.pendingReason,
            transferGroupId = groupId,
            revision = current.revision + 1,
            updatedAtMs = now
        )
    }

    private suspend fun insertCounterpart(
        existingId: String,
        input: MovementInput,
        plan: TransferPairPlan,
        groupId: String,
        now: Long
    ) {
        val counterId = newId()
        val counterType = if (plan.existingIsOut) TxType.TRANSFER_IN else TxType.TRANSFER_OUT
        val counterAccount = if (plan.existingIsOut) plan.inAccountId else plan.outAccountId
        db.transactions().insert(manual(counterId, input, counterType, counterAccount, groupId, now))
        db.decisions().insertTransferGroup(
            TransferGroupEntity(
                groupId,
                if (plan.existingIsOut) existingId else counterId,
                if (plan.existingIsOut) counterId else existingId,
                TransferState.CONFIRMED,
                now
            )
        )
    }

    private fun manual(id: String, input: MovementInput, type: TxType, accountId: String, groupId: String?, now: Long) =
        TransactionEntity(
            id = id,
            accountId = accountId,
            type = type,
            amountMinor = input.amountMinor,
            occurredAt = LedgerTime.toStorage(input.occurredAt),
            zoneId = LedgerTime.ZONE_ID,
            timeBasis = TimeBasis.MANUAL,
            status = LedgerStatus.CONFIRMED,
            pendingReason = null,
            categoryId = input.categoryId.takeIf { groupId == null },
            description = null,
            note = input.note,
            merchant = app.finanzas.parser.MerchantName.normalize(input.merchant),
            origin = Origin.MANUAL,
            transferGroupId = groupId,
            derivedAmountMinor = null,
            derivedType = null,
            derivedOccurredAt = null,
            derivedAccountLast4 = null,
            counterpartyLast4 = null,
            revision = 1,
            createdAtMs = now,
            updatedAtMs = now
        )

    private fun overrides(old: TransactionEntity, new: TransactionEntity): List<Pair<String, String?>> = buildList {
        if (old.type != new.type) add("type" to new.type.name)
        if (old.accountId != new.accountId) add("accountId" to new.accountId)
        if (old.amountMinor != new.amountMinor) add("amountMinor" to new.amountMinor.toString())
        if (old.occurredAt != new.occurredAt) add("occurredAt" to new.occurredAt)
        if (old.categoryId != new.categoryId) add("categoryId" to new.categoryId)
        if (old.note != new.note) add("note" to new.note)
        if (old.merchant != new.merchant) add("merchant" to new.merchant)
    }

    private companion object {
        const val MAX_NOTE = 200

        fun categoryKindsFor(type: TxType): Set<CategoryKind> = when (type) {
            TxType.INCOME -> setOf(CategoryKind.INCOME, CategoryKind.ANY)
            TxType.EXPENSE, TxType.REFUND -> setOf(CategoryKind.EXPENSE, CategoryKind.ANY)
            TxType.TRANSFER_OUT, TxType.TRANSFER_IN, TxType.ADJUSTMENT -> emptySet()
        }
    }
}
