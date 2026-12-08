package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "traveling_sheets")
data class TravelingSheetEntity(
    @PrimaryKey val id: String,
    val userId: String = "",
    val officerName: String,
    val designation: String,
    val monthNumber: Int,
    val yearNumber: Int,
    val monthYearLabel: String,
    val photoPath: String,
    val daysJson: String,
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val syncError: String = "",
    val ownerUid: String = "",
    val updatedByName: String = "",
    val isDeleted: Boolean = false,
    val syncedAtMillis: Long = 0L,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

fun TravelingSheetEntity.toDomain(): TravelingSheetRecord {
    val parsedDays = try {
        val arr = JSONArray(daysJson)
        val list = mutableListOf<TravelingDayEntry>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val isSun = obj.optBoolean("isSunday", false)
            list.add(
                TravelingDayEntry(
                    dayOfMonth = obj.optInt("dayOfMonth", i + 1),
                    date = obj.optString("date", ""),
                    dayName = obj.optString("dayName", ""),
                    isSunday = isSun,
                    route = obj.optString("route", if (isSun) "SUNDAY / OFF" else ""),
                    openingKm = obj.optInt("openingKm", 0),
                    closingKm = obj.optInt("closingKm", 0),
                    manualKm = if (obj.has("manualKm") && !obj.isNull("manualKm")) obj.optInt("manualKm") else null,
                    amount = obj.optDouble("amount", 0.0),
                    otherExpense = obj.optDouble("otherExpense", 0.0)
                )
            )
        }
        if (list.isNotEmpty()) list else TravelingSheetRecord.generateDaysForMonth(yearNumber, monthNumber)
    } catch (_: Exception) {
        TravelingSheetRecord.generateDaysForMonth(yearNumber, monthNumber)
    }

    return TravelingSheetRecord(
        id = id,
        userId = userId,
        officerName = officerName,
        designation = designation,
        monthNumber = monthNumber,
        yearNumber = yearNumber,
        monthYearLabel = monthYearLabel,
        photoPath = photoPath,
        days = parsedDays,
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

fun TravelingSheetRecord.toEntity(resolvedId: String, createdAt: Long, updatedAt: Long): TravelingSheetEntity {
    val jsonArray = JSONArray().apply {
        days.forEach { d ->
            put(
                JSONObject().apply {
                    put("dayOfMonth", d.dayOfMonth)
                    put("date", d.date)
                    put("dayName", d.dayName)
                    put("isSunday", d.isSunday)
                    put("route", d.route)
                    put("openingKm", d.openingKm)
                    put("closingKm", d.closingKm)
                    if (d.manualKm != null) put("manualKm", d.manualKm)
                    put("amount", d.amount)
                    put("otherExpense", d.otherExpense)
                }
            )
        }
    }

    return TravelingSheetEntity(
        id = resolvedId,
        userId = userId,
        officerName = officerName.trim(),
        designation = designation.trim().ifEmpty { "ASM" },
        monthNumber = monthNumber.coerceIn(1, 12),
        yearNumber = yearNumber,
        monthYearLabel = monthYearLabel.trim().ifEmpty {
            TravelingSheetRecord.monthTitle(yearNumber, monthNumber)
        },
        photoPath = photoPath,
        daysJson = jsonArray.toString(),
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
