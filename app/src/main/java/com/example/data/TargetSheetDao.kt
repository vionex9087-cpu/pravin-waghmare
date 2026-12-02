package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TargetSheetDao {
    @Query("SELECT * FROM target_sheets ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<TargetSheetEntity>>

    @Query("SELECT * FROM target_sheets")
    suspend fun getAllSnapshot(): List<TargetSheetEntity>

    @Query("SELECT * FROM target_sheets WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TargetSheetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TargetSheetEntity)

    @Query("SELECT COUNT(*) FROM target_sheets WHERE (:userId != '' AND userId = :userId) OR LOWER(officerName) = LOWER(:officerName)")
    suspend fun countForUser(userId: String, officerName: String): Int

    @Query("DELETE FROM target_sheets WHERE id = :id")
    suspend fun deleteById(id: String)
}
