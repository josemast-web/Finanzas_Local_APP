package app.finanzas.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AccountEntity::class,
        NuPositionEntity::class,
        NuGoalEntity::class,
        AccountDebitCardEntity::class,
        CategoryEntity::class,
        RawMessageEntity::class,
        EventAliasEntity::class,
        ParseAttemptEntity::class,
        TransactionEntity::class,
        TransactionEvidenceEntity::class,
        UserOverrideEntity::class,
        DecisionEntity::class,
        TransferGroupEntity::class,
        KeyEpochEntity::class,
        TagEntity::class, TransactionTagEntity::class, TransactionSplitEntity::class,
        RuleEntity::class, RejectedTransferPairEntity::class,
        BudgetEntity::class, RecurringSeriesEntity::class, StatementImportEntity::class, StatementProfileEntity::class
    ],
    version = 8,
    exportSchema = true
)
abstract class FinanzasDatabase : RoomDatabase() {
    abstract fun accounts(): AccountDao
    abstract fun nuPositions(): NuPositionDao
    abstract fun categories(): CategoryDao
    abstract fun transactions(): TransactionDao
    abstract fun evidence(): EvidenceDao
    abstract fun decisions(): DecisionDao
    abstract fun keyEpochs(): KeyEpochDao
    abstract fun backup(): BackupDao
    abstract fun classifications(): ClassificationDao
    abstract fun automation(): AutomationDao
    abstract fun planning(): PlanningDao

    companion object {
        private const val NAME = "finanzas.db"

        /** No destructive migration fallback (CLAUDE.md): a missing migration fails loudly. */
        fun build(context: Context): FinanzasDatabase =
            Room.databaseBuilder(context, FinanzasDatabase::class.java, NAME)
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_3_5,
                    MIGRATION_5_6,
                    MIGRATION_4_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8
                )
                .addCallback(SeedCallback)
                .build()
    }
}

/** Existing date-only anchors keep their original start-of-day meaning. */
internal val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE account ADD COLUMN openingAt TEXT NOT NULL DEFAULT ''")
        db.execSQL("UPDATE account SET openingAt = openingDate || 'T00:00:00'")
    }
}

/** Card aliases require explicit owner enrollment; existing accounts remain unresolved. */
internal val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE account ADD COLUMN debitCardLast4 TEXT")
        db.execSQL("CREATE INDEX index_account_debitCardLast4 ON account (debitCardLast4)")
    }
}

/** Preserve explicitly enrolled v3 card suffixes in the normalized many-card mapping. */
internal val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS account_debit_card (accountId TEXT NOT NULL, last4 TEXT NOT NULL, " +
                "PRIMARY KEY(accountId, last4), FOREIGN KEY(accountId) REFERENCES account(id) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE)"
        )
        db.execSQL("CREATE INDEX index_account_debit_card_last4 ON account_debit_card (last4)")
        db.execSQL(
            "INSERT INTO account_debit_card (accountId, last4) " +
                "SELECT id, debitCardLast4 FROM account WHERE debitCardLast4 IS NOT NULL"
        )
        db.execSQL("UPDATE account SET debitCardLast4 = NULL")
    }
}

/** Default categories with fixed IDs. They are not financial data and are editable by the owner. */
internal object DefaultCategories {
    val all: List<CategoryEntity> = listOf(
        cat("cat-food", "Alimentaci\u00f3n", CategoryKind.EXPENSE, 1),
        cat("cat-transport", "Transporte", CategoryKind.EXPENSE, 2),
        cat("cat-housing", "Vivienda", CategoryKind.EXPENSE, 3),
        cat("cat-utilities", "Servicios p\u00fablicos", CategoryKind.EXPENSE, 4),
        cat("cat-health", "Salud", CategoryKind.EXPENSE, 5),
        cat("cat-education", "Educaci\u00f3n", CategoryKind.EXPENSE, 6),
        cat("cat-leisure", "Entretenimiento", CategoryKind.EXPENSE, 7),
        cat("cat-shopping", "Compras", CategoryKind.EXPENSE, 8),
        cat("cat-fees", "Comisiones bancarias", CategoryKind.EXPENSE, 9),
        cat("cat-other-expense", "Otros gastos", CategoryKind.EXPENSE, 10),
        cat("cat-salary", "Salario", CategoryKind.INCOME, 11),
        cat("cat-other-income", "Otros ingresos", CategoryKind.INCOME, 12)
    )

    private fun cat(id: String, name: String, kind: CategoryKind, order: Int) =
        CategoryEntity(id = id, name = name, kind = kind, sortOrder = order, archived = false, system = true)
}

private object SeedCallback : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        DefaultCategories.all.forEach { c ->
            db.execSQL(
                "INSERT OR IGNORE INTO category (id, name, kind, sortOrder, archived, system) " +
                    "VALUES (?, ?, ?, ?, 0, 1)",
                arrayOf<Any>(c.id, c.name, c.kind.name, c.sortOrder)
            )
        }
    }
}
