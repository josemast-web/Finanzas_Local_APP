package app.finanzas.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.finanzas.backup.BackupService
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.AccountType
import app.finanzas.data.db.EventAliasEntity
import app.finanzas.data.db.EvidenceRole
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.ParseState
import app.finanzas.data.db.RawMessageEntity
import app.finanzas.data.db.TransactionEvidenceEntity
import app.finanzas.data.db.TransactionSplitEntity
import app.finanzas.data.db.TrustState
import app.finanzas.data.db.UserOverrideEntity
import app.finanzas.parser.CaptureSource
import app.finanzas.parser.TxType
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ClassificationDatabaseTest {
    @Test
    fun merchantBackfillOnlyChangesNullFieldAndPreservesOwnerChoices() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, FinanzasDatabase::class.java).build()
        try {
            val lock = Mutex()
            db.accounts().insert(
                AccountEntity(
                    "a", "Prueba", AccountType.SAVINGS, true, null, "1234", "COP", 1000, "2026-01-01", false, 1
                )
            )
            val ledger = LedgerRepository(db, lock, newId = { "t" })
            ledger.createManual(
                MovementInput(TxType.EXPENSE, "a", null, 100, LocalDateTime.of(2026, 10, 25, 10, 0), null, null)
            )
            val original = checkNotNull(db.transactions().get("t"))
            db.evidence().insertRaw(
                RawMessageEntity(
                    "r", CaptureSource.SMS, "12345", "bancolombia", null, 1, 2, null, null,
                    TrustState.ENROLLED_SOURCE, ParseState.SUCCESS, null, null, 1
                )
            )
            db.evidence().insertAlias(EventAliasEntity("sms-fp-e1", "synthetic", "r", 1))
            db.evidence().insertEvidence(TransactionEvidenceEntity("t", "r", EvidenceRole.PRIMARY))
            assertEquals(1, db.classifications().fillMerchant("r", "TIENDA PRUEBA"))
            assertEquals(original.copy(merchant = "TIENDA PRUEBA"), db.transactions().get("t"))
            assertEquals(0, db.classifications().fillMerchant("r", "OTHER"))
            assertEquals(0, db.classifications().fillMerchant("unknown", "OTHER"))
            db.transactions().update(original)
            db.decisions().upsertOverride(UserOverrideEntity("t", "merchant", null, 2, 3))
            assertEquals(0, db.classifications().fillMerchant("r", "OTHER"))
            db.transactions().update(original.copy(status = LedgerStatus.DELETED))
            assertEquals(0, db.classifications().fillMerchant("r", "OTHER"))
            assertEquals(1, db.backup().transactions().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun classificationWritesBackupRestoreAndSplitGuardsAreAtomic() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, FinanzasDatabase::class.java).build()
        try {
            val lock = Mutex()
            db.accounts().insert(
                AccountEntity("a", "Prueba", AccountType.SAVINGS, true, null, null, "COP", 1000, "2026-01-01", false, 1)
            )
            val ledger = LedgerRepository(db, lock, newId = { "t" })
            val input = MovementInput(TxType.EXPENSE, "a", null, 100, LocalDateTime.of(2026, 10, 25, 10, 0), null, null)
            assertEquals(LedgerResult.Ok, ledger.createManual(input))
            val repo = ClassificationRepository(db, lock)
            assertTrue(repo.saveTag(null, "Prueba"))
            assertEquals(false, repo.saveTag(null, "PRUEBA"))
            val tag = db.classifications().tags().single()
            assertEquals(1, repo.assignTag(setOf("t"), tag.id, true))
            assertEquals(0, repo.assignTag(setOf("t"), tag.id, true))
            assertEquals(1, repo.exclude(setOf("t"), true))
            val lines = listOf(TransactionSplitEntity("s", "t", null, 100, null, 0))
            assertEquals(LedgerResult.Ok, repo.saveSplits("t", lines))
            assertTrue(ledger.edit("t", input.copy(amountMinor = 101), false) is LedgerResult.Invalid)
            assertEquals(100L, db.transactions().get("t")?.amountMinor)
            val backup = BackupService(db, lock, "test")
            val snapshot = backup.snapshot()
            assertTrue(backup.apply(snapshot) is app.finanzas.backup.BackupResult.Ok)
            val restored = backup.snapshot()
            assertEquals(snapshot.transactions, restored.transactions)
            assertEquals(snapshot.tags, restored.tags)
            assertEquals(snapshot.transactionTags, restored.transactionTags)
            assertEquals(snapshot.splits, restored.splits)
            assertEquals(snapshot.overrides, restored.overrides)
            assertEquals(snapshot.decisions, restored.decisions)
        } finally {
            db.close()
        }
    }

    @Test
    fun merchantBackfillUsesExistingFingerprintAndNeverReprocessesTheLedger() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, FinanzasDatabase::class.java).build()
        try {
            val lock = Mutex()
            db.accounts().insert(
                AccountEntity(
                    "a", "Prueba", AccountType.SAVINGS, true, "bancolombia", "1234", "COP", 1000,
                    "2026-01-01", false, 1
                )
            )
            val pipeline = app.finanzas.capture.IngestionPipeline(
                db,
                app.finanzas.capture.FingerprintKeys(db.keyEpochs(), aliasPrefix = "synthetic_merchant_"),
                lock
            )
            val source = app.finanzas.capture.EnrolledSource(
                app.finanzas.capture.CaptureRoute.SMS,
                "SYNTHBANK",
                "Prueba",
                "bancolombia",
                app.finanzas.parser.AmountFormat.US
            )
            val input = app.finanzas.capture.CaptureInput(
                app.finanzas.capture.CaptureRoute.SMS,
                "SYNTHBANK",
                "Bancolombia: Pagaste \$1,000.00 a TIENDA PRUEBA desde tu producto 1234 el 10/11/2026 10:00:00.",
                1_794_324_000_000,
                1_794_324_000_001,
                app.finanzas.capture.CaptureNative("", "1", true)
            )
            assertEquals(app.finanzas.capture.IngestOutcome.STORED_CONFIRMED, pipeline.ingest(input, source))
            val captured = db.backup().transactions().single()
            val rows = db.transactions().observePayees(0, Long.MAX_VALUE, listOf("SYNTHBANK")).first()
            assertEquals(captured.id, rows.single().tx.id)
            val groups = app.finanzas.domain.payeeGroups(rows)
            assertEquals(captured.amountMinor, groups.single().total)
            assertTrue(db.transactions().observePayees(0, 1, listOf("SYNTHBANK")).first().isEmpty())
            assertTrue(db.transactions().observePayees(0, Long.MAX_VALUE, listOf("OTHER")).first().isEmpty())
            assertEquals("TIENDA PRUEBA", captured.merchant)
            db.transactions().update(captured.copy(merchant = null))
            val backup = BackupService(db, lock, "test", clock = { 1 })
            val before = backup.snapshot()
            assertEquals(1, pipeline.fillMerchant(input, source))
            assertEquals(before.copy(transactions = listOf(captured)), backup.snapshot())
            assertEquals(0, pipeline.fillMerchant(input, source))
            assertEquals(
                0,
                pipeline.fillMerchant(
                    app.finanzas.capture.CaptureInput(
                        input.route,
                        input.senderKey,
                        input.body,
                        input.sourceTimeMs + 1,
                        input.captureTimeMs,
                        input.native
                    ),
                    source
                )
            )
            assertEquals(app.finanzas.capture.IngestOutcome.DUPLICATE, pipeline.ingest(input, source))
            val ledger = LedgerRepository(db, lock)
            val edit = MovementInput(
                captured.type,
                "a",
                null,
                captured.amountMinor,
                LocalDateTime.parse(captured.occurredAt),
                null,
                null,
                merchant = null
            )
            assertEquals(LedgerResult.Ok, ledger.edit(captured.id, edit, false))
            assertEquals(0, pipeline.fillMerchant(input, source))
            assertEquals(1, db.backup().transactions().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun parentArchivalArchivesChildrenAndReassignmentKeepsThemActive() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, FinanzasDatabase::class.java).build()
        try {
            val repo = CategoryRepository(db, Mutex())
            val kind = app.finanzas.data.db.CategoryKind.EXPENSE
            assertTrue(repo.create("Principal", kind))
            assertTrue(repo.create("Otra", kind))
            val parent = db.backup().categories().first { it.name == "Principal" }
            val other = db.backup().categories().first { it.name == "Otra" }
            assertTrue(repo.create("Hija", kind, parentId = parent.id))
            val child = db.backup().categories().first { it.name == "Hija" }
            assertEquals(false, repo.create("Nieta", kind, parentId = child.id))
            assertTrue(repo.update(child.copy(parentId = other.id)))
            repo.setArchived(parent, true)
            assertEquals(false, db.categories().get(child.id)?.archived)
            repo.setArchived(other, true)
            assertEquals(true, db.categories().get(child.id)?.archived)
            repo.setArchived(child, false)
            assertEquals(true, db.categories().get(child.id)?.archived)
        } finally {
            db.close()
        }
    }
}
