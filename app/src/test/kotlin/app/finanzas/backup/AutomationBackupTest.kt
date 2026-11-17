package app.finanzas.backup

import app.finanzas.data.db.RejectedTransferPairEntity
import app.finanzas.data.db.RuleEntity
import app.finanzas.domain.RuleActions
import app.finanzas.domain.RuleCondition
import app.finanzas.domain.RuleField
import app.finanzas.domain.RuleJson
import app.finanzas.domain.RuleOperator
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AutomationBackupTest {
    private val rule = RuleEntity(
        "r", "Shop", true, 0, "ALL",
        RuleJson.encode(
            listOf(
                RuleCondition(RuleField.MERCHANT, RuleOperator.CONTAINS, "shop")
            )
        ),
        RuleJson.encode(RuleActions(categoryId = "c1", forcePending = true)), 1, 2
    )

    @Test
    fun rulesAndRejectionsSurviveCurrentRoundTrip() {
        val snapshot = Samples.snapshot().copy(
            rules = listOf(rule),
            rejectedPairs = listOf(RejectedTransferPairEntity("t2", "t3", 3))
        )
        assertNull(BackupValidator.validate(snapshot))
        assertEquals(snapshot, (BackupCodec.decode(BackupCodec.encode(snapshot)) as DecodeResult.Ok).snapshot)
        assertEquals(
            "RULE_CONTENT",
            BackupValidator.validate(snapshot.copy(rules = listOf(rule.copy(actionsJson = "{\"confirm\":true}"))))
        )
        assertEquals(
            "RULE_CATEGORY",
            BackupValidator.validate(
                snapshot.copy(
                    rules = listOf(rule.copy(actionsJson = RuleJson.encode(RuleActions(categoryId = "missing"))))
                )
            )
        )
    }

    @Test
    fun versionsOneThroughFiveDefaultToEmptyAutomation() {
        val root = Json.parseToJsonElement(BackupCodec.encode(Samples.snapshot()).decodeToString()) as JsonObject
        for (version in 1..5) {
            val legacy = JsonObject(
                root.filterKeys {
                    it !in setOf("rules", "rejectedPairs")
                } + ("schemaVersion" to JsonPrimitive(version))
            )
            val decoded = (BackupCodec.decode(legacy.toString().toByteArray()) as DecodeResult.Ok).snapshot
            assertEquals(BackupSnapshot.SCHEMA_VERSION, decoded.schemaVersion)
            assertTrue(decoded.rules.isEmpty() && decoded.rejectedPairs.isEmpty())
            assertNull(BackupValidator.validate(decoded))
        }
    }
}
