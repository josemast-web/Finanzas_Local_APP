package app.finanzas.capture

import app.finanzas.parser.FixtureBody
import java.io.IOException
import java.io.OutputStream
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

enum class FixtureWriteResult { SAVED, FAILED }

/** A draft in the fixture corpus shape; expected values and amount format need manual completion. */
object FixtureExport {
    fun json(body: FixtureBody): String = JsonArray(
        listOf(
            JsonObject(
                mapOf(
                    "id" to JsonPrimitive("reviewed-unrecognized"),
                    "provenance" to JsonPrimitive("source-derived-anonymized"),
                    "bankId" to JsonPrimitive("bancolombia"),
                    "captureSource" to JsonPrimitive("SMS"),
                    "amountFormat" to JsonPrimitive(""),
                    "body" to JsonPrimitive(body.text),
                    "expected" to JsonObject(
                        mapOf(
                            "result" to JsonPrimitive(""),
                            "type" to JsonPrimitive(""),
                            "amountMinor" to JsonNull,
                            "sourceAccountLast4" to JsonPrimitive(""),
                            "counterpartyLast4" to JsonPrimitive(""),
                            "counterpartyKind" to JsonPrimitive(""),
                            "occurredAt" to JsonPrimitive(""),
                            "reason" to JsonPrimitive("")
                        )
                    )
                )
            )
        )
    ).toString()

    /** Reports success only after close; partial provider files contain masked text only. */
    fun write(body: FixtureBody, open: () -> OutputStream?): FixtureWriteResult = try {
        val stream = open() ?: throw IOException("NO_STREAM")
        stream.use { it.write(json(body).toByteArray(Charsets.UTF_8)) }
        FixtureWriteResult.SAVED
    } catch (e: IOException) {
        FixtureWriteResult.FAILED
    } catch (e: SecurityException) {
        FixtureWriteResult.FAILED
    }
}
