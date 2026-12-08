package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TargetSheetDao {
    @Query("SELECT * FROM target_sheets WHERE isDeleted = 0 ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<TargetSheetEntity>>

    @Query("SELECT * FROM target_sheets WHERE isDeleted = 0")
    suspend fun getAllSnapshot(): List<TargetSheetEntity>

    @Query("SELECT * FROM target_sheets")
    suspend fun getAllSnapshotIncludingDeleted(): List<TargetSheetEntity>

    @Query("SELECT * FROM target_sheets WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TargetSheetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TargetSheetEntity)

    @Query("SELECT COUNT(*) FROM target_sheets WHERE isDeleted = 0 AND ((:userId != '' AND userId = :userId) OR LOWER(officerName) = LOWER(:officerName))")
    suspend fun countForUser(userId: String, officerName: String): Int

    @Query("UPDATE target_sheets SET isDeleted = 1, syncStatus = 'PENDING_SYNC', updatedAtMillis = :updatedAt, updatedByName = :updatedBy WHERE id = :id")
    suspend fun softDeleteById(id: String, updatedAt: Long, updatedBy: String)

    @Query("UPDATE target_sheets SET syncStatus = :status, syncError = :error, syncedAtMillis = :syncedAt WHERE id = :id")
    suspend fun updateSyncState(id: String, status: String, error: String, syncedAt: Long)

    @Query("DELETE FROM target_sheets WHERE id = :id")
    suspend fun deleteById(id: String)
}
