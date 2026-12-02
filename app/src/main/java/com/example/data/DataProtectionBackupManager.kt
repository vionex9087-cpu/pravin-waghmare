package com.example.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Safeguards all application records against accidental loss by maintaining an
 * atomic JSON snapshot in app-private storage (`filesDir`) synchronized after
 * every save or confirmed manual deletion.
 */
object DataProtectionBackupManager {
    private const val TAG = "DataBackupVault"
    private const val VAULT_FILENAME = "blackworm_vault_backup.json"
    private const val VAULT_TEMP_FILENAME = "blackworm_vault_backup.tmp"
    private val mutex = Mutex()

    suspend fun syncVaultSnapshot(
        context: Context,
        userFormDao: UserFormDao,
        dealerFormDao: DealerFormDao,
        targetSheetDao: TargetSheetDao,
        travelingSheetDao: TravelingSheetDao
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val users = userFormDao.getAllSnapshot()
                val dealers = dealerFormDao.getAllSnapshot()
                val targets = targetSheetDao.getAllSnapshot()
                val travels = travelingSheetDao.getAllSnapshot()

                val root = JSONObject().apply {
                    put("version", 1)
                    put("savedAtMillis", System.currentTimeMillis())
                    put("user_forms", JSONArray().apply { users.forEach { put(userToJson(it)) } })
                    put("dealer_forms", JSONArray().apply { dealers.forEach { put(dealerToJson(it)) } })
                    put("target_sheets", JSONArray().apply { targets.forEach { put(targetToJson(it)) } })
                    put("traveling_sheets", JSONArray().apply { travels.forEach { put(travelToJson(it)) } })
                }

                val targetFile = File(context.filesDir, VAULT_FILENAME)
                val tempFile = File(context.filesDir, VAULT_TEMP_FILENAME)
                tempFile.writeText(root.toString(), Charsets.UTF_8)
                if (tempFile.exists()) {
                    if (targetFile.exists()) targetFile.delete()
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "Vault sync skipped", err)
            }
        }
    }

    suspend fun restoreIfDatabaseEmpty(
        context: Context,
        userFormDao: UserFormDao,
        dealerFormDao: DealerFormDao,
        targetSheetDao: TargetSheetDao,
        travelingSheetDao: TravelingSheetDao
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val vaultFile = File(context.filesDir, VAULT_FILENAME)
                if (!vaultFile.exists() || !vaultFile.canRead()) return@withContext
                val raw = vaultFile.readText(Charsets.UTF_8)
                if (raw.isBlank()) return@withContext

                val root = JSONObject(raw)
                val existingUsers = userFormDao.getAllSnapshot()
                val existingDealers = dealerFormDao.getAllSnapshot()
                val existingTargets = targetSheetDao.getAllSnapshot()
                val existingTravels = travelingSheetDao.getAllSnapshot()

                if (existingUsers.isEmpty()) {
                    root.optJSONArray("user_forms")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            userFormDao.upsert(jsonToUser(arr.getJSONObject(i)))
                        }
                    }
                }
                if (existingDealers.isEmpty()) {
                    root.optJSONArray("dealer_forms")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            dealerFormDao.upsert(jsonToDealer(arr.getJSONObject(i)))
                        }
                    }
                }
                if (existingTargets.isEmpty()) {
                    root.optJSONArray("target_sheets")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            targetSheetDao.upsert(jsonToTarget(arr.getJSONObject(i)))
                        }
                    }
                }
                if (existingTravels.isEmpty()) {
                    root.optJSONArray("traveling_sheets")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            travelingSheetDao.upsert(jsonToTravel(arr.getJSONObject(i)))
                        }
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "Vault restore skipped", err)
            }
        }
    }

    private fun userToJson(e: UserFormEntity) = JSONObject().apply {
        put("id", e.id)
        put("empCode", e.empCode)
        put("autoCodeLabel", e.autoCodeLabel)
        put("joiningDate", e.joiningDate)
        put("fullName", e.fullName)
        put("designation", e.designation)
        put("centerHq", e.centerHq)
        put("systemRole", e.systemRole)
        put("mobileNo", e.mobileNo)
        put("altWhatsapp", e.altWhatsapp)
        put("emailId", e.emailId)
        put("state", e.state)
        put("fullAddress", e.fullAddress)
        put("villageCity", e.villageCity)
        put("talukaTehsil", e.talukaTehsil)
        put("district", e.district)
        put("pinCode", e.pinCode)
        put("dateOfBirth", e.dateOfBirth)
        put("aadhaarNo", e.aadhaarNo)
        put("panCardNo", e.panCardNo)
        put("bankName", e.bankName)
        put("bankAddress", e.bankAddress)
        put("accountNo", e.accountNo)
        put("ifscCode", e.ifscCode)
        put("securityCheque", e.securityCheque)
        put("chequeNo", e.chequeNo)
        put("loginId", e.loginId)
        put("password", e.password)
        put("passwordHash", e.passwordHash)
        put("accountStatus", e.accountStatus)
        put("accessMode", e.accessMode)
        put("allowedModuleIds", e.allowedModuleIds)
        put("isOwnerAdmin", e.isOwnerAdmin)
        put("photoPath", e.photoPath)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToUser(o: JSONObject) = UserFormEntity(
        id = o.optString("id"),
        empCode = o.optString("empCode"),
        autoCodeLabel = o.optString("autoCodeLabel", "#EMP-100"),
        joiningDate = o.optString("joiningDate"),
        fullName = o.optString("fullName"),
        designation = o.optString("designation"),
        centerHq = o.optString("centerHq"),
        systemRole = o.optString("systemRole"),
        mobileNo = o.optString("mobileNo"),
        altWhatsapp = o.optString("altWhatsapp"),
        emailId = o.optString("emailId"),
        state = o.optString("state"),
        fullAddress = o.optString("fullAddress"),
        villageCity = o.optString("villageCity"),
        talukaTehsil = o.optString("talukaTehsil"),
        district = o.optString("district"),
        pinCode = o.optString("pinCode"),
        dateOfBirth = o.optString("dateOfBirth"),
        aadhaarNo = o.optString("aadhaarNo"),
        panCardNo = o.optString("panCardNo"),
        bankName = o.optString("bankName"),
        bankAddress = o.optString("bankAddress"),
        accountNo = o.optString("accountNo"),
        ifscCode = o.optString("ifscCode"),
        securityCheque = o.optString("securityCheque"),
        chequeNo = o.optString("chequeNo"),
        loginId = o.optString("loginId"),
        password = o.optString("password"),
        passwordHash = o.optString("passwordHash"),
        accountStatus = o.optString("accountStatus", "ACTIVE"),
        accessMode = o.optString("accessMode"),
        allowedModuleIds = o.optString("allowedModuleIds"),
        isOwnerAdmin = o.optBoolean("isOwnerAdmin", false),
        photoPath = o.optString("photoPath"),
        createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
        updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
    )

    private fun dealerToJson(e: DealerFormEntity) = JSONObject().apply {
        put("id", e.id)
        put("userId", e.userId)
        put("center", e.center)
        put("formDate", e.formDate)
        put("dealerCode", e.dealerCode)
        put("village", e.village)
        put("deposit", e.deposit)
        put("depositAmount", e.depositAmount)
        put("depositMode", e.depositMode)
        put("depositRefNo", e.depositRefNo)
        put("depositNotes", e.depositNotes)
        put("firmName", e.firmName)
        put("proprietorName", e.proprietorName)
        put("contact", e.contact)
        put("state", e.state)
        put("emailId", e.emailId)
        put("taluka", e.taluka)
        put("responsiblePerson", e.responsiblePerson)
        put("responsibleContact", e.responsibleContact)
        put("aadhaarNo", e.aadhaarNo)
        put("district", e.district)
        put("panNo", e.panNo)
        put("dob", e.dob)
        put("gstNo", e.gstNo)
        put("pinCode", e.pinCode)
        put("bankName", e.bankName)
        put("bankAddress", e.bankAddress)
        put("accountNo", e.accountNo)
        put("ifscCode", e.ifscCode)
        put("chequeNo", e.chequeNo)
        put("place", e.place)
        put("signDateTime", e.signDateTime)
        put("remarks", e.remarks)
        put("officerName", e.officerName)
        put("photoPath", e.photoPath)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToDealer(o: JSONObject) = DealerFormEntity(
        id = o.optString("id"),
        userId = o.optString("userId"),
        center = o.optString("center"),
        formDate = o.optString("formDate"),
        dealerCode = o.optString("dealerCode", "100"),
        village = o.optString("village"),
        deposit = o.optString("deposit", "NA"),
        depositAmount = o.optString("depositAmount"),
        depositMode = o.optString("depositMode"),
        depositRefNo = o.optString("depositRefNo"),
        depositNotes = o.optString("depositNotes"),
        firmName = o.optString("firmName"),
        proprietorName = o.optString("proprietorName"),
        contact = o.optString("contact"),
        state = o.optString("state"),
        emailId = o.optString("emailId"),
        taluka = o.optString("taluka"),
        responsiblePerson = o.optString("responsiblePerson"),
        responsibleContact = o.optString("responsibleContact"),
        aadhaarNo = o.optString("aadhaarNo"),
        district = o.optString("district"),
        panNo = o.optString("panNo"),
        dob = o.optString("dob"),
        gstNo = o.optString("gstNo"),
        pinCode = o.optString("pinCode"),
        bankName = o.optString("bankName"),
        bankAddress = o.optString("bankAddress"),
        accountNo = o.optString("accountNo"),
        ifscCode = o.optString("ifscCode"),
        chequeNo = o.optString("chequeNo"),
        place = o.optString("place"),
        signDateTime = o.optString("signDateTime"),
        remarks = o.optString("remarks"),
        officerName = o.optString("officerName"),
        photoPath = o.optString("photoPath"),
        createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
        updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
    )

    private fun targetToJson(e: TargetSheetEntity) = JSONObject().apply {
        put("id", e.id)
        put("userId", e.userId)
        put("docRef", e.docRef)
        put("officerName", e.officerName)
        put("centerHq", e.centerHq)
        put("yearLabel", e.yearLabel)
        put("lySaleLakh", e.lySaleLakh)
        put("targetLakh", e.targetLakh)
        put("lyOutstdLakh", e.lyOutstdLakh)
        put("lyCollLakh", e.lyCollLakh)
        put("currOutstdLakh", e.currOutstdLakh)
        put("collTargetPercent", e.collTargetPercent)
        put("monthsJson", e.monthsJson)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToTarget(o: JSONObject) = TargetSheetEntity(
        id = o.optString("id"),
        userId = o.optString("userId"),
        docRef = o.optString("docRef"),
        officerName = o.optString("officerName"),
        centerHq = o.optString("centerHq"),
        yearLabel = o.optString("yearLabel"),
        lySaleLakh = o.optDouble("lySaleLakh", 0.0),
        targetLakh = o.optDouble("targetLakh", 0.0),
        lyOutstdLakh = o.optDouble("lyOutstdLakh", 0.0),
        lyCollLakh = o.optDouble("lyCollLakh", 0.0),
        currOutstdLakh = o.optDouble("currOutstdLakh", 0.0),
        collTargetPercent = o.optDouble("collTargetPercent", 50.0),
        monthsJson = o.optString("monthsJson"),
        createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
        updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
    )

    private fun travelToJson(e: TravelingSheetEntity) = JSONObject().apply {
        put("id", e.id)
        put("userId", e.userId)
        put("officerName", e.officerName)
        put("designation", e.designation)
        put("monthNumber", e.monthNumber)
        put("yearNumber", e.yearNumber)
        put("monthYearLabel", e.monthYearLabel)
        put("photoPath", e.photoPath)
        put("daysJson", e.daysJson)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToTravel(o: JSONObject) = TravelingSheetEntity(
        id = o.optString("id"),
        userId = o.optString("userId"),
        officerName = o.optString("officerName"),
        designation = o.optString("designation"),
        monthNumber = o.optInt("monthNumber", 1),
        yearNumber = o.optInt("yearNumber", 2026),
        monthYearLabel = o.optString("monthYearLabel"),
        photoPath = o.optString("photoPath"),
        daysJson = o.optString("daysJson"),
        createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
        updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
    )
}
