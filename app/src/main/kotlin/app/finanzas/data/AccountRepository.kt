package app.finanzas.data

import androidx.room.withTransaction
import app.finanzas.data.db.AccountDebitCardEntity
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.AccountType
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.CategoryKind
import app.finanzas.data.db.FinanzasDatabase
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class AccountInput(
    val label: String,
    val type: AccountType,
    val bankId: String?,
    val last4: String?,
    val openingBalanceMinor: Long,
    val openingDate: LocalDate,
    val openingAt: LocalDateTime? = null,
    val debitCardLast4s: List<String> = emptyList()
)

/** F04 validation result. A shared last4 is allowed but reported (matching goes to Pending). */
sealed interface AccountSaveResult {
    data class Saved(val sharedLast4: Boolean) : AccountSaveResult

    data class Invalid(val code: String) : AccountSaveResult
}

class AccountRepository(
    private val db: FinanzasDatabase,
    private val restoreLock: Mutex,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() }
) {
    val accounts = db.accounts().observeAll()

    suspend fun save(existingId: String?, input: AccountInput): AccountSaveResult {
        val label = input.label.filterNot { it.isISOControl() }.trim()
        val last4 = input.last4?.trim()?.ifEmpty { null }
        val cards = input.debitCardLast4s.map(String::trim)
        invalid(label, last4, cards, input.openingBalanceMinor)?.let { return it }
        return restoreLock.withLock {
            val shared = last4 != null && db.accounts().findOwnedByLast4(last4).any { it.id != existingId }
            val current = existingId?.let { db.accounts().get(it) }
            val entity = AccountEntity(
                id = current?.id ?: newId(),
                label = label,
                type = input.type,
                owned = true,
                bankId = input.bankId,
                last4 = last4,
                currency = "COP",
                openingBalanceMinor = input.openingBalanceMinor,
                openingDate = input.openingDate.toString(),
                archived = current?.archived ?: false,
                createdAtMs = current?.createdAtMs ?: clock(),
                openingAt = openingAt(input, current).withNano(0).toString(),
                debitCardLast4 = null
            )
            db.withTransaction {
                if (current == null) db.accounts().insert(entity) else db.accounts().update(entity)
                db.accounts().clearDebitCardsFor(entity.id)
                db.accounts().insertDebitCards(cards.map { AccountDebitCardEntity(entity.id, it) })
            }
            val sharedCard = hasSharedCard(cards, entity.id)
            AccountSaveResult.Saved(shared || sharedCard)
        }
    }

    private fun openingAt(input: AccountInput, current: AccountEntity?): LocalDateTime {
        val now = app.finanzas.domain.LedgerTime.fromEpochMillis(clock())
        return input.openingAt ?: when {
            current != null &&
                current.openingDate == input.openingDate.toString() &&
                current.openingBalanceMinor == input.openingBalanceMinor ->
                LocalDateTime.parse(current.openingAt)
            input.openingDate == now.toLocalDate() -> now
            else -> input.openingDate.atStartOfDay()
        }
    }

    private suspend fun hasSharedCard(cards: List<String>, accountId: String): Boolean = cards.any { card ->
        db.accounts().findOwnedByDebitCardLast4(card).any { it.id != accountId }
    }

    private fun invalid(label: String, last4: String?, cards: List<String>, opening: Long): AccountSaveResult.Invalid? =
        when {
            label.isEmpty() || label.length > MAX_LABEL -> AccountSaveResult.Invalid("LABEL")
            last4 != null && !LAST4.matches(last4) -> AccountSaveResult.Invalid("LAST4")
            cards.size > MAX_CARDS || cards.any { !LAST4.matches(it) } || cards.size != cards.distinct().size ->
                AccountSaveResult.Invalid("CARD_LAST4")
            opening < 0 -> AccountSaveResult.Invalid("OPENING")
            else -> null
        }

    /** Accounts are archived, never deleted, so movements keep their reference. */
    suspend fun setArchived(id: String, archived: Boolean) {
        restoreLock.withLock {
            db.accounts().get(id)?.let { db.accounts().update(it.copy(archived = archived)) }
        }
    }

    private companion object {
        const val MAX_LABEL = 40
        const val MAX_CARDS = 10
        val LAST4 = Regex("^[0-9]{4}$")
    }
}

class CategoryRepository(
    private val db: FinanzasDatabase,
    private val restoreLock: Mutex,
    private val newId: () -> String = { UUID.randomUUID().toString() }
) {
    val categories = db.categories().observeAll()

    suspend fun create(name: String, kind: CategoryKind): Boolean {
        val clean = name.filterNot { it.isISOControl() }.trim()
        if (clean.isEmpty() || clean.length > MAX_NAME) return false
        return restoreLock.withLock {
            val order = db.categories().maxSortOrder() + 1
            db.categories().insert(CategoryEntity(newId(), clean, kind, order, archived = false, system = false))
            true
        }
    }

    suspend fun setArchived(category: CategoryEntity, archived: Boolean) {
        restoreLock.withLock { db.categories().update(category.copy(archived = archived)) }
    }

    private companion object {
        const val MAX_NAME = 30
    }
}
