package app.finanzas.domain

import app.finanzas.parser.MerchantName
import app.finanzas.parser.TxType
import java.time.LocalDateTime

enum class MatchMode { ALL, ANY }
enum class RuleField { MERCHANT, DESCRIPTION, AMOUNT, TYPE, ACCOUNT, SOURCE, BANK, DAY_OF_MONTH, DAY_OF_WEEK }
enum class RuleOperator { EQUALS, CONTAINS, STARTS_WITH, MIN, MAX, IN, RANGE }
data class RuleCondition(val field: RuleField, val operator: RuleOperator, val value: String)
data class RuleActions(
    val categoryId: String? = null,
    val merchant: String? = null,
    val tagIds: Set<String> = emptySet(),
    val excludeFromReports: Boolean? = null,
    val forcePending: Boolean = false
)
data class UserRule(
    val id: String,
    val priority: Int,
    val enabled: Boolean,
    val mode: MatchMode,
    val conditions: List<RuleCondition>,
    val actions: RuleActions
)
data class RuleInput(
    val merchant: String?,
    val description: String?,
    val amountMinor: Long,
    val type: TxType,
    val accountId: String?,
    val source: String?,
    val bank: String?,
    val time: LocalDateTime,
    val protectedFields: Set<String> = emptySet()
)
data class RulePatch(val actions: RuleActions, val reasons: Map<String, String>)

/** Matching always uses the original input, never values assigned by a previous rule. */
object RuleEngine {
    fun evaluate(input: RuleInput, rules: List<UserRule>): RulePatch {
        var actions = RuleActions()
        val reasons = linkedMapOf<String, String>()
        rules.filter { it.enabled }.sortedWith(compareBy<UserRule> { it.priority }.thenBy { it.id }).forEach { rule ->
            if (!matchesRule(input, rule)) {
                return@forEach
            }
            fun claim(field: String, present: Boolean): Boolean {
                if (!present) return false
                if (field in input.protectedFields || field in reasons) return false
                reasons[field] = "RULE:${rule.id}"
                return true
            }
            val a = rule.actions
            if (claim("categoryId", a.categoryId != null)) actions = actions.copy(categoryId = a.categoryId)
            if (claim("merchant", a.merchant != null)) actions = actions.copy(merchant = a.merchant)
            if (claim("tags", a.tagIds.isNotEmpty())) actions = actions.copy(tagIds = a.tagIds)
            if (claim("excludeFromReports", a.excludeFromReports != null)) {
                actions = actions.copy(excludeFromReports = a.excludeFromReports)
            }
            if (claim("status", a.forcePending)) actions = actions.copy(forcePending = true)
        }
        return RulePatch(actions, reasons)
    }

    private fun matchesRule(input: RuleInput, rule: UserRule): Boolean {
        val matches = rule.conditions.map { matches(input, it) }
        return matches.isNotEmpty() && if (rule.mode == MatchMode.ALL) matches.all { it } else matches.any { it }
    }

    fun valid(condition: RuleCondition): Boolean {
        val c = condition
        if (c.value.isBlank() || c.value.length > MAX_VALUE) return false
        return when (c.field) {
            RuleField.MERCHANT, RuleField.DESCRIPTION -> c.operator in TEXT_OPERATORS
            RuleField.AMOUNT -> validBounds(c, Long.MAX_VALUE)
            RuleField.DAY_OF_MONTH -> validBounds(c, MAX_MONTH_DAY.toLong())
            RuleField.DAY_OF_WEEK ->
                c.operator == RuleOperator.IN &&
                    c.value.split(',').all { it.toIntOrNull() in 1..MAX_WEEK_DAY }
            RuleField.TYPE -> c.operator == RuleOperator.EQUALS && TxType.entries.any { it.name == c.value }
            else -> c.operator == RuleOperator.EQUALS
        }
    }

    fun valid(actions: RuleActions): Boolean = (actions.categoryId == null || actions.categoryId.isNotBlank()) &&
        (actions.merchant == null || MerchantName.normalize(actions.merchant) == actions.merchant) &&
        actions.tagIds.size <= MAX_TAGS &&
        actions.tagIds.all { it.isNotBlank() }

    private fun matches(i: RuleInput, c: RuleCondition): Boolean {
        if (!valid(c)) return false
        val value = value(i, c.field) ?: return false
        return when (c.operator) {
            RuleOperator.EQUALS -> value.equals(c.value, ignoreCase = true)
            RuleOperator.CONTAINS -> value.contains(c.value, ignoreCase = true)
            RuleOperator.STARTS_WITH -> value.startsWith(c.value, ignoreCase = true)
            RuleOperator.MIN -> value.toLong() >= c.value.toLong()
            RuleOperator.MAX -> value.toLong() <= c.value.toLong()
            RuleOperator.IN -> value in c.value.split(',')
            RuleOperator.RANGE -> bounds(c.value)?.let { value.toLong() in it } == true
        }
    }

    private fun bounds(value: String): LongRange? {
        val parts = value.split(',')
        if (parts.size != 2) return null
        val numbers = parts.mapNotNull { it.toLongOrNull() }
        if (numbers.size != 2) return null
        val (min, max) = numbers
        return (min..max).takeIf { min > 0 && min <= max }
    }

    private fun validBounds(c: RuleCondition, maximum: Long): Boolean = if (c.operator == RuleOperator.RANGE) {
        bounds(c.value)?.let { it.last <= maximum } == true
    } else {
        c.operator in BOUNDS && c.value.toLongOrNull() in 1..maximum
    }

    private fun value(i: RuleInput, field: RuleField): String? = when (field) {
        RuleField.MERCHANT -> i.merchant
        RuleField.DESCRIPTION -> i.description
        RuleField.TYPE -> i.type.name
        RuleField.ACCOUNT -> i.accountId
        RuleField.SOURCE -> i.source
        RuleField.BANK -> i.bank
        RuleField.AMOUNT -> i.amountMinor.toString()
        RuleField.DAY_OF_MONTH -> i.time.dayOfMonth.toString()
        RuleField.DAY_OF_WEEK -> i.time.dayOfWeek.value.toString()
    }

    private const val MAX_VALUE = 200
    private const val MAX_MONTH_DAY = 31
    private const val MAX_WEEK_DAY = 7
    private const val MAX_TAGS = 100
    private val TEXT_OPERATORS = setOf(RuleOperator.EQUALS, RuleOperator.CONTAINS, RuleOperator.STARTS_WITH)
    private val BOUNDS = setOf(RuleOperator.MIN, RuleOperator.MAX)
}
