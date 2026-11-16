package app.finanzas.domain

import app.finanzas.parser.TxType
import java.time.LocalDateTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AutomationTest {
    private val time = LocalDateTime.of(2026, 11, 16, 12, 0)
    private val input = RuleInput("SHOP", "Payment", 10000, TxType.EXPENSE, "a", "SMS", "bancolombia", time)
    private val merchant = RuleCondition(RuleField.MERCHANT, RuleOperator.CONTAINS, "shop")
    private fun rule(id: String, priority: Int, actions: RuleActions) =
        UserRule(id, priority, true, MatchMode.ALL, listOf(merchant), actions)

    @Test
    fun priorityWinsPerFieldRegardlessOfInputOrder() {
        val result = RuleEngine.evaluate(
            input,
            listOf(
                rule("later", 20, RuleActions(categoryId = "b", merchant = "LATER")),
                rule("first", 1, RuleActions(categoryId = "a"))
            )
        )
        assertEquals("a", result.actions.categoryId)
        assertEquals("LATER", result.actions.merchant)
        assertEquals(mapOf("categoryId" to "RULE:first", "merchant" to "RULE:later"), result.reasons)
    }

    @Test
    fun allAnyAndDisabledRules() {
        val base = rule("r", 0, RuleActions(forcePending = true)).copy(
            conditions = listOf(
                merchant,
                RuleCondition(RuleField.AMOUNT, RuleOperator.MIN, "20000")
            )
        )
        assertFalse(RuleEngine.evaluate(input, listOf(base)).actions.forcePending)
        assertTrue(RuleEngine.evaluate(input, listOf(base.copy(mode = MatchMode.ANY))).actions.forcePending)
        assertFalse(
            RuleEngine.evaluate(input, listOf(base.copy(mode = MatchMode.ANY, enabled = false))).actions.forcePending
        )
    }

    @Test
    fun explicitNullAndFalseOverridesProtectEveryAction() {
        val r = rule("r", 0, RuleActions("cat", "OTHER", setOf("tag"), true, true))
        val protected = input.copy(
            protectedFields = setOf("categoryId", "merchant", "tags", "excludeFromReports", "status")
        )
        assertEquals(RuleActions(), RuleEngine.evaluate(protected, listOf(r)).actions)
        assertEquals(emptyMap<String, String>(), RuleEngine.evaluate(protected, listOf(r)).reasons)
    }

    @Test
    fun matchesOriginalMerchantAndBoundsAreInclusive() {
        val first = rule("a", 0, RuleActions(merchant = "OTHER"))
        val second = rule("b", 1, RuleActions(categoryId = "cat"))
        assertEquals("cat", RuleEngine.evaluate(input, listOf(first, second)).actions.categoryId)
        val conditions = listOf(
            RuleCondition(RuleField.AMOUNT, RuleOperator.MIN, "10000"),
            RuleCondition(RuleField.AMOUNT, RuleOperator.MAX, "10000"),
            RuleCondition(RuleField.DAY_OF_MONTH, RuleOperator.MIN, "16"),
            RuleCondition(RuleField.DAY_OF_MONTH, RuleOperator.MAX, "16"),
            RuleCondition(RuleField.DAY_OF_WEEK, RuleOperator.IN, "1,7"),
            RuleCondition(RuleField.SOURCE, RuleOperator.EQUALS, "sms"),
            RuleCondition(RuleField.BANK, RuleOperator.EQUALS, "bancolombia"),
            RuleCondition(RuleField.TYPE, RuleOperator.EQUALS, "EXPENSE"),
            RuleCondition(RuleField.ACCOUNT, RuleOperator.EQUALS, "a"),
            RuleCondition(RuleField.DESCRIPTION, RuleOperator.STARTS_WITH, "pay")
        )
        assertEquals("cat", RuleEngine.evaluate(input, listOf(second.copy(conditions = conditions))).actions.categoryId)
    }

    @Test
    fun forbiddenActionsAndInvalidConditionsFailClosed() {
        listOf("amountMinor", "date", "type", "accountId", "confirm", "status").forEach { key ->
            assertThrows(IllegalArgumentException::class.java) { RuleJson.actions("{\"$key\":\"x\"}") }
        }
        assertThrows(IllegalArgumentException::class.java) { RuleJson.conditions("[]") }
        assertFalse(RuleEngine.valid(RuleCondition(RuleField.AMOUNT, RuleOperator.MIN, "9223372036854775808")))
        assertFalse(RuleEngine.valid(RuleCondition(RuleField.DAY_OF_WEEK, RuleOperator.IN, "0,8")))
        assertFalse(RuleEngine.valid(RuleCondition(RuleField.TYPE, RuleOperator.CONTAINS, "EXP")))
        val actions = RuleActions("cat", "SHOP", setOf("tag"), false, true)
        assertEquals(actions, RuleJson.actions(RuleJson.encode(actions)))
    }

    @Test
    fun dayRangeIsOneConditionInsideAnyMode() {
        val r = rule("range", 0, RuleActions(forcePending = true)).copy(
            mode = MatchMode.ANY,
            conditions = listOf(
                RuleCondition(RuleField.MERCHANT, RuleOperator.EQUALS, "OTHER"),
                RuleCondition(RuleField.DAY_OF_MONTH, RuleOperator.RANGE, "1,15")
            )
        )
        assertFalse(RuleEngine.evaluate(input, listOf(r)).actions.forcePending)
        assertTrue(
            RuleEngine.evaluate(
                input,
                listOf(
                    r.copy(
                        conditions = listOf(
                            RuleCondition(RuleField.DAY_OF_MONTH, RuleOperator.RANGE, "16,16")
                        )
                    )
                )
            ).actions.forcePending
        )
        assertFalse(RuleEngine.valid(RuleCondition(RuleField.DAY_OF_MONTH, RuleOperator.RANGE, "31,1")))
        assertFalse(RuleEngine.valid(RuleCondition(RuleField.DAY_OF_MONTH, RuleOperator.RANGE, "1,32")))
    }

    private fun candidate(
        id: String,
        outgoing: Boolean,
        minutes: Long = 0,
        account: String = if (outgoing) "a" else "b"
    ) = TransferCandidate(id, account, outgoing, 10000, time.plusMinutes(minutes))

    @Test
    fun uniqueCandidateAtWindowEdgeOnlyProposesAndRejectedPairNeverReturns() {
        val rows = listOf(candidate("out", true), candidate("in", false, 30))
        val pair = TransferPair("out", "in")
        assertEquals(listOf(pair), TransferProposals.find(rows, emptySet()).pairs)
        assertTrue(TransferProposals.find(rows, setOf(pair)).pairs.isEmpty())
        assertTrue(TransferProposals.find(rows, emptySet(), 29).pairs.isEmpty())
    }

    @Test
    fun ambiguityInEitherDirectionProducesNoPair() {
        listOf(
            listOf(candidate("o", true), candidate("i", false), candidate("i2", false)),
            listOf(candidate("o", true), candidate("o2", true), candidate("i", false))
        ).forEach { rows ->
            val result = TransferProposals.find(rows, emptySet())
            assertTrue(result.pairs.isEmpty())
            assertEquals(rows.map { it.id }.toSet(), result.ambiguousIds)
        }
    }

    @Test
    fun differentAccountsAmountsAndThirtyMinuteBoundAreRequired() {
        val out = candidate("o", true)
        assertTrue(
            TransferProposals.find(listOf(out, candidate("i", false, account = "a")), emptySet()).pairs.isEmpty()
        )
        assertTrue(TransferProposals.find(listOf(out, candidate("i", false, 31)), emptySet()).pairs.isEmpty())
        assertTrue(
            TransferProposals.find(
                listOf(out, candidate("i", false).copy(amountMinor = 10001)),
                emptySet()
            ).pairs.isEmpty()
        )
    }
}
