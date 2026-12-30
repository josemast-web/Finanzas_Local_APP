package app.finanzas.data.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import app.finanzas.parser.TxType
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM account ORDER BY archived, label")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT COUNT(*) FROM account WHERE owned = 1 AND archived = 0")
    suspend fun countActiveOwned(): Int

    @Query("SELECT * FROM account WHERE id = :id")
    suspend fun get(id: String): AccountEntity?

    @Query("SELECT * FROM account WHERE owned = 1 AND archived = 0 AND last4 = :last4")
    suspend fun findOwnedByLast4(last4: String): List<AccountEntity>

    @Query(
        "SELECT account.* FROM account INNER JOIN account_debit_card ON account.id = account_debit_card.accountId " +
            "WHERE account.owned = 1 AND account.archived = 0 AND account_debit_card.last4 = :last4"
    )
    suspend fun findOwnedByDebitCardLast4(last4: String): List<AccountEntity>

    @Query("SELECT * FROM account_debit_card")
    fun observeDebitCards(): Flow<List<AccountDebitCardEntity>>

    @Query("SELECT * FROM account_debit_card WHERE accountId = :accountId ORDER BY last4")
    suspend fun debitCardsFor(accountId: String): List<AccountDebitCardEntity>

    @Query("DELETE FROM account_debit_card WHERE accountId = :accountId")
    suspend fun clearDebitCardsFor(accountId: String)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDebitCards(cards: List<AccountDebitCardEntity>)

    @Query("SELECT * FROM account WHERE owned = 1 AND archived = 0 AND bankId = :bankId")
    suspend fun findOwnedByBank(bankId: String): List<AccountEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(account: AccountEntity)

    @Update
    suspend fun update(account: AccountEntity)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM category ORDER BY archived, sortOrder, name")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM category WHERE id = :id")
    suspend fun get(id: String): CategoryEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM category")
    suspend fun maxSortOrder(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIfMissing(categories: List<CategoryEntity>)

    @Update
    suspend fun update(category: CategoryEntity)
}

/** Transaction row with display names resolved by LEFT JOIN. */
data class TransactionRow(@Embedded val tx: TransactionEntity, val accountLabel: String?, val categoryName: String?)

@Dao
interface TransactionDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(tx: TransactionEntity)

    @Update
    suspend fun update(tx: TransactionEntity)

    @Query("SELECT * FROM ledger_transaction WHERE id = :id")
    suspend fun get(id: String): TransactionEntity?

    @Query(
        "SELECT t.*, a.label AS accountLabel, c.name AS categoryName FROM ledger_transaction t " +
            "LEFT JOIN account a ON a.id = t.accountId LEFT JOIN category c ON c.id = t.categoryId " +
            "WHERE t.id = :id"
    )
    fun observeRow(id: String): Flow<TransactionRow?>

    /** Confirmed and pending rows in [fromInclusive, toExclusive) local time, newest first. */
    @Query(
        "SELECT t.*, a.label AS accountLabel, c.name AS categoryName FROM ledger_transaction t " +
            "LEFT JOIN account a ON a.id = t.accountId LEFT JOIN category c ON c.id = t.categoryId " +
            "WHERE t.status IN ('CONFIRMED', 'PENDING') AND t.occurredAt >= :fromInclusive " +
            "AND t.occurredAt < :toExclusive ORDER BY t.occurredAt DESC, t.createdAtMs DESC"
    )
    fun observeRange(fromInclusive: String, toExclusive: String): Flow<List<TransactionRow>>

    @Query(
        "SELECT t.*, a.label AS accountLabel, c.name AS categoryName FROM ledger_transaction t " +
            "LEFT JOIN account a ON a.id = t.accountId LEFT JOIN category c ON c.id = t.categoryId " +
            "WHERE t.status = 'PENDING' ORDER BY t.occurredAt DESC"
    )
    fun observePending(): Flow<List<TransactionRow>>

    /** Ignored by the owner; shown only in the Ignored list, never in totals. */
    @Query(
        "SELECT t.*, a.label AS accountLabel, c.name AS categoryName FROM ledger_transaction t " +
            "LEFT JOIN account a ON a.id = t.accountId LEFT JOIN category c ON c.id = t.categoryId " +
            "WHERE t.status = 'IGNORED' ORDER BY t.updatedAtMs DESC, t.id"
    )
    fun observeIgnored(): Flow<List<TransactionRow>>

    /** Confirmed and pending rows of every month, newest first, for a search without month limit. */
    @Query(
        "SELECT t.*, a.label AS accountLabel, c.name AS categoryName FROM ledger_transaction t " +
            "LEFT JOIN account a ON a.id = t.accountId LEFT JOIN category c ON c.id = t.categoryId " +
            "WHERE t.status IN ('CONFIRMED', 'PENDING') ORDER BY t.occurredAt DESC, t.createdAtMs DESC"
    )
    fun observeActive(): Flow<List<TransactionRow>>

    @Query(
        "SELECT t.*, a.label AS accountLabel, c.name AS categoryName FROM ledger_transaction t " +
            "LEFT JOIN account a ON a.id = t.accountId LEFT JOIN category c ON c.id = t.categoryId " +
            "WHERE t.status = 'CONFIRMED' AND t.type = 'EXPENSE' AND EXISTS (" +
            "SELECT 1 FROM transaction_evidence e JOIN raw_message r ON r.id = e.rawMessageId " +
            "WHERE e.transactionId = t.id AND r.sourceKind = 'SMS' AND r.sourceKey IN (:senders) " +
            "AND r.sourceTimestampMs >= :start AND r.sourceTimestampMs < :end) " +
            "ORDER BY t.occurredAt DESC, t.id"
    )
    fun observePayees(start: Long, end: Long, senders: List<String>): Flow<List<TransactionRow>>

    /** Pending captured movements the owner has not touched (no edit, no transfer group). */
    @Query(
        "SELECT * FROM ledger_transaction WHERE status = 'PENDING' AND revision = 1 " +
            "AND origin != 'MANUAL' AND transferGroupId IS NULL"
    )
    suspend fun pendingUntouchedCaptures(): List<TransactionEntity>

    /** Repairs the missing category reminder on older auto-confirmed captures only. */
    @Query(
        "UPDATE ledger_transaction SET note = :note, updatedAtMs = :now " +
            "WHERE status = 'CONFIRMED' AND type = 'EXPENSE' AND origin != 'MANUAL' " +
            "AND revision = 1 AND categoryId IS NULL AND note IS NULL AND transferGroupId IS NULL"
    )
    suspend fun annotateUncategorizedAutoExpenses(note: String, now: Long): Int

    @Query("SELECT * FROM ledger_transaction WHERE status = 'CONFIRMED' AND accountId IS NOT NULL")
    fun observeConfirmedWithAccount(): Flow<List<TransactionEntity>>

    /** Room emits on every ledger invalidation, including edits that leave the count unchanged. */
    @Query("SELECT COUNT(*) FROM ledger_transaction")
    fun watchLedger(): Flow<Int>

    @Query(
        "SELECT t.* FROM ledger_transaction t WHERE " +
            "((t.occurredAt >= :start AND t.occurredAt < :end) OR " +
            "(t.derivedOccurredAt >= :start AND t.derivedOccurredAt < :end)) AND NOT EXISTS (" +
            "SELECT 1 FROM transaction_evidence e JOIN raw_message r ON r.id = e.rawMessageId " +
            "WHERE e.transactionId = t.id AND e.role = 'PRIMARY' AND r.sourceKind = 'EMAIL')"
    )
    suspend fun emailImportCandidates(start: String, end: String): List<TransactionEntity>

    /** Candidate signals only; never merges (docs/02 Level 2). */
    @Query(
        "SELECT * FROM ledger_transaction WHERE id != :excludeId AND accountId = :accountId " +
            "AND type = :type AND amountMinor = :amountMinor AND status IN ('CONFIRMED', 'PENDING') " +
            "AND occurredAt >= :from AND occurredAt <= :to"
    )
    suspend fun findSimilar(
        excludeId: String,
        accountId: String,
        type: TxType,
        amountMinor: Long,
        from: String,
        to: String
    ): List<TransactionEntity>
}

@Dao
interface EvidenceDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRaw(message: RawMessageEntity)

    @Update
    suspend fun updateRaw(message: RawMessageEntity)

    @Query("SELECT * FROM raw_message WHERE id = :id")
    suspend fun getRaw(id: String): RawMessageEntity?

    @Query("SELECT * FROM event_alias WHERE namespace = :namespace AND alias = :alias")
    suspend fun findAlias(namespace: String, alias: String): EventAliasEntity?

    @Query("SELECT alias FROM event_alias WHERE namespace = :namespace AND alias IN (:aliases)")
    suspend fun aliasesIn(namespace: String, aliases: List<String>): List<String>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAlias(alias: EventAliasEntity)

    @Insert
    suspend fun insertParseAttempt(attempt: ParseAttemptEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEvidence(evidence: TransactionEvidenceEntity)

    @Query(
        "SELECT r.* FROM raw_message r JOIN transaction_evidence e ON e.rawMessageId = r.id " +
            "WHERE e.transactionId = :transactionId"
    )
    fun observeEvidenceFor(transactionId: String): Flow<List<RawMessageEntity>>

    /**
     * Metadata-only or failed captures with no movement whose latest owner decision, if any,
     * reopened them. Decisions are append-only; the highest revision is the current one.
     */
    @Query(
        "SELECT * FROM raw_message r WHERE r.pendingReason IS NOT NULL " +
            "AND NOT EXISTS (SELECT 1 FROM transaction_evidence e WHERE e.rawMessageId = r.id) " +
            "AND NOT EXISTS (SELECT 1 FROM decision d WHERE d.targetKind = 'RAW_MESSAGE' AND d.targetId = r.id " +
            "AND d.choice != 'EDIT' AND NOT EXISTS (SELECT 1 FROM decision n " +
            "WHERE n.targetKind = 'RAW_MESSAGE' AND n.targetId = r.id AND n.revision > d.revision)) " +
            "ORDER BY r.capturedAtMs DESC"
    )
    fun observePendingRaw(): Flow<List<RawMessageEntity>>

    /** Messages without a movement whose latest owner decision is to ignore them. */
    @Query(
        "SELECT * FROM raw_message r WHERE r.pendingReason IS NOT NULL " +
            "AND NOT EXISTS (SELECT 1 FROM transaction_evidence e WHERE e.rawMessageId = r.id) " +
            "AND EXISTS (SELECT 1 FROM decision d WHERE d.targetKind = 'RAW_MESSAGE' AND d.targetId = r.id " +
            "AND d.choice = 'IGNORE' AND NOT EXISTS (SELECT 1 FROM decision n " +
            "WHERE n.targetKind = 'RAW_MESSAGE' AND n.targetId = r.id AND n.revision > d.revision)) " +
            "ORDER BY r.capturedAtMs DESC"
    )
    fun observeIgnoredRaw(): Flow<List<RawMessageEntity>>

    @Query("SELECT COUNT(*) FROM raw_message")
    fun observeCount(): Flow<Int>

    @Query(
        "SELECT r.* FROM raw_message r JOIN transaction_evidence e ON e.rawMessageId = r.id " +
            "WHERE e.transactionId = :transactionId"
    )
    suspend fun evidenceOf(transactionId: String): List<RawMessageEntity>

    @Query("SELECT COUNT(*) FROM transaction_evidence WHERE rawMessageId = :rawId")
    suspend fun evidenceCount(rawId: String): Int

    @Query("SELECT COUNT(*) FROM decision WHERE targetKind = 'RAW_MESSAGE' AND targetId = :rawId")
    suspend fun rawDecisionCount(rawId: String): Int
}

@Dao
interface DecisionDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(decision: DecisionEntity)

    @Query("SELECT COALESCE(MAX(revision), 0) FROM decision WHERE targetKind = 'RAW_MESSAGE' AND targetId = :rawId")
    suspend fun lastRawRevision(rawId: String): Int

    @Query(
        "SELECT choice FROM decision WHERE targetKind = 'RAW_MESSAGE' AND targetId = :rawId " +
            "ORDER BY revision DESC LIMIT 1"
    )
    suspend fun lastRawChoice(rawId: String): DecisionChoice?

    @Upsert
    suspend fun upsertOverride(override: UserOverrideEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTransferGroup(group: TransferGroupEntity)

    @Query("SELECT * FROM transfer_group WHERE id = :id")
    suspend fun groupById(id: String): TransferGroupEntity?

    @Query("SELECT COUNT(*) FROM decision")
    fun observeCount(): Flow<Int>
}

@Dao
interface KeyEpochDao {
    @Query("SELECT * FROM key_epoch WHERE active = 1 ORDER BY epoch DESC LIMIT 1")
    suspend fun active(): KeyEpochEntity?

    @Query("SELECT COALESCE(MAX(epoch), 0) FROM key_epoch")
    suspend fun maxEpoch(): Int

    @Query("UPDATE key_epoch SET active = 0")
    suspend fun deactivateAll()

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(epoch: KeyEpochEntity)
}
