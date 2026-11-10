package app.finanzas.data

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.MIGRATION_1_2
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Creates the exported v1 schema, then opens it with Room v2 and real migration SQL. */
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
            .addMigrations(MIGRATION_1_2).build()
        try {
            val account = migrated.accounts().get("a1")
            assertEquals(5_000_000L, account?.openingBalanceMinor)
            assertEquals("2026-05-01T00:00:00", account?.openingAt)
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }
}
