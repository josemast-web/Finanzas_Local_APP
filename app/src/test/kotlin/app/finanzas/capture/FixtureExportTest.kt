package app.finanzas.capture

import app.finanzas.parser.MessageMasker
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FixtureExportTest {
    private val body = checkNotNull(
        MessageMasker.maskForFixture(
            "Bancolombia nuevo COP 12000 cuenta 1234 teléfono 3001234567 correo@ejemplo.test www.ejemplo.test/ref9876"
        )
    )

    @Test
    fun producesFixtureArrayWithEmptyExpectedFieldsAndNoSenderAccountDigitsOrTimestamps() {
        val json = FixtureExport.json(body)
        val item = Json.parseToJsonElement(json).jsonArray.single().jsonObject
        assertEquals(
            setOf("id", "provenance", "bankId", "captureSource", "amountFormat", "body", "expected"),
            item.keys
        )
        assertEquals("SMS", item.getValue("captureSource").jsonPrimitive.content)
        assertEquals("bancolombia", item.getValue("bankId").jsonPrimitive.content)
        assertEquals("source-derived-anonymized", item.getValue("provenance").jsonPrimitive.content)
        assertEquals("", item.getValue("amountFormat").jsonPrimitive.content)
        assertFalse(item.getValue("body").jsonPrimitive.content.codePoints().anyMatch(Character::isDigit))
        val expected = item.getValue("expected").jsonObject
        assertEquals(
            setOf(
                "result",
                "type",
                "amountMinor",
                "sourceAccountLast4",
                "counterpartyLast4",
                "counterpartyKind",
                "occurredAt",
                "reason"
            ),
            expected.keys
        )
        assertTrue(expected.values.all { it == JsonNull || it.jsonPrimitive.content.isEmpty() })
        listOf("12000", "1234", "3001234567", "correo@", "ejemplo.test", "9876", "receivedMs", "sender").forEach {
            assertFalse(json.contains(it))
        }
    }

    @Test
    fun writesOnlyMaskedJsonAndReportsSuccessAfterClose() {
        var closed = false
        val stream = object : ByteArrayOutputStream() {
            override fun close() {
                closed = true
                super.close()
            }
        }
        assertEquals(FixtureWriteResult.SAVED, FixtureExport.write(body) { stream })
        assertTrue(closed)
        assertEquals(FixtureExport.json(body), stream.toString(Charsets.UTF_8))
    }

    @Test
    fun unavailableDeniedWriteAndCloseFailuresNeverReportSuccess() {
        assertEquals(FixtureWriteResult.FAILED, FixtureExport.write(body) { null })
        assertEquals(FixtureWriteResult.FAILED, FixtureExport.write(body) { throw SecurityException("synthetic") })
        val broken = object : java.io.OutputStream() {
            override fun write(b: Int): Unit = throw IOException("synthetic")
        }
        assertEquals(FixtureWriteResult.FAILED, FixtureExport.write(body) { broken })
        val brokenClose = object : ByteArrayOutputStream() {
            override fun close(): Unit = throw IOException("synthetic")
        }
        assertEquals(FixtureWriteResult.FAILED, FixtureExport.write(body) { brokenClose })
    }

    @Test
    fun escapesQuotesBackslashesAndControlCharactersAsValidJson() {
        val quoted = checkNotNull(MessageMasker.maskForFixture("COP 12 \"texto\" \\ ref\tprueba"))
        val item = Json.parseToJsonElement(FixtureExport.json(quoted)).jsonArray.single().jsonObject
        assertEquals(quoted.text, item.getValue("body").jsonPrimitive.content)
    }
}
