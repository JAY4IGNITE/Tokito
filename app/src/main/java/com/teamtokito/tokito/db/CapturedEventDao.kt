package com.teamtokito.tokito.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Delete
import kotlinx.coroutines.flow.Flow

@Dao
interface CapturedEventDao {
    @Query("SELECT * FROM events ORDER BY timestamp DESC")
    fun getAllEvents(): Flow<List<CapturedEvent>>

    @Insert
    suspend fun insertEvent(event: CapturedEvent): Long

    @Delete
    suspend fun deleteEvent(event: CapturedEvent)

    @Query("DELETE FROM events")
    suspend fun deleteAllEvents()
}
