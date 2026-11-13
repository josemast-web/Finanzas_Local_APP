package app.finanzas.data

import androidx.room.withTransaction
import app.finanzas.data.db.DecisionChoice
import app.finanzas.data.db.DecisionEntity
import app.finanzas.data.db.DecisionTarget
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.TagEntity
import app.finanzas.data.db.TransactionEntity
import app.finanzas.data.db.TransactionSplitEntity
import app.finanzas.data.db.TransactionTagEntity
import app.finanzas.data.db.UserOverrideEntity
import app.finanzas.domain.SplitPolicy
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Owner edits share the restore lock and a Room transaction with their audit rows. */
class ClassificationRepository(private val db: FinanzasDatabase, private val restoreLock: Mutex) {
    suspend fun saveTag(id: String?, name: String, archived: Boolean = false): Boolean = write {
        val clean = name.trim()
        if (!app.finanzas.domain.TagPolicy.validName(clean)) return@write false
        val existing = db.classifications().tags()
        if (existing.any {
                it.id != id && it.name.lowercase(Locale.ROOT) == clean.lowercase(Locale.ROOT)
            }
        ) {
            return@write false
        }
        if (id != null && existing.none { it.id == id }) return@write false
        val tag = TagEntity(id ?: UUID.randomUUID().toString(), clean, archived)
        if (id == null) db.classifications().insertTags(listOf(tag)) else db.classifications().updateTag(tag)
        true
    }

    suspend fun exclude(ids: Set<String>, excluded: Boolean): Int = write {
        ids.count { id ->
            val tx = editable(id) ?: return@count false
            if (tx.excludeFromReports == excluded) return@count false
            audit(tx, "excludeFromReports", excluded.toString())
            db.transactions().update(
                tx.copy(
                    excludeFromReports = excluded,
                    revision = tx.revision + 1,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            true
        }
    }

    /** A bulk assignment adds/removes one tag; existing assignments stay intact. */
    suspend fun assignTag(ids: Set<String>, tagId: String, assigned: Boolean): Int = write {
        val tag = db.classifications().tags().firstOrNull { it.id == tagId } ?: return@write 0
        if (assigned && tag.archived) return@write 0
        ids.count { id ->
            val tx = editable(id) ?: return@count false
            val links = db.classifications().links().filter { it.transactionId == id }
            if (links.any { it.tagId == tagId } == assigned) return@count false
            val updatedLinks = links.filter { it.tagId != tagId } +
                if (assigned) listOf(TransactionTagEntity(id, tagId)) else emptyList()
            db.classifications().clearLinks(id)
            db.classifications().insertLinks(updatedLinks)
            audit(tx, "tags", updatedLinks.map { it.tagId }.sorted().joinToString("|"))
            db.transactions().update(tx.copy(revision = tx.revision + 1, updatedAtMs = System.currentTimeMillis()))
            true
        }
    }

    suspend fun saveSplits(id: String, lines: List<TransactionSplitEntity>): LedgerResult = write {
        val tx = editable(id) ?: return@write LedgerResult.Invalid("NOT_FOUND")
        SplitPolicy.validate(tx, lines)?.let { return@write LedgerResult.Invalid(it) }
        val categories = db.backup().categories().associateBy { it.id }
        val retained = db.classifications().splitsFor(id).map { it.categoryId }.toSet()
        if (lines.any { line ->
                line.categoryId?.let {
                    categories[it] == null || (categories[it]?.archived == true && it !in retained)
                } ==
                    true
            }
        ) {
            return@write LedgerResult.Invalid("CATEGORY")
        }
        db.classifications().clearSplits(id)
        db.classifications().insertSplits(lines)
        audit(tx, "splits", "USER_DEFINED")
        db.transactions().update(tx.copy(revision = tx.revision + 1, updatedAtMs = System.currentTimeMillis()))
        LedgerResult.Ok
    }

    private suspend fun editable(id: String) = db.transactions().get(id)?.takeIf {
        it.status in setOf(LedgerStatus.CONFIRMED, LedgerStatus.PENDING)
    }

    private suspend fun audit(tx: TransactionEntity, field: String, value: String?) {
        val now = System.currentTimeMillis()
        db.decisions().upsertOverride(UserOverrideEntity(tx.id, field, value, tx.revision + 1, now))
        db.decisions().insert(
            DecisionEntity(
                UUID.randomUUID().toString(),
                DecisionTarget.TRANSACTION,
                tx.id,
                DecisionChoice.EDIT,
                null,
                tx.revision + 1,
                now
            )
        )
    }

    private suspend fun <T> write(block: suspend () -> T): T = restoreLock.withLock { db.withTransaction { block() } }
}
