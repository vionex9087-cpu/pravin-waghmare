package com.example.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class UserFormRecord(
    val id: String = "",
    val empCode: String = "",
    val autoCodeLabel: String = "#EMP-100",
    val joiningDate: String = currentIsoDate(),
    val fullName: String = "",
    val designation: String = "",
    val centerHq: String = "",
    val systemRole: String = "",
    val mobileNo: String = "",
    val altWhatsapp: String = "",
    val emailId: String = "",
    val state: String = "Maharashtra",
    val fullAddress: String = "",
    val villageCity: String = "",
    val talukaTehsil: String = "",
    val district: String = "",
    val pinCode: String = "",
    val dateOfBirth: String = "",
    val aadhaarNo: String = "",
    val panCardNo: String = "",
    val bankName: String = "",
    val bankAddress: String = "",
    val accountNo: String = "",
    val ifscCode: String = "",
    val securityCheque: String = "NO (नाही)",
    val chequeNo: String = "",
    val loginId: String = "",
    val password: String = "",
    val passwordHash: String = "",
    val accountStatus: String = "ACTIVE",
    val accessMode: String = "11 MODULES",
    val allowedModuleIds: String = "",
    val isOwnerAdmin: Boolean = false,
    val photoPath: String = "",
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val syncError: String = "",
    val ownerUid: String = "",
    val updatedByName: String = "",
    val isDeleted: Boolean = false,
    val syncedAtMillis: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class DealerFormRecord(
    val id: String = "",
    val userId: String = "",
    val center: String = "",
    val formDate: String = currentIsoDate(),
    val dealerCode: String = "100",
    val village: String = "",
    val deposit: String = "NA",
    val depositAmount: String = "",
    val depositMode: String = "",
    val depositRefNo: String = "",
    val depositNotes: String = "",
    val firmName: String = "",
    val proprietorName: String = "",
    val contact: String = "",
    val state: String = "MAHARASHTRA",
    val emailId: String = "",
    val taluka: String = "",
    val responsiblePerson: String = "",
    val responsibleContact: String = "",
    val aadhaarNo: String = "",
    val district: String = "",
    val panNo: String = "",
    val dob: String = "",
    val gstNo: String = "",
    val pinCode: String = "",
    val bankName: String = "",
    val bankAddress: String = "",
    val accountNo: String = "",
    val ifscCode: String = "",
    val chequeNo: String = "",
    val place: String = "",
    val signDateTime: String = currentDisplayDateTime(),
    val remarks: String = "",
    val officerName: String = "",
    val photoPath: String = "",
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val syncError: String = "",
    val ownerUid: String = "",
    val updatedByName: String = "",
    val isDeleted: Boolean = false,
    val syncedAtMillis: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class AppNotificationRecord(
    val id: String = "",
    val title: String = "",
    val message: String = "",
    val moduleName: String = "",
    val actorName: String = "",
    val actorRole: String = "",
    val actorIsAdmin: Boolean = false,
    val recipientScope: String = "ADMIN",
    val targetUserId: String = "",
    val targetOfficerName: String = "",
    val isRead: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

fun currentIsoDate(): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

fun currentDisplayDateTime(): String =
    SimpleDateFormat("dd / MMM / yyyy . hh:mm a", Locale.US).format(Date())

fun formatPickedDateWithCurrentTime(utcDateMillis: Long): String {
    val utcCal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = utcDateMillis
    }
    val localCal = java.util.Calendar.getInstance().apply {
        set(
            utcCal.get(java.util.Calendar.YEAR),
            utcCal.get(java.util.Calendar.MONTH),
            utcCal.get(java.util.Calendar.DAY_OF_MONTH)
        )
    }
    return SimpleDateFormat("dd / MMM / yyyy . hh:mm a", Locale.US).format(localCal.time)
}

fun formatSignDateTimeForDisplay(raw: String): String {
    val clean = raw.trim()
    if (clean.isEmpty()) return currentDisplayDateTime()
    if (clean.contains(" / ") && clean.contains(" . ")) return clean
    val legacyPatterns = listOf(
        "dd/MM/yyyy, h:mm a",
        "dd/MM/yyyy, hh:mm a",
        "dd/MM/yyyy",
        "yyyy-MM-dd",
        "dd-MM-yyyy"
    )
    for (pattern in legacyPatterns) {
        val parsed = runCatching {
            SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(clean)
        }.getOrNull()
        if (parsed != null) {
            return if (pattern.contains("a")) {
                SimpleDateFormat("dd / MMM / yyyy . hh:mm a", Locale.US).format(parsed)
            } else {
                val nowCal = java.util.Calendar.getInstance()
                val dateCal = java.util.Calendar.getInstance().apply {
                    time = parsed
                    set(java.util.Calendar.HOUR_OF_DAY, nowCal.get(java.util.Calendar.HOUR_OF_DAY))
                    set(java.util.Calendar.MINUTE, nowCal.get(java.util.Calendar.MINUTE))
                }
                SimpleDateFormat("dd / MMM / yyyy . hh:mm a", Locale.US).format(dateCal.time)
            }
        }
    }
    return clean
}
