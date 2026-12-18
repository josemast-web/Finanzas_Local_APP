package app.finanzas.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import org.junit.jupiter.api.TestInstance

/** Data-driven cases from fixtures/bancolombia.json (Phase 1 step 2). Case IDs only in output. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FixtureTest {
    private val passed = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val cases: List<JsonObject> by lazy {
        val text = checkNotNull(javaClass.getResource("/bancolombia.json")) { "FIXTURE_MISSING" }.readText()
        Json.parseToJsonElement(text).jsonArray.map { it.jsonObject }
    }

    private fun JsonObject.str(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull

    @Test
    fun everyCaseDeclaresProvenanceFormatAndOutcome() {
        assertTrue(cases.isNotEmpty())
        val ids = cases.map { it.str("id") }
        assertEquals(ids.size, ids.toSet().size, "DUPLICATE_FIXTURE_ID")
        cases.forEach { case ->
            assertTrue(case.str("provenance") in setOf("source-derived-anonymized", "synthetic"))
            AmountFormat.valueOf(checkNotNull(case.str("amountFormat")))
            CaptureSource.valueOf(checkNotNull(case.str("captureSource")))
            assertTrue(
                case["expected"]?.jsonObject?.str("result") in setOf("SUCCESS", "FAILURE", "DROPPED", "UNSUPPORTED")
            )
        }
    }

    @TestFactory
    fun fixtures(): List<DynamicTest> = cases.map { case ->
        DynamicTest.dynamicTest("fixture/${case.str("id")}") {
            check(case)
            passed.add(checkNotNull(case.str("id")))
        }
    }

    @AfterAll
    fun coverageSummary() {
        val templates = listOf(
            "Transferiste", "Pagaste", "Compraste", "le informa Compra", "Factura Programada", "recibiste", "recepcion",
            "Nomina", "Recibiste"
        )
        val grouped = cases.groupBy { case ->
            templates.firstOrNull { case.str("body").orEmpty().contains(it, ignoreCase = true) } ?: "other"
        }
        (templates + "other").forEach { template ->
            val rows = grouped[template].orEmpty()
            println("TEMPLATE $template: ${rows.count { it.str("id") in passed }} / ${rows.size}")
        }
    }

    private fun check(case: JsonObject) {
        val expected = checkNotNull(case["expected"]).jsonObject
        // A "raw" case is an SMS as received: the sanitizer runs first, as in the pipeline.
        val raw = case["raw"]?.jsonPrimitive?.contentOrNull == "true"
        val sanitized = if (raw) MessageMasker.sanitize(checkNotNull(case.str("body"))) else null
        when (expected.str("result")) {
            "DROPPED" -> {
                assertTrue(sanitized is SanitizationResult.Dropped, "EXPECTED_DROPPED")
                return
            }
            "UNSUPPORTED" -> {
                assertTrue(sanitized is SanitizationResult.MetadataOnly, "EXPECTED_UNSUPPORTED")
                return
            }
        }
        if (raw) assertTrue(sanitized is SanitizationResult.Sanitized, "EXPECTED_SANITIZED")
        val safe = sanitized as? SanitizationResult.Sanitized
        val message = SanitizedMessage(
            bankId = checkNotNull(case.str("bankId")),
            source = CaptureSource.valueOf(checkNotNull(case.str("captureSource"))),
            body = safe?.body ?: checkNotNull(case.str("body")),
            sourceTimestampMillis = 1L,
            capturedAtMillis = 2L,
            merchant = safe?.merchant
        )
        val format = AmountFormat.valueOf(checkNotNull(case.str("amountFormat")))
        val parsed = ParserRegistry(listOf(BancolombiaParser(format))).parse(message)
        if (expected.str("result") == "SUCCESS") {
            assertTrue(parsed is ParseResult.Success, "EXPECTED_SUCCESS")
            val tx = (parsed as ParseResult.Success).transaction
            assertEquals(expected["amountMinor"]?.jsonPrimitive?.longOrNull, tx.amountMinor)
            assertEquals(expected.str("type"), tx.type.name)
            assertEquals(expected.str("sourceAccountLast4"), tx.sourceAccountLast4)
            assertEquals(expected.str("counterpartyLast4"), tx.counterpartyLast4)
            assertEquals(expected.str("counterpartyKind"), tx.counterpartyKind.name)
            assertEquals(expected.str("occurredAt"), tx.occurredAt.toString())
            assertEquals(7, tx.parserVersion)
        } else {
            assertTrue(parsed is ParseResult.Failure, "EXPECTED_FAILURE")
            assertEquals(expected.str("reason"), (parsed as ParseResult.Failure).reason.name)
        }
    }
}
