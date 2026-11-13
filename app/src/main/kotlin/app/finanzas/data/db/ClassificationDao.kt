package app.finanzas.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ClassificationDao {
    @Query("SELECT * FROM tag ORDER BY archived, name COLLATE NOCASE")
    fun observeTags(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tag")
    suspend fun tags(): List<TagEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTags(rows: List<TagEntity>)

    @Update
    suspend fun updateTag(tag: TagEntity)

    @Query("SELECT * FROM transaction_tag")
    fun observeLinks(): Flow<List<TransactionTagEntity>>

    @Query("SELECT * FROM transaction_tag")
    suspend fun links(): List<TransactionTagEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLinks(rows: List<TransactionTagEntity>)

    @Query("DELETE FROM transaction_tag WHERE transactionId = :id")
    suspend fun clearLinks(id: String)

    @Query("SELECT * FROM transaction_split ORDER BY sortOrder")
    fun observeSplits(): Flow<List<TransactionSplitEntity>>

    @Query("SELECT * FROM transaction_split ORDER BY sortOrder")
    suspend fun splits(): List<TransactionSplitEntity>

    @Query("SELECT * FROM transaction_split WHERE transactionId = :id ORDER BY sortOrder")
    suspend fun splitsFor(id: String): List<TransactionSplitEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSplits(rows: List<TransactionSplitEntity>)

    @Query("DELETE FROM transaction_split WHERE transactionId = :id")
    suspend fun clearSplits(id: String)

    @Query("DELETE FROM transaction_tag")
    suspend fun clearAllLinks()

    @Query("DELETE FROM transaction_split")
    suspend fun clearAllSplits()

    @Query("DELETE FROM tag")
    suspend fun clearTags()

    @Query(
        "UPDATE ledger_transaction SET merchant = :merchant WHERE merchant IS NULL " +
            "AND status IN ('CONFIRMED', 'PENDING') AND id IN " +
            "(SELECT transactionId FROM transaction_evidence WHERE rawMessageId = :rawId) " +
            "AND NOT EXISTS (SELECT 1 FROM user_override u WHERE u.transactionId = ledger_transaction.id " +
            "AND u.field = 'merchant') " +
            "AND NOT EXISTS (SELECT 1 FROM decision d WHERE d.targetKind = 'RAW_MESSAGE' AND d.targetId = :rawId)"
    )
    suspend fun fillMerchant(rawId: String, merchant: String): Int
}
