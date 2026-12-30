package app.finanzas.data

import androidx.room.withTransaction
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.NuGoalEntity
import app.finanzas.data.db.NuPositionEntity
import app.finanzas.domain.AccountBalance
import app.finanzas.domain.NuPlan
import app.finanzas.domain.NuSavings
import app.finanzas.domain.TimedMovement
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class NuPositionRepository(private val db: FinanzasDatabase, private val restoreLock: Mutex) {
    private val dao = db.nuPositions()
    val positions = dao.observe()
    val goals = dao.observeGoals()

    suspend fun goal(id: String, plan: NuGoalEntity?): Boolean = restoreLock.withLock {
        db.withTransaction {
            val account = db.accounts().get(id) ?: return@withTransaction false
            if (!NuSavings.isNu(account) || account.archived) return@withTransaction false
            if (plan == null) {
                dao.removeGoal(id)
            } else {
                if (id != plan.accountId || !NuPlan.valid(plan)) return@withTransaction false
                dao.saveGoals(listOf(plan))
            }
            true
        }
    }

    /** Validate the live balance and the edited row inside the same transaction as the write. */
    suspend fun change(before: NuPositionEntity?, after: NuPositionEntity?): Boolean = restoreLock.withLock {
        db.withTransaction {
            val target = before ?: after ?: return@withTransaction false
            val account = db.accounts().get(target.accountId) ?: return@withTransaction false
            if (!NuSavings.isNu(account) || account.archived) return@withTransaction false
            val rows = dao.forAccount(account.id)
            if (rows.firstOrNull { it.id == target.id } != before) return@withTransaction false
            if (after == null) {
                dao.remove(target.id)
            } else {
                val next = rows.filterNot { it.id == target.id } + after
                if (!validChange(target, after)) return@withTransaction false
                val available = NuSavings.breakdown(balance(account), next)?.available
                // Allow progressive corrections if a subsequent movement reduced the balance.
                if (available == null && (before == null || after.amountMinor >= before.amountMinor)) {
                    return@withTransaction false
                }
                if (before == null) dao.insert(listOf(after)) else dao.update(after)
            }
            true
        }
    }

    /** A reviewed initial breakdown is all-or-nothing, including retries after an interrupted import. */
    suspend fun initialize(rows: List<NuPositionEntity>, plan: NuGoalEntity): Boolean = restoreLock.withLock {
        db.withTransaction {
            val id = rows.firstOrNull()?.accountId ?: return@withTransaction false
            if (plan.accountId != id || !NuPlan.valid(plan)) return@withTransaction false
            if (dao.goals().any { it.accountId == id }) return@withTransaction false
            val account = db.accounts().get(id) ?: return@withTransaction false
            if (!NuSavings.isNu(account) || account.archived || dao.forAccount(id).isNotEmpty()) {
                return@withTransaction false
            }
            val invalid = rows.any { it.accountId != id || !NuSavings.valid(it) }
            if (invalid || rows.distinctBy { it.id }.size != rows.size) return@withTransaction false
            if (NuSavings.breakdown(balance(account), rows)?.available == null) return@withTransaction false
            dao.insert(rows)
            dao.saveGoals(listOf(plan))
            true
        }
    }

    private fun validChange(target: NuPositionEntity, after: NuPositionEntity): Boolean =
        after.accountId == target.accountId && after.id == target.id && NuSavings.valid(after)

    private suspend fun balance(account: AccountEntity) = AccountBalance.estimate(
        account.openingBalanceMinor,
        account.openingAt,
        dao.confirmed(account.id).map { TimedMovement(it.occurredAt, it.type, it.amountMinor) }
    )
}
