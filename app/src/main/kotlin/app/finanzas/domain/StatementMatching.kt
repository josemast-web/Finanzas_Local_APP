package app.finanzas.domain

import java.time.LocalDate

data class StatementMovement(val id: String, val date: LocalDate, val amountMinor: Long, val debit: Boolean)
data class StatementPair(val line: StatementLine, val movement: StatementMovement)

data class StatementReview(
    val matched: List<StatementPair>,
    val missingInApp: List<StatementLine>,
    val missingInStatement: List<StatementMovement>,
    val amountMismatches: List<StatementPair>,
    val needsReview: List<StatementLine>
)

object StatementMatching {
    fun duplicate(sha256: String, existingHashForAccount: String?): Boolean = sha256 == existingHashForAccount

    fun compare(
        lines: List<StatementLine>,
        confirmed: List<StatementMovement>,
        protected: List<StatementMovement>,
        period: ClosedRange<LocalDate>
    ): StatementReview {
        val ordered = lines.sortedWith(compareBy(StatementLine::date, StatementLine::row))
        val remaining = confirmed.associateBy { it.id }.toMutableMap()
        val matched = exactMatches(ordered, confirmed, remaining)
        val usedRows = matched.mapTo(hashSetOf()) { it.line.row }
        val unmatched = ordered.filter { it.row !in usedRows }
        val mismatches = mismatches(unmatched, remaining.values.toList())
        mismatches.forEach { remaining.remove(it.movement.id) }
        usedRows.addAll(mismatches.map { it.line.row })

        val possible = (protected + remaining.values).groupBy { it.date to it.debit }
        val (needsReview, missing) = unmatched.filter { it.row !in usedRows }.partition { line ->
            nearby(line.date).any { possible[it to line.debit].orEmpty().isNotEmpty() }
        }
        return StatementReview(matched, missing, remaining.values.filter { it.date in period }, mismatches, needsReview)
    }

    private fun exactMatches(
        lines: List<StatementLine>,
        confirmed: List<StatementMovement>,
        remaining: MutableMap<String, StatementMovement>
    ): List<StatementPair> {
        val byKey = confirmed.sortedBy { it.id }
            .groupBy { Triple(it.date, it.amountMinor, it.debit) }
            .mapValues { (_, values) -> ArrayDeque(values) }
        val exact = lines.mapNotNull { line -> take(line, line.date, byKey) }
        val used = exact.mapTo(hashSetOf()) { it.line.row }
        val adjacent = lines.filter { it.row !in used }.mapNotNull { line ->
            take(line, line.date.minusDays(1), byKey) ?: take(line, line.date.plusDays(1), byKey)
        }
        return (exact + adjacent).onEach { remaining.remove(it.movement.id) }
    }

    private fun take(
        line: StatementLine,
        date: LocalDate,
        byKey: Map<Triple<LocalDate, Long, Boolean>, ArrayDeque<StatementMovement>>
    ): StatementPair? = byKey[Triple(date, line.amountMinor, line.debit)]?.removeFirstOrNull()
        ?.let { StatementPair(line, it) }

    private fun mismatches(lines: List<StatementLine>, movements: List<StatementMovement>): List<StatementPair> {
        val byDate = movements.groupBy { it.date to it.debit }
        val linesByDate = lines.groupingBy { it.date to it.debit }.eachCount()
        return lines.mapNotNull { line ->
            val candidates = nearby(line.date).flatMap { byDate[it to line.debit].orEmpty().take(2) }
            val only = candidates.singleOrNull() ?: return@mapNotNull null
            val competitors = nearby(only.date).sumOf { linesByDate[it to only.debit] ?: 0 }
            StatementPair(line, only).takeIf { competitors == 1 && line.amountMinor != only.amountMinor }
        }
    }

    private fun nearby(date: LocalDate) = listOf(date, date.minusDays(1), date.plusDays(1))
}
