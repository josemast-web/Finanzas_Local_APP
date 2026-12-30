package app.finanzas.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

enum class NuKind { CDT, POCKET }

@Entity(
    tableName = "nu_goal",
    foreignKeys = [ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"])]
)
data class NuGoalEntity(
    @PrimaryKey val accountId: String,
    val firstDate: String,
    val targetDate: String,
    val monthlyMinor: Long
)

/** A portion of an existing Nu account balance, never an additional asset or movement. */
@Entity(
    tableName = "nu_position",
    indices = [Index("accountId")],
    foreignKeys = [ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"])]
)
data class NuPositionEntity(
    @PrimaryKey val id: String,
    val accountId: String,
    val kind: NuKind,
    val name: String,
    val amountMinor: Long,
    val maturity: String?
)

@Dao
interface NuPositionDao {
    @Query("SELECT * FROM nu_goal")
    fun observeGoals(): Flow<List<NuGoalEntity>>

    @Query("SELECT * FROM nu_goal ORDER BY accountId")
    suspend fun goals(): List<NuGoalEntity>

    @Upsert
    suspend fun saveGoals(goals: List<NuGoalEntity>)

    @Query("DELETE FROM nu_goal WHERE accountId = :accountId")
    suspend fun removeGoal(accountId: String)

    @Query("DELETE FROM nu_goal")
    suspend fun clearGoals()

    @Query("SELECT * FROM nu_position ORDER BY kind, maturity, name, id")
    fun observe(): Flow<List<NuPositionEntity>>

    @Query("SELECT * FROM nu_position ORDER BY id")
    suspend fun all(): List<NuPositionEntity>

    @Query("SELECT * FROM nu_position WHERE accountId = :accountId")
    suspend fun forAccount(accountId: String): List<NuPositionEntity>

    @Query("SELECT * FROM ledger_transaction WHERE status = 'CONFIRMED' AND accountId = :accountId")
    suspend fun confirmed(accountId: String): List<TransactionEntity>

    @Insert
    suspend fun insert(rows: List<NuPositionEntity>)

    @Update
    suspend fun update(row: NuPositionEntity)

    @Query("DELETE FROM nu_position WHERE id = :id")
    suspend fun remove(id: String)

    @Query("DELETE FROM nu_position")
    suspend fun clear()
}

internal val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE nu_position (
                id TEXT NOT NULL PRIMARY KEY, accountId TEXT NOT NULL, kind TEXT NOT NULL,
                name TEXT NOT NULL, amountMinor INTEGER NOT NULL, maturity TEXT,
                FOREIGN KEY(accountId) REFERENCES account(id) ON UPDATE NO ACTION ON DELETE NO ACTION)"""
        )
        db.execSQL("CREATE INDEX index_nu_position_accountId ON nu_position (accountId)")
        db.execSQL(
            """CREATE TABLE nu_goal (
                accountId TEXT NOT NULL PRIMARY KEY, firstDate TEXT NOT NULL, targetDate TEXT NOT NULL,
                monthlyMinor INTEGER NOT NULL,
                FOREIGN KEY(accountId) REFERENCES account(id) ON UPDATE NO ACTION ON DELETE NO ACTION)"""
        )
    }
}
