package app.finanzas.domain

import app.finanzas.data.db.NuGoalEntity
import app.finanzas.data.db.NuPositionEntity
import java.time.LocalDate
import java.time.format.DateTimeParseException

data class NuProjection(val contributions: List<LocalDate>, val added: Long, val capital: Long)

object NuPlan {
    // Nu's December 2026 published terms. These are scenarios, never a rate or availability promise.
    private val terms = listOf(360L, 270L, 180L, 120L, 90L, 60L)
    private const val MINIMUM_MINOR = 5_000_000L
    private const val BUFFER_DAYS = 7L
    private const val MAX_YEARS = 10L
    private const val EARLIEST = 1900
    private const val LATEST = 2100

    fun cutoff(target: LocalDate, margin: Long = BUFFER_DAYS): LocalDate = target.minusDays(margin)

    fun valid(goal: NuGoalEntity): Boolean = try {
        val start = LocalDate.parse(goal.firstDate)
        val target = LocalDate.parse(goal.targetDate)
        goal.monthlyMinor > 0 &&
            start.year >= EARLIEST &&
            target.year <= LATEST &&
            target in start..start.plusYears(MAX_YEARS)
    } catch (_: DateTimeParseException) {
        false
    }

    fun exampleTerm(start: LocalDate, target: LocalDate, amountMinor: Long, margin: Long = BUFFER_DAYS): Long? {
        if (amountMinor < MINIMUM_MINOR) return null
        return terms.firstOrNull { start.plusDays(it) <= cutoff(target, margin) }
    }

    /** Use only upcoming contributions. Prior plans are not evidence that money was deposited. */
    fun project(goal: NuGoalEntity, rows: List<NuPositionEntity>, today: LocalDate): NuProjection? {
        if (!valid(goal)) return null
        val start = LocalDate.parse(goal.firstDate)
        val target = LocalDate.parse(goal.targetDate)
        val dates = generateSequence(0L) { it + 1 }.map(start::plusMonths)
            .takeWhile { it <= target }.filter { it >= today }.toList()
        val included = rows.filter {
            it.accountId == goal.accountId && (it.maturity == null || it.maturity <= goal.targetDate)
        }
        return try {
            val added = Math.multiplyExact(goal.monthlyMinor, dates.size.toLong())
            val capital = included.fold(added) { total, row -> Math.addExact(total, row.amountMinor) }
            NuProjection(dates, added, capital)
        } catch (_: ArithmeticException) {
            null
        }
    }
}
