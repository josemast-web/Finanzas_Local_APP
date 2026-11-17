package app.finanzas.domain

import app.finanzas.backup.Samples
import app.finanzas.data.db.BudgetEntity
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.CategoryKind
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.TransactionSplitEntity
import app.finanzas.parser.TxType
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlanningTest {
    private val today = LocalDate.of(2026, 10, 31)
    private val parent = CategoryEntity("p", "Parent", CategoryKind.EXPENSE, 0, false, false)
    private val child = parent.copy(id = "c", name = "Child", parentId = parent.id)
    private val other = parent.copy(id = "o", name = "Other")
    private val expense = Samples.tx("split", TxType.EXPENSE, "a1", amount = 200).copy(categoryId = other.id)

    @Test
    fun budgetUsesSplitsChildrenAndOnlyReportableExpenses() {
        val limits = listOf(BudgetEntity("p", parent.id, 100, true, 1), BudgetEntity("c", child.id, 100, true, 1))
        val lines = listOf(
            TransactionSplitEntity("s1", "split", child.id, 80, null, 0),
            TransactionSplitEntity("s2", "split", other.id, 120, null, 1)
        )
        val rows = listOf(
            expense,
            expense.copy(id = "parent", amountMinor = 20, categoryId = parent.id),
            expense.copy(id = "excluded", categoryId = child.id, excludeFromReports = true),
            expense.copy(id = "transfer", categoryId = child.id),
            expense.copy(id = "pending", categoryId = child.id, status = LedgerStatus.PENDING),
            expense.copy(id = "refund", categoryId = child.id, type = TxType.REFUND),
            expense.copy(id = "other-month", categoryId = child.id, occurredAt = "2026-09-30T23:00")
        )
        val (parentBudget, childBudget) =
            BudgetCalculator.progress(today, limits, listOf(parent, child, other), rows, lines, setOf("transfer"))
        assertEquals(100L, parentBudget.spentMinor)
        assertEquals(BudgetStatus.OVER, parentBudget.status)
        assertEquals(0L, parentBudget.dailyAllowanceMinor)
        assertEquals(80L, childBudget.spentMinor)
        assertEquals(BudgetStatus.WARNING, childBudget.status)
        assertEquals(20L, childBudget.dailyAllowanceMinor)
    }

    @Test
    fun lastDayKeepsRemainingAllowanceAndOverflowNeverWraps() {
        val limits = listOf(BudgetEntity("p", parent.id, Long.MAX_VALUE, true, 1))
        val row = expense.copy(categoryId = "p", amountMinor = Long.MAX_VALUE)
        val empty = BudgetCalculator.progress(
            today,
            limits,
            listOf(parent),
            emptyList(),
            emptyList(),
            emptySet()
        ).single()
        assertEquals(Long.MAX_VALUE, empty.dailyAllowanceMinor)
        val overflow = BudgetCalculator.progress(
            today,
            limits,
            listOf(parent),
            listOf(row, row.copy(id = "duplicate", amountMinor = 1)),
            emptyList(),
            emptySet()
        ).single()
        assertNull(overflow.spentMinor)
        assertNull(overflow.dailyAllowanceMinor)
    }

    @Test
    fun recurringUsesMedianBoundsExactSpreadAndNormalizedMerchant() {
        val rows = listOf(occurrence(0), occurrence(26, 110), occurrence(61))
        val found = RecurringPayments.detect(rows).single()
        assertEquals("TIENDA", found.merchantKey)
        assertEquals(30, found.cadenceDays)
        assertEquals(100L, found.expectedAmountMinor)
        assertEquals(today.plusDays(91), found.nextDueDate)
        assertTrue(RecurringPayments.detect(rows.take(2)).isEmpty())
        assertTrue(
            RecurringPayments.detect(
                rows.map {
                    it.copy(
                        date = it.date.minusDays(
                            if (it.date ==
                                today
                            ) {
                                0
                            } else {
                                20
                            }
                        )
                    )
                }
            ).isEmpty()
        )
        assertTrue(
            RecurringPayments.detect(
                rows.map {
                    it.copy(
                        amountMinor = if (it.date ==
                            today
                        ) {
                            111
                        } else {
                            100
                        }
                    )
                }
            ).isEmpty()
        )
        assertTrue(RecurringPayments.detect(rows, setOf("TIENDA")).isEmpty())
    }

    @Test
    fun scheduledBillsNeedTwoRecognizedEventsAndStillRespectCadence() {
        val bill = RecurringOccurrence(null, null, today, 100, scheduledBill = true, accountId = "a")
        val next = bill.copy(date = today.plusDays(35), amountMinor = 110)
        val detected = RecurringPayments.detect(listOf(bill, next)).single()
        assertEquals(35, detected.cadenceDays)
        assertTrue(RecurringPayments.detect(listOf(bill, next.copy(date = today.plusDays(36)))).isEmpty())
        assertTrue(RecurringPayments.detect(listOf(bill, next.copy(scheduledBill = false))).isEmpty())
        assertTrue(RecurringPayments.detect(listOf(bill, next), setOf(detected.merchantKey)).isEmpty())
        val fallback = listOf(occurrence(0), occurrence(30), occurrence(60)).map {
            it.copy(merchant = null, description = "  SERVICIO   FICTICIO ref 12345678 ")
        }
        assertEquals("SERVICIO FICTICIO REF", RecurringPayments.detect(fallback).single().merchantKey)
    }

    private fun occurrence(days: Long, amount: Long = 100) =
        RecurringOccurrence("  Tienda ", null, today.plusDays(days), amount)
}
