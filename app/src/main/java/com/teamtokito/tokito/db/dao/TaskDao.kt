package com.teamtokito.tokito.db.dao

import androidx.room.*
import com.teamtokito.tokito.db.entities.Task
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY priority DESC, createdAt DESC")
    fun getAllTasks(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE status = 'pending' ORDER BY priority DESC, createdAt DESC")
    fun getPendingTasks(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getTaskById(id: Int): Task?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: Task): Long

    @Update
    suspend fun updateTask(task: Task)

    @Query("UPDATE tasks SET status = 'done', updatedAt = :timestamp WHERE id = :id")
    suspend fun markDone(id: Int, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE tasks SET priority = :priority, updatedAt = :timestamp WHERE id = :id")
    suspend fun setPriority(id: Int, priority: Int, timestamp: Long = System.currentTimeMillis())

    @Delete
    suspend fun deleteTask(task: Task)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteTaskById(id: Int)

    @Query("DELETE FROM tasks")
    suspend fun deleteAllTasks()
}
