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
    private val appNotificationDao: AppNotificationDao,
    private val priceListDao: PriceListDao,
    private val outstandingDao: OutstandingDao,
    private val syncConflictDao: SyncConflictDao
) {
    fun observeUserForms(): Flow<List<UserFormRecord>> =
        userFormDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeDealerForms(): Flow<List<DealerFormRecord>> =
        dealerFormDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeTravelingSheets(): Flow<List<TravelingSheetRecord>> =
        travelingSheetDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeNotifications(): Flow<List<AppNotificationRecord>> =
        appNotificationDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observePriceList(): Flow<List<PriceListItemRecord>> =
        priceListDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeOutstandingItems(): Flow<List<OutstandingItemRecord>> =
        outstandingDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeSyncConflicts(): Flow<List<SyncConflictRecord>> =
        syncConflictDao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun saveUserForm(
        record: UserFormRecord,
        actorName: String = "",
        ownerUid: String = ""
    ): Result<String> {
        return try {
            val cleanName = record.fullName.trim()
            require(cleanName.isNotEmpty()) { "Full name is required" }

            val now = System.currentTimeMillis()
            val resolvedId = record.id.ifBlank { UUID.randomUUID().toString() }
            val existing = if (record.id.isNotBlank()) userFormDao.getById(resolvedId) else null
            val allUsers = userFormDao.getAllSnapshot().map { it.toDomain() }
            val otherUsers = allUsers.filter { it.id != resolvedId }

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

            val newRawPass = record.password.trim()
            val resolvedHash = when {
                existing != null && existing.passwordHash.isNotBlank() &&
                    (newRawPass.isEmpty() || PasswordSecurity.verifyPassword(newRawPass, existing.passwordHash)) ->
                    existing.passwordHash
                newRawPass.isNotEmpty() -> PasswordSecurity.hashPassword(newRawPass)
                record.passwordHash.isNotBlank() -> record.passwordHash
                existing != null && existing.passwordHash.isNotBlank() -> existing.passwordHash
                existing != null && existing.password.isNotBlank() -> PasswordSecurity.hashPassword(
                    PasswordSecurity.unsealAdminViewPassword(existing.password).ifBlank { existing.password }
                )
                else -> ""
            }
            val resolvedSealedPassword = when {
                newRawPass.isNotEmpty() -> PasswordSecurity.sealAdminViewPassword(newRawPass)
                existing != null && existing.password.isNotBlank() -> {
                    if (PasswordSecurity.isSealedPassword(existing.password)) existing.password
                    else PasswordSecurity.sealAdminViewPassword(existing.password)
                }
                else -> ""
            }

            val resolvedOwnerUid = existing?.ownerUid?.takeIf { it.isNotBlank() }
                ?: record.ownerUid.ifBlank { ownerUid }

            val cleanEmail = record.emailId.trim().lowercase(java.util.Locale.US)
            val previousEmail = existing?.emailId?.trim()?.lowercase(java.util.Locale.US).orEmpty()

            val normalizedRecord = record.copy(
                id = resolvedId,
                empCode = candidateEmpCode,
                autoCodeLabel = resolvedAutoLabel,
                emailId = cleanEmail,
                loginId = cleanLoginId,
                password = resolvedSealedPassword,
                passwordHash = resolvedHash,
                isOwnerAdmin = isOwner,
                allowedModuleIds = resolvedModuleIds,
                accessMode = resolvedAccessSummary,
                syncStatus = SyncStatusCatalog.PENDING_SYNC,
                syncError = "",
                ownerUid = resolvedOwnerUid,
                updatedByName = actorName.ifBlank { cleanName },
                isDeleted = false,
                syncedAtMillis = existing?.syncedAtMillis ?: record.syncedAtMillis
            )

            val createdAt = existing?.createdAtMillis ?: record.createdAtMillis.takeIf { it > 0L } ?: now
            userFormDao.upsert(normalizedRecord.toEntity(resolvedId, createdAt, now))
            provisionDefaultSheetsForUser(normalizedRecord, now, resolvedOwnerUid)

            if (cleanEmail.isNotBlank() && cleanEmail != previousEmail) {
                markUserOwnedRecordsForResync(resolvedId, cleanName, now)
            }

            Result.success(resolvedId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun ensureSheetsForAllUsers(): Boolean {
        val now = System.currentTimeMillis()
        val users = userFormDao.getAllSnapshot().map { it.toDomain() }
        var createdAny = false
        users.forEach { user ->
            if (user.fullName.isNotBlank()) {
                if (provisionDefaultSheetsForUser(user, now, user.ownerUid)) {
                    createdAny = true
                }
            }
        }
        return createdAny
    }

    private suspend fun provisionDefaultSheetsForUser(
        record: UserFormRecord,
        now: Long,
        ownerUid: String
    ): Boolean {
        val cleanName = record.fullName.trim()
        if (cleanName.isEmpty()) return false
        var created = false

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
                syncStatus = SyncStatusCatalog.PENDING_SYNC,
                ownerUid = ownerUid,
                updatedByName = record.updatedByName.ifBlank { cleanName },
                createdAtMillis = now,
                updatedAtMillis = now
            )
            targetSheetDao.upsert(defaultTarget.toEntity(targetId, now, now))
            created = true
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
                syncStatus = SyncStatusCatalog.PENDING_SYNC,
                ownerUid = ownerUid,
                updatedByName = record.updatedByName.ifBlank { cleanName },
                createdAtMillis = now,
                updatedAtMillis = now
            )
            travelingSheetDao.upsert(defaultTravel.toEntity(travelId, now, now))
            created = true
        }
        return created
    }

    private suspend fun markUserOwnedRecordsForResync(
        userId: String,
        officerName: String,
        now: Long
    ) {
        targetSheetDao.getAllSnapshot()
            .filter {
                (userId.isNotBlank() && it.userId == userId) ||
                    (officerName.isNotBlank() && it.officerName.equals(officerName, ignoreCase = true))
            }
            .forEach { sheet ->
                targetSheetDao.upsert(
                    sheet.copy(
                        syncStatus = SyncStatusCatalog.PENDING_SYNC,
                        updatedAtMillis = maxOf(sheet.updatedAtMillis + 1L, now)
                    )
                )
            }

        travelingSheetDao.getAllSnapshot()
            .filter {
                (userId.isNotBlank() && it.userId == userId) ||
                    (officerName.isNotBlank() && it.officerName.equals(officerName, ignoreCase = true))
            }
            .forEach { travel ->
                travelingSheetDao.upsert(
                    travel.copy(
                        syncStatus = SyncStatusCatalog.PENDING_SYNC,
                        updatedAtMillis = maxOf(travel.updatedAtMillis + 1L, now)
                    )
                )
            }

        dealerFormDao.getAllSnapshot()
            .filter {
                (userId.isNotBlank() && it.userId == userId) ||
                    (officerName.isNotBlank() && it.officerName.equals(officerName, ignoreCase = true))
            }
            .forEach { dealer ->
                dealerFormDao.upsert(
                    dealer.copy(
                        syncStatus = SyncStatusCatalog.PENDING_SYNC,
                        updatedAtMillis = maxOf(dealer.updatedAtMillis + 1L, now)
                    )
                )
            }

        outstandingDao.getAllSnapshot()
            .filter {
                (userId.isNotBlank() && it.userId == userId) ||
                    (officerName.isNotBlank() && it.updatedByName.equals(officerName, ignoreCase = true))
            }
            .forEach { outItem ->
                outstandingDao.upsert(
                    outItem.copy(
                        syncStatus = SyncStatusCatalog.PENDING_SYNC,
                        updatedAtMillis = maxOf(outItem.updatedAtMillis + 1L, now)
                    )
                )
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
            val sealed = PasswordSecurity.sealAdminViewPassword(clean)
            userFormDao.resetPassword(
                id = userId,
                password = sealed,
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

    suspend fun deleteUserForm(id: String, actorName: String = "Owner"): Result<Unit> {
        return try {
            require(id.isNotBlank())
            val existing = userFormDao.getById(id)
            if (existing != null && (existing.ownerUid.isNotBlank() || existing.syncedAtMillis > 0L)) {
                userFormDao.softDeleteById(id, System.currentTimeMillis(), actorName)
            } else {
                userFormDao.deleteById(id)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveDealerForm(
        record: DealerFormRecord,
        actorName: String = "",
        ownerUid: String = ""
    ): Result<DealerFormRecord> {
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
            val resolvedOwnerUid = existing?.ownerUid?.takeIf { it.isNotBlank() }
                ?: record.ownerUid.ifBlank { ownerUid }
            val normalized = record.copy(
                id = resolvedId,
                dealerCode = finalDealerCode,
                syncStatus = SyncStatusCatalog.PENDING_SYNC,
                syncError = "",
                ownerUid = resolvedOwnerUid,
                updatedByName = actorName.ifBlank { record.officerName }.ifBlank { "Officer" },
                isDeleted = false,
                syncedAtMillis = existing?.syncedAtMillis ?: record.syncedAtMillis,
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

    suspend fun deleteDealerForm(id: String, actorName: String = "Officer"): Result<Unit> {
        return try {
            require(id.isNotBlank())
            val existing = dealerFormDao.getById(id)
            if (existing != null && (existing.ownerUid.isNotBlank() || existing.syncedAtMillis > 0L)) {
                dealerFormDao.softDeleteById(id, System.currentTimeMillis(), actorName)
            } else {
                dealerFormDao.deleteById(id)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveTravelingSheet(
        record: TravelingSheetRecord,
        actorName: String = "",
        ownerUid: String = ""
    ): Result<String> {
        return try {
            require(record.officerName.trim().isNotEmpty()) { "Officer name is required" }
            val now = System.currentTimeMillis()
            val resolvedId = record.id.ifBlank { UUID.randomUUID().toString() }
            val existing = if (record.id.isNotBlank()) travelingSheetDao.getById(resolvedId) else null
            val createdAt = existing?.createdAtMillis ?: record.createdAtMillis.takeIf { it > 0L } ?: now
            val resolvedOwnerUid = existing?.ownerUid?.takeIf { it.isNotBlank() }
                ?: record.ownerUid.ifBlank { ownerUid }
            val synced = record.copy(
                syncStatus = SyncStatusCatalog.PENDING_SYNC,
                syncError = "",
                ownerUid = resolvedOwnerUid,
                updatedByName = actorName.ifBlank { record.officerName },
                isDeleted = false,
                syncedAtMillis = existing?.syncedAtMillis ?: record.syncedAtMillis
            )
            travelingSheetDao.upsert(synced.toEntity(resolvedId, createdAt, now))
            Result.success(resolvedId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteTravelingSheet(id: String, actorName: String = "Officer"): Result<Unit> {
        return try {
            require(id.isNotBlank())
            val existing = travelingSheetDao.getById(id)
            if (existing != null && (existing.ownerUid.isNotBlank() || existing.syncedAtMillis > 0L)) {
                travelingSheetDao.softDeleteById(id, System.currentTimeMillis(), actorName)
            } else {
                travelingSheetDao.deleteById(id)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Price List Operations ---

    suspend fun savePriceListItem(
        item: PriceListItemRecord,
        actorName: String = "",
        ownerUid: String = ""
    ): Result<String> {
        return try {
            require(item.productName.trim().isNotEmpty()) { "Product name is required" }
            val now = System.currentTimeMillis()
            val resolvedId = item.id.ifBlank { UUID.randomUUID().toString() }
            val existing = if (item.id.isNotBlank()) priceListDao.getById(resolvedId) else null
            val createdAt = existing?.createdAtMillis ?: item.createdAtMillis.takeIf { it > 0L } ?: now
            val resolvedOwnerUid = existing?.ownerUid?.takeIf { it.isNotBlank() } ?: item.ownerUid.ifBlank { ownerUid }
            val entity = item.copy(
                syncStatus = SyncStatusCatalog.PENDING_SYNC,
                syncError = "",
                ownerUid = resolvedOwnerUid,
                updatedByName = actorName.ifBlank { item.updatedByName }.ifBlank { "User" },
                isDeleted = false,
                syncedAtMillis = existing?.syncedAtMillis ?: item.syncedAtMillis
            ).toEntity(resolvedId, createdAt, now)
            priceListDao.upsert(entity)
            Result.success(resolvedId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun savePriceListBatch(
        items: List<PriceListItemRecord>,
        actorName: String,
        ownerUid: String
    ): Result<Int> {
        return try {
            val now = System.currentTimeMillis()
            val entities = items.filter { it.productName.isNotBlank() }.map { item ->
                val resolvedId = item.id.ifBlank { UUID.randomUUID().toString() }
                item.copy(
                    syncStatus = SyncStatusCatalog.PENDING_SYNC,
                    syncError = "",
                    ownerUid = item.ownerUid.ifBlank { ownerUid },
                    updatedByName = actorName.ifBlank { "User" },
                    isDeleted = false
                ).toEntity(resolvedId, now, now)
            }
            if (entities.isNotEmpty()) {
                priceListDao.upsertAll(entities)
            }
            Result.success(entities.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deletePriceListItem(id: String, actorName: String = "User"): Result<Unit> {
        return try {
            require(id.isNotBlank())
            val existing = priceListDao.getById(id)
            if (existing != null && (existing.ownerUid.isNotBlank() || existing.syncedAtMillis > 0L)) {
                priceListDao.softDeleteById(id, System.currentTimeMillis(), actorName)
            } else {
                priceListDao.deleteById(id)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Outstanding List Operations ---

    suspend fun saveOutstandingItem(
        item: OutstandingItemRecord,
        actorName: String = "",
        ownerUid: String = ""
    ): Result<String> {
        return try {
            require(item.dealerName.trim().isNotEmpty()) { "Dealer / Shop Name is required" }
            val now = System.currentTimeMillis()
            val resolvedId = item.id.ifBlank { UUID.randomUUID().toString() }
            val existing = if (item.id.isNotBlank()) outstandingDao.getById(resolvedId) else null
            val createdAt = existing?.createdAtMillis ?: item.createdAtMillis.takeIf { it > 0L } ?: now
            val resolvedOwnerUid = existing?.ownerUid?.takeIf { it.isNotBlank() } ?: item.ownerUid.ifBlank { ownerUid }
            val entity = item.copy(
                syncStatus = SyncStatusCatalog.PENDING_SYNC,
                syncError = "",
                ownerUid = resolvedOwnerUid,
                updatedByName = actorName.ifBlank { item.updatedByName }.ifBlank { "User" },
                isDeleted = false,
                syncedAtMillis = existing?.syncedAtMillis ?: item.syncedAtMillis
            ).toEntity(resolvedId, createdAt, now)
            outstandingDao.upsert(entity)
            Result.success(resolvedId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveOutstandingBatch(
        items: List<OutstandingItemRecord>,
        actorName: String,
        ownerUid: String
    ): Result<Int> {
        return try {
            val now = System.currentTimeMillis()
            val entities = items.filter { it.dealerName.isNotBlank() }.map { item ->
                val resolvedId = item.id.ifBlank { UUID.randomUUID().toString() }
                item.copy(
                    syncStatus = SyncStatusCatalog.PENDING_SYNC,
                    syncError = "",
                    ownerUid = item.ownerUid.ifBlank { ownerUid },
                    updatedByName = actorName.ifBlank { "User" },
                    isDeleted = false
                ).toEntity(resolvedId, now, now)
            }
            if (entities.isNotEmpty()) {
                outstandingDao.upsertAll(entities)
            }
            Result.success(entities.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteOutstandingItem(id: String, actorName: String = "User"): Result<Unit> {
        return try {
            require(id.isNotBlank())
            val existing = outstandingDao.getById(id)
            if (existing != null && (existing.ownerUid.isNotBlank() || existing.syncedAtMillis > 0L)) {
                outstandingDao.softDeleteById(id, System.currentTimeMillis(), actorName)
            } else {
                outstandingDao.deleteById(id)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recordNotification(notification: AppNotificationRecord): AppNotificationRecord {
        val now = notification.createdAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
        val resolvedId = notification.id.ifBlank { UUID.randomUUID().toString() }
        val entity = notification.toEntity(resolvedId, now)
        appNotificationDao.upsert(entity)
        return entity.toDomain()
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

    suspend fun restoreVaultIfEmpty(context: Context): Boolean {
        return DataProtectionBackupManager.restoreIfDatabaseEmpty(
            context = context,
            userFormDao = userFormDao,
            dealerFormDao = dealerFormDao,
            targetSheetDao = targetSheetDao,
            travelingSheetDao = travelingSheetDao,
            priceListDao = priceListDao,
            outstandingDao = outstandingDao
        )
    }

    suspend fun syncVaultBackup(context: Context) {
        DataProtectionBackupManager.syncVaultSnapshot(
            context = context,
            userFormDao = userFormDao,
            dealerFormDao = dealerFormDao,
            targetSheetDao = targetSheetDao,
            travelingSheetDao = travelingSheetDao,
            priceListDao = priceListDao,
            outstandingDao = outstandingDao
        )
    }
}
