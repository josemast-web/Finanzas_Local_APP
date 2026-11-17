package app.finanzas.data.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "budget",
    foreignKeys = [ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"])],
    indices = [Index(value = ["categoryId"], unique = true)]
)
data class BudgetEntity(
    @PrimaryKey val id: String,
    val categoryId: String,
    val monthlyLimitMinor: Long,
    val active: Boolean,
    val createdAtMs: Long
)

enum class RecurringStatus { SUGGESTED, ACTIVE, DISMISSED }

@Entity(tableName = "recurring_series", indices = [Index(value = ["merchantKey"], unique = true)])
data class RecurringSeriesEntity(
    @PrimaryKey val id: String,
    val merchantKey: String,
    val expectedAmountMinor: Long,
    val cadenceDays: Int,
    val lastOccurredAt: String,
    val nextDueDate: String,
    val status: RecurringStatus
)

data class StatementCounts(
    val matched: Int,
    val missingInApp: Int,
    val missingInStatement: Int,
    val amountMismatches: Int,
    val needsReview: Int,
    val created: Int
)

@Entity(
    tableName = "statement_import",
    foreignKeys = [ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"])],
    indices = [Index(value = ["accountId", "fileSha256"], unique = true)]
)
data class StatementImportEntity(
    @PrimaryKey val id: String,
    val accountId: String,
    val periodStart: String,
    val periodEnd: String,
    val fileSha256: String,
    @Embedded val counts: StatementCounts,
    val createdAtMs: Long
)

@Entity(
    tableName = "statement_profile",
    foreignKeys = [ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"])]
)
data class StatementProfileEntity(@PrimaryKey val accountId: String, val mapping: String)

@Dao
interface PlanningDao {
    @Query("SELECT * FROM budget ORDER BY createdAtMs, id")
    fun observeBudgets(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budget")
    suspend fun budgets(): List<BudgetEntity>

    @Query("SELECT * FROM budget WHERE categoryId = :categoryId")
    suspend fun budget(categoryId: String): BudgetEntity?

    @Upsert
    suspend fun saveBudget(row: BudgetEntity)

    @Query("SELECT * FROM recurring_series ORDER BY nextDueDate, merchantKey")
    fun observeSeries(): Flow<List<RecurringSeriesEntity>>

    @Query("SELECT * FROM recurring_series")
    suspend fun series(): List<RecurringSeriesEntity>

    @Query("SELECT * FROM recurring_series WHERE id = :id")
    suspend fun series(id: String): RecurringSeriesEntity?

    @Query("DELETE FROM recurring_series WHERE status = 'SUGGESTED' AND id = :id")
    suspend fun deleteSuggestion(id: String)

    @Upsert
    suspend fun saveSeries(row: RecurringSeriesEntity)

    @Query("SELECT * FROM statement_import")
    suspend fun statements(): List<StatementImportEntity>

    @Query("SELECT fileSha256 FROM statement_import WHERE accountId = :accountId AND fileSha256 = :sha")
    suspend fun imported(accountId: String, sha: String): String?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertStatement(row: StatementImportEntity): Long

    @Query("SELECT * FROM statement_profile")
    suspend fun profiles(): List<StatementProfileEntity>

    @Query("SELECT * FROM statement_profile WHERE accountId = :accountId")
    suspend fun profile(accountId: String): StatementProfileEntity?

    @Upsert
    suspend fun saveProfile(row: StatementProfileEntity)

    @Query("SELECT * FROM transfer_group WHERE state = 'CONFIRMED'")
    fun observeConfirmedGroups(): Flow<List<TransferGroupEntity>>

    @Query("SELECT * FROM transfer_group WHERE state = 'CONFIRMED'")
    suspend fun confirmedGroups(): List<TransferGroupEntity>

    @Query(
        """SELECT DISTINCT e.transactionId FROM transaction_evidence e
        JOIN raw_message r ON e.rawMessageId = r.id
        WHERE r.bankId = 'bancolombia' AND r.sanitizedBody LIKE 'Bancolombia: Factura Programada %'"""
    )
    suspend fun scheduledBills(): List<String>

    @Query(
        """SELECT * FROM ledger_transaction WHERE accountId = :accountId
        AND occurredAt >= :start AND occurredAt < :end ORDER BY occurredAt, id"""
    )
    suspend fun reconcile(accountId: String, start: String, end: String): List<TransactionEntity>

    @Query("DELETE FROM budget")
    suspend fun clearBudgets()

    @Query("DELETE FROM recurring_series")
    suspend fun clearSeries()

    @Query("DELETE FROM statement_import")
    suspend fun clearStatements()

    @Query("DELETE FROM statement_profile")
    suspend fun clearProfiles()
}
