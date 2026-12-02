package com.example.data

import android.content.Context
import com.example.util.PasswordSecurity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class FormsRepository(
    private val userFormDao: UserFormDao,
    private val dealerFormDao: DealerFormDao,
    private val travelingSheetDao: TravelingSheetDao,
    private val targetSheetDao: TargetSheetDao,
    private val appNotificationDao: AppNotificationDao
) {
    fun observeUserForms(): Flow<List<UserFormRecord>> =
        userFormDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeDealerForms(): Flow<List<DealerFormRecord>> =
        dealerFormDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeTravelingSheets(): Flow<List<TravelingSheetRecord>> =
        travelingSheetDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeNotifications(): Flow<List<AppNotificationRecord>> =
        appNotificationDao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun saveUserForm(record: UserFormRecord): Result<String> {
        return try {
            val cleanName = record.fullName.trim()
            require(cleanName.isNotEmpty()) { "Full name is required" }

            val now = System.currentTimeMillis()
            val resolvedId = record.id.ifBlank { UUID.randomUUID().toString() }
            val existing = if (record.id.isNotBlank()) userFormDao.getById(resolvedId) else null
            val allUsers = userFormDao.getAllSnapshot().map { it.toDomain() }
            val otherUsers = allUsers.filter { it.id != resolvedId }

            // Enforce unique auto-generated Employee Code / User Code
            val generatedPair = EmployeeCodeGenerator.generateNextCodePair(otherUsers)
            val candidateEmpCode = record.empCode.trim().ifEmpty { generatedPair.first }
            val duplicateEmpCode = otherUsers.any {
                it.empCode.equals(candidateEmpCode, ignoreCase = true) ||
                    it.autoCodeLabel.equals(candidateEmpCode, ignoreCase = true)
            }
            require(!duplicateEmpCode) {
                "Employee Code '$candidateEmpCode' is already used. Each user must have a unique code."
            }

            val candidateAutoLabel = record.autoCodeLabel.trim().ifEmpty { generatedPair.second }
            val resolvedAutoLabel = if (
                otherUsers.any { it.autoCodeLabel.equals(candidateAutoLabel, ignoreCase = true) }
            ) {
                generatedPair.second
            } else {
                candidateAutoLabel
            }

            val cleanLoginId = record.loginId.trim().ifEmpty {
                EmployeeCodeGenerator.generateSimpleLoginId(cleanName, candidateEmpCode, otherUsers)
            }
            val duplicateLogin = otherUsers.any {
                it.loginId.isNotBlank() && it.loginId.equals(cleanLoginId, ignoreCase = true)
            }
            require(!duplicateLogin) {
                "Login ID '$cleanLoginId' is already taken by another user."
            }

            val isOwner = record.isOwnerAdmin || DesignationCatalog.isOwnerDesignation(record.designation)
            val resolvedModuleIds = if (isOwner) {
                AccessPermissionResolver.ALL_MARKER
            } else if (record.allowedModuleIds.isNotBlank()) {
                val parsed = AccessPermissionResolver.parseSerializedModuleIds(record.allowedModuleIds)
                AccessPermissionResolver.serializeModuleIds(parsed)
            } else {
                AccessPermissionResolver.serializeModuleIds(AccessPermissionResolver.resolveAllowedModuleIds(record))
            }

            val resolvedAccessSummary = AccessPermissionResolver.formatAccessSummary(
                selectedIds = AccessPermissionResolver.parseSerializedModuleIds(resolvedModuleIds),
                isOwner = isOwner
            )

            // Hash newly supplied password; preserve existing hash if password field left blank on edit
            val newRawPass = record.password.trim()
            val resolvedHash = when {
                newRawPass.isNotEmpty() -> PasswordSecurity.hashPassword(newRawPass)
                record.passwordHash.isNotBlank() -> record.passwordHash
                existing != null && existing.passwordHash.isNotBlank() -> existing.passwordHash
                existing != null && existing.password.isNotBlank() -> PasswordSecurity.hashPassword(existing.password)
                else -> ""
            }

            val normalizedRecord = record.copy(
                id = resolvedId,
                empCode = candidateEmpCode,
                autoCodeLabel = resolvedAutoLabel,
                loginId = cleanLoginId,
                password = "",
                passwordHash = resolvedHash,
                isOwnerAdmin = isOwner,
                allowedModuleIds = resolvedModuleIds,
                accessMode = resolvedAccessSummary
            )

            val createdAt = existing?.createdAtMillis ?: record.createdAtMillis.takeIf { it > 0L } ?: now
            userFormDao.upsert(normalizedRecord.toEntity(resolvedId, createdAt, now))

            // Automatically provision a Target Sheet & Traveling Sheet for this user
            provisionDefaultSheetsForUser(normalizedRecord, now)

            Result.success(resolvedId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun ensureSheetsForAllUsers() {
        val now = System.currentTimeMillis()
        val users = userFormDao.getAllSnapshot().map { it.toDomain() }
        users.forEach { user ->
            if (user.fullName.isNotBlank()) {
                provisionDefaultSheetsForUser(user, now)
            }
        }
    }

    private suspend fun provisionDefaultSheetsForUser(record: UserFormRecord, now: Long) {
        val cleanName = record.fullName.trim()
        if (cleanName.isEmpty()) return

        val targetCount = targetSheetDao.countForUser(record.id, cleanName)
        if (targetCount == 0) {
            val targetId = UUID.randomUUID().toString()
            val defaultTarget = TargetSheet(
                id = targetId,
                userId = record.id,
                docRef = "BW/TS/2026-27",
                officerName = cleanName,
                centerHq = record.centerHq.trim().ifBlank { record.villageCity.trim() },
                yearLabel = "2026-27",
                createdAtMillis = now,
                updatedAtMillis = now
            )
            targetSheetDao.upsert(defaultTarget.toEntity(targetId, now, now))
        }

        val travelCount = travelingSheetDao.countForUser(record.id, cleanName)
        if (travelCount == 0) {
            val travelId = UUID.randomUUID().toString()
            val roleLabel = record.designation.trim()
                .ifBlank { record.systemRole.trim() }
                .ifBlank { "ASM" }
                .uppercase()
            val defaultTravel = TravelingSheetRecord(
                id = travelId,
                userId = record.id,
                officerName = cleanName,
                designation = roleLabel,
                photoPath = record.photoPath,
                createdAtMillis = now,
                updatedAtMillis = now
            )
            travelingSheetDao.upsert(defaultTravel.toEntity(travelId, now, now))
        }
    }

    suspend fun setUserActiveStatus(userId: String, active: Boolean): Result<Unit> {
        return try {
            require(userId.isNotBlank())
            userFormDao.updateAccountStatus(
                id = userId,
                status = if (active) "ACTIVE" else "INACTIVE",
                updatedAt = System.currentTimeMillis()
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun resetUserPassword(userId: String, newPassword: String): Result<Unit> {
        return try {
            require(userId.isNotBlank())
            val clean = newPassword.trim()
            require(clean.length >= 4) { "Password must be at least 4 characters" }
            val hashed = PasswordSecurity.hashPassword(clean)
            userFormDao.resetPassword(
                id = userId,
                passwordHash = hashed,
                updatedAt = System.currentTimeMillis()
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateUserDesignation(userId: String, newDesignation: String): Result<Unit> {
        return try {
            require(userId.isNotBlank())
            val clean = newDesignation.trim()
            require(clean.isNotEmpty()) { "Designation is required" }
            val isOwner = DesignationCatalog.isOwnerDesignation(clean)
            userFormDao.updateDesignation(
                id = userId,
                designation = clean,
                isOwnerAdmin = isOwner,
                updatedAt = System.currentTimeMillis()
            )
            if (isOwner) {
                userFormDao.updateAccessPermissions(
                    id = userId,
                    allowedModuleIds = AccessPermissionResolver.ALL_MARKER,
                    accessMode = AccessPermissionResolver.formatAccessSummary(
                        AccessPermissionResolver.allModuleIds(),
                        isOwner = true
                    ),
                    updatedAt = System.currentTimeMillis()
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateUserPermissions(userId: String, moduleIds: Set<String>): Result<Unit> {
        return try {
            require(userId.isNotBlank())
            val existing = userFormDao.getById(userId)?.toDomain()
            val isOwner = existing?.let {
                it.isOwnerAdmin || DesignationCatalog.isOwnerDesignation(it.designation)
            } ?: false
            val serialized = if (isOwner) {
                AccessPermissionResolver.ALL_MARKER
            } else {
                AccessPermissionResolver.serializeModuleIds(moduleIds)
            }
            val summary = AccessPermissionResolver.formatAccessSummary(
                selectedIds = if (isOwner) AccessPermissionResolver.allModuleIds() else moduleIds,
                isOwner = isOwner
            )
            userFormDao.updateAccessPermissions(
                id = userId,
                allowedModuleIds = serialized,
                accessMode = summary,
                updatedAt = System.currentTimeMillis()
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteUserForm(id: String): Result<Unit> {
        return try {
            require(id.isNotBlank())
            userFormDao.deleteById(id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveDealerForm(record: DealerFormRecord): Result<DealerFormRecord> {
        return try {
            require(
                record.firmName.trim().isNotEmpty() || record.proprietorName.trim().isNotEmpty()
            ) { "Firm name or Proprietor name is required" }
            val now = System.currentTimeMillis()
            val resolvedId = record.id.ifBlank { UUID.randomUUID().toString() }
            val existing = if (record.id.isNotBlank()) dealerFormDao.getById(resolvedId) else null
            val allDealers = dealerFormDao.getAllSnapshot().map { it.toDomain() }
            val otherDealers = allDealers.filter { it.id != resolvedId }

            val finalDealerCode = if (existing == null) {
                val candidate = record.dealerCode.trim()
                val nextAuto = DealerCodeGenerator.generateNextSerialCode(otherDealers)
                val existingMax = otherDealers.mapNotNull { it.dealerCode.trim().toIntOrNull() }.maxOrNull()
                val isCollision = candidate.isEmpty() || otherDealers.any {
                    it.dealerCode.trim().equals(candidate, ignoreCase = true)
                }
                if (isCollision || (existingMax != null && (candidate.toIntOrNull() ?: 0) <= existingMax)) {
                    nextAuto
                } else {
                    candidate
                }
            } else {
                record.dealerCode.trim().ifEmpty { existing.dealerCode }
            }

            val createdAt = existing?.createdAtMillis ?: record.createdAtMillis.takeIf { it > 0L } ?: now
            val normalized = record.copy(
                id = resolvedId,
                dealerCode = finalDealerCode,
                createdAtMillis = createdAt,
                updatedAtMillis = now
            )
            dealerFormDao.upsert(normalized.toEntity(resolvedId, createdAt, now))
            Result.success(normalized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteDealerForm(id: String): Result<Unit> {
        return try {
            require(id.isNotBlank())
            dealerFormDao.deleteById(id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveTravelingSheet(record: TravelingSheetRecord): Result<String> {
        return try {
            require(record.officerName.trim().isNotEmpty()) { "Officer name is required" }
            val now = System.currentTimeMillis()
            val resolvedId = record.id.ifBlank { UUID.randomUUID().toString() }
            val existing = if (record.id.isNotBlank()) travelingSheetDao.getById(resolvedId) else null
            val createdAt = existing?.createdAtMillis ?: record.createdAtMillis.takeIf { it > 0L } ?: now
            travelingSheetDao.upsert(record.toEntity(resolvedId, createdAt, now))
            Result.success(resolvedId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteTravelingSheet(id: String): Result<Unit> {
        return try {
            require(id.isNotBlank())
            travelingSheetDao.deleteById(id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recordNotification(notification: AppNotificationRecord) {
        val now = System.currentTimeMillis()
        val resolvedId = notification.id.ifBlank { UUID.randomUUID().toString() }
        appNotificationDao.upsert(notification.toEntity(resolvedId, now))
    }

    suspend fun findUserIdByOfficerName(officerName: String): String {
        val clean = officerName.trim()
        if (clean.isEmpty()) return ""
        return userFormDao.getAllSnapshot()
            .firstOrNull { it.fullName.trim().equals(clean, ignoreCase = true) }
            ?.id
            .orEmpty()
    }

    suspend fun markNotificationRead(id: String) {
        if (id.isNotBlank()) {
            appNotificationDao.markRead(id)
        }
    }

    suspend fun markAllNotificationsRead(profile: UserProfile) {
        if (profile.isAdmin) {
            appNotificationDao.markAllAdminRead()
        } else {
            appNotificationDao.markAllUserRead(
                userId = profile.loggedInUserId.trim(),
                officerName = profile.fullName.trim()
            )
        }
    }

    suspend fun clearNotifications(profile: UserProfile) {
        if (profile.isAdmin) {
            appNotificationDao.clearAdmin()
        } else {
            appNotificationDao.clearForUser(
                userId = profile.loggedInUserId.trim(),
                officerName = profile.fullName.trim()
            )
        }
    }

    suspend fun restoreVaultIfEmpty(context: Context) {
        DataProtectionBackupManager.restoreIfDatabaseEmpty(
            context = context,
            userFormDao = userFormDao,
            dealerFormDao = dealerFormDao,
            targetSheetDao = targetSheetDao,
            travelingSheetDao = travelingSheetDao
        )
    }

    suspend fun syncVaultBackup(context: Context) {
        DataProtectionBackupManager.syncVaultSnapshot(
            context = context,
            userFormDao = userFormDao,
            dealerFormDao = dealerFormDao,
            targetSheetDao = targetSheetDao,
            travelingSheetDao = travelingSheetDao
        )
    }
}
