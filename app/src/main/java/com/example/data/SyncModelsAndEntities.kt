package com.example.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

object SyncStatusCatalog {
    const val SYNCED = "SYNCED"
    const val PENDING_SYNC = "PENDING_SYNC"
    const val SYNC_FAILED = "SYNC_FAILED"
}

object PriceListMetaCodec {
    private const val MARKER_PREFIX = "[[BWM|"
    private const val MARKER_SUFFIX = "]]"

    data class DecodedMeta(
        val visibleNotes: String,
        val srNo: String = "",
        val productGrade: String = "",
        val basicRate: Double = 0.0,
        val effectivePeriod: String = "",
        val sortOrder: Int = 0
    )

    private fun sanitizeToken(raw: String): String =
        raw.trim().replace("|", "/").replace("]]", ")")

    fun encodeSyncNotes(entity: PriceListItemEntity): String {
        val visible = stripMeta(entity.notes).trim()
        val parts = mutableListOf<String>()
        if (entity.srNo.isNotBlank()) parts.add("sr=${sanitizeToken(entity.srNo).take(20)}")
        if (entity.productGrade.isNotBlank()) parts.add("g=${sanitizeToken(entity.productGrade).take(140)}")
        if (entity.basicRate > 0.0) {
            val formatted = if (entity.basicRate % 1.0 == 0.0) {
                entity.basicRate.toLong().toString()
            } else {
                String.format(java.util.Locale.US, "%.2f", entity.basicRate)
            }
            parts.add("b=$formatted")
        }
        if (entity.effectivePeriod.isNotBlank()) parts.add("p=${sanitizeToken(entity.effectivePeriod).take(60)}")
        if (entity.sortOrder != 0) parts.add("o=${entity.sortOrder}")
        if (parts.isEmpty()) return visible.take(500)
        val metaBlock = "$MARKER_PREFIX${parts.joinToString("|")}$MARKER_SUFFIX"
        val maxVisible = (500 - metaBlock.length - 1).coerceAtLeast(0)
        val trimmedVisible = visible.take(maxVisible)
        return if (trimmedVisible.isNotEmpty()) "$trimmedVisible\n$metaBlock" else metaBlock.take(500)
    }

    fun decodeSyncNotes(rawNotes: String): DecodedMeta {
        val start = rawNotes.indexOf(MARKER_PREFIX)
        if (start < 0) return DecodedMeta(visibleNotes = rawNotes.trim())
        val end = rawNotes.indexOf(MARKER_SUFFIX, start + MARKER_PREFIX.length)
        if (end < 0) return DecodedMeta(visibleNotes = rawNotes.trim())
        val visible = (rawNotes.substring(0, start) + rawNotes.substring(end + MARKER_SUFFIX.length)).trim()
        val payload = rawNotes.substring(start + MARKER_PREFIX.length, end)
        var sr = ""
        var grade = ""
        var basic = 0.0
        var period = ""
        var order = 0
        payload.split("|").forEach { token ->
            val idx = token.indexOf('=')
            if (idx > 0) {
                val k = token.substring(0, idx)
                val v = token.substring(idx + 1)
                when (k) {
                    "sr" -> sr = v.trim()
                    "g" -> grade = v.trim()
                    "b" -> basic = v.toDoubleOrNull()?.takeIf { it >= 0.0 } ?: 0.0
                    "p" -> period = v.trim()
                    "o" -> order = v.toIntOrNull() ?: 0
                }
            }
        }
        return DecodedMeta(
            visibleNotes = visible,
            srNo = sr,
            productGrade = grade,
            basicRate = basic,
            effectivePeriod = period,
            sortOrder = order
        )
    }

    fun stripMeta(rawNotes: String): String {
        val start = rawNotes.indexOf(MARKER_PREFIX)
        if (start < 0) return rawNotes.trim()
        val end = rawNotes.indexOf(MARKER_SUFFIX, start + MARKER_PREFIX.length)
        if (end < 0) return rawNotes.trim()
        return (rawNotes.substring(0, start) + rawNotes.substring(end + MARKER_SUFFIX.length)).trim()
    }
}

data class PriceListItemRecord(
    val id: String = "",
    val userId: String = "",
    val ownerUid: String = "",
    val srNo: String = "",
    val productName: String = "",
    val productGrade: String = "",
    val packSize: String = "",
    val basicRate: Double = 0.0,
    val mrp: Double = 0.0,
    val dealerRate: Double = 0.0,
    val gstPercent: Double = 0.0,
    val category: String = "",
    val effectivePeriod: String = "",
    val sortOrder: Int = 0,
    val notes: String = "",
    val updatedByName: String = "",
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val syncError: String = "",
    val isDeleted: Boolean = false,
    val syncedAtMillis: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class OutstandingItemRecord(
    val id: String = "",
    val userId: String = "",
    val ownerUid: String = "",
    val dealerName: String = "",
    val mobileNumber: String = "",
    val outstandingAmount: Double = 0.0,
    val needsReview: Boolean = false,
    val reviewNote: String = "",
    val updatedByName: String = "",
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val syncError: String = "",
    val isDeleted: Boolean = false,
    val syncedAtMillis: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class SyncConflictRecord(
    val id: String = "",
    val ownerUid: String = "",
    val entityType: String = "",
    val recordId: String = "",
    val recordTitle: String = "",
    val localUserName: String = "",
    val localUpdatedAtMillis: Long = 0L,
    val remoteUpdatedAtMillis: Long = 0L,
    val localSummary: String = "",
    val remoteSummary: String = "",
    val localPayloadJson: String = "",
    val remotePayloadJson: String = "",
    val status: String = "OPEN",
    val resolvedByName: String = "",
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class SyncSummaryItem(
    val id: String,
    val entityType: String,
    val title: String,
    val updatedByName: String,
    val updatedAtMillis: Long,
    val syncStatus: String,
    val syncError: String
)

data class RealtimeSyncTelemetry(
    val isActive: Boolean = false,
    val activeListenerCount: Int = 0,
    val hasPendingWrites: Boolean = false,
    val isFromCache: Boolean = false,
    val lastServerAckMillis: Long = 0L
)

data class SyncOverviewState(
    val isOnline: Boolean = false,
    val isCloudLinked: Boolean = false,
    val cloudEmail: String = "",
    val cloudUid: String = "",
    val isSyncing: Boolean = false,
    val syncedCount: Int = 0,
    val pendingCount: Int = 0,
    val failedCount: Int = 0,
    val openConflictCount: Int = 0,
    val lastSyncedAtMillis: Long = 0L,
    val lastError: String = "",
    val isRealtimeActive: Boolean = false,
    val hasPendingCloudWrites: Boolean = false,
    val isFromCache: Boolean = false,
    val lastServerAckMillis: Long = 0L,
    val realtimeStatusLabel: String = ""
) {
    val overallStatus: String
        get() = when {
            failedCount > 0 -> SyncStatusCatalog.SYNC_FAILED
            pendingCount > 0 || hasPendingCloudWrites -> SyncStatusCatalog.PENDING_SYNC
            else -> SyncStatusCatalog.SYNCED
        }
}

data class BackupCompressionStats(
    val rawBytes: Long = 0L,
    val compressedBytes: Long = 0L,
    val savingsPercent: Int = 0,
    val recordCount: Int = 0,
    val sha256Short: String = "",
    val lastBackupAtMillis: Long = 0L
)

data class RestoreVerificationReport(
    val passed: Boolean = false,
    val verifiedAtMillis: Long = 0L,
    val rawBytes: Long = 0L,
    val compressedBytes: Long = 0L,
    val savingsPercent: Int = 0,
    val totalRecordsVerified: Int = 0,
    val checksumShort: String = "",
    val summary: String = "",
    val errorMessage: String = ""
)

data class CloudBackupSnapshotSummary(
    val id: String,
    val summaryLabel: String,
    val recordCount: Int,
    val rawBytes: Long,
    val compressedBytes: Long,
    val sha256Checksum: String,
    val createdByName: String,
    val createdAtMillis: Long
)

@Entity(tableName = "price_list_items")
data class PriceListItemEntity(
    @PrimaryKey val id: String,
    val userId: String = "",
    val ownerUid: String = "",
    val srNo: String = "",
    val productName: String,
    val productGrade: String = "",
    val packSize: String = "",
    val basicRate: Double = 0.0,
    val mrp: Double = 0.0,
    val dealerRate: Double = 0.0,
    val gstPercent: Double = 0.0,
    val category: String = "",
    val effectivePeriod: String = "",
    val sortOrder: Int = 0,
    val notes: String = "",
    val updatedByName: String = "",
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val syncError: String = "",
    val isDeleted: Boolean = false,
    val syncedAtMillis: Long = 0L,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(tableName = "outstanding_items")
data class OutstandingItemEntity(
    @PrimaryKey val id: String,
    val userId: String = "",
    val ownerUid: String = "",
    val dealerName: String,
    val mobileNumber: String = "",
    val outstandingAmount: Double = 0.0,
    val needsReview: Boolean = false,
    val reviewNote: String = "",
    val updatedByName: String = "",
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val syncError: String = "",
    val isDeleted: Boolean = false,
    val syncedAtMillis: Long = 0L,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(tableName = "sync_conflicts")
data class SyncConflictEntity(
    @PrimaryKey val id: String,
    val ownerUid: String = "",
    val entityType: String,
    val recordId: String,
    val recordTitle: String,
    val localUserName: String,
    val localUpdatedAtMillis: Long,
    val remoteUpdatedAtMillis: Long,
    val localSummary: String,
    val remoteSummary: String,
    val localPayloadJson: String,
    val remotePayloadJson: String,
    val status: String = "OPEN",
    val resolvedByName: String = "",
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

fun PriceListItemEntity.toDomain() = PriceListItemRecord(
    id = id,
    userId = userId,
    ownerUid = ownerUid,
    srNo = srNo,
    productName = productName,
    productGrade = productGrade,
    packSize = packSize,
    basicRate = basicRate,
    mrp = mrp,
    dealerRate = dealerRate,
    gstPercent = gstPercent,
    category = category,
    effectivePeriod = effectivePeriod,
    sortOrder = sortOrder,
    notes = PriceListMetaCodec.stripMeta(notes),
    updatedByName = updatedByName,
    syncStatus = syncStatus,
    syncError = syncError,
    isDeleted = isDeleted,
    syncedAtMillis = syncedAtMillis,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun PriceListItemRecord.toEntity(
    resolvedId: String,
    createdAt: Long,
    updatedAt: Long
) = PriceListItemEntity(
    id = resolvedId,
    userId = userId.trim(),
    ownerUid = ownerUid.trim(),
    srNo = srNo.trim(),
    productName = productName.trim(),
    productGrade = productGrade.trim(),
    packSize = packSize.trim(),
    basicRate = basicRate.coerceIn(0.0, 10_000_000.0),
    mrp = mrp.coerceIn(0.0, 10_000_000.0),
    dealerRate = dealerRate.coerceIn(0.0, 10_000_000.0),
    gstPercent = gstPercent.coerceIn(0.0, 100.0),
    category = category.trim(),
    effectivePeriod = effectivePeriod.trim(),
    sortOrder = sortOrder,
    notes = PriceListMetaCodec.stripMeta(notes),
    updatedByName = updatedByName.trim(),
    syncStatus = syncStatus,
    syncError = syncError,
    isDeleted = isDeleted,
    syncedAtMillis = syncedAtMillis,
    createdAtMillis = createdAt,
    updatedAtMillis = updatedAt
)

fun OutstandingItemEntity.toDomain() = OutstandingItemRecord(
    id = id,
    userId = userId,
    ownerUid = ownerUid,
    dealerName = dealerName,
    mobileNumber = mobileNumber,
    outstandingAmount = outstandingAmount,
    needsReview = needsReview,
    reviewNote = reviewNote,
    updatedByName = updatedByName,
    syncStatus = syncStatus,
    syncError = syncError,
    isDeleted = isDeleted,
    syncedAtMillis = syncedAtMillis,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun OutstandingItemRecord.toEntity(
    resolvedId: String,
    createdAt: Long,
    updatedAt: Long
) = OutstandingItemEntity(
    id = resolvedId,
    userId = userId.trim(),
    ownerUid = ownerUid.trim(),
    dealerName = dealerName.trim(),
    mobileNumber = mobileNumber.trim(),
    outstandingAmount = outstandingAmount.coerceIn(0.0, 1_000_000_000.0),
    needsReview = needsReview,
    reviewNote = reviewNote.trim(),
    updatedByName = updatedByName.trim(),
    syncStatus = syncStatus,
    syncError = syncError,
    isDeleted = isDeleted,
    syncedAtMillis = syncedAtMillis,
    createdAtMillis = createdAt,
    updatedAtMillis = updatedAt
)

fun SyncConflictEntity.toDomain() = SyncConflictRecord(
    id = id,
    ownerUid = ownerUid,
    entityType = entityType,
    recordId = recordId,
    recordTitle = recordTitle,
    localUserName = localUserName,
    localUpdatedAtMillis = localUpdatedAtMillis,
    remoteUpdatedAtMillis = remoteUpdatedAtMillis,
    localSummary = localSummary,
    remoteSummary = remoteSummary,
    localPayloadJson = localPayloadJson,
    remotePayloadJson = remotePayloadJson,
    status = status,
    resolvedByName = resolvedByName,
    syncStatus = syncStatus,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun SyncConflictRecord.toEntity(resolvedId: String) = SyncConflictEntity(
    id = resolvedId,
    ownerUid = ownerUid,
    entityType = entityType,
    recordId = recordId,
    recordTitle = recordTitle,
    localUserName = localUserName,
    localUpdatedAtMillis = localUpdatedAtMillis,
    remoteUpdatedAtMillis = remoteUpdatedAtMillis,
    localSummary = localSummary,
    remoteSummary = remoteSummary,
    localPayloadJson = localPayloadJson,
    remotePayloadJson = remotePayloadJson,
    status = status,
    resolvedByName = resolvedByName,
    syncStatus = syncStatus,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

@Dao
interface PriceListDao {
    @Query("SELECT * FROM price_list_items WHERE isDeleted = 0 ORDER BY sortOrder ASC, category ASC, productName ASC")
    fun observeAll(): Flow<List<PriceListItemEntity>>

    @Query("SELECT * FROM price_list_items")
    suspend fun getAllSnapshotIncludingDeleted(): List<PriceListItemEntity>

    @Query("SELECT * FROM price_list_items WHERE isDeleted = 0")
    suspend fun getAllSnapshot(): List<PriceListItemEntity>

    @Query("SELECT * FROM price_list_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PriceListItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PriceListItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<PriceListItemEntity>)

    @Query("UPDATE price_list_items SET isDeleted = 1, syncStatus = 'PENDING_SYNC', updatedAtMillis = :updatedAt, updatedByName = :updatedBy WHERE id = :id")
    suspend fun softDeleteById(id: String, updatedAt: Long, updatedBy: String)

    @Query("UPDATE price_list_items SET syncStatus = :status, syncError = :error, syncedAtMillis = :syncedAt WHERE id = :id")
    suspend fun updateSyncState(id: String, status: String, error: String, syncedAt: Long)

    @Query("DELETE FROM price_list_items WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface OutstandingDao {
    @Query("SELECT * FROM outstanding_items WHERE isDeleted = 0 ORDER BY dealerName ASC")
    fun observeAll(): Flow<List<OutstandingItemEntity>>

    @Query("SELECT * FROM outstanding_items")
    suspend fun getAllSnapshotIncludingDeleted(): List<OutstandingItemEntity>

    @Query("SELECT * FROM outstanding_items WHERE isDeleted = 0")
    suspend fun getAllSnapshot(): List<OutstandingItemEntity>

    @Query("SELECT * FROM outstanding_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): OutstandingItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: OutstandingItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<OutstandingItemEntity>)

    @Query("UPDATE outstanding_items SET isDeleted = 1, syncStatus = 'PENDING_SYNC', updatedAtMillis = :updatedAt, updatedByName = :updatedBy WHERE id = :id")
    suspend fun softDeleteById(id: String, updatedAt: Long, updatedBy: String)

    @Query("UPDATE outstanding_items SET syncStatus = :status, syncError = :error, syncedAtMillis = :syncedAt WHERE id = :id")
    suspend fun updateSyncState(id: String, status: String, error: String, syncedAt: Long)

    @Query("DELETE FROM outstanding_items WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface SyncConflictDao {
    @Query("SELECT * FROM sync_conflicts ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<SyncConflictEntity>>

    @Query("SELECT * FROM sync_conflicts")
    suspend fun getAllSnapshot(): List<SyncConflictEntity>

    @Query("SELECT * FROM sync_conflicts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SyncConflictEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SyncConflictEntity)

    @Query("UPDATE sync_conflicts SET status = :status, resolvedByName = :resolvedBy, syncStatus = :syncStatus, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun updateResolution(id: String, status: String, resolvedBy: String, syncStatus: String, updatedAt: Long)
}
