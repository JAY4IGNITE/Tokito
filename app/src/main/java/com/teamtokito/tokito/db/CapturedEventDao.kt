package com.teamtokito.tokito.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Delete
import kotlinx.coroutines.flow.Flow

@Dao
interface CapturedEventDao {
    @Query("SELECT COUNT(*) FROM events")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM events ORDER BY timestamp DESC")
    fun getAllEvents(): Flow<List<CapturedEvent>>

    @Query("SELECT * FROM events ORDER BY timestamp DESC")
    suspend fun getAllEventsSync(): List<CapturedEvent>

    @Insert
    suspend fun insertEvent(event: CapturedEvent): Long

    @Delete
    suspend fun deleteEvent(event: CapturedEvent)

    @Query("DELETE FROM events")
    suspend fun deleteAllEvents()
}
