package app.finanzas.data

import app.finanzas.data.db.CategoryKind
import app.finanzas.data.db.DecisionChoice
import app.finanzas.data.db.DecisionEntity
import app.finanzas.data.db.DecisionTarget
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.PendingReason
import app.finanzas.data.db.RawMessageEntity
import app.finanzas.data.db.RuleEntity
import app.finanzas.data.db.TransactionEntity
import app.finanzas.data.db.TransactionTagEntity
import app.finanzas.domain.ExpenseCategoryNote
import app.finanzas.domain.LedgerTime
import app.finanzas.domain.MatchMode
import app.finanzas.domain.RuleEngine
import app.finanzas.domain.RuleInput
import app.finanzas.domain.RuleJson
import app.finanzas.domain.RulePatch
import app.finanzas.domain.UserRule
import java.util.UUID

internal fun RuleEntity.model() = UserRule(
    id,
    priority,
    enabled,
    MatchMode.valueOf(matchMode),
    RuleJson.conditions(conditionsJson),
    RuleJson.actions(actionsJson)
)

/** Caller holds the restore lock and Room transaction, including new-capture inserts. */
internal class RuleApplication(private val db: FinanzasDatabase) {
    suspend fun plan(tx: TransactionEntity, rules: List<RuleEntity>, raw: RawMessageEntity? = null): RulePatch {
        val protected = db.backup().overrides().filter { it.transactionId == tx.id }.map { it.field }.toMutableSet()
        val decisions = db.backup().decisions().filter {
            it.targetKind == DecisionTarget.TRANSACTION &&
                it.targetId == tx.id &&
                it.reason?.startsWith("RULE:") != true
        }
        if (decisions.isNotEmpty()) protected.add("status")
        if (tx.transferGroupId != null ||
            db.classifications().splitsFor(tx.id).isNotEmpty()
        ) {
            protected.add("categoryId")
        }
        if (tx.transferGroupId != null) protected.add("status")
        val source = raw ?: db.evidence().evidenceOf(tx.id).firstOrNull()
        val categories = db.backup().categories().filter { !it.archived }.associateBy { it.id }
        val tags = db.classifications().tags().filter { !it.archived }.map { it.id }.toSet()
        val usable = rules.map { it.model() }.map { r ->
            val cat = categories[r.actions.categoryId]
            val kind = when (tx.type) {
                app.finanzas.parser.TxType.EXPENSE, app.finanzas.parser.TxType.REFUND -> CategoryKind.EXPENSE
                app.finanzas.parser.TxType.INCOME -> CategoryKind.INCOME
                else -> null
            }
            r.copy(
                actions = r.actions.copy(
                    categoryId = cat?.id?.takeIf { kind != null && cat.kind in setOf(kind, CategoryKind.ANY) },
                    tagIds = r.actions.tagIds.intersect(tags)
                )
            )
        }
        return RuleEngine.evaluate(
            RuleInput(
                tx.merchant, tx.description, tx.amountMinor, tx.type, tx.accountId,
                source?.sourceKind?.name, source?.bankId, LedgerTime.fromStorage(tx.occurredAt), protected
            ),
            usable
        )
    }

    suspend fun apply(tx: TransactionEntity, patch: RulePatch): Boolean {
        val a = patch.actions
        val noteProtected = db.backup().overrides().any { it.transactionId == tx.id && it.field == "note" }
        val now = System.currentTimeMillis()
        val updated = tx.copy(
            categoryId = a.categoryId ?: tx.categoryId,
            merchant = a.merchant ?: tx.merchant,
            excludeFromReports = a.excludeFromReports ?: tx.excludeFromReports,
            status = if (a.forcePending) LedgerStatus.PENDING else tx.status,
            pendingReason = if (a.forcePending) PendingReason.NEEDS_CLASSIFICATION else tx.pendingReason,
            note = if (a.categoryId != null && tx.note == ExpenseCategoryNote.TEXT && !noteProtected) null else tx.note
        )
        val existing = db.classifications().links().filter { it.transactionId == tx.id }.map { it.tagId }.toSet()
        val added = a.tagIds - existing
        if (updated == tx && added.isEmpty()) return false
        db.transactions().update(updated.copy(revision = tx.revision + 1, updatedAtMs = now))
        db.classifications().insertLinks(added.map { TransactionTagEntity(tx.id, it) })
        patch.reasons.values.distinct().forEach { reason ->
            db.decisions().insert(
                DecisionEntity(
                    UUID.randomUUID().toString(),
                    DecisionTarget.TRANSACTION,
                    tx.id,
                    DecisionChoice.EDIT,
                    reason,
                    tx.revision + 1,
                    now
                )
            )
        }
        return true
    }
}
