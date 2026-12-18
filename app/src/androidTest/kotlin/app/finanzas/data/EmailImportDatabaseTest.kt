package app.finanzas.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.finanzas.backup.BackupCodec
import app.finanzas.backup.BackupResult
import app.finanzas.backup.BackupService
import app.finanzas.backup.DecodeResult
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.AccountType
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.LedgerStatus
import app.finanzas.domain.EmailJson
import app.finanzas.parser.CaptureSource
import app.finanzas.parser.TxType
import java.time.LocalDateTime
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EmailImportDatabaseTest {
    @Test
    fun keepsCrossChannelMatchesOutAndRetainsExactIdsThroughRestore() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            FinanzasDatabase::class.java
        ).build()
        try {
            val lock = Mutex()
            val importer = EmailImportRepository(db, lock)
            val ledger = LedgerRepository(db, lock)
            db.accounts().insert(
                AccountEntity(
                    id = "a",
                    label = "Test",
                    type = AccountType.SAVINGS,
                    owned = true,
                    bankId = "bancolombia",
                    last4 = "1234",
                    currency = "COP",
                    openingBalanceMinor = 0,
                    openingDate = "2026-01-01",
                    archived = false,
                    createdAtMs = 1
                )
            )
            val emails = listOf(
                row("possible", 15),
                row("new", 25),
                row("new", 25),
                row("distinct", 25),
                row("income", 30, "Ingreso")
            ).joinToString()
            val batch = checkNotNull(EmailJson.read("""{"emails":[$emails]}""".toByteArray()))
            val empty = importer.preview(batch)
            val time = LocalDateTime.of(2026, 11, 2, 20, 0)
            val input = MovementInput(TxType.EXPENSE, "a", null, 1_500, time, null, null, "Owner decision")
            assertEquals(LedgerResult.Ok, ledger.createManual(input))
            val original = db.backup().transactions().single()
            val stale = importer.commit(batch, empty, emptySet()) as EmailCommit.Stale
            assertEquals(1, stale.review.possible.size)
            assertEquals(1, stale.review.repeated)

            val first = async { importer.commit(batch, stale.review, emptySet()) }
            val second = async { importer.commit(batch, stale.review, emptySet()) }
            val results = listOf(first.await(), second.await())
            assertEquals(EmailSaved(2, 1, 1, 1), results.filterIsInstance<EmailCommit.Saved>().single().counts)
            assertEquals(1, results.filterIsInstance<EmailCommit.Stale>().size)
            val rows = db.backup().transactions()
            assertEquals(4, rows.size)
            assertEquals(3, rows.count { it.status == LedgerStatus.CONFIRMED })
            assertEquals(original, rows.single { it.id == original.id })
            val evidence = db.backup().rawMessages()
            assertTrue(evidence.all { it.sourceKind == CaptureSource.EMAIL && it.sourceKey == null })
            evidence.forEach { assertNull(it.sanitizedBody) }
            assertTrue(db.backup().aliases().all { it.alias.length == 64 && '@' !in it.alias })

            val service = BackupService(db, lock, "test")
            val snapshot = service.snapshot()
            val roundTrip = BackupCodec.decode(BackupCodec.encode(snapshot)) as DecodeResult.Ok
            assertTrue(service.apply(roundTrip.snapshot) is BackupResult.Ok)
            val repeated = importer.preview(batch)
            assertTrue(repeated.new.isEmpty())
            assertEquals(1, repeated.possible.size)
            assertEquals(4, repeated.repeated)
        } finally {
            db.close()
        }
    }

    private fun row(id: String, amount: Int, direction: String = "Egreso") = """
        {"message_id":"$id@example.test","date":"2026-11-02T15:16:00Z","body_text":"Private content",
         "transaccion":{"contabilizar":true,"tipo":"Pago PSE / en linea","moneda":"COP","direccion":"$direction",
                        "monto":$amount,"fecha_transaccion":"02/11/26 10:15","producto":"*1234"}}
    """.trimIndent()
}
