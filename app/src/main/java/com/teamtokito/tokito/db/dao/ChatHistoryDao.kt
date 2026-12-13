package com.teamtokito.tokito.db.dao

import androidx.room.*
import com.teamtokito.tokito.db.entities.ChatHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatHistoryDao {
    @Query("SELECT COUNT(*) FROM chat_history")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM chat_history ORDER BY timestamp ASC, id ASC")
    fun getAllMessages(): Flow<List<ChatHistoryEntity>>

    @Query("SELECT * FROM chat_history WHERE threadId = :threadId ORDER BY timestamp ASC, id ASC")
    fun getMessagesForThread(threadId: String): Flow<List<ChatHistoryEntity>>

    @Query("SELECT * FROM (SELECT * FROM chat_history ORDER BY timestamp DESC, id DESC LIMIT :limit) ORDER BY timestamp, id")
    fun recent(limit: Int): Flow<List<ChatHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatHistoryEntity): Long

    @Update
    suspend fun updateMessage(message: ChatHistoryEntity)

    @Query("DELETE FROM chat_history WHERE threadId = :threadId")
    suspend fun deleteThread(threadId: String)

    @Query("DELETE FROM chat_history WHERE threadId = :threadId AND timestamp >= :fromTimestamp")
    suspend fun deleteMessagesFrom(threadId: String, fromTimestamp: Long)

    @Query("DELETE FROM chat_history")
    suspend fun deleteAllMessages()
}
