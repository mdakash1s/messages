package com.messages.app.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationStateDao {
    @Query("SELECT * FROM conversation_states")
    fun observeAll(): Flow<List<ConversationStateEntity>>

    @Query("SELECT * FROM conversation_states WHERE addressKey = :addressKey LIMIT 1")
    suspend fun getByKey(addressKey: String): ConversationStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ConversationStateEntity)

    @Query("DELETE FROM conversation_states WHERE addressKey = :addressKey")
    suspend fun deleteByKey(addressKey: String)
}

@Dao
interface BlockedNumberDao {
    @Query("SELECT * FROM blocked_numbers ORDER BY blockedAt DESC")
    fun observeAll(): Flow<List<BlockedNumberEntity>>

    @Query("SELECT * FROM blocked_numbers")
    suspend fun getAll(): List<BlockedNumberEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: BlockedNumberEntity)

    @Query("DELETE FROM blocked_numbers WHERE normalizedNumber = :normalizedNumber")
    suspend fun delete(normalizedNumber: String)
}

@Dao
interface SpamRuleDao {
    @Query("SELECT * FROM spam_rules ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SpamRuleEntity>>

    @Query("SELECT * FROM spam_rules WHERE isEnabled = 1")
    suspend fun getEnabledRules(): List<SpamRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SpamRuleEntity): Long

    @Query("UPDATE spam_rules SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM spam_rules WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ScheduledSmsDao {
    @Query("SELECT * FROM scheduled_sms ORDER BY scheduledAtMillis ASC")
    fun observeAll(): Flow<List<ScheduledSmsEntity>>

    @Query("SELECT * FROM scheduled_sms WHERE status = 'PENDING' ORDER BY scheduledAtMillis ASC")
    suspend fun getPending(): List<ScheduledSmsEntity>

    @Query("SELECT * FROM scheduled_sms WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ScheduledSmsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ScheduledSmsEntity): Long

    @Update
    suspend fun update(entity: ScheduledSmsEntity)

    @Query("UPDATE scheduled_sms SET status = :status, errorMessage = :errorMessage WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, errorMessage: String? = null)

    @Query("DELETE FROM scheduled_sms WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface MessageStatusOverlayDao {
    @Query("SELECT * FROM message_status_overlays")
    fun observeAll(): Flow<List<MessageStatusOverlayEntity>>

    @Query("SELECT * FROM message_status_overlays WHERE smsId = :smsId LIMIT 1")
    suspend fun getBySmsId(smsId: Long): MessageStatusOverlayEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MessageStatusOverlayEntity)

    @Query("DELETE FROM message_status_overlays WHERE smsId = :smsId")
    suspend fun deleteBySmsId(smsId: Long)
}

@Dao
interface CachedConversationDao {
    @Query("SELECT * FROM cached_conversations ORDER BY isPinned DESC, timestamp DESC")
    fun observeAll(): Flow<List<CachedConversationEntity>>

    @Query("SELECT * FROM cached_conversations ORDER BY isPinned DESC, timestamp DESC")
    suspend fun getAll(): List<CachedConversationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedConversationEntity>)

    @Query("DELETE FROM cached_conversations")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(items: List<CachedConversationEntity>) {
        clearAll()
        if (items.isNotEmpty()) {
            upsertAll(items)
        }
    }
}
