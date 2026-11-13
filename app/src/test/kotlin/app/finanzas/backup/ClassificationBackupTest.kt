package app.finanzas.backup

import app.finanzas.data.db.TagEntity
import app.finanzas.data.db.TransactionSplitEntity
import app.finanzas.data.db.TransactionTagEntity
import app.finanzas.parser.TxType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ClassificationBackupTest {
    private fun snapshot(): BackupSnapshot {
        val base = Samples.snapshot()
        val tx = Samples.tx(
            "expense",
            TxType.EXPENSE,
            "a1",
            amount = 100
        ).copy(merchant = "TIENDA PRUEBA", excludeFromReports = true)
        return base.copy(
            transactions = base.transactions + tx,
            tags = listOf(TagEntity("tag", "Prueba")),
            transactionTags = listOf(TransactionTagEntity(tx.id, "tag")),
            splits = listOf(
                TransactionSplitEntity("s1", tx.id, "c1", 40, "=test", 0),
                TransactionSplitEntity("s2", tx.id, null, 60, null, 1)
            )
        )
    }

    @Test
    fun v5RoundTripPreservesClassificationAndCsvHasOneRowPerSplit() {
        val s = snapshot()
        assertNull(BackupValidator.validate(s))
        assertEquals(s, (BackupCodec.decode(BackupCodec.encode(s)) as DecodeResult.Ok).snapshot)
        val csv = CsvRows.from(s, { it.name }).filter { it.merchant.isNotEmpty() }
        assertEquals(listOf(1, 2), csv.map { it.splitIndex })
        assertEquals(listOf("0,40", "0,60"), csv.map { it.amount })
        assertTrue(csv.all { it.excluded && it.tags == "Prueba" })
        assertTrue(CsvExport.build(emptyList(), csv).contains("'=test"))
    }

    @Test
    fun actualLegacyFieldsDecodeWithSafeDefaultsForEveryOldVersion() {
        val root = Json.parseToJsonElement(BackupCodec.encode(Samples.snapshot()).decodeToString()) as JsonObject
        for (version in 1..4) {
            val old = JsonObject(
                root.filterKeys { it !in setOf("tags", "transactionTags", "splits") } + mapOf(
                    "schemaVersion" to JsonPrimitive(version),
                    "categories" to
                        JsonArray(
                            (root["categories"] as JsonArray).map { item ->
                                JsonObject(
                                    (item as JsonObject).filterKeys {
                                        it !in
                                            setOf("colorKey", "iconKey", "parentId")
                                    }
                                )
                            }
                        ),
                    "transactions" to
                        JsonArray(
                            (root["transactions"] as JsonArray).map { item ->
                                JsonObject(
                                    (item as JsonObject).filterKeys {
                                        it !in
                                            setOf("merchant", "excludeFromReports")
                                    }
                                )
                            }
                        )
                )
            )
            val decoded = (BackupCodec.decode(old.toString().toByteArray()) as DecodeResult.Ok).snapshot
            assertTrue(decoded.tags.isEmpty() && decoded.splits.isEmpty() && decoded.transactionTags.isEmpty())
            assertTrue(decoded.transactions.all { it.merchant == null && !it.excludeFromReports })
            assertTrue(decoded.categories.all { it.parentId == null && it.colorKey == "blue" })
            assertNull(BackupValidator.validate(decoded))
        }
    }

    @Test
    fun invalidTagsMerchantReferencesAndSplitsAreRejected() {
        val s = snapshot()
        assertEquals("DUP_TAG_NAME", BackupValidator.validate(s.copy(tags = s.tags + TagEntity("other", "PRUEBA"))))
        assertEquals(
            "REF_TAG",
            BackupValidator.validate(s.copy(transactionTags = listOf(TransactionTagEntity("missing", "tag"))))
        )
        assertEquals("SPLIT_SUM", BackupValidator.validate(s.copy(splits = s.splits.dropLast(1))))
        assertEquals(
            "MERCHANT",
            BackupValidator.validate(
                s.copy(
                    transactions = s.transactions.map {
                        if (it.id ==
                            "expense"
                        ) {
                            it.copy(merchant = "TIENDA 123456")
                        } else {
                            it
                        }
                    }
                )
            )
        )
        val categories =
            s.categories + s.categories.first().copy(id = "child", parentId = "c1") +
                s.categories.first().copy(id = "grandchild", parentId = "child")
        assertEquals("CATEGORY_TREE", BackupValidator.validate(s.copy(categories = categories)))
    }
}
