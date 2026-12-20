package com.example.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import java.util.Locale

object OperationsAccessHelper {
    private val normalizedOwnerLocationNames = setOf(
        "प्रवीण कुमार वाघमारे",
        "प्रवीणकुमार वाघमारे",
        "pravin kumar waghmare",
        "pravinkumar waghmare"
    )

    fun normalizeNameForMatch(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)

    /**
     * Hidden Owner Location tracker is strictly visible & accessible ONLY when
     * logged-in Owner's name matches 'प्रवीण कुमार वाघमारे'.
     */
    fun isHiddenLocationOwner(profile: UserProfile): Boolean {
        if (!profile.isAdmin) return false
        val normalized = normalizeNameForMatch(profile.fullName)
        return normalized in normalizedOwnerLocationNames
    }

    /**
     * Admin (Owner) OR ASM can review, approve, reject, or unlock submitted daily logs.
     */
    fun canReviewApprovals(profile: UserProfile): Boolean {
        if (profile.isAdmin) return true
        val role = profile.role.trim().lowercase(Locale.US)
        return role == "asm" ||
            role.contains("asm") ||
            role.contains("area sales manager")
    }

    fun isDispatchRole(designationOrRole: String): Boolean {
        val role = designationOrRole.trim().lowercase(Locale.US)
        return role.contains("dispatch") ||
            role.contains("godown") ||
            role.contains("factory") ||
            role.contains("warehouse") ||
            role.contains("logistics")
    }

    private val normalizedOwnerBadgeNames = setOf(
        "shridhar balkrishna shinde",
        "श्रीधर बाळकृष्ण शिंदे"
    )

    fun isOwnerRecord(user: UserFormRecord): Boolean =
        user.isOwnerAdmin ||
            DesignationCatalog.isOwnerDesignation(user.designation) ||
            normalizeNameForMatch(user.fullName) in normalizedOwnerBadgeNames

    fun displayEmployeeBadge(user: UserFormRecord): String =
        if (isOwnerRecord(user)) "OWNER"
        else user.empCode.ifBlank { user.autoCodeLabel }

    fun isAdminOrOwnerDesignation(designationOrRole: String): Boolean {
        val clean = designationOrRole.trim().lowercase(Locale.US)
        if (clean.isEmpty()) return false
        return DesignationCatalog.isOwnerDesignation(designationOrRole) ||
            clean == "admin" ||
            clean == "super admin" ||
            clean == "admin officer" ||
            clean == "director" ||
            clean == "md" ||
            clean.contains("owner") ||
            clean.contains("superadmin") ||
            Regex("\\badmin\\b").containsMatchIn(clean)
    }

    fun isExcludedFromReports(user: UserFormRecord): Boolean =
        isOwnerRecord(user) ||
            isAdminOrOwnerDesignation(user.designation) ||
            isAdminOrOwnerDesignation(user.systemRole)

    fun calculateTotalKm(openingKm: Int, closingKm: Int): Int {
        if (openingKm <= 0 || closingKm <= openingKm) return 0
        return closingKm - openingKm
    }
}

object PunchApprovalStatus {
    const val OPEN = "OPEN"
    const val PENDING = "PENDING"
    const val APPROVED = "APPROVED"
    const val REJECTED = "REJECTED"
}

// -----------------------------------------------------------------------------
// 1. Collection Receipts (Collections Module + Outstanding Reconciliation)
// -----------------------------------------------------------------------------

@Entity(tableName = "collection_receipts")
data class CollectionReceiptEntity(
    @PrimaryKey val id: String,
    val companyId: String = "",
    val userId: String = "",
    val ownerUid: String = "",
    val outstandingItemId: String = "",
    val dealerName: String = "",
    val mobileNumber: String = "",
    val previousOutstanding: Double = 0.0,
    val collectedAmount: Double = 0.0,
    val remainingOutstanding: Double = 0.0,
    val paymentMode: String = "Cash",
    val referenceNo: String = "",
    val receiptPhotoPath: String = "",
    val remarks: String = "",
    val collectedDateTime: String = "",
    val collectedByName: String = "",
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val syncError: String = "",
    val isDeleted: Boolean = false,
    val syncedAtMillis: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class CollectionReceiptRecord(
    val id: String = "",
    val companyId: String = "",
    val userId: String = "",
    val ownerUid: String = "",
    val outstandingItemId: String = "",
    val dealerName: String = "",
    val mobileNumber: String = "",
    val previousOutstanding: Double = 0.0,
    val collectedAmount: Double = 0.0,
    val remainingOutstanding: Double = 0.0,
    val paymentMode: String = "Cash",
    val referenceNo: String = "",
    val receiptPhotoPath: String = "",
    val remarks: String = "",
    val collectedDateTime: String = "",
    val collectedByName: String = "",
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val syncError: String = "",
    val isDeleted: Boolean = false,
    val syncedAtMillis: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

fun CollectionReceiptEntity.toDomain() = CollectionReceiptRecord(
    id = id,
    companyId = companyId,
    userId = userId,
    ownerUid = ownerUid,
    outstandingItemId = outstandingItemId,
    dealerName = dealerName,
    mobileNumber = mobileNumber,
    previousOutstanding = previousOutstanding,
    collectedAmount = collectedAmount,
    remainingOutstanding = remainingOutstanding,
    paymentMode = paymentMode,
    referenceNo = referenceNo,
    receiptPhotoPath = receiptPhotoPath,
    remarks = remarks,
    collectedDateTime = collectedDateTime,
    collectedByName = collectedByName,
    syncStatus = syncStatus,
    syncError = syncError,
    isDeleted = isDeleted,
    syncedAtMillis = syncedAtMillis,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun CollectionReceiptRecord.toEntity(
    resolvedId: String,
    createdAt: Long = createdAtMillis,
    updatedAt: Long = System.currentTimeMillis()
) = CollectionReceiptEntity(
    id = resolvedId,
    companyId = companyId,
    userId = userId,
    ownerUid = ownerUid,
    outstandingItemId = outstandingItemId,
    dealerName = dealerName,
    mobileNumber = mobileNumber,
    previousOutstanding = previousOutstanding,
    collectedAmount = collectedAmount,
    remainingOutstanding = remainingOutstanding,
    paymentMode = paymentMode,
    referenceNo = referenceNo,
    receiptPhotoPath = receiptPhotoPath,
    remarks = remarks,
    collectedDateTime = collectedDateTime,
    collectedByName = collectedByName,
    syncStatus = syncStatus,
    syncError = syncError,
    isDeleted = isDeleted,
    syncedAtMillis = syncedAtMillis,
    createdAtMillis = createdAt,
    updatedAtMillis = updatedAt
)

@Dao
interface CollectionReceiptDao {
    @Query("SELECT * FROM collection_receipts WHERE isDeleted = 0 ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<CollectionReceiptEntity>>

    @Query("SELECT * FROM collection_receipts WHERE isDeleted = 0 ORDER BY updatedAtMillis DESC")
    suspend fun getAllSnapshot(): List<CollectionReceiptEntity>

    @Query("SELECT * FROM collection_receipts ORDER BY updatedAtMillis DESC")
    suspend fun getAllSnapshotIncludingDeleted(): List<CollectionReceiptEntity>

    @Query("SELECT * FROM collection_receipts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CollectionReceiptEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CollectionReceiptEntity)

    @Query(
        "UPDATE collection_receipts SET syncStatus = :status, syncError = :error, syncedAtMillis = :syncedAt WHERE id = :id"
    )
    suspend fun updateSyncState(id: String, status: String, error: String, syncedAt: Long)

    @Query(
        "UPDATE collection_receipts SET isDeleted = 1, syncStatus = 'PENDING_SYNC', updatedAtMillis = :updatedAt, collectedByName = :actorName WHERE id = :id"
    )
    suspend fun softDeleteById(id: String, updatedAt: Long, actorName: String)

    @Query("DELETE FROM collection_receipts WHERE id = :id")
    suspend fun deleteById(id: String)
}

// -----------------------------------------------------------------------------
// 2. Daily KM Punch In / Punch Out Logs + Approval Lock
// -----------------------------------------------------------------------------

@Entity(tableName = "daily_punch_logs")
data class DailyPunchLogEntity(
    @PrimaryKey val id: String,
    val userId: String = "",
    val ownerUid: String = "",
    val officerName: String = "",
    val designation: String = "",
    val workDateKey: String = "",
    val dateLabel: String = "",
    val routePlaces: String = "",
    val openingKm: Int = 0,
    val openingPhotoPath: String = "",
    val openingLat: Double = 0.0,
    val openingLng: Double = 0.0,
    val openingTimeMillis: Long = 0L,
    val closingKm: Int = 0,
    val closingPhotoPath: String = "",
    val closingLat: Double = 0.0,
    val closingLng: Double = 0.0,
    val closingTimeMillis: Long = 0L,
    val totalKm: Int = 0,
    val travelExpenseAmount: Double = 0.0,
    val otherExpenseAmount: Double = 0.0,
    val expenseType: String = ExpenseCategory.FUEL,
    val billPhotoPath: String = "",
    val status: String = PunchApprovalStatus.OPEN,
    val isLocked: Boolean = false,
    val missedUnlockRequested: Boolean = false,
    val reviewedByName: String = "",
    val reviewedByRole: String = "",
    val reviewedAtMillis: Long = 0L,
    val reviewRemark: String = "",
    val updatedByName: String = "",
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val syncError: String = "",
    val isDeleted: Boolean = false,
    val syncedAtMillis: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class DailyPunchLogRecord(
    val id: String = "",
    val userId: String = "",
    val ownerUid: String = "",
    val officerName: String = "",
    val designation: String = "",
    val workDateKey: String = "",
    val dateLabel: String = "",
    val routePlaces: String = "",
    val openingKm: Int = 0,
    val openingPhotoPath: String = "",
    val openingLat: Double = 0.0,
    val openingLng: Double = 0.0,
    val openingTimeMillis: Long = 0L,
    val closingKm: Int = 0,
    val closingPhotoPath: String = "",
    val closingLat: Double = 0.0,
    val closingLng: Double = 0.0,
    val closingTimeMillis: Long = 0L,
    val totalKm: Int = 0,
    val travelExpenseAmount: Double = 0.0,
    val otherExpenseAmount: Double = 0.0,
    val expenseType: String = ExpenseCategory.FUEL,
    val billPhotoPath: String = "",
    val status: String = PunchApprovalStatus.OPEN,
    val isLocked: Boolean = false,
    val missedUnlockRequested: Boolean = false,
    val reviewedByName: String = "",
    val reviewedByRole: String = "",
    val reviewedAtMillis: Long = 0L,
    val reviewRemark: String = "",
    val updatedByName: String = "",
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val syncError: String = "",
    val isDeleted: Boolean = false,
    val syncedAtMillis: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

fun DailyPunchLogEntity.toDomain() = DailyPunchLogRecord(
    id = id,
    userId = userId,
    ownerUid = ownerUid,
    officerName = officerName,
    designation = designation,
    workDateKey = workDateKey,
    dateLabel = dateLabel,
    routePlaces = routePlaces,
    openingKm = openingKm,
    openingPhotoPath = openingPhotoPath,
    openingLat = openingLat,
    openingLng = openingLng,
    openingTimeMillis = openingTimeMillis,
    closingKm = closingKm,
    closingPhotoPath = closingPhotoPath,
    closingLat = closingLat,
    closingLng = closingLng,
    closingTimeMillis = closingTimeMillis,
    totalKm = totalKm,
    travelExpenseAmount = travelExpenseAmount,
    otherExpenseAmount = otherExpenseAmount,
    expenseType = expenseType,
    billPhotoPath = billPhotoPath,
    status = status,
    isLocked = isLocked,
    missedUnlockRequested = missedUnlockRequested,
    reviewedByName = reviewedByName,
    reviewedByRole = reviewedByRole,
    reviewedAtMillis = reviewedAtMillis,
    reviewRemark = reviewRemark,
    updatedByName = updatedByName,
    syncStatus = syncStatus,
    syncError = syncError,
    isDeleted = isDeleted,
    syncedAtMillis = syncedAtMillis,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun DailyPunchLogRecord.toEntity(
    resolvedId: String,
    createdAt: Long = createdAtMillis,
    updatedAt: Long = System.currentTimeMillis()
) = DailyPunchLogEntity(
    id = resolvedId,
    userId = userId,
    ownerUid = ownerUid,
    officerName = officerName,
    designation = designation,
    workDateKey = workDateKey,
    dateLabel = dateLabel,
    routePlaces = routePlaces,
    openingKm = openingKm,
    openingPhotoPath = openingPhotoPath,
    openingLat = openingLat,
    openingLng = openingLng,
    openingTimeMillis = openingTimeMillis,
    closingKm = closingKm,
    closingPhotoPath = closingPhotoPath,
    closingLat = closingLat,
    closingLng = closingLng,
    closingTimeMillis = closingTimeMillis,
    totalKm = totalKm,
    travelExpenseAmount = travelExpenseAmount,
    otherExpenseAmount = otherExpenseAmount,
    expenseType = expenseType,
    billPhotoPath = billPhotoPath,
    status = status,
    isLocked = isLocked,
    missedUnlockRequested = missedUnlockRequested,
    reviewedByName = reviewedByName,
    reviewedByRole = reviewedByRole,
    reviewedAtMillis = reviewedAtMillis,
    reviewRemark = reviewRemark,
    updatedByName = updatedByName,
    syncStatus = syncStatus,
    syncError = syncError,
    isDeleted = isDeleted,
    syncedAtMillis = syncedAtMillis,
    createdAtMillis = createdAt,
    updatedAtMillis = updatedAt
)

@Dao
interface DailyPunchLogDao {
    @Query("SELECT * FROM daily_punch_logs WHERE isDeleted = 0 ORDER BY workDateKey DESC, updatedAtMillis DESC")
    fun observeAll(): Flow<List<DailyPunchLogEntity>>

    @Query("SELECT * FROM daily_punch_logs WHERE isDeleted = 0 ORDER BY workDateKey DESC, updatedAtMillis DESC")
    suspend fun getAllSnapshot(): List<DailyPunchLogEntity>

    @Query("SELECT * FROM daily_punch_logs ORDER BY workDateKey DESC, updatedAtMillis DESC")
    suspend fun getAllSnapshotIncludingDeleted(): List<DailyPunchLogEntity>

    @Query("SELECT * FROM daily_punch_logs WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DailyPunchLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DailyPunchLogEntity)

    @Query(
        "UPDATE daily_punch_logs SET syncStatus = :status, syncError = :error, syncedAtMillis = :syncedAt WHERE id = :id"
    )
    suspend fun updateSyncState(id: String, status: String, error: String, syncedAt: Long)

    @Query("DELETE FROM daily_punch_logs WHERE id = :id")
    suspend fun deleteById(id: String)
}

// -----------------------------------------------------------------------------
// 3. Permanent Immutable Approval Audit History
// -----------------------------------------------------------------------------

@Entity(tableName = "approval_history_logs")
data class ApprovalHistoryEntity(
    @PrimaryKey val id: String,
    val targetRecordId: String = "",
    val entityType: String = "DAILY_PUNCH",
    val officerName: String = "",
    val workDateKey: String = "",
    val action: String = "",
    val actorUserId: String = "",
    val actorName: String = "",
    val actorRole: String = "",
    val remarks: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC
)

data class ApprovalHistoryRecord(
    val id: String = "",
    val targetRecordId: String = "",
    val entityType: String = "DAILY_PUNCH",
    val officerName: String = "",
    val workDateKey: String = "",
    val action: String = "",
    val actorUserId: String = "",
    val actorName: String = "",
    val actorRole: String = "",
    val remarks: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC
)

fun ApprovalHistoryEntity.toDomain() = ApprovalHistoryRecord(
    id = id,
    targetRecordId = targetRecordId,
    entityType = entityType,
    officerName = officerName,
    workDateKey = workDateKey,
    action = action,
    actorUserId = actorUserId,
    actorName = actorName,
    actorRole = actorRole,
    remarks = remarks,
    createdAtMillis = createdAtMillis,
    syncStatus = syncStatus
)

fun ApprovalHistoryRecord.toEntity(resolvedId: String) = ApprovalHistoryEntity(
    id = resolvedId,
    targetRecordId = targetRecordId,
    entityType = entityType,
    officerName = officerName,
    workDateKey = workDateKey,
    action = action,
    actorUserId = actorUserId,
    actorName = actorName,
    actorRole = actorRole,
    remarks = remarks,
    createdAtMillis = createdAtMillis,
    syncStatus = syncStatus
)

@Dao
interface ApprovalHistoryDao {
    @Query("SELECT * FROM approval_history_logs ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<ApprovalHistoryEntity>>

    @Query("SELECT * FROM approval_history_logs ORDER BY createdAtMillis DESC")
    suspend fun getAllSnapshot(): List<ApprovalHistoryEntity>

    @Query("SELECT * FROM approval_history_logs WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ApprovalHistoryEntity?

    // Immutable audit trail: insert ignore prevents post-creation mutation or deletion
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertImmutable(entity: ApprovalHistoryEntity)

    @Query("UPDATE approval_history_logs SET syncStatus = :status WHERE id = :id")
    suspend fun updateSyncState(id: String, status: String)
}

// -----------------------------------------------------------------------------
// 4. Independent Location Mapping Pins (100% Isolated from dealer_forms)
// -----------------------------------------------------------------------------

@Entity(tableName = "independent_location_pins")
data class IndependentLocationPinEntity(
    @PrimaryKey val id: String,
    val userId: String = "",
    val ownerUid: String = "",
    val shopName: String = "",
    val proprietorName: String = "",
    val licenseGstNo: String = "",
    val mobileNumber: String = "",
    val extraMobileNumbers: String = "",
    val responsibleName: String = "",
    val responsibleMobile: String = "",
    val employeeName: String = "",
    val employeeMobile: String = "",
    val isSubBranch: Boolean = false,
    val mainDealerName: String = "",
    val country: String = "India",
    val state: String = "Maharashtra",
    val village: String = "",
    val taluka: String = "",
    val district: String = "",
    val pinCode: String = "",
    val photoPath: String = "",
    val notes: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Float = 0f,
    val capturedByName: String = "",
    val capturedByDesignation: String = "",
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val syncError: String = "",
    val isDeleted: Boolean = false,
    val syncedAtMillis: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class IndependentLocationPinRecord(
    val id: String = "",
    val userId: String = "",
    val ownerUid: String = "",
    val shopName: String = "",
    val proprietorName: String = "",
    val licenseGstNo: String = "",
    val mobileNumber: String = "",
    val extraMobileNumbers: String = "",
    val responsibleName: String = "",
    val responsibleMobile: String = "",
    val employeeName: String = "",
    val employeeMobile: String = "",
    val isSubBranch: Boolean = false,
    val mainDealerName: String = "",
    val country: String = "India",
    val state: String = "Maharashtra",
    val village: String = "",
    val taluka: String = "",
    val district: String = "",
    val pinCode: String = "",
    val photoPath: String = "",
    val notes: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Float = 0f,
    val capturedByName: String = "",
    val capturedByDesignation: String = "",
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val syncError: String = "",
    val isDeleted: Boolean = false,
    val syncedAtMillis: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

fun IndependentLocationPinEntity.toDomain() = IndependentLocationPinRecord(
    id = id,
    userId = userId,
    ownerUid = ownerUid,
    shopName = shopName,
    proprietorName = proprietorName,
    licenseGstNo = licenseGstNo,
    mobileNumber = mobileNumber,
    extraMobileNumbers = extraMobileNumbers,
    responsibleName = responsibleName,
    responsibleMobile = responsibleMobile,
    employeeName = employeeName,
    employeeMobile = employeeMobile,
    isSubBranch = isSubBranch,
    mainDealerName = mainDealerName,
    country = country,
    state = state,
    village = village,
    taluka = taluka,
    district = district,
    pinCode = pinCode,
    photoPath = photoPath,
    notes = notes,
    latitude = latitude,
    longitude = longitude,
    accuracyMeters = accuracyMeters,
    capturedByName = capturedByName,
    capturedByDesignation = capturedByDesignation,
    syncStatus = syncStatus,
    syncError = syncError,
    isDeleted = isDeleted,
    syncedAtMillis = syncedAtMillis,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun IndependentLocationPinRecord.toEntity(
    resolvedId: String,
    createdAt: Long = createdAtMillis,
    updatedAt: Long = System.currentTimeMillis()
) = IndependentLocationPinEntity(
    id = resolvedId,
    userId = userId,
    ownerUid = ownerUid,
    shopName = shopName,
    proprietorName = proprietorName,
    licenseGstNo = licenseGstNo,
    mobileNumber = mobileNumber,
    extraMobileNumbers = extraMobileNumbers,
    responsibleName = responsibleName,
    responsibleMobile = responsibleMobile,
    employeeName = employeeName,
    employeeMobile = employeeMobile,
    isSubBranch = isSubBranch,
    mainDealerName = mainDealerName,
    country = country,
    state = state,
    village = village,
    taluka = taluka,
    district = district,
    pinCode = pinCode,
    photoPath = photoPath,
    notes = notes,
    latitude = latitude,
    longitude = longitude,
    accuracyMeters = accuracyMeters,
    capturedByName = capturedByName,
    capturedByDesignation = capturedByDesignation,
    syncStatus = syncStatus,
    syncError = syncError,
    isDeleted = isDeleted,
    syncedAtMillis = syncedAtMillis,
    createdAtMillis = createdAt,
    updatedAtMillis = updatedAt
)

@Dao
interface IndependentLocationPinDao {
    @Query("SELECT * FROM independent_location_pins WHERE isDeleted = 0 ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<IndependentLocationPinEntity>>

    @Query("SELECT * FROM independent_location_pins WHERE isDeleted = 0 ORDER BY updatedAtMillis DESC")
    suspend fun getAllSnapshot(): List<IndependentLocationPinEntity>

    @Query("SELECT * FROM independent_location_pins ORDER BY updatedAtMillis DESC")
    suspend fun getAllSnapshotIncludingDeleted(): List<IndependentLocationPinEntity>

    @Query("SELECT * FROM independent_location_pins WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): IndependentLocationPinEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: IndependentLocationPinEntity)

    @Query(
        "UPDATE independent_location_pins SET syncStatus = :status, syncError = :error, syncedAtMillis = :syncedAt WHERE id = :id"
    )
    suspend fun updateSyncState(id: String, status: String, error: String, syncedAt: Long)

    @Query(
        "UPDATE independent_location_pins SET isDeleted = 1, syncStatus = 'PENDING_SYNC', updatedAtMillis = :updatedAt WHERE id = :id"
    )
    suspend fun softDeleteById(id: String, updatedAt: Long)

    @Query("DELETE FROM independent_location_pins WHERE id = :id")
    suspend fun deleteById(id: String)
}

// -----------------------------------------------------------------------------
// 5. User Live Location Snapshots (Hidden Owner Tracker)
// -----------------------------------------------------------------------------

@Entity(tableName = "user_live_locations")
data class UserLiveLocationEntity(
    @PrimaryKey val userId: String,
    val fullName: String = "",
    val designation: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Float = 0f,
    val addressHint: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC
)

data class UserLiveLocationRecord(
    val userId: String = "",
    val fullName: String = "",
    val designation: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Float = 0f,
    val addressHint: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC
)

fun UserLiveLocationEntity.toDomain() = UserLiveLocationRecord(
    userId = userId,
    fullName = fullName,
    designation = designation,
    latitude = latitude,
    longitude = longitude,
    accuracyMeters = accuracyMeters,
    addressHint = addressHint,
    updatedAtMillis = updatedAtMillis,
    syncStatus = syncStatus
)

fun UserLiveLocationRecord.toEntity() = UserLiveLocationEntity(
    userId = userId,
    fullName = fullName,
    designation = designation,
    latitude = latitude,
    longitude = longitude,
    accuracyMeters = accuracyMeters,
    addressHint = addressHint,
    updatedAtMillis = updatedAtMillis,
    syncStatus = syncStatus
)

@Dao
interface UserLiveLocationDao {
    @Query("SELECT * FROM user_live_locations ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<UserLiveLocationEntity>>

    @Query("SELECT * FROM user_live_locations ORDER BY updatedAtMillis DESC")
    suspend fun getAllSnapshot(): List<UserLiveLocationEntity>

    @Query("SELECT * FROM user_live_locations WHERE userId = :userId LIMIT 1")
    suspend fun getById(userId: String): UserLiveLocationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: UserLiveLocationEntity)

    @Query("UPDATE user_live_locations SET syncStatus = :status WHERE userId = :userId")
    suspend fun updateSyncState(userId: String, status: String)
}
