package app.finanzas.data

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.finanzas.data.db.FinanzasDatabase
import app.finanzas.data.db.MIGRATION_1_2
import app.finanzas.data.db.MIGRATION_2_3
import app.finanzas.data.db.MIGRATION_3_4
import app.finanzas.data.db.MIGRATION_3_5
import app.finanzas.data.db.MIGRATION_4_5
import app.finanzas.data.db.MIGRATION_4_6
import app.finanzas.data.db.MIGRATION_5_6
import app.finanzas.data.db.MIGRATION_6_7
import app.finanzas.data.db.MIGRATION_7_8
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Creates exported old schemas, then opens them with Room v8 and real migration SQL. */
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
            .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_4_6,
                MIGRATION_6_7,
                MIGRATION_7_8
            ).build()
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
            .addMigrations(MIGRATION_3_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8).build()
        try {
            assertEquals(5_000_000L, migrated.accounts().get("a1")?.openingBalanceMinor)
            assertEquals(null, migrated.accounts().get("a1")?.debitCardLast4)
            assertEquals(listOf("5678"), migrated.accounts().debitCardsFor("a1").map { it.last4 })
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun versionThreePreservesEveryMovementCategoryAndBalance() = verifyFoundationMigration(3)

    @Test
    fun versionFourPreservesEveryMovementCategoryAndBalance() = verifyFoundationMigration(4)

    @Test
    fun versionFivePreservesEveryMovementCategoryAndBalance() = verifyFoundationMigration(5)

    @Test
    fun versionSixPreservesEveryMovementCategoryAndBalance() = verifyFoundationMigration(6)

    @Test
    fun versionSevenPreservesEveryMovementCategoryAndBalance() = verifyFoundationMigration(7)

    private fun verifyFoundationMigration(version: Int) = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val name = "foundation-v$version-probe.db"
        context.deleteDatabase(name)
        val schema = instrumentation.context.assets.open("app.finanzas.data.db.FinanzasDatabase/$version.json")
            .bufferedReader().use { JSONObject(it.readText()) }.getJSONObject("database")
        val sqlite = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null)
        val before: Map<String, List<List<String?>>>
        try {
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                sqlite.execSQL(entity.getString("createSql").replace("${'$'}{TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    sqlite.execSQL(
                        indices.getJSONObject(j).getString("createSql").replace("${'$'}{TABLE_NAME}", table)
                    )
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) sqlite.execSQL(setup.getString(i))
            sqlite.execSQL(
                "INSERT INTO account (id,label,type,owned,bankId,last4,currency,openingBalanceMinor," +
                    "openingDate,archived,createdAtMs,openingAt) VALUES ('a','Prueba','SAVINGS',1," +
                    "'bancolombia','1234','COP',5000000,'2026-01-01',0,1,'2026-01-01T00:00:00')"
            )
            sqlite.execSQL(
                "INSERT INTO category (id,name,kind,sortOrder,archived,system) VALUES ('c','Prueba','EXPENSE',1,0,0)"
            )
            for (i in 1..3) {
                sqlite.execSQL(
                    "INSERT INTO ledger_transaction (id,accountId,type,amountMinor,occurredAt,zoneId," +
                        "timeBasis,status,pendingReason,categoryId,description,note,origin,transferGroupId," +
                        "derivedAmountMinor,derivedType,derivedOccurredAt,derivedAccountLast4," +
                        "counterpartyLast4,revision,createdAtMs,updatedAtMs) VALUES " +
                        "('t$i','a','EXPENSE',${i * 100},'2026-10-25T10:21','America/Bogota','MANUAL'," +
                        "'CONFIRMED',NULL,'c',NULL,'synthetic','MANUAL',NULL,NULL,NULL,NULL,NULL,NULL,1,1,1)"
                )
            }
            before = listOf("account", "category", "ledger_transaction").associateWith { table ->
                sqlite.rawQuery("SELECT * FROM $table ORDER BY id", null).use { cursor ->
                    buildList {
                        while (cursor.moveToNext()) add((0 until cursor.columnCount).map { cursor.getString(it) })
                    }
                }
            }
            sqlite.version = version
        } finally {
            sqlite.close()
        }
        val migrated = Room.databaseBuilder(context, FinanzasDatabase::class.java, name)
            .addMigrations(MIGRATION_3_5, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_4_6, MIGRATION_6_7, MIGRATION_7_8)
            .build()
        try {
            val database = migrated.openHelper.writableDatabase
            before.forEach { (table, rows) ->
                val oldColumns = schema.getJSONArray("entities").let { entities ->
                    (0 until entities.length()).map { entities.getJSONObject(it) }.first {
                        it.getString("tableName") ==
                            table
                    }.getJSONArray("fields")
                }
                val columns = (0 until oldColumns.length()).joinToString(",") {
                    oldColumns.getJSONObject(it).getString("columnName")
                }
                val after = database.query("SELECT $columns FROM $table ORDER BY id").use { cursor ->
                    buildList {
                        while (cursor.moveToNext()) add((0 until cursor.columnCount).map { cursor.getString(it) })
                    }
                }
                assertEquals("$table values", rows, after)
            }
            val txs = migrated.backup().transactions()
            assertEquals(3, txs.size)
            assertEquals(
                4_999_400L,
                app.finanzas.domain.SummaryCalculator.balance(
                    5_000_000L,
                    txs.map {
                        it.type to
                            it.amountMinor
                    }
                )
            )
            org.junit.Assert.assertTrue(txs.all { it.merchant == null && !it.excludeFromReports })
            assertEquals("blue", migrated.categories().get("c")?.colorKey)
            assertEquals(emptyList<Any>(), migrated.planning().budgets())
            assertEquals(emptyList<Any>(), migrated.planning().series())
            assertEquals(emptyList<Any>(), migrated.planning().statements())
            assertEquals(emptyList<Any>(), migrated.planning().profiles())
            assertEquals(emptyList<Any>(), migrated.nuPositions().all())
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }
}
