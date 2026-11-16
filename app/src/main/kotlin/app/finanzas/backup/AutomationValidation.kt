package app.finanzas.backup

import app.finanzas.data.model

internal object AutomationValidation {
    private const val MAX_RULES = 10_000
    private const val MAX_REJECTIONS = 1_000_000
    private const val MAX_NAME = 60
    fun validate(s: BackupSnapshot): String? {
        if (s.rules.size > MAX_RULES || s.rejectedPairs.size > MAX_REJECTIONS) return "AUTOMATION_SIZE"
        if (s.rules.map { it.id }.toSet().size != s.rules.size) return "DUP_RULE"
        if (s.rejectedPairs.map { it.outId to it.inId }.toSet().size != s.rejectedPairs.size) return "DUP_REJECTION"
        val transactions = s.transactions.map { it.id }.toSet()
        if (s.rejectedPairs.any { it.outId !in transactions || it.inId !in transactions || it.outId == it.inId }) {
            return "REJECTION_REFERENCE"
        }
        return rules(s)
    }

    private fun rules(s: BackupSnapshot): String? {
        val categories = s.categories.map { it.id }.toSet()
        val tags = s.tags.map { it.id }.toSet()
        return s.rules.firstNotNullOfOrNull { rule ->
            try {
                val model = rule.model()
                when {
                    rule.name.isBlank() || rule.name.length > MAX_NAME -> "RULE_NAME"
                    model.actions.categoryId?.let { it !in categories } == true -> "RULE_CATEGORY"
                    model.actions.tagIds.any { it !in tags } -> "RULE_TAG"
                    else -> null
                }
            } catch (e: IllegalArgumentException) {
                "RULE_CONTENT"
            } catch (e: IllegalStateException) {
                "RULE_CONTENT"
            }
        }
    }
}
