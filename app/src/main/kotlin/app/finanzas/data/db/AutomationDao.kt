package app.finanzas.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "rule")
data class RuleEntity(
    @PrimaryKey val id: String,
    val name: String,
    val enabled: Boolean,
    val priority: Int,
    val matchMode: String,
    val conditionsJson: String,
    val actionsJson: String,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

/** Independent history permits a rejected leg to participate in a different future pair. */
@Entity(tableName = "rejected_transfer_pair", primaryKeys = ["outId", "inId"])
data class RejectedTransferPairEntity(val outId: String, val inId: String, val rejectedAtMs: Long)

@Dao
interface AutomationDao {
    @Query("SELECT * FROM rule ORDER BY priority, id")
    fun observeRules(): Flow<List<RuleEntity>>

    @Query("SELECT * FROM rule ORDER BY priority, id")
    suspend fun rules(): List<RuleEntity>

    @Upsert
    suspend fun saveRule(rule: RuleEntity)

    @Query("DELETE FROM rule WHERE id = :id")
    suspend fun deleteRule(id: String)

    @Query("DELETE FROM rule")
    suspend fun clearRules()

    @Query("SELECT * FROM rejected_transfer_pair")
    suspend fun rejections(): List<RejectedTransferPairEntity>

    @Insert
    suspend fun reject(pair: RejectedTransferPairEntity)

    @Query("DELETE FROM rejected_transfer_pair")
    suspend fun clearRejections()

    @Query("SELECT * FROM transfer_group WHERE state = 'PROPOSED'")
    fun observeProposals(): Flow<List<TransferGroupEntity>>

    @Query("DELETE FROM transfer_group WHERE id = :id AND state = 'PROPOSED'")
    suspend fun deleteProposal(id: String)

    @Query("UPDATE transfer_group SET state = 'CONFIRMED' WHERE id = :id AND state = 'PROPOSED'")
    suspend fun confirmProposal(id: String)
}
