package app.finanzas.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.finanzas.backup.BackupResult
import app.finanzas.backup.BackupService
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.AccountType
import app.finanzas.data.db.CategoryEntity
import app.finanzas.data.db.CategoryKind
import app.finanzas.data.db.DecisionChoice
import app.finanzas.data.db.DecisionEntity
import app.finanzas.data.db.DecisionTarget
import app.finanzas.data.db.EvidenceRole
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.LedgerStatus
import app.finanzas.data.db.Origin
import app.finanzas.data.db.ParseState
import app.finanzas.data.db.PendingReason
import app.finanzas.data.db.RawMessageEntity
import app.finanzas.data.db.RuleEntity
import app.finanzas.data.db.TransactionEvidenceEntity
import app.finanzas.data.db.TransferState
import app.finanzas.data.db.TrustState
import app.finanzas.data.db.UserOverrideEntity
import app.finanzas.domain.ExpenseCategoryNote
import app.finanzas.domain.RuleActions
import app.finanzas.domain.RuleCondition
import app.finanzas.domain.RuleField
import app.finanzas.domain.RuleJson
import app.finanzas.domain.RuleOperator
import app.finanzas.parser.CaptureSource
import app.finanzas.parser.TxType
import java.time.LocalDateTime
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AutomationDatabaseTest {
    private fun database(): FinanzasDatabase = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext,
        FinanzasDatabase::class.java
    ).build()

    private suspend fun setup(db: FinanzasDatabase) {
        listOf("a", "b").forEach { id ->
            db.accounts().insert(
                AccountEntity(
                    id, id, AccountType.SAVINGS, true, "bancolombia", null, "COP", 1000, "2026-01-01", false, 1
                )
            )
        }
        db.categories().insert(CategoryEntity("cat", "Prueba", CategoryKind.EXPENSE, 0, false, false))
    }

    private suspend fun capture(db: FinanzasDatabase, lock: Mutex, id: String, type: TxType, account: String) {
        val ledger = LedgerRepository(db, lock, newId = { id })
        assertEquals(
            LedgerResult.Ok,
            ledger.createManual(
                MovementInput(
                    type,
                    account,
                    null,
                    100,
                    LocalDateTime.of(2026, 11, 16, 12, 0),
                    null,
                    null,
                    "SHOP"
                )
            )
        )
        val tx = checkNotNull(db.transactions().get(id))
        db.transactions().update(
            tx.copy(
                origin = Origin.CAPTURED,
                note = ExpenseCategoryNote.TEXT,
                status = if (type == TxType.INCOME) LedgerStatus.PENDING else LedgerStatus.CONFIRMED,
                pendingReason = if (type == TxType.INCOME) PendingReason.INCOME_REVIEW else null
            )
        )
        db.evidence().insertRaw(
            RawMessageEntity(
                "raw-$id", CaptureSource.SMS, null, "bancolombia", null,
                1, 2, null, null, TrustState.ENROLLED_SOURCE, ParseState.SUCCESS, null, null, 1
            )
        )
        db.evidence().insertEvidence(TransactionEvidenceEntity(id, "raw-$id", EvidenceRole.PRIMARY))
    }

    @Test
    fun rulesPreviewRejectsStaleRowsAndPreservesOverridesAndConfirmations() = runBlocking {
        val db = database()
        try {
            val lock = Mutex()
            setup(db)
            capture(db, lock, "t", TxType.EXPENSE, "a")
            val repo = AutomationRepository(db, lock)
            val rule = RuleEntity(
                "r", "Prueba", true, 0, "ALL",
                RuleJson.encode(
                    listOf(
                        RuleCondition(RuleField.MERCHANT, RuleOperator.EQUALS, "shop")
                    )
                ),
                RuleJson.encode(RuleActions(categoryId = "cat", forcePending = true)), 1, 1
            )
            assertTrue(repo.save(rule))
            val preview = repo.preview()
            assertEquals(1, preview.rows.size)
            val tx = checkNotNull(db.transactions().get("t"))
            db.transactions().update(tx.copy(note = "Owner note", revision = 2))
            assertFalse(repo.apply(preview))
            assertTrue(repo.apply(repo.preview()))
            val updated = checkNotNull(db.transactions().get("t"))
            assertEquals("cat", updated.categoryId)
            assertEquals("Owner note", updated.note)
            assertEquals(LedgerStatus.PENDING, updated.status)
            assertEquals(0, repo.preview().rows.size)
            db.decisions().upsertOverride(UserOverrideEntity("t", "categoryId", null, 3, 1))
            db.transactions().update(updated.copy(categoryId = null, status = LedgerStatus.CONFIRMED))
            db.decisions().insert(
                DecisionEntity("owner", DecisionTarget.TRANSACTION, "t", DecisionChoice.CONFIRM, null, 3, 1)
            )
            assertEquals(0, repo.preview().rows.size)
            assertTrue(db.backup().decisions().any { it.reason == "RULE:r" })
        } finally {
            db.close()
        }
    }

    @Test
    fun proposedPairRejectRestoreAndDifferentPairConfirmation() = runBlocking {
        val db = database()
        try {
            val lock = Mutex()
            setup(db)
            capture(db, lock, "out", TxType.EXPENSE, "a")
            capture(db, lock, "in", TxType.INCOME, "b")
            val repo = AutomationRepository(db, lock)
            assertEquals(1, repo.searchTransfers())
            val group = db.backup().transferGroups().single()
            assertEquals(TransferState.PROPOSED, group.state)
            assertEquals(TxType.EXPENSE, db.transactions().get("out")?.type)
            assertEquals(LedgerStatus.PENDING, db.transactions().get("in")?.status)
            assertEquals(LedgerResult.Invalid("TRANSFER_PAIR_REQUIRED"), LedgerRepository(db, lock).confirm("in"))
            assertTrue(repo.decideTransfer(group.id, false))
            assertEquals(0, repo.searchTransfers())
            val backup = BackupService(db, lock, "test")
            assertTrue(backup.apply(backup.snapshot()) is BackupResult.Ok)
            assertEquals(0, repo.searchTransfers())
            capture(db, lock, "other", TxType.INCOME, "b")
            assertEquals(1, repo.searchTransfers())
            val second = db.backup().transferGroups().single()
            assertTrue(repo.decideTransfer(second.id, true))
            assertFalse(repo.decideTransfer(second.id, true))
            assertEquals(TxType.TRANSFER_OUT, db.transactions().get("out")?.type)
            assertEquals(TxType.TRANSFER_IN, db.transactions().get("other")?.type)
            assertEquals(LedgerStatus.CONFIRMED, db.transactions().get("other")?.status)
        } finally {
            db.close()
        }
    }

    @Test
    fun newCaptureAppliesCategoryAndForcePendingBeforeCommit() = runBlocking {
        val db = database()
        try {
            val lock = Mutex()
            setup(db)
            db.accounts().update(checkNotNull(db.accounts().get("a")).copy(last4 = "1234"))
            val repo = AutomationRepository(db, lock)
            assertTrue(
                repo.save(
                    RuleEntity(
                        "r", "Prueba", true, 0, "ALL",
                        RuleJson.encode(
                            listOf(
                                RuleCondition(RuleField.MERCHANT, RuleOperator.EQUALS, "SHOP")
                            )
                        ),
                        RuleJson.encode(RuleActions(categoryId = "cat", forcePending = true)), 1, 1
                    )
                )
            )
            val pipeline = app.finanzas.capture.IngestionPipeline(
                db,
                app.finanzas.capture.FingerprintKeys(db.keyEpochs(), aliasPrefix = "synthetic_rules_"),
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
                "Bancolombia: Pagaste \$1,000.00 a SHOP desde tu producto 1234 el 10/11/2026 10:00:00.",
                1_794_324_000_000,
                1_794_324_000_001,
                app.finanzas.capture.CaptureNative("", "1", true)
            )
            assertEquals(app.finanzas.capture.IngestOutcome.STORED_PENDING, pipeline.ingest(input, source))
            val tx = db.backup().transactions().single()
            assertEquals("cat", tx.categoryId)
            assertEquals(null, tx.note)
            assertEquals(0, app.finanzas.capture.PendingReclassifier(db, lock).run(listOf(source)))
            assertEquals(app.finanzas.capture.IngestOutcome.DUPLICATE, pipeline.ingest(input, source))
            assertEquals(tx, db.backup().transactions().single())
        } finally {
            db.close()
        }
    }
}
