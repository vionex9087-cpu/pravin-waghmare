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
    SimpleDateFormat("dd/MM/yyyy, h:mm a", Locale.US).format(Date())
