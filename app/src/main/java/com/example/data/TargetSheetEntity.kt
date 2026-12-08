package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "target_sheets")
data class TargetSheetEntity(
    @PrimaryKey val id: String,
    val userId: String = "",
    val docRef: String,
    val officerName: String,
    val centerHq: String,
    val yearLabel: String,
    val lySaleLakh: Double,
    val targetLakh: Double,
    val lyOutstdLakh: Double,
    val lyCollLakh: Double,
    val currOutstdLakh: Double,
    val collTargetPercent: Double,
    val monthsJson: String,
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val syncError: String = "",
    val ownerUid: String = "",
    val updatedByName: String = "",
    val isDeleted: Boolean = false,
    val syncedAtMillis: Long = 0L,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

fun TargetSheetEntity.toDomain(): TargetSheet {
    val parsedMonths = try {
        val array = JSONArray(monthsJson)
        val list = mutableListOf<MonthTargetEntry>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            list.add(
                MonthTargetEntry(
                    sr = obj.optInt("sr", i + 1),
                    monthName = obj.optString("monthName", TargetSheet.FISCAL_MONTH_NAMES.getOrElse(i) { "" }),
                    targetLakh = obj.optDouble("targetLakh", 0.0),
                    achieveLakh = if (obj.has("achieveLakh") && !obj.isNull("achieveLakh")) obj.optDouble("achieveLakh") else null,
                    collectionLakh = obj.optDouble("collectionLakh", 0.0),
                    actualCollLakh = if (obj.has("actualCollLakh") && !obj.isNull("actualCollLakh")) obj.optDouble("actualCollLakh") else null
                )
            )
        }
        if (list.size == 12) list else TargetSheet.defaultFiscalMonths()
    } catch (_: Exception) {
        TargetSheet.defaultFiscalMonths()
    }

    return TargetSheet(
        id = id,
        userId = userId,
        docRef = docRef,
        officerName = officerName,
        centerHq = centerHq,
        yearLabel = yearLabel,
        lySaleLakh = lySaleLakh,
        targetLakh = targetLakh,
        lyOutstdLakh = lyOutstdLakh,
        lyCollLakh = lyCollLakh,
        currOutstdLakh = currOutstdLakh,
        collTargetPercent = collTargetPercent,
        months = parsedMonths,
        syncStatus = syncStatus,
        syncError = syncError,
        ownerUid = ownerUid,
        updatedByName = updatedByName,
        isDeleted = isDeleted,
        syncedAtMillis = syncedAtMillis,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )
}

fun TargetSheet.toEntity(resolvedId: String, createdAt: Long, updatedAt: Long): TargetSheetEntity {
    val safeYear = yearLabel.trim().ifEmpty { "2026-27" }.take(20)
    val safeDocRef = docRef.trim().ifEmpty { "BW/TS/$safeYear" }.take(60)
    val safeMonths = if (months.size == 12) months else TargetSheet.defaultFiscalMonths()
    val jsonArray = JSONArray().apply {
        safeMonths.forEach { entry ->
            put(
                JSONObject().apply {
                    put("sr", entry.sr)
                    put("monthName", entry.monthName)
                    put("targetLakh", entry.targetLakh)
                    if (entry.achieveLakh != null) put("achieveLakh", entry.achieveLakh)
                    put("collectionLakh", entry.collectionLakh)
                    if (entry.actualCollLakh != null) put("actualCollLakh", entry.actualCollLakh)
                }
            )
        }
    }

    return TargetSheetEntity(
        id = resolvedId,
        userId = userId,
        docRef = safeDocRef,
        officerName = officerName.trim().take(100),
        centerHq = centerHq.trim().take(120),
        yearLabel = safeYear,
        lySaleLakh = lySaleLakh.coerceIn(0.0, 100000.0),
        targetLakh = computedTotalTargetLakh.coerceIn(0.0, 100000.0),
        lyOutstdLakh = lyOutstdLakh.coerceIn(0.0, 100000.0),
        lyCollLakh = lyCollLakh.coerceIn(0.0, 100000.0),
        currOutstdLakh = currOutstdLakh.coerceIn(0.0, 100000.0),
        collTargetPercent = collTargetPercent.coerceIn(0.0, 100.0),
        monthsJson = jsonArray.toString(),
        syncStatus = syncStatus,
        syncError = syncError,
        ownerUid = ownerUid,
        updatedByName = updatedByName,
        isDeleted = isDeleted,
        syncedAtMillis = syncedAtMillis,
        createdAtMillis = createdAt,
        updatedAtMillis = updatedAt
    )
}
