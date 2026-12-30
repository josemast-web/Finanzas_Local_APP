package app.finanzas.backup

import app.finanzas.data.db.NuGoalEntity
import app.finanzas.data.db.NuKind
import app.finanzas.data.db.NuPositionEntity
import app.finanzas.domain.NuBreakdown
import app.finanzas.domain.NuSavings
import java.util.UUID
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NuSavingsTest {
    private val cdt = NuPositionEntity(
        UUID.randomUUID().toString(),
        "a1",
        NuKind.CDT,
        "CDT 1",
        700_000L,
        "2028-02-29"
    )
    private val pocket = NuPositionEntity(
        UUID.randomUUID().toString(),
        "a1",
        NuKind.POCKET,
        "Viaje",
        150_000L,
        null
    )
    private val baseline: BackupSnapshot = Samples.snapshot()
    private val snapshot: BackupSnapshot = baseline.copy(
        accounts = baseline.accounts.map {
            if (it.id == "a1") it.copy(bankId = "nu", openingBalanceMinor = 2_000_000L) else it
        },
        nuPositions = listOf(cdt, pocket),
        nuGoals = listOf(NuGoalEntity("a1", "2027-01-03", "2028-06-01", 100_000L))
    )

    @Test
    fun allocationsNeverAddToTheExistingTotal() {
        val rows = listOf(cdt, pocket)
        assertEquals(NuBreakdown(700_000, 150_000, 150_000), NuSavings.breakdown(1_000_000, rows))
        assertEquals(0L, NuSavings.breakdown(850_000, rows)?.available)
        assertNull(NuSavings.breakdown(849_999, rows)?.available)
        assertNull(NuSavings.breakdown(null, rows)?.available)
        assertNull(NuSavings.breakdown(Long.MAX_VALUE, listOf(cdt.copy(amountMinor = Long.MAX_VALUE), pocket)))
    }

    @Test
    fun roundTripAndLegacyDefaultsPreserveTheLedger() {
        assertNull(BackupValidator.validate(snapshot))
        val bytes = BackupCodec.encode(snapshot)
        assertEquals(snapshot, (BackupCodec.decode(bytes) as DecodeResult.Ok).snapshot)
        val json = Json.parseToJsonElement(bytes.decodeToString()) as JsonObject
        val legacy = JsonObject(json.minus("nuPositions") + ("schemaVersion" to JsonPrimitive(8)))
        val decoded = (BackupCodec.decode(legacy.toString().toByteArray()) as DecodeResult.Ok).snapshot
        assertTrue(decoded.nuPositions.isEmpty())
        assertTrue(decoded.nuGoals.isEmpty())
        assertEquals(snapshot.transactions, decoded.transactions)
        assertEquals(snapshot.accounts, decoded.accounts)
    }

    @Test
    fun rejectsBadDatesAmountsNamesIdsAndForeignAccounts() {
        listOf(
            cdt.copy(maturity = "2027-02-29"),
            cdt.copy(maturity = null),
            cdt.copy(accountId = "a2"),
            cdt.copy(id = "bad"),
            pocket.copy(amountMinor = 0),
            pocket.copy(maturity = "2027-01-05"),
            pocket.copy(name = "  "),
            pocket.copy(name = "12 345 678")
        ).forEach {
            assertEquals("NU_POSITION", BackupValidator.validate(snapshot.copy(nuPositions = listOf(it))))
        }
        assertEquals("NU_DUPLICATE", BackupValidator.validate(snapshot.copy(nuPositions = listOf(cdt, cdt))))
    }
}
