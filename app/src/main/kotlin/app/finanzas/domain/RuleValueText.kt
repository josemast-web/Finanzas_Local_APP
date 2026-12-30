package app.finanzas.domain

import app.finanzas.parser.ManualAmount

/**
 * Converts rule bounds between what the owner types and the stored form. Amounts are stored in
 * minor units and typed in pesos. An unreadable part becomes empty, which the engine rejects.
 */
object RuleValueText {
    /** One text per input: two for a range, one otherwise. */
    fun toTexts(condition: RuleCondition): List<String> {
        val count = if (condition.operator == RuleOperator.RANGE) 2 else 1
        val parts = condition.value.split(',')
        return List(count) { index ->
            val part = parts.getOrNull(index)?.trim().orEmpty()
            if (condition.field == RuleField.AMOUNT) {
                part.toLongOrNull()?.takeIf { it > 0 }?.let(Money::editable).orEmpty()
            } else {
                part
            }
        }
    }

    fun toStored(field: RuleField, texts: List<String>): String = texts.joinToString(",") { text ->
        if (field == RuleField.AMOUNT) {
            ManualAmount.toMinorUnits(text)?.toString().orEmpty()
        } else {
            text.trim()
        }
    }
}
