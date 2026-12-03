package com.teamtokito.tokito.db.dao

import androidx.room.*
import com.teamtokito.tokito.db.entities.AutomationHistory
import kotlinx.coroutines.flow.Flow

@Dao
interface AutomationHistoryDao {
    @Query("SELECT * FROM automation_history ORDER BY executedAt DESC")
    fun getAllHistory(): Flow<List<AutomationHistory>>

    @Query("SELECT * FROM automation_history ORDER BY executedAt DESC LIMIT :limit")
    fun getRecentHistory(limit: Int = 50): Flow<List<AutomationHistory>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(history: AutomationHistory): Long

    @Query("DELETE FROM automation_history")
    suspend fun deleteAllHistory()
}
