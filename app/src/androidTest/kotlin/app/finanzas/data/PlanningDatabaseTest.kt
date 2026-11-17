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
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.Origin
import app.finanzas.data.db.RecurringStatus
import app.finanzas.domain.StatementCsv
import app.finanzas.domain.StatementDate
import app.finanzas.domain.StatementDirection
import app.finanzas.domain.StatementMapping
import app.finanzas.domain.StatementParse
import app.finanzas.parser.AmountFormat
import app.finanzas.parser.TxType
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlanningDatabaseTest {
    private val first = LocalDate.of(2026, 1, 2)

    @Test
    fun duplicateCommitIsAccountScopedAndImportDoesNotKeepRawText() = withDb { db, lock ->
        val repository = StatementRepository(db, lock)
        val draft = draft("a")
        val review = (repository.preview(draft) as StatementResult.Ok).value
        assertEquals(2, review.missingInApp.size)
        val selected = setOf(review.missingInApp.first().row)
        assertTrue(repository.commit(draft, review, selected) is StatementResult.Ok)
        assertEquals(StatementResult.Duplicate, repository.preview(draft))
        assertEquals(StatementResult.Duplicate, repository.commit(draft, review, selected))
        assertTrue(repository.preview(draft.copy(accountId = "b")) is StatementResult.Ok)
        assertEquals(draft.mapping, repository.profile("a"))
        val tx = db.backup().transactions().single()
        assertEquals(Origin.IMPORTED, tx.origin)
        assertEquals(1, db.planning().statements().single().counts.created)
        assertNull(tx.description)
        assertTrue(db.backup().rawMessages().isEmpty())
    }

    @Test
    fun staleStatementCannotOverwriteUserDecisionAndPlanningSurvivesRestore() = withDb { db, lock ->
        val repository = StatementRepository(db, lock)
        val draft = draft("a")
        val before = (repository.preview(draft) as StatementResult.Ok).value
        val ledger = LedgerRepository(db, lock)
        val input = MovementInput(TxType.EXPENSE, "a", null, 1_000, first.atTime(12, 0), "cat", null, "Prueba")
        assertEquals(LedgerResult.Ok, ledger.createManual(input))
        assertEquals(StatementResult.Stale, repository.commit(draft, before, setOf(before.missingInApp.first().row)))
        val reviewed = (repository.preview(draft) as StatementResult.Ok).value
        assertTrue(repository.commit(draft, reviewed, emptySet()) is StatementResult.Ok)

        val planning = PlanningRepository(db, lock)
        assertTrue(planning.saveBudget("cat", 2_000, true))
        assertTrue(planning.saveBudget("cat", 3_000, true))
        assertEquals(1, db.planning().budgets().size)
        assertEquals(LedgerResult.Ok, ledger.createManual(input.copy(occurredAt = first.plusDays(30).atTime(12, 0))))
        assertEquals(LedgerResult.Ok, ledger.createManual(input.copy(occurredAt = first.plusDays(60).atTime(12, 0))))
        planning.detect()
        val suggested = db.planning().series().single()
        assertTrue(planning.decideSeries(suggested.id, RecurringStatus.DISMISSED))

        val service = BackupService(db, lock, "test")
        val snapshot = service.snapshot()
        assertTrue(service.apply(snapshot) is BackupResult.Ok)
        planning.detect()
        assertEquals(RecurringStatus.DISMISSED, db.planning().series().single().status)
        assertEquals(3_000L, db.planning().budgets().single().monthlyLimitMinor)
        assertEquals(StatementResult.Duplicate, repository.preview(draft))
    }

    private fun withDb(block: suspend (FinanzasDatabase, Mutex) -> Unit) = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            FinanzasDatabase::class.java
        ).build()
        try {
            for (id in listOf("a", "b")) {
                db.accounts().insert(
                    AccountEntity(id, id, AccountType.SAVINGS, true, null, null, "COP", 0, "2025-12-01", false, 1)
                )
            }
            db.categories().insert(CategoryEntity("cat", "Prueba", CategoryKind.EXPENSE, 0, false, false))
            block(db, Mutex())
        } finally {
            db.close()
        }
    }

    private fun draft(accountId: String): StatementDraft {
        val text = "Fecha;Detalle;Importe\n2026-01-02;Prueba 123456789;-10,00\n2026-01-03;Prueba;+20"
        val file = checkNotNull(StatementCsv.read(text.toByteArray()))
        val mapping =
            StatementMapping(0, 1, 2, null, StatementDate.ISO, AmountFormat.CO, StatementDirection.POSITIVE_CREDIT)
        val lines = (StatementCsv.parse(file, mapping) as StatementParse.Ok).lines
        return StatementDraft(accountId, file.sha256, mapping, lines, first..first.plusDays(1))
    }
}
