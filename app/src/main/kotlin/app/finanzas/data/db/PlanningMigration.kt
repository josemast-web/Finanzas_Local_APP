package app.finanzas.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// v5 upgrades through the existing v5 -> v6 migration before this step.
internal val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS budget (
                id TEXT NOT NULL PRIMARY KEY, categoryId TEXT NOT NULL, monthlyLimitMinor INTEGER NOT NULL,
                active INTEGER NOT NULL, createdAtMs INTEGER NOT NULL,
                FOREIGN KEY(categoryId) REFERENCES category(id) ON UPDATE NO ACTION ON DELETE NO ACTION)"""
        )
        db.execSQL("CREATE UNIQUE INDEX index_budget_categoryId ON budget (categoryId)")
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS recurring_series (
                id TEXT NOT NULL PRIMARY KEY, merchantKey TEXT NOT NULL, expectedAmountMinor INTEGER NOT NULL,
                cadenceDays INTEGER NOT NULL, lastOccurredAt TEXT NOT NULL, nextDueDate TEXT NOT NULL,
                status TEXT NOT NULL)"""
        )
        db.execSQL("CREATE UNIQUE INDEX index_recurring_series_merchantKey ON recurring_series (merchantKey)")
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS statement_import (
                id TEXT NOT NULL PRIMARY KEY, accountId TEXT NOT NULL, periodStart TEXT NOT NULL,
                periodEnd TEXT NOT NULL, fileSha256 TEXT NOT NULL, matched INTEGER NOT NULL,
                missingInApp INTEGER NOT NULL, missingInStatement INTEGER NOT NULL, amountMismatches INTEGER NOT NULL,
                needsReview INTEGER NOT NULL, created INTEGER NOT NULL, createdAtMs INTEGER NOT NULL,
                FOREIGN KEY(accountId) REFERENCES account(id) ON UPDATE NO ACTION ON DELETE NO ACTION)"""
        )
        db.execSQL(
            "CREATE UNIQUE INDEX index_statement_import_accountId_fileSha256 " +
                "ON statement_import (accountId, fileSha256)"
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS statement_profile (
                accountId TEXT NOT NULL PRIMARY KEY, mapping TEXT NOT NULL,
                FOREIGN KEY(accountId) REFERENCES account(id) ON UPDATE NO ACTION ON DELETE NO ACTION)"""
        )
    }
}
