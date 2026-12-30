package app.finanzas.backup

import app.finanzas.data.db.CategoryKind
import app.finanzas.data.db.RecurringSeriesEntity
import app.finanzas.data.db.StatementImportEntity
import app.finanzas.domain.NuPlan
import app.finanzas.domain.NuSavings
import app.finanzas.domain.RecurringPayments
import app.finanzas.domain.StatementMapping
import java.time.LocalDate
import java.time.format.DateTimeParseException

internal object PlanningValidation {
    private val sha256 = Regex("[0-9a-f]{64}")
    private const val MAX_ROWS = 1_000_000
    private const val MAX_STATEMENT_LINES = 10_000

    fun validate(s: BackupSnapshot): String? {
        val accounts = s.accounts.filter { it.owned }.mapTo(hashSetOf()) { it.id }
        val categories = s.categories.filter { it.kind != CategoryKind.INCOME }.mapTo(hashSetOf()) { it.id }
        return budgets(s, categories) ?: series(s, accounts) ?: statements(s, accounts) ?: nuPositions(s)
    }

    private fun nuPositions(s: BackupSnapshot): String? {
        val accounts = s.accounts.filter(NuSavings::isNu).mapTo(hashSetOf()) { it.id }
        return when {
            s.nuPositions.size > MAX_ROWS -> "NU_COUNT"
            duplicates(s.nuGoals.map { it.accountId }) -> "NU_GOAL_DUPLICATE"
            s.nuGoals.any { it.accountId !in accounts || !NuPlan.valid(it) } -> "NU_GOAL"
            duplicates(s.nuPositions.map { it.id }) -> "NU_DUPLICATE"
            s.nuPositions.any { it.accountId !in accounts || !NuSavings.valid(it) } -> "NU_POSITION"
            s.nuPositions.groupBy { it.accountId }.values.any { NuSavings.breakdown(null, it) == null } -> "NU_TOTAL"
            else -> null
        }
    }

    private fun budgets(s: BackupSnapshot, categories: Set<String>): String? = when {
        s.budgets.size > MAX_ROWS -> "BUDGET_COUNT"
        duplicates(s.budgets.map { it.id }) || duplicates(s.budgets.map { it.categoryId }) -> "DUP_BUDGET"
        s.budgets.any { it.categoryId !in categories || it.monthlyLimitMinor <= 0 || it.createdAtMs < 0 } -> "BUDGET"
        else -> null
    }

    private fun series(s: BackupSnapshot, accounts: Set<String>): String? = when {
        s.recurringSeries.size > MAX_ROWS -> "RECURRING_COUNT"
        duplicates(s.recurringSeries.map { it.id }) ||
            duplicates(s.recurringSeries.map { it.merchantKey }) -> "DUP_RECURRING"
        s.recurringSeries.any { !validSeries(it, accounts) } -> "RECURRING"
        else -> null
    }

    private fun statements(s: BackupSnapshot, accounts: Set<String>): String? = when {
        s.statementImports.size > MAX_ROWS || s.statementProfiles.size > MAX_ROWS -> "STATEMENT_COUNT"
        duplicates(s.statementImports.map { it.id }) ||
            duplicates(s.statementImports.map { it.accountId to it.fileSha256 }) -> "DUP_STATEMENT"
        duplicates(s.statementProfiles.map { it.accountId }) -> "DUP_PROFILE"
        s.statementImports.any { it.accountId !in accounts || !validStatement(it) } -> "STATEMENT"
        s.statementProfiles.any {
            it.accountId !in accounts || StatementMapping.decode(it.mapping) == null
        } -> "PROFILE"
        else -> null
    }

    private fun validSeries(row: RecurringSeriesEntity, accounts: Set<String>): Boolean {
        val last = date(row.lastOccurredAt) ?: return false
        val due = date(row.nextDueDate) ?: return false
        return row.expectedAmountMinor > 0 &&
            row.cadenceDays in RecurringPayments.MIN_CADENCE..RecurringPayments.MAX_CADENCE &&
            runCatching { last.plusDays(row.cadenceDays.toLong()) }.getOrNull() == due &&
            RecurringPayments.validKey(row.merchantKey, accounts)
    }

    private fun validStatement(row: StatementImportEntity): Boolean {
        val start = date(row.periodStart) ?: return false
        val end = date(row.periodEnd) ?: return false
        val counts = row.counts
        val lines = listOf(counts.matched, counts.missingInApp, counts.amountMismatches, counts.needsReview)
        return start <= end &&
            sha256.matches(row.fileSha256) &&
            row.createdAtMs >= 0 &&
            lines.all { it in 0..MAX_STATEMENT_LINES } &&
            lines.sum() in 1..MAX_STATEMENT_LINES &&
            counts.missingInStatement >= 0 &&
            counts.created in 0..counts.missingInApp
    }

    private fun <T> duplicates(rows: List<T>): Boolean = rows.size != rows.toSet().size

    private fun date(text: String): LocalDate? = try {
        LocalDate.parse(text).takeIf { it.toString() == text }
    } catch (_: DateTimeParseException) {
        null
    }
}
