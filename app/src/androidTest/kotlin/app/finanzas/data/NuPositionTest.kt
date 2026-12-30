package app.finanzas.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.finanzas.backup.BackupResult
import app.finanzas.backup.BackupService
import app.finanzas.data.db.AccountEntity
import app.finanzas.data.db.AccountType
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.NuGoalEntity
import app.finanzas.data.db.NuKind
import app.finanzas.data.db.NuPositionEntity
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NuPositionTest {
    @Test
    fun breakdownAndRestoreLeaveTheAccountAndMovementsIntact() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, FinanzasDatabase::class.java).build()
        try {
            val lock = Mutex()
            val repo = NuPositionRepository(db, lock)
            val backups = BackupService(db, lock, "probe")
            val account = AccountEntity(
                "a", "Prueba", AccountType.WALLET, true, "nu", null, "COP", 1_000_000, "2026-01-01", false, 1
            )
            db.accounts().insert(account)
            val cdt = NuPositionEntity(
                UUID.randomUUID().toString(),
                "a",
                NuKind.CDT,
                "CDT",
                800_000L,
                "2027-02-01"
            )
            val pocket = NuPositionEntity(UUID.randomUUID().toString(), "a", NuKind.POCKET, "Viaje", 200_000L, null)
            val plan = NuGoalEntity("a", "2027-03-15", "2027-10-01", 100_000L)
            assertFalse(repo.initialize(listOf(cdt, pocket.copy(amountMinor = 200_001L)), plan))
            assertTrue(repo.initialize(listOf(cdt), plan))
            assertFalse(repo.initialize(listOf(cdt), plan))
            assertFalse(repo.change(null, cdt))
            assertFalse(repo.change(null, pocket.copy(amountMinor = 200_001L)))
            assertTrue(repo.change(null, pocket))
            val snapshot = backups.snapshot()
            assertTrue(repo.change(cdt, cdt.copy(amountMinor = 500_000L)))
            assertFalse(repo.change(cdt, null))
            assertTrue(repo.change(pocket, null))
            assertTrue(backups.apply(snapshot) is BackupResult.Ok)
            assertEquals(snapshot.nuPositions, db.nuPositions().all())
            assertEquals(listOf(plan), db.nuPositions().goals())
            assertEquals(account, db.accounts().get(account.id))
            assertTrue(db.backup().transactions().isEmpty())
        } finally {
            db.close()
        }
    }
}
