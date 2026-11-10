package app.finanzas.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** Bulk access for logical backup and atomic restore (docs/04). Call inside one Room transaction. */
@Dao
interface BackupDao {
    @Query("SELECT * FROM account")
    suspend fun accounts(): List<AccountEntity>

    @Query("SELECT * FROM account_debit_card")
    suspend fun debitCards(): List<AccountDebitCardEntity>

    @Query("SELECT * FROM category")
    suspend fun categories(): List<CategoryEntity>

    @Query("SELECT * FROM raw_message")
    suspend fun rawMessages(): List<RawMessageEntity>

    @Query("SELECT * FROM event_alias")
    suspend fun aliases(): List<EventAliasEntity>

    @Query("SELECT * FROM parse_attempt")
    suspend fun parseAttempts(): List<ParseAttemptEntity>

    @Query("SELECT * FROM ledger_transaction")
    suspend fun transactions(): List<TransactionEntity>

    @Query("SELECT * FROM transaction_evidence")
    suspend fun evidence(): List<TransactionEvidenceEntity>

    @Query("SELECT * FROM user_override")
    suspend fun overrides(): List<UserOverrideEntity>

    @Query("SELECT * FROM decision")
    suspend fun decisions(): List<DecisionEntity>

    @Query("SELECT * FROM transfer_group")
    suspend fun transferGroups(): List<TransferGroupEntity>

    @Query("SELECT * FROM key_epoch")
    suspend fun keyEpochs(): List<KeyEpochEntity>

    // Delete children before parents so foreign keys stay satisfied.
    @Query("DELETE FROM user_override")
    suspend fun clearOverrides()

    @Query("DELETE FROM decision")
    suspend fun clearDecisions()

    @Query("DELETE FROM transaction_evidence")
    suspend fun clearEvidence()

    @Query("DELETE FROM transfer_group")
    suspend fun clearTransferGroups()

    @Query("DELETE FROM parse_attempt")
    suspend fun clearParseAttempts()

    @Query("DELETE FROM event_alias")
    suspend fun clearAliases()

    @Query("DELETE FROM ledger_transaction")
    suspend fun clearTransactions()

    @Query("DELETE FROM raw_message")
    suspend fun clearRawMessages()

    @Query("DELETE FROM category")
    suspend fun clearCategories()

    @Query("DELETE FROM account")
    suspend fun clearAccounts()

    @Query("DELETE FROM account_debit_card")
    suspend fun clearDebitCards()

    @Query("DELETE FROM key_epoch")
    suspend fun clearKeyEpochs()

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAccounts(rows: List<AccountEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDebitCards(rows: List<AccountDebitCardEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCategories(rows: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRawMessages(rows: List<RawMessageEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAliases(rows: List<EventAliasEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertParseAttempts(rows: List<ParseAttemptEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTransactions(rows: List<TransactionEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEvidence(rows: List<TransactionEvidenceEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertOverrides(rows: List<UserOverrideEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDecisions(rows: List<DecisionEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTransferGroups(rows: List<TransferGroupEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertKeyEpochs(rows: List<KeyEpochEntity>)
}
