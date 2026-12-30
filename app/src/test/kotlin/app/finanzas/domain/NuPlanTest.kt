package app.finanzas.domain

import app.finanzas.data.db.NuGoalEntity
import app.finanzas.data.db.NuKind
import app.finanzas.data.db.NuPositionEntity
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class NuPlanTest {
    private val goal = NuGoalEntity("a", "2028-01-05", "2028-12-15", 20_000_000L)
    private val start = LocalDate.parse(goal.firstDate)
    private val target = LocalDate.parse(goal.targetDate)

    @Test
    fun countsOnlyUpcomingDatesAndCapitalWithinTheGoal() {
        val pocket = NuPositionEntity("1", "a", NuKind.POCKET, "Test", 100L, null)
        val cdt = pocket.copy(id = "2", kind = NuKind.CDT, maturity = "2029-01-01")
        val rows = listOf(pocket, cdt, pocket.copy(accountId = "b"))
        val result = NuPlan.project(goal, rows, start)
        assertEquals(12, result?.contributions?.size)
        assertEquals(240_000_100L, result?.capital)
        assertEquals(11, NuPlan.project(goal, rows, start.plusDays(1))?.contributions?.size)
        assertNull(NuPlan.project(goal.copy(monthlyMinor = Long.MAX_VALUE), rows, start))
        assertNull(NuPlan.project(goal.copy(targetDate = "2027-02-29"), rows, start))
    }

    @Test
    fun exampleTermsAlwaysLeaveAtLeastOneWeek() {
        val cutoff = NuPlan.cutoff(target)
        assertEquals(7L, target.toEpochDay() - cutoff.toEpochDay())
        assertEquals(180L, NuPlan.exampleTerm(cutoff.minusDays(200), target, goal.monthlyMinor))
        assertEquals(120L, NuPlan.exampleTerm(cutoff.minusDays(168), target, goal.monthlyMinor))
        assertEquals(60L, NuPlan.exampleTerm(cutoff.minusDays(60), target, goal.monthlyMinor))
        assertNull(NuPlan.exampleTerm(cutoff.minusDays(59), target, goal.monthlyMinor))
        assertNull(NuPlan.exampleTerm(start, target, 1L))
    }
}
