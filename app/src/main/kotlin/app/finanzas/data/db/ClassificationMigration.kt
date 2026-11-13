package app.finanzas.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

internal val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE ledger_transaction ADD COLUMN merchant TEXT")
        db.execSQL("ALTER TABLE ledger_transaction ADD COLUMN excludeFromReports INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE category ADD COLUMN colorKey TEXT NOT NULL DEFAULT 'blue'")
        db.execSQL("ALTER TABLE category ADD COLUMN iconKey TEXT NOT NULL DEFAULT 'ShoppingCart'")
        db.execSQL("ALTER TABLE category ADD COLUMN parentId TEXT REFERENCES category(id)")
        db.execSQL("CREATE INDEX index_category_parentId ON category (parentId)")
        db.execSQL(
            "CREATE TABLE tag (id TEXT NOT NULL PRIMARY KEY, name TEXT COLLATE NOCASE NOT NULL, archived " +
                "INTEGER NOT NULL)"
        )
        db.execSQL("CREATE UNIQUE INDEX index_tag_name ON tag (name)")
        db.execSQL(
            "CREATE TABLE transaction_tag (transactionId TEXT NOT NULL, tagId TEXT NOT NULL, " +
                "PRIMARY KEY(transactionId, tagId), " +
                "FOREIGN KEY(transactionId) REFERENCES ledger_transaction(id) ON DELETE CASCADE, " +
                "FOREIGN KEY(tagId) REFERENCES tag(id) ON DELETE NO ACTION)"
        )
        db.execSQL("CREATE INDEX index_transaction_tag_tagId ON transaction_tag (tagId)")
        db.execSQL(
            "CREATE TABLE transaction_split (id TEXT NOT NULL PRIMARY KEY, transactionId TEXT NOT NULL, " +
                "categoryId TEXT, amountMinor INTEGER NOT NULL, note TEXT, sortOrder INTEGER NOT NULL, " +
                "FOREIGN KEY(transactionId) REFERENCES ledger_transaction(id) ON DELETE CASCADE, " +
                "FOREIGN KEY(categoryId) REFERENCES category(id) ON DELETE NO ACTION)"
        )
        db.execSQL("CREATE INDEX index_transaction_split_transactionId ON transaction_split (transactionId)")
        db.execSQL("CREATE INDEX index_transaction_split_categoryId ON transaction_split (categoryId)")
    }
}

internal val MIGRATION_3_5 = object : Migration(3, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_3_4.migrate(db)
        MIGRATION_4_5.migrate(db)
    }
}
