package app.finanzas.domain

import app.finanzas.parser.TxType
import java.time.LocalDateTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Synthetic merchant names shaped like the normalized SMS merchant field. */
class DefaultCategoryRulesTest {
    private val rules = DefaultCategoryRules.entities(1L).map {
        UserRule(
            it.id,
            it.priority,
            it.enabled,
            MatchMode.valueOf(it.matchMode),
            RuleJson.conditions(it.conditionsJson),
            RuleJson.actions(it.actionsJson)
        )
    }

    private fun category(merchant: String?, owner: List<UserRule> = emptyList()): String? = RuleEngine.evaluate(
        RuleInput(
            merchant,
            null,
            1_000_000,
            TxType.EXPENSE,
            "acc",
            "SMS",
            "bancolombia",
            LocalDateTime.of(2026, 11, 1, 10, 0)
        ),
        owner + rules
    ).actions.categoryId

    @Test
    fun everyStarterIsValidAndRunsAfterOwnerRules() {
        assertEquals(DefaultCategoryRules.starters.size, rules.size)
        assertTrue(rules.all { it.priority >= DefaultCategoryRules.FIRST_PRIORITY })
        assertEquals(rules.size, rules.map { it.id }.toSet().size)
    }

    @Test
    fun merchantsFromRecentSmsMapToExpectedCategories() {
        mapOf(
            "DLO UBER*RIDES" to "cat-transport",
            "PAYU*UBER" to "cat-transport",
            "RAPPI" to "cat-food",
            "TIENDA D1 BQUILLA BO" to "cat-food",
            "BOLD SA*RESTAURA" to "cat-food",
            "GASES DEL CARIB" to "cat-utilities",
            "MOVISTAR FIJO Y" to "cat-utilities",
            "FIDUCIARIA BANCOLOMBIA S A SOC" to "cat-utilities",
            "APORTES EN LINEA" to "cat-health",
            "DOLLARCITY BOSTON" to "cat-shopping",
            "IMUSA HOME Y COOK OU" to "cat-shopping"
        ).forEach { (merchant, expected) -> assertEquals(expected, category(merchant), merchant) }
    }

    @Test
    fun unknownOrAmbiguousMerchantsStayUncategorized() {
        assertNull(category(null))
        assertNull(category("MERCADOPAGO COLOMBIA S A"))
        assertNull(category("CAFE CONTIGO"))
        assertNull(category("CALLE"))
    }

    @Test
    fun ownerRuleWinsOverStarter() {
        val owner = UserRule(
            "owner",
            0,
            true,
            MatchMode.ANY,
            listOf(RuleCondition(RuleField.MERCHANT, RuleOperator.CONTAINS, "RAPPI")),
            RuleActions(categoryId = "cat-leisure")
        )
        assertEquals("cat-leisure", category("RAPPI", listOf(owner)))
    }
}
