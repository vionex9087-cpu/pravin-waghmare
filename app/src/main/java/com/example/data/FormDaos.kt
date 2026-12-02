package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface UserFormDao {
    @Query("SELECT * FROM user_forms ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<UserFormEntity>>

    @Query("SELECT * FROM user_forms")
    suspend fun getAllSnapshot(): List<UserFormEntity>

    @Query("SELECT * FROM user_forms WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): UserFormEntity?

    @Query("SELECT COUNT(*) FROM user_forms")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: UserFormEntity)

    @Query("UPDATE user_forms SET accountStatus = :status, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun updateAccountStatus(id: String, status: String, updatedAt: Long)

    @Query("UPDATE user_forms SET password = '', passwordHash = :passwordHash, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun resetPassword(id: String, passwordHash: String, updatedAt: Long)

    @Query("UPDATE user_forms SET designation = :designation, isOwnerAdmin = :isOwnerAdmin, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun updateDesignation(id: String, designation: String, isOwnerAdmin: Boolean, updatedAt: Long)

    @Query("UPDATE user_forms SET allowedModuleIds = :allowedModuleIds, accessMode = :accessMode, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun updateAccessPermissions(id: String, allowedModuleIds: String, accessMode: String, updatedAt: Long)

    @Query("DELETE FROM user_forms WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface DealerFormDao {
    @Query("SELECT * FROM dealer_forms ORDER BY createdAtMillis ASC")
    fun observeAll(): Flow<List<DealerFormEntity>>

    @Query("SELECT * FROM dealer_forms")
    suspend fun getAllSnapshot(): List<DealerFormEntity>

    @Query("SELECT * FROM dealer_forms WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DealerFormEntity?

    @Query("SELECT COUNT(*) FROM dealer_forms")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DealerFormEntity)

    @Query("DELETE FROM dealer_forms WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface TravelingSheetDao {
    @Query("SELECT * FROM traveling_sheets ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<TravelingSheetEntity>>

    @Query("SELECT * FROM traveling_sheets")
    suspend fun getAllSnapshot(): List<TravelingSheetEntity>

    @Query("SELECT * FROM traveling_sheets WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TravelingSheetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TravelingSheetEntity)

    @Query("SELECT COUNT(*) FROM traveling_sheets WHERE (:userId != '' AND userId = :userId) OR LOWER(officerName) = LOWER(:officerName)")
    suspend fun countForUser(userId: String, officerName: String): Int

    @Query("DELETE FROM traveling_sheets WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface AppNotificationDao {
    @Query("SELECT * FROM app_notifications ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<AppNotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AppNotificationEntity)

    @Query("UPDATE app_notifications SET isRead = 1 WHERE id = :id")
    suspend fun markRead(id: String)

    @Query("UPDATE app_notifications SET isRead = 1 WHERE recipientScope = 'ADMIN'")
    suspend fun markAllAdminRead()

    @Query("UPDATE app_notifications SET isRead = 1 WHERE recipientScope = 'USER' AND ((:userId != '' AND targetUserId = :userId) OR (:officerName != '' AND LOWER(targetOfficerName) = LOWER(:officerName)))")
    suspend fun markAllUserRead(userId: String, officerName: String)

    @Query("DELETE FROM app_notifications WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM app_notifications WHERE recipientScope = 'ADMIN'")
    suspend fun clearAdmin()

    @Query("DELETE FROM app_notifications WHERE recipientScope = 'USER' AND ((:userId != '' AND targetUserId = :userId) OR (:officerName != '' AND LOWER(targetOfficerName) = LOWER(:officerName)))")
    suspend fun clearForUser(userId: String, officerName: String)
}
