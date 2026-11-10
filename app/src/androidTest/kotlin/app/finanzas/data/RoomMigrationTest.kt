package app.finanzas.data

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.MIGRATION_1_2
import app.finanzas.data.db.MIGRATION_2_3
import app.finanzas.data.db.MIGRATION_3_4
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Creates exported old schemas, then opens them with Room v4 and real migration SQL. */
@RunWith(AndroidJUnit4::class)
class RoomMigrationTest {
    @Test
    fun existingAccountKeepsBalanceAndStartOfDayAnchor() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val name = "migration-probe.db"
        context.deleteDatabase(name)
        val schema = instrumentation.context.assets.open("app.finanzas.data.db.FinanzasDatabase/1.json")
            .bufferedReader().use { JSONObject(it.readText()) }.getJSONObject("database")
        val sqlite = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null)
        try {
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                sqlite.execSQL(entity.getString("createSql").replace("${'$'}{TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    sqlite.execSQL(indices.getJSONObject(j).getString("createSql").replace("${'$'}{TABLE_NAME}", table))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) sqlite.execSQL(setup.getString(i))
            sqlite.execSQL(
                "INSERT INTO account (id,label,type,owned,bankId,last4,currency,openingBalanceMinor," +
                    "openingDate,archived,createdAtMs) VALUES ('a1','Prueba','SAVINGS',1,'bancolombia'," +
                    "'1234','COP',5000000,'2026-05-01',0,1)"
            )
            sqlite.version = 1
        } finally {
            sqlite.close()
        }
        val migrated = Room.databaseBuilder(context, FinanzasDatabase::class.java, name)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build()
        try {
            val account = migrated.accounts().get("a1")
            assertEquals(5_000_000L, account?.openingBalanceMinor)
            assertEquals("2026-05-01T00:00:00", account?.openingAt)
            assertEquals(null, account?.debitCardLast4)
            assertEquals(emptyList<Any>(), migrated.accounts().debitCardsFor("a1"))
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun versionThreeCardMappingMovesToAliasTable() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val name = "migration-card-probe.db"
        context.deleteDatabase(name)
        val schema = instrumentation.context.assets.open("app.finanzas.data.db.FinanzasDatabase/3.json")
            .bufferedReader().use { JSONObject(it.readText()) }.getJSONObject("database")
        val sqlite = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null)
        try {
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                sqlite.execSQL(entity.getString("createSql").replace("${'$'}{TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    sqlite.execSQL(indices.getJSONObject(j).getString("createSql").replace("${'$'}{TABLE_NAME}", table))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) sqlite.execSQL(setup.getString(i))
            sqlite.execSQL(
                "INSERT INTO account (id,label,type,owned,bankId,last4,currency,openingBalanceMinor," +
                    "openingDate,archived,createdAtMs,openingAt,debitCardLast4) VALUES " +
                    "('a1','Prueba','SAVINGS',1,'bancolombia','1234','COP',5000000," +
                    "'2026-05-01',0,1,'2026-05-01T00:00:00','5678')"
            )
            sqlite.version = 3
        } finally {
            sqlite.close()
        }
        val migrated = Room.databaseBuilder(context, FinanzasDatabase::class.java, name)
            .addMigrations(MIGRATION_3_4).build()
        try {
            assertEquals(5_000_000L, migrated.accounts().get("a1")?.openingBalanceMinor)
            assertEquals(null, migrated.accounts().get("a1")?.debitCardLast4)
            assertEquals(listOf("5678"), migrated.accounts().debitCardsFor("a1").map { it.last4 })
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }
}
