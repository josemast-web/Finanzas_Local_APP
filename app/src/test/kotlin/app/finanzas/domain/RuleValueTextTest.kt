package app.finanzas.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// RUL-07: rule amounts are typed in pesos and stored in minor units.
class RuleValueTextTest {
    @Test
    fun pesosBecomeMinorUnitsAndReturnUnchanged() {
        assertEquals("5000000", RuleValueText.toStored(RuleField.AMOUNT, listOf("50.000")))
        val range = RuleCondition(
            RuleField.AMOUNT,
            RuleOperator.RANGE,
            RuleValueText.toStored(RuleField.AMOUNT, listOf("50.000", "80.000,50"))
        )
        assertEquals("5000000,8000050", range.value)
        assertTrue(RuleEngine.valid(range))
        assertEquals(range.value, RuleValueText.toStored(RuleField.AMOUNT, RuleValueText.toTexts(range)))
    }

    @Test
    fun unreadableAmountsNeverBecomeARule() {
        listOf("", "0", "1.23.4", "abc", "-5").forEach { text ->
            val stored = RuleValueText.toStored(RuleField.AMOUNT, listOf(text))
            assertFalse(RuleEngine.valid(RuleCondition(RuleField.AMOUNT, RuleOperator.MIN, stored)), text)
        }
    }

    @Test
    fun daysStayAsTyped() {
        assertEquals("1,15", RuleValueText.toStored(RuleField.DAY_OF_MONTH, listOf("1", "15")))
        val range = RuleCondition(RuleField.DAY_OF_MONTH, RuleOperator.RANGE, "1,15")
        assertEquals(listOf("1", "15"), RuleValueText.toTexts(range))
    }
}
