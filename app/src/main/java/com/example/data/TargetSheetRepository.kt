package com.example.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class TargetSheetRepository(
    private val dao: TargetSheetDao,
    private val profileStore: UserProfileStore
) {
    fun observeUserProfile(): Flow<UserProfile> = profileStore.userProfile

    suspend fun updateUserProfile(
        fullName: String,
        role: String,
        employeeCode: String
    ): Result<Unit> {
        return try {
            val cleanName = fullName.trim().take(100)
            val cleanRole = role.trim().take(40)
            require(cleanName.isNotEmpty()) { "Full name is required" }
            require(cleanRole.isNotEmpty()) { "Role is required" }
            profileStore.updateProfile(cleanName, cleanRole, employeeCode)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateDarkMode(darkMode: Boolean): Result<Unit> {
        return try {
            profileStore.updateDarkMode(darkMode)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun switchToAdmin(fullName: String, role: String = "Owner", employeeCode: String = ""): Result<Unit> {
        return try {
            profileStore.switchToAdmin(fullName, role, employeeCode)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun switchToUser(user: UserFormRecord): Result<Unit> {
        return try {
            profileStore.switchToUser(user)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setupOwnerCredentials(
        fullName: String,
        loginId: String,
        rawPassword: String
    ): Result<Unit> {
        return try {
            require(loginId.trim().isNotEmpty()) { "Login ID is required" }
            require(rawPassword.trim().length >= 4) { "Password must be at least 4 characters" }
            profileStore.setupOwnerCredentials(fullName, loginId, rawPassword)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun ensureDefaultOwnerCredentials() {
        profileStore.ensureDefaultOwnerCredentials()
    }

    suspend fun verifyOwnerLogin(loginId: String, rawPassword: String): Boolean =
        profileStore.verifyOwnerLogin(loginId, rawPassword)

    suspend fun logout(): Result<Unit> {
        return try {
            profileStore.logout()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setDevLoginBypass(enabled: Boolean): Result<Unit> {
        return try {
            profileStore.setDevLoginBypass(enabled)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateCompanyLogoPath(path: String, updatedAtMillis: Long = System.currentTimeMillis()): Result<Unit> {
        return try {
            profileStore.updateCompanyLogoPath(path, updatedAtMillis)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getOwnerVaultMetadata(): UserProfileStore.OwnerVaultMetadata =
        profileStore.getOwnerVaultMetadata()

    suspend fun restoreOwnerVaultFromCloud(
        fullName: String,
        loginId: String,
        passwordHash: String,
        role: String,
        autoBackupEnabled: Boolean,
        signInImmediately: Boolean = false,
        remoteUpdatedAtMillis: Long = System.currentTimeMillis()
    ) {
        profileStore.restoreOwnerVaultFromCloud(
            fullName = fullName,
            loginId = loginId,
            passwordHash = passwordHash,
            role = role,
            autoBackupEnabled = autoBackupEnabled,
            signInImmediately = signInImmediately,
            remoteUpdatedAtMillis = remoteUpdatedAtMillis
        )
    }

    suspend fun markCloudSnapshotAt(timestampMillis: Long) {
        profileStore.markCloudSnapshotAt(timestampMillis)
    }

    fun observeTargetSheets(): Flow<List<TargetSheet>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    suspend fun saveTargetSheet(
        sheet: TargetSheet,
        actorName: String = "",
        ownerUid: String = ""
    ): Result<String> {
        return try {
            require(sheet.officerName.trim().isNotEmpty()) { "Officer name is required" }
            require(sheet.yearLabel.trim().length in 2..20) { "Year is required" }
            require(sheet.months.size == 12) { "Target sheet must contain 12 months" }

            val now = System.currentTimeMillis()
            val resolvedId = sheet.id.ifBlank { UUID.randomUUID().toString() }
            val existing = if (sheet.id.isNotBlank()) dao.getById(resolvedId) else null
            val createdAt = existing?.createdAtMillis ?: sheet.createdAtMillis.takeIf { it > 0L } ?: now
            val resolvedOwnerUid = existing?.ownerUid?.takeIf { it.isNotBlank() }
                ?: sheet.ownerUid.ifBlank { ownerUid }
            val syncedSheet = sheet.copy(
                syncStatus = SyncStatusCatalog.PENDING_SYNC,
                syncError = "",
                ownerUid = resolvedOwnerUid,
                updatedByName = actorName.ifBlank { sheet.updatedByName }.ifBlank { sheet.officerName },
                isDeleted = false,
                syncedAtMillis = existing?.syncedAtMillis ?: sheet.syncedAtMillis
            )
            dao.upsert(syncedSheet.toEntity(resolvedId = resolvedId, createdAt = createdAt, updatedAt = now))
            Result.success(resolvedId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteTargetSheet(sheetId: String, actorName: String = "Owner"): Result<Unit> {
        return try {
            require(sheetId.isNotBlank()) { "Sheet ID is required" }
            val existing = dao.getById(sheetId)
            if (existing != null && (existing.ownerUid.isNotBlank() || existing.syncedAtMillis > 0L)) {
                dao.softDeleteById(sheetId, System.currentTimeMillis(), actorName.ifBlank { "Owner" })
            } else {
                dao.deleteById(sheetId)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
