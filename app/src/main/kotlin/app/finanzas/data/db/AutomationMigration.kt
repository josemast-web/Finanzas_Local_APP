package app.finanzas.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

internal val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS rule (id TEXT NOT NULL, name TEXT NOT NULL, enabled INTEGER NOT NULL, " +
                "priority INTEGER NOT NULL, matchMode TEXT NOT NULL, conditionsJson TEXT NOT NULL, " +
                "actionsJson TEXT NOT NULL, createdAtMs INTEGER NOT NULL, " +
                "updatedAtMs INTEGER NOT NULL, PRIMARY KEY(id))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS rejected_transfer_pair (outId TEXT NOT NULL, inId TEXT NOT NULL, " +
                "rejectedAtMs INTEGER NOT NULL, PRIMARY KEY(outId, inId))"
        )
    }
}
internal val MIGRATION_4_6 = object : Migration(4, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_4_5.migrate(db)
        MIGRATION_5_6.migrate(db)
    }
}
