package app.finanzas.backup

import app.finanzas.data.db.BudgetEntity
import app.finanzas.data.db.RecurringSeriesEntity
import app.finanzas.data.db.RecurringStatus
import app.finanzas.data.db.StatementCounts
import app.finanzas.data.db.StatementImportEntity
import app.finanzas.data.db.StatementProfileEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlanningBackupTest {
    private val snapshot = Samples.snapshot().copy(
        budgets = listOf(BudgetEntity("budget", "c1", 1_000, true, 50)),
        recurringSeries = listOf(
            RecurringSeriesEntity("series", "PRUEBA", 100, 30, "2026-01-01", "2026-01-31", RecurringStatus.DISMISSED)
        ),
        statementImports = listOf(
            StatementImportEntity(
                "file",
                "a1",
                "2026-01-01",
                "2026-01-31",
                "f".repeat(64),
                StatementCounts(1, 1, 1, 1, 0, 1),
                50
            )
        ),
        statementProfiles = listOf(StatementProfileEntity("a1", "0|1|2||ISO|CO|POSITIVE_CREDIT"))
    )

    @Test
    fun versionSevenPreservesPlanningAndValidatesBeforeRestore() {
        assertNull(BackupValidator.validate(snapshot))
        assertEquals(snapshot, (BackupCodec.decode(BackupCodec.encode(snapshot)) as DecodeResult.Ok).snapshot)
        val file = snapshot.statementImports.single()
        assertEquals(
            "DUP_STATEMENT",
            BackupValidator.validate(snapshot.copy(statementImports = listOf(file, file.copy(id = "x"))))
        )
        assertEquals(
            "PROFILE",
            BackupValidator.validate(snapshot.copy(statementProfiles = listOf(StatementProfileEntity("a1", "raw"))))
        )
        assertEquals(
            "BUDGET",
            BackupValidator.validate(
                snapshot.copy(
                    budgets = snapshot.budgets.map {
                        it.copy(monthlyLimitMinor = 0)
                    }
                )
            )
        )
    }

    @Test
    fun legacyVersionsHaveNoPlanningRows() {
        val root = Json.parseToJsonElement(BackupCodec.encode(snapshot).decodeToString()) as JsonObject
        for (version in 1..6) {
            val newKeys = setOf("budgets", "recurringSeries", "statementImports", "statementProfiles")
            val legacy = JsonObject(root.filterKeys { it !in newKeys } + ("schemaVersion" to JsonPrimitive(version)))
            val restored = (BackupCodec.decode(legacy.toString().toByteArray()) as DecodeResult.Ok).snapshot
            assertTrue(restored.budgets.isEmpty() && restored.recurringSeries.isEmpty())
            assertTrue(restored.statementImports.isEmpty() && restored.statementProfiles.isEmpty())
            assertNull(BackupValidator.validate(restored))
        }
    }
}
