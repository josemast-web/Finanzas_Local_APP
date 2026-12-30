package app.finanzas.domain

import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.Origin
import app.finanzas.data.db.TimeBasis
import app.finanzas.data.db.TransactionEntity
import app.finanzas.data.db.TransactionRow
import app.finanzas.parser.TxType
import app.finanzas.ui.ledger.FilterChoice
import app.finanzas.ui.ledger.PendingState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// UI-09: search and filters of Movimientos.
class MovementSearchTest {
    private val coffee = row("1", TxType.EXPENSE, 1_200_000, "Café Ñandú", "Comida")
    private val salary = row("2", TxType.INCOME, 500_000_000, null, null, LedgerStatus.PENDING)
    private val excluded = row("3", TxType.EXPENSE, 90_000, "Tienda", null).let {
        it.copy(tx = it.tx.copy(excludeFromReports = true, accountId = "a2"))
    }
    private val rows = listOf(coffee, salary, excluded)

    private fun ids(filter: MovementFilter) = MovementSearch.apply(rows, filter).map { it.tx.id }

    @Test
    fun accentsCaseAndAmountSeparatorsDoNotMatter() {
        assertEquals(listOf("1"), ids(MovementFilter("cafe nandu")))
        assertEquals(listOf("1"), ids(MovementFilter(" COMIDA ")))
        assertEquals(listOf("1"), ids(MovementFilter("12000")))
        assertEquals(listOf("1"), ids(MovementFilter("12.000")))
        assertEquals(emptyList<String>(), ids(MovementFilter("inexistente")))
    }

    @Test
    fun filtersCombine() {
        assertEquals(listOf("1", "3"), ids(MovementFilter(type = TxType.EXPENSE)))
        assertEquals(listOf("3"), ids(MovementFilter(type = TxType.EXPENSE, accountId = "a2")))
        assertEquals(listOf("2"), ids(MovementFilter(status = LedgerStatus.PENDING)))
        assertEquals(listOf("3"), ids(MovementFilter(excludedOnly = true)))
        assertEquals(listOf("1"), ids(MovementFilter(taggedIds = setOf("1"))))
        assertEquals(emptyList<String>(), ids(MovementFilter(taggedIds = emptySet())))
        assertEquals(listOf("1", "2", "3"), ids(MovementFilter(categoryIds = setOf(null))))
        assertFalse(MovementFilter().narrowed)
        assertTrue(MovementFilter(query = "x").narrowed)
    }

    @Test
    fun savedChoiceRoundTrips() {
        val choice = FilterChoice(true, "a1", TxType.REFUND, LedgerStatus.CONFIRMED, "t1", true)
        assertEquals(choice, FilterChoice.decode(choice.encode()))
        assertEquals(FilterChoice(), FilterChoice.decode(FilterChoice().encode()))
    }

    @Test
    fun badgeCountsOnlyItemsThatNeedADecision() {
        assertEquals(1, PendingState(listOf(salary), emptyList()).actionable)
        assertTrue(PendingState(emptyList(), emptyList()).isEmpty)
    }

    private fun row(
        id: String,
        type: TxType,
        amount: Long,
        merchant: String?,
        category: String?,
        status: LedgerStatus = LedgerStatus.CONFIRMED
    ) = TransactionRow(
        TransactionEntity(
            id = id, accountId = "a1", type = type, amountMinor = amount,
            occurredAt = "2026-11-09T10:00", zoneId = "America/Bogota", timeBasis = TimeBasis.MANUAL,
            status = status, pendingReason = null, categoryId = null, description = null,
            note = null, origin = Origin.MANUAL, transferGroupId = null, derivedAmountMinor = null,
            derivedType = null, derivedOccurredAt = null, derivedAccountLast4 = null,
            counterpartyLast4 = null, revision = 1, createdAtMs = 1, updatedAtMs = 1, merchant = merchant
        ),
        "Ahorros",
        category
    )
}
