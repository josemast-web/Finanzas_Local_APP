package app.finanzas.domain

import app.finanzas.backup.Samples
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.CategoryKind
import app.finanzas.data.db.TransactionSplitEntity
import app.finanzas.parser.TxType
import java.time.YearMonth
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ClassificationTest {
    private val tx = Samples.tx("t", TxType.EXPENSE, "a", amount = 100)
    private fun line(amount: Long, order: Int) =
        TransactionSplitEntity("s$order", tx.id, "c$order", amount, null, order)

    @Test
    fun splitsRequireExactPositiveSumAndCannotOverflowOrSplitTransfers() {
        val valid = listOf(line(40, 0), line(60, 1))
        assertNull(SplitPolicy.validate(tx, valid))
        assertEquals("SPLIT_SUM", SplitPolicy.validate(tx, listOf(line(99, 0))))
        assertEquals("SPLIT_LINE", SplitPolicy.validate(tx, listOf(line(0, 0), line(100, 1))))
        assertEquals("SPLIT_OVERFLOW", SplitPolicy.validate(tx, listOf(line(Long.MAX_VALUE, 0), line(1, 1))))
        assertEquals("SPLIT_TRANSFER", SplitPolicy.validate(tx.copy(type = TxType.TRANSFER_OUT), valid))
        assertEquals("SPLIT_TRANSFER", SplitPolicy.validate(tx.copy(transferGroupId = "group"), valid))
        assertEquals("SPLIT_ORDER", SplitPolicy.validate(tx, listOf(line(100, 1))))
        assertNull(SplitPolicy.validate(tx, emptyList()))
    }

    @Test
    fun exclusionAndSplitsAffectReportsWithoutChangingBalance() {
        val excluded = tx.copy(excludeFromReports = true)
        assertTrue(reportLines(excluded, emptyList()).isEmpty())
        assertEquals(900L, SummaryCalculator.balance(1000, listOf(excluded.type to excluded.amountMinor)))
        val rows = reportLines(tx.copy(categoryId = "ignored"), listOf(line(40, 0), line(60, 1)))
        assertEquals(listOf("c0", "c1"), rows.map { it.categoryId })
        val summary = SummaryCalculator.compute(
            rows.map {
                Movement(it.type, it.amountMinor, it.status, it.categoryId)
            }
        ) as MonthSummary.Ok
        assertEquals(100L, summary.expenseMinor)
        assertEquals(
            0L,
            (
                SummaryCalculator.compute(
                    listOf(Movement(excluded.type, 100, excluded.status, null, true))
                ) as MonthSummary.Ok
                ).expenseMinor
        )
        val chart = ExpenseCharts.build(
            YearMonth.of(2026, 10),
            listOf(ChartMovement(tx.occurredAt, tx.type, tx.status, null, 100, true))
        )
        assertEquals(0L, chart?.totalMinor)
    }

    @Test
    fun hierarchyIsOneLevelSameKindAndAChildCannotBecomeAParent() {
        val parent = CategoryEntity("p", "Principal", CategoryKind.EXPENSE, 1, false, false)
        val child = parent.copy(id = "c", parentId = "p")
        assertTrue(CategoryStyle.valid(child, listOf(parent, child)))
        assertFalse(CategoryStyle.valid(child.copy(parentId = "c"), listOf(parent, child)))
        assertFalse(CategoryStyle.valid(parent.copy(id = "g", parentId = "c"), listOf(parent, child)))
        assertFalse(CategoryStyle.valid(child.copy(kind = CategoryKind.INCOME), listOf(parent, child)))
        assertFalse(
            CategoryStyle.valid(parent.copy(parentId = "other"), listOf(parent, child, parent.copy(id = "other")))
        )
        assertFalse(CategoryStyle.valid(child.copy(colorKey = "dynamic"), listOf(parent, child)))
    }

    @Test
    fun suggestedStyleOnlyAppliesToUntouchedBuiltInCategories() {
        val food = CategoryEntity("cat-food", "Comida", CategoryKind.EXPENSE, 1, false, true)
        assertEquals("Restaurant" to "orange", CategoryStyle.iconOf(food) to CategoryStyle.colorOf(food))
        val chosen = food.copy(iconKey = "Star")
        assertEquals("Star" to "blue", CategoryStyle.iconOf(chosen) to CategoryStyle.colorOf(chosen))
        assertEquals("teal", CategoryStyle.colorOf(food.copy(colorKey = "teal")))
        val own = food.copy(id = "own", system = false)
        assertEquals("ShoppingCart" to "blue", CategoryStyle.iconOf(own) to CategoryStyle.colorOf(own))
        CategoryStyle.icons.forEach { assertTrue(CategoryStyle.valid(own.copy(iconKey = it), emptyList())) }
        assertFalse(CategoryStyle.valid(own.copy(iconKey = "Unknown"), emptyList()))
    }
}
