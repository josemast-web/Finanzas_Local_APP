package app.finanzas.data

import androidx.room.withTransaction
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.RuleEntity
import app.finanzas.data.db.TransactionEntity
import app.finanzas.domain.RulePatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Preview holds exact rows and rule versions; a stale preview never writes. */
data class RulePreview(val rules: List<RuleEntity>, val rows: List<TransactionEntity>, val patches: List<RulePatch>)

class AutomationRepository(private val db: FinanzasDatabase, private val lock: Mutex) {
    suspend fun save(rule: RuleEntity): Boolean = write {
        if (rule.name.isBlank() || rule.name.length > MAX_NAME) return@write false
        try {
            rule.model()
        } catch (e: IllegalArgumentException) {
            return@write false
        }
        db.automation().saveRule(rule)
        true
    }

    suspend fun delete(id: String) = write { db.automation().deleteRule(id) }

    suspend fun move(id: String, delta: Int) = write {
        val rules = db.automation().rules().toMutableList()
        val index = rules.indexOfFirst { it.id == id }
        val target = index + delta
        if (index !in rules.indices || target !in rules.indices) return@write
        val item = rules.removeAt(index)
        rules.add(target, item)
        rules.forEachIndexed { i, r ->
            db.automation().saveRule(r.copy(priority = i, updatedAtMs = System.currentTimeMillis()))
        }
    }

    suspend fun preview(): RulePreview = write { buildPreview() }

    private suspend fun buildPreview(): RulePreview {
        val rules = db.automation().rules()
        val app = RuleApplication(db)
        val pairs = db.backup().transactions().filter {
            it.status in setOf(LedgerStatus.PENDING, LedgerStatus.CONFIRMED)
        }.map { it to app.plan(it, rules) }.filter { (tx, patch) -> changes(tx, patch) }
        return RulePreview(rules, pairs.map { it.first }, pairs.map { it.second })
    }

    suspend fun apply(preview: RulePreview): Boolean = write {
        if (preview != buildPreview()) return@write false
        val app = RuleApplication(db)
        preview.rows.zip(preview.patches).forEach { (tx, patch) -> app.apply(tx, patch) }
        true
    }

    private suspend fun changes(tx: TransactionEntity, patch: RulePatch): Boolean {
        val a = patch.actions
        val tags = db.classifications().links().filter { it.transactionId == tx.id }.map { it.tagId }.toSet()
        return (a.categoryId != null && a.categoryId != tx.categoryId) ||
            (a.merchant != null && a.merchant != tx.merchant) ||
            (a.excludeFromReports != null && a.excludeFromReports != tx.excludeFromReports) ||
            (a.forcePending && tx.status != LedgerStatus.PENDING) ||
            (a.tagIds - tags).isNotEmpty()
    }

    suspend fun searchTransfers(): Int = write { TransferAutomation(db).search() }
    suspend fun decideTransfer(id: String, confirm: Boolean): Boolean =
        write { TransferAutomation(db).decide(id, confirm) }
    private companion object {
        const val MAX_NAME = 60
    }

    private suspend fun <T> write(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        lock.withLock { db.withTransaction { block() } }
    }
}
