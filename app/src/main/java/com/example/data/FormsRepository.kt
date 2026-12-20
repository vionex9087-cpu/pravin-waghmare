package com.example.data

import android.content.Context
import com.example.util.PasswordSecurity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

class FormsRepository(
    private val userFormDao: UserFormDao,
    private val dealerFormDao: DealerFormDao,
    private val travelingSheetDao: TravelingSheetDao,
    private val targetSheetDao: TargetSheetDao,
    private val appNotificationDao: AppNotificationDao,
    private val priceListDao: PriceListDao,
    private val outstandingDao: OutstandingDao,
    private val syncConflictDao: SyncConflictDao,
    private val collectionReceiptDao: CollectionReceiptDao? = null,
    private val dailyPunchLogDao: DailyPunchLogDao? = null,
    private val approvalHistoryDao: ApprovalHistoryDao? = null,
    private val independentLocationPinDao: IndependentLocationPinDao? = null,
    private val userLiveLocationDao: UserLiveLocationDao? = null,
    private val expenseEntryDao: ExpenseEntryDao? = null,
    private val orderDao: OrderDao? = null,
    private val context: Context? = null
) {
    private val userSaveMutex = Mutex()

    companion object {
        private fun sanitizeIdToken(raw: String): String =
            raw.trim().replace(Regex("[^a-zA-Z0-9_-]"), "").take(64)

        private fun normalizePersonName(raw: String): String =
            raw.trim().replace(Regex("\\s+"), " ").lowercase(Locale.US)

        private fun normalizeMobile10(raw: String): String {
            val digits = raw.filter { it.isDigit() }
            return if (digits.length >= 10) digits.takeLast(10) else digits
        }

        internal fun normalizeDealerMatchKey(raw: String): String =
            raw.trim()
                .replace(Regex("[.,'\"/\\\\()\\[\\]\\-]+"), " ")
                .replace(Regex("\\s+"), " ")
                .lowercase(Locale.US)

        internal fun normalizePriceTextToken(raw: String): String =
            raw.trim()
                .replace(Regex("[.,'\"/\\\\()\\[\\]\\-–—_:]+"), " ")
                .replace(Regex("\\s+"), " ")
                .lowercase(Locale.US)

        internal fun normalizePackSizeToken(raw: String): String {
            var s = raw.trim().lowercase(Locale.US)
                .replace(Regex("\\s+"), " ")
                .replace(Regex("(\\d)\\.0+(?=\\s*[a-z]|$)"), "$1")
            s = s.replace(Regex("\\b(litres?|liters?|ltrs?|ltr|lt)\\b"), "l")
                .replace(Regex("\\b(kilograms?|kilos?|kgs?)\\b"), "kg")
                .replace(Regex("\\b(grams?|gms?|gm)\\b"), "g")
                .replace(Regex("\\b(millilitres?|milliliters?|mls?)\\b"), "ml")
                .replace(Regex("\\b(packets?|pkts?|pkt)\\b"), "pkt")
                .replace(Regex("\\b(pieces?|pcs?)\\b"), "pc")
                .replace(Regex("\\b(bottles?|btls?|btl)\\b"), "btl")
                .replace(Regex("[^a-z0-9.]"), "")
            return s
        }

        internal fun normalizePriceProductPackKey(
            productName: String,
            packSize: String,
            productGrade: String = ""
        ): String {
            val n = normalizePriceTextToken(productName)
            val p = normalizePackSizeToken(packSize)
            val g = normalizePriceTextToken(productGrade)
            return if (g.isNotEmpty()) "$n|$g|$p" else "$n|$p"
        }

        internal fun normalizePriceBaseKey(productName: String, packSize: String): String {
            val n = normalizePriceTextToken(productName)
            val p = normalizePackSizeToken(packSize)
            return "$n|$p"
        }

        internal fun normalizePriceSrPackKey(
            srNo: String,
            packSize: String,
            category: String = ""
        ): String {
            val s = srNo.trim().replace(Regex("[^a-zA-Z0-9]"), "").lowercase(Locale.US)
            if (s.isEmpty()) return ""
            val p = normalizePackSizeToken(packSize)
            val c = normalizePriceTextToken(category)
            return if (c.isNotEmpty()) "sr:$c|$s|$p" else "sr:$s|$p"
        }

        internal fun deterministicPriceItemId(
            productName: String,
            packSize: String,
            productGrade: String = ""
        ): String {
            val canonical = normalizePriceProductPackKey(productName, packSize, productGrade)
            val digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest(canonical.toByteArray(Charsets.UTF_8))
            val hex = digest.joinToString("") { "%02x".format(it) }.take(20)
            return "pl_$hex"
        }

        fun defaultTargetSheetId(userId: String, yearLabel: String): String {
            val u = sanitizeIdToken(userId).ifBlank { "u" }
            val y = sanitizeIdToken(yearLabel).ifBlank { "202627" }
            return "ts_${u}_$y".take(120)
        }

        fun defaultTravelingSheetId(userId: String, yearNumber: Int, monthNumber: Int): String {
            val u = sanitizeIdToken(userId).ifBlank { "u" }
            val m = monthNumber.coerceIn(1, 12)
            return "tr_${u}_${yearNumber}_$m".take(120)
        }
    }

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

    fun observeCollectionReceipts(): Flow<List<CollectionReceiptRecord>> =
        collectionReceiptDao?.observeAll()?.map { list -> list.map { it.toDomain() } }
            ?: flowOf(emptyList())

    fun observeDailyPunchLogs(): Flow<List<DailyPunchLogRecord>> =
        dailyPunchLogDao?.observeAll()?.map { list -> list.map { it.toDomain() } }
            ?: flowOf(emptyList())

    fun observeApprovalHistory(): Flow<List<ApprovalHistoryRecord>> =
        approvalHistoryDao?.observeAll()?.map { list -> list.map { it.toDomain() } }
            ?: flowOf(emptyList())

    fun observeIndependentLocationPins(): Flow<List<IndependentLocationPinRecord>> =
        independentLocationPinDao?.observeAll()?.map { list -> list.map { it.toDomain() } }
            ?: flowOf(emptyList())

    fun observeUserLiveLocations(): Flow<List<UserLiveLocationRecord>> =
        userLiveLocationDao?.observeAll()?.map { list -> list.map { it.toDomain() } }
            ?: flowOf(emptyList())

    fun observeExpenseEntries(): Flow<List<ExpenseEntryRecord>> =
        expenseEntryDao?.observeAll()?.map { list -> list.map { it.toDomain() } }
            ?: flowOf(emptyList())

    fun observeOrders(): Flow<List<OrderRecord>> =
        orderDao?.observeAll()?.map { list -> list.map { it.toDomain() } }
            ?: flowOf(emptyList())

    data class PreparedUserForm(
        val resolvedId: String,
        val normalizedRecord: UserFormRecord,
        val createdAtMillis: Long,
        val updatedAtMillis: Long,
        val emailChanged: Boolean,
        val ownerUid: String
    )

    suspend fun prepareUserFormForCloudProvision(
        record: UserFormRecord,
        actorName: String = "",
        ownerUid: String = ""
    ): Result<PreparedUserForm> = userSaveMutex.withLock {
        return try {
            val cleanName = record.fullName.trim().replace(Regex("\\s+"), " ")
            require(cleanName.isNotEmpty()) { "Full name is required" }

            val now = System.currentTimeMillis()
            val resolvedId = record.id.ifBlank { UUID.randomUUID().toString() }
            val existing = if (record.id.isNotBlank()) userFormDao.getById(resolvedId) else null
            val allUsers = userFormDao.getAllSnapshot().map { it.toDomain() }
            val otherUsers = allUsers.filter { it.id != resolvedId }

            val normalizedName = normalizePersonName(cleanName)
            val duplicateNameUser = otherUsers.firstOrNull {
                normalizePersonName(it.fullName) == normalizedName
            }
            require(duplicateNameUser == null) {
                "User '${duplicateNameUser?.fullName ?: cleanName}' already exists. Duplicate profile is not allowed."
            }

            val mobile10 = normalizeMobile10(record.mobileNo)
            if (mobile10.length >= 10) {
                val duplicateMobileUser = otherUsers.firstOrNull {
                    normalizeMobile10(it.mobileNo) == mobile10
                }
                require(duplicateMobileUser == null) {
                    "Mobile number '${record.mobileNo}' is already registered for ${duplicateMobileUser?.fullName}."
                }
            }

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

            val isOwner = record.isOwnerAdmin ||
                DesignationCatalog.isOwnerDesignation(record.designation) ||
                record.systemRole.equals("Owner (MD)", ignoreCase = true)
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
                    .ifBlank { newRawPass }
                existing != null && existing.password.isNotBlank() -> {
                    if (PasswordSecurity.isSealedPassword(existing.password)) existing.password
                    else PasswordSecurity.sealAdminViewPassword(existing.password).ifBlank { existing.password }
                }
                else -> ""
            }

            val resolvedOwnerUid = existing?.ownerUid?.takeIf { it.isNotBlank() }
                ?: record.ownerUid.ifBlank { ownerUid }

            val cleanEmail = record.emailId.trim().lowercase(Locale.US)
            val previousEmail = existing?.emailId?.trim()?.lowercase(Locale.US).orEmpty()

            val normalizedRecord = record.copy(
                id = resolvedId,
                empCode = candidateEmpCode,
                autoCodeLabel = resolvedAutoLabel,
                emailId = cleanEmail,
                state = FormDropdownCatalogs.toEnglishState(record.state),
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
            Result.success(
                PreparedUserForm(
                    resolvedId = resolvedId,
                    normalizedRecord = normalizedRecord,
                    createdAtMillis = createdAt,
                    updatedAtMillis = now,
                    emailChanged = cleanEmail.isNotBlank() && cleanEmail != previousEmail,
                    ownerUid = resolvedOwnerUid
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun commitPreparedUserForm(
        prepared: PreparedUserForm,
        markSyncedAtMillis: Long = 0L,
        ownerUidOverride: String = ""
    ): Result<String> = userSaveMutex.withLock {
        return try {
            val resolvedOwner = ownerUidOverride.ifBlank { prepared.ownerUid }
            val finalRecord = if (markSyncedAtMillis > 0L) {
                prepared.normalizedRecord.copy(
                    ownerUid = resolvedOwner,
                    syncStatus = SyncStatusCatalog.SYNCED,
                    syncError = "",
                    syncedAtMillis = markSyncedAtMillis,
                    updatedAtMillis = maxOf(prepared.updatedAtMillis, markSyncedAtMillis)
                )
            } else {
                prepared.normalizedRecord.copy(ownerUid = resolvedOwner)
            }
            userFormDao.upsert(
                finalRecord.toEntity(
                    prepared.resolvedId,
                    prepared.createdAtMillis,
                    finalRecord.updatedAtMillis.coerceAtLeast(prepared.updatedAtMillis)
                )
            )
            provisionDefaultSheetsForUser(finalRecord, prepared.updatedAtMillis, resolvedOwner)

            if (prepared.emailChanged) {
                markUserOwnedRecordsForResync(prepared.resolvedId, finalRecord.fullName.trim(), prepared.updatedAtMillis)
            }
            Result.success(prepared.resolvedId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveUserForm(
        record: UserFormRecord,
        actorName: String = "",
        ownerUid: String = ""
    ): Result<String> {
        val prep = prepareUserFormForCloudProvision(record, actorName, ownerUid)
        val prepared = prep.getOrElse { return Result.failure(it) }
        return commitPreparedUserForm(prepared)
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
        if (OperationsAccessHelper.isExcludedFromReports(record)) return false
        var created = false

        val targetCount = targetSheetDao.countForUser(record.id, cleanName)
        if (targetCount == 0) {
            val targetId = defaultTargetSheetId(record.id, "2026-27")
            val existingTarget = targetSheetDao.getById(targetId)
            if (existingTarget == null) {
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
        }

        val travelCount = travelingSheetDao.countForUser(record.id, cleanName)
        if (travelCount == 0) {
            val roleLabel = record.designation.trim()
                .ifBlank { record.systemRole.trim() }
                .ifBlank { "ASM" }
                .uppercase()
            val sampleTravel = TravelingSheetRecord(
                userId = record.id,
                officerName = cleanName,
                designation = roleLabel,
                photoPath = record.photoPath
            )
            val travelId = defaultTravelingSheetId(record.id, sampleTravel.yearNumber, sampleTravel.monthNumber)
            val existingTravel = travelingSheetDao.getById(travelId)
            if (existingTravel == null) {
                val defaultTravel = sampleTravel.copy(
                    id = travelId,
                    syncStatus = SyncStatusCatalog.PENDING_SYNC,
                    ownerUid = ownerUid,
                    updatedByName = record.updatedByName.ifBlank { cleanName },
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
                travelingSheetDao.upsert(defaultTravel.toEntity(travelId, now, now))
                created = true
            }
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

            val normFirm = OperationsAccessHelper.normalizeNameForMatch(record.firmName)
            val normContact = record.contact.filter { it.isDigit() }.takeLast(10)
            val duplicateDealer = otherDealers.firstOrNull { existingDealer ->
                val existingFirm = OperationsAccessHelper.normalizeNameForMatch(existingDealer.firmName)
                val existingContact = existingDealer.contact.filter { it.isDigit() }.takeLast(10)
                (normFirm.isNotEmpty() && existingFirm == normFirm) ||
                    (normContact.length == 10 && existingContact == normContact)
            }
            if (duplicateDealer != null) {
                val dupName = duplicateDealer.firmName.ifBlank { duplicateDealer.proprietorName }.ifBlank { "Existing Dealer" }
                return Result.failure(
                    IllegalArgumentException(
                        "Duplicate dealer: $dupName (#${duplicateDealer.dealerCode}) already exists with the same name or mobile number."
                    )
                )
            }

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
                state = FormDropdownCatalogs.toEnglishState(record.state),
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
            val cleanUserId = record.userId.trim()
            val matchedExisting = if (record.id.isBlank() && cleanUserId.isNotBlank()) {
                travelingSheetDao.getAllSnapshot().firstOrNull {
                    it.userId == cleanUserId &&
                        it.yearNumber == record.yearNumber &&
                        it.monthNumber == record.monthNumber
                }
            } else {
                null
            }
            val resolvedId = record.id.ifBlank {
                matchedExisting?.id ?: if (cleanUserId.isNotBlank()) {
                    defaultTravelingSheetId(cleanUserId, record.yearNumber, record.monthNumber)
                } else {
                    UUID.randomUUID().toString()
                }
            }
            val existing = matchedExisting ?: travelingSheetDao.getById(resolvedId)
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
            val cleanName = item.productName.trim()
            require(cleanName.isNotEmpty()) { "Product name is required" }
            val now = System.currentTimeMillis()
            val cleanPack = item.packSize.trim()
            val fullKey = normalizePriceProductPackKey(cleanName, cleanPack, item.productGrade)
            val baseKey = normalizePriceBaseKey(cleanName, cleanPack)
            val allActive = priceListDao.getAllSnapshot()
            val existing = when {
                item.id.isNotBlank() -> priceListDao.getById(item.id)
                else -> allActive.firstOrNull {
                    normalizePriceProductPackKey(it.productName, it.packSize, it.productGrade) == fullKey
                } ?: allActive.firstOrNull {
                    normalizePriceBaseKey(it.productName, it.packSize) == baseKey &&
                        (item.productGrade.isBlank() || it.productGrade.isBlank())
                }
            }
            val resolvedId = item.id.ifBlank {
                existing?.id.orEmpty().ifBlank {
                    deterministicPriceItemId(cleanName, cleanPack, item.productGrade)
                }
            }
            val persistedExisting = existing ?: priceListDao.getById(resolvedId)
            val createdAt = persistedExisting?.createdAtMillis ?: item.createdAtMillis.takeIf { it > 0L } ?: now
            val resolvedOwnerUid = persistedExisting?.ownerUid?.takeIf { it.isNotBlank() } ?: item.ownerUid.ifBlank { ownerUid }
            val entity = item.copy(
                id = resolvedId,
                productName = cleanName,
                packSize = cleanPack,
                syncStatus = SyncStatusCatalog.PENDING_SYNC,
                syncError = "",
                ownerUid = resolvedOwnerUid,
                updatedByName = actorName.ifBlank { item.updatedByName }.ifBlank { "User" },
                isDeleted = false,
                syncedAtMillis = persistedExisting?.syncedAtMillis ?: item.syncedAtMillis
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
        ownerUid: String,
        replaceAllPrevious: Boolean = true
    ): Result<Int> {
        return try {
            val now = System.currentTimeMillis()
            val cleanActor = actorName.ifBlank { "User" }
            val existingAll = priceListDao.getAllSnapshot()

            // Deduplicate existing database records by canonical product+grade+pack key
            val existingByFullKey = linkedMapOf<String, PriceListItemEntity>()
            val existingByBaseKey = linkedMapOf<String, MutableList<PriceListItemEntity>>()
            val existingBySrPack = linkedMapOf<String, PriceListItemEntity>()
            val duplicateRowsToClean = mutableListOf<PriceListItemEntity>()
            existingAll
                .sortedByDescending { it.updatedAtMillis }
                .forEach { entity ->
                    val fk = normalizePriceProductPackKey(entity.productName, entity.packSize, entity.productGrade)
                    val bk = normalizePriceBaseKey(entity.productName, entity.packSize)
                    if (fk.isNotBlank()) {
                        if (!existingByFullKey.containsKey(fk)) {
                            existingByFullKey[fk] = entity
                            existingByBaseKey.getOrPut(bk) { mutableListOf() }.add(entity)
                        } else {
                            duplicateRowsToClean.add(entity)
                        }
                    }
                    val srk = normalizePriceSrPackKey(entity.srNo, entity.packSize, entity.category)
                    if (srk.isNotBlank() && entity.category.isNotBlank() && !existingBySrPack.containsKey(srk)) {
                        existingBySrPack[srk] = entity
                    }
                }

            // Deduplicate incoming rows strictly:
            // - Identical product + grade + normalized pack merges into 1 row (latest non-zero values win)
            // - Same product + pack with DIFFERENT grades (e.g. Granular vs Powder) are BOTH preserved!
            val dedupedIncoming = linkedMapOf<String, PriceListItemRecord>()
            items.forEachIndexed { idx, rawItem ->
                val cleanName = rawItem.productName.trim()
                if (cleanName.isNotEmpty()) {
                    val cleanPack = rawItem.packSize.trim()
                    val cleanGrade = rawItem.productGrade.trim()
                    val cleanCat = rawItem.category.trim()
                    val cleanSr = rawItem.srNo.trim()
                    val cleanPeriod = rawItem.effectivePeriod.trim()
                    val resolvedSortOrder = if (rawItem.sortOrder > 0) rawItem.sortOrder else (idx + 1)
                    val candidate = rawItem.copy(
                        productName = cleanName,
                        packSize = cleanPack,
                        srNo = cleanSr,
                        productGrade = cleanGrade,
                        category = cleanCat,
                        effectivePeriod = cleanPeriod,
                        sortOrder = resolvedSortOrder,
                        notes = PriceListMetaCodec.stripMeta(rawItem.notes)
                    )
                    val fk = normalizePriceProductPackKey(cleanName, cleanPack, cleanGrade)
                    val prev = dedupedIncoming[fk]
                    if (prev != null) {
                        dedupedIncoming[fk] = candidate.copy(
                            srNo = candidate.srNo.ifBlank { prev.srNo },
                            productGrade = candidate.productGrade.ifBlank { prev.productGrade },
                            category = candidate.category.ifBlank { prev.category },
                            effectivePeriod = candidate.effectivePeriod.ifBlank { prev.effectivePeriod },
                            basicRate = if (candidate.basicRate > 0.0) candidate.basicRate else prev.basicRate,
                            gstPercent = if (candidate.gstPercent > 0.0) candidate.gstPercent else prev.gstPercent,
                            dealerRate = if (candidate.dealerRate > 0.0) candidate.dealerRate else prev.dealerRate,
                            mrp = if (candidate.mrp > 0.0) candidate.mrp else prev.mrp,
                            notes = candidate.notes.ifBlank { prev.notes },
                            sortOrder = minOf(prev.sortOrder, candidate.sortOrder)
                        )
                    } else {
                        dedupedIncoming[fk] = candidate
                    }
                }
            }

            if (dedupedIncoming.isEmpty()) {
                return Result.success(0)
            }

            val entitiesToUpsert = mutableListOf<PriceListItemEntity>()
            val matchedExistingIds = mutableSetOf<String>()

            dedupedIncoming.forEach { (fk, item) ->
                val bk = normalizePriceBaseKey(item.productName, item.packSize)
                val srk = if (item.category.isNotBlank()) {
                    normalizePriceSrPackKey(item.srNo, item.packSize, item.category)
                } else {
                    ""
                }
                val byId = item.id.takeIf { it.isNotBlank() }?.let { id ->
                    existingAll.firstOrNull { it.id == id && it.id !in matchedExistingIds }
                }
                val byFullKey = existingByFullKey[fk]?.takeIf { it.id !in matchedExistingIds }
                val byBaseKey = existingByBaseKey[bk]?.firstOrNull { cand ->
                    cand.id !in matchedExistingIds &&
                        (item.productGrade.isBlank() || cand.productGrade.isBlank())
                }
                val bySr = if (srk.isNotBlank()) {
                    existingBySrPack[srk]?.takeIf { cand ->
                        cand.id !in matchedExistingIds && (
                            normalizePriceTextToken(cand.productName) == normalizePriceTextToken(item.productName) ||
                                (replaceAllPrevious && (
                                    cand.productGrade.isBlank() ||
                                        item.productGrade.isBlank() ||
                                        normalizePriceTextToken(cand.productGrade) == normalizePriceTextToken(item.productGrade) ||
                                        dedupedIncoming.values.count {
                                            normalizePriceSrPackKey(it.srNo, it.packSize, it.category) == srk
                                        } == 1
                                    ))
                            )
                    }
                } else {
                    null
                }
                val matched = byId ?: byFullKey ?: byBaseKey ?: bySr
                if (matched != null) {
                    matchedExistingIds.add(matched.id)
                    entitiesToUpsert.add(
                        item.copy(
                            id = matched.id,
                            userId = item.userId.ifBlank { matched.userId },
                            ownerUid = matched.ownerUid.ifBlank { item.ownerUid.ifBlank { ownerUid } },
                            updatedByName = cleanActor,
                            syncStatus = SyncStatusCatalog.PENDING_SYNC,
                            syncError = "",
                            isDeleted = false,
                            syncedAtMillis = matched.syncedAtMillis,
                            createdAtMillis = matched.createdAtMillis,
                            updatedAtMillis = now
                        ).toEntity(matched.id, matched.createdAtMillis, now)
                    )
                } else {
                    val resolvedId = item.id.ifBlank {
                        deterministicPriceItemId(item.productName, item.packSize, item.productGrade)
                    }
                    // If a soft-deleted record with the same deterministic ID exists, revive it cleanly
                    val softDeleted = priceListDao.getById(resolvedId)
                    val createdAt = softDeleted?.createdAtMillis?.takeIf { it > 0L } ?: now
                    entitiesToUpsert.add(
                        item.copy(
                            id = resolvedId,
                            userId = item.userId.ifBlank { softDeleted?.userId.orEmpty() },
                            ownerUid = softDeleted?.ownerUid?.takeIf { it.isNotBlank() } ?: item.ownerUid.ifBlank { ownerUid },
                            updatedByName = cleanActor,
                            syncStatus = SyncStatusCatalog.PENDING_SYNC,
                            syncError = "",
                            isDeleted = false,
                            syncedAtMillis = softDeleted?.syncedAtMillis ?: 0L,
                            createdAtMillis = createdAt,
                            updatedAtMillis = now
                        ).toEntity(resolvedId, createdAt, now)
                    )
                }
            }

            if (entitiesToUpsert.isNotEmpty()) {
                priceListDao.upsertAll(entitiesToUpsert)
            }

            // Clean up any pre-existing duplicate rows
            duplicateRowsToClean.forEach { dup ->
                if (dup.id !in matchedExistingIds) {
                    if (dup.ownerUid.isNotBlank() || dup.syncedAtMillis > 0L) {
                        priceListDao.softDeleteById(dup.id, now, cleanActor)
                    } else {
                        priceListDao.deleteById(dup.id)
                    }
                }
            }

            // Reconcile/remove stale old items when uploading a new price list sheet
            if (replaceAllPrevious) {
                val upsertedIds = entitiesToUpsert.map { it.id }.toSet()
                existingAll.forEach { oldRow ->
                    if (oldRow.id !in matchedExistingIds && oldRow.id !in upsertedIds) {
                        if (oldRow.ownerUid.isNotBlank() || oldRow.syncedAtMillis > 0L) {
                            priceListDao.softDeleteById(oldRow.id, now, cleanActor)
                        } else {
                            priceListDao.deleteById(oldRow.id)
                        }
                    }
                }
            }

            Result.success(entitiesToUpsert.size)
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
            val cleanDealer = item.dealerName.trim()
            require(cleanDealer.isNotEmpty()) { "Dealer / Shop Name is required" }
            val now = System.currentTimeMillis()
            val dealerKey = normalizeDealerMatchKey(cleanDealer)
            val allExisting = outstandingDao.getAllSnapshot()
            val existing = when {
                item.id.isNotBlank() -> outstandingDao.getById(item.id)
                dealerKey.isNotBlank() -> allExisting.firstOrNull {
                    normalizeDealerMatchKey(it.dealerName) == dealerKey
                }
                else -> null
            }
            val resolvedId = item.id.ifBlank { existing?.id.orEmpty().ifBlank { UUID.randomUUID().toString() } }
            val createdAt = existing?.createdAtMillis ?: item.createdAtMillis.takeIf { it > 0L } ?: now
            val resolvedOwnerUid = existing?.ownerUid?.takeIf { it.isNotBlank() } ?: item.ownerUid.ifBlank { ownerUid }
            val resolvedMobile = normalizeMobile10(item.mobileNumber).ifBlank {
                normalizeMobile10(existing?.mobileNumber.orEmpty())
            }
            val entity = item.copy(
                id = resolvedId,
                userId = item.userId.ifBlank { existing?.userId.orEmpty() },
                dealerName = cleanDealer,
                mobileNumber = resolvedMobile,
                needsReview = resolvedMobile.length != 10 || item.outstandingAmount <= 0.0,
                reviewNote = if (resolvedMobile.length != 10) "Verify 10-digit mobile number" else "",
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
        ownerUid: String,
        removeMissingDealers: Boolean = false
    ): Result<Int> {
        return try {
            val now = System.currentTimeMillis()
            val cleanActor = actorName.ifBlank { "User" }
            val existingAll = outstandingDao.getAllSnapshot()

            // Deduplicate existing database records by normalized dealer name (keep newest/primary, remove extra copies)
            val existingByKey = linkedMapOf<String, OutstandingItemEntity>()
            val duplicateIdsToClean = mutableListOf<OutstandingItemEntity>()
            existingAll
                .sortedByDescending { it.updatedAtMillis }
                .forEach { entity ->
                    val key = normalizeDealerMatchKey(entity.dealerName)
                    if (key.isNotBlank()) {
                        if (!existingByKey.containsKey(key)) {
                            existingByKey[key] = entity
                        } else {
                            duplicateIdsToClean.add(entity)
                        }
                    }
                }

            // Deduplicate incoming rows by normalized dealer name (if same dealer appears multiple times in file, keep latest entry)
            val dedupedIncoming = linkedMapOf<String, OutstandingItemRecord>()
            items.forEach { item ->
                val cleanName = item.dealerName.trim()
                if (cleanName.isNotEmpty()) {
                    val key = normalizeDealerMatchKey(cleanName)
                    val prev = dedupedIncoming[key]
                    val cleanMobile = normalizeMobile10(item.mobileNumber).ifBlank {
                        normalizeMobile10(prev?.mobileNumber.orEmpty())
                    }
                    dedupedIncoming[key] = item.copy(
                        dealerName = cleanName,
                        mobileNumber = cleanMobile
                    )
                }
            }

            val entitiesToUpsert = mutableListOf<OutstandingItemEntity>()
            val matchedExistingIds = mutableSetOf<String>()

            dedupedIncoming.forEach { (key, item) ->
                val mobileDigits = normalizeMobile10(item.mobileNumber)
                val matched = existingByKey[key] ?: if (mobileDigits.length == 10) {
                    existingAll.firstOrNull {
                        it.id !in matchedExistingIds &&
                            normalizeMobile10(it.mobileNumber) == mobileDigits
                    }
                } else {
                    null
                }

                if (matched != null) {
                    matchedExistingIds.add(matched.id)
                    val finalMobile = mobileDigits.ifBlank { normalizeMobile10(matched.mobileNumber) }
                    val needsRev = finalMobile.length != 10 || item.outstandingAmount < 0.0
                    val revNote = when {
                        finalMobile.length != 10 -> "Verify 10-digit mobile number"
                        else -> ""
                    }
                    entitiesToUpsert.add(
                        matched.copy(
                            dealerName = item.dealerName,
                            mobileNumber = finalMobile,
                            outstandingAmount = item.outstandingAmount.coerceAtLeast(0.0),
                            needsReview = needsRev,
                            reviewNote = revNote,
                            updatedByName = cleanActor,
                            ownerUid = matched.ownerUid.ifBlank { ownerUid },
                            syncStatus = SyncStatusCatalog.PENDING_SYNC,
                            syncError = "",
                            isDeleted = false,
                            updatedAtMillis = now
                        )
                    )
                } else {
                    val resolvedId = item.id.ifBlank { UUID.randomUUID().toString() }
                    val needsRev = mobileDigits.length != 10 || item.outstandingAmount <= 0.0
                    val revNote = when {
                        mobileDigits.length != 10 -> "Verify 10-digit mobile number"
                        item.outstandingAmount <= 0.0 -> "Amount is 0"
                        else -> ""
                    }
                    entitiesToUpsert.add(
                        item.copy(
                            id = resolvedId,
                            mobileNumber = mobileDigits,
                            outstandingAmount = item.outstandingAmount.coerceAtLeast(0.0),
                            needsReview = needsRev,
                            reviewNote = revNote,
                            syncStatus = SyncStatusCatalog.PENDING_SYNC,
                            syncError = "",
                            ownerUid = item.ownerUid.ifBlank { ownerUid },
                            updatedByName = cleanActor,
                            isDeleted = false
                        ).toEntity(resolvedId, now, now)
                    )
                }
            }

            if (entitiesToUpsert.isNotEmpty()) {
                outstandingDao.upsertAll(entitiesToUpsert)
            }

            // Clean up any pre-existing duplicate rows
            duplicateIdsToClean.forEach { dup ->
                if (dup.id !in matchedExistingIds) {
                    if (dup.ownerUid.isNotBlank() || dup.syncedAtMillis > 0L) {
                        outstandingDao.softDeleteById(dup.id, now, cleanActor)
                    } else {
                        outstandingDao.deleteById(dup.id)
                    }
                }
            }

            // Optional full-list reconciliation: remove dealers omitted from the newly uploaded full statement
            if (removeMissingDealers && dedupedIncoming.isNotEmpty()) {
                existingByKey.values.forEach { existing ->
                    if (existing.id !in matchedExistingIds) {
                        if (existing.ownerUid.isNotBlank() || existing.syncedAtMillis > 0L) {
                            outstandingDao.softDeleteById(existing.id, now, cleanActor)
                        } else {
                            outstandingDao.deleteById(existing.id)
                        }
                    }
                }
            }

            Result.success(entitiesToUpsert.size)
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
        val existing = appNotificationDao.getById(resolvedId)
        val persistedRead = NotificationLocalStateStore.isRead(context, resolvedId)
        val effectiveRead = notification.isRead || (existing?.isRead == true) || persistedRead
        val entity = notification.copy(isRead = effectiveRead).toEntity(resolvedId, now)
        if (!NotificationLocalStateStore.isDismissed(context, resolvedId)) {
            appNotificationDao.upsert(entity)
        }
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

    suspend fun markNotificationRead(id: String, profile: UserProfile? = null) {
        if (id.isNotBlank() && !id.startsWith("task_")) {
            val sessionKey = profile?.let { NotificationLocalStateStore.sessionKeyFor(it) } ?: "GLOBAL"
            NotificationLocalStateStore.markDismissed(context, listOf(id), sessionKey)
            appNotificationDao.markRead(id)
        }
    }

    suspend fun markAllNotificationsRead(profile: UserProfile): List<String> {
        val snapshot = appNotificationDao.getAllSnapshot()
        val uid = profile.loggedInUserId.trim()
        val officerName = profile.fullName.trim()
        val sessionKey = NotificationLocalStateStore.sessionKeyFor(profile)
        val visibleIds = snapshot.filter { notice ->
            if (profile.isAdmin) {
                notice.recipientScope == "ADMIN" || notice.recipientScope == "ALL"
            } else {
                notice.recipientScope == "ALL" || (
                    notice.recipientScope == "USER" && (
                        (uid.isNotBlank() && notice.targetUserId == uid) ||
                            (officerName.isNotBlank() && notice.targetOfficerName.equals(officerName, ignoreCase = true))
                        )
                    )
            }
        }
        val unreadIds = visibleIds.filter { !it.isRead }.map { it.id }
        NotificationLocalStateStore.markDismissed(context, visibleIds.map { it.id }, sessionKey)

        if (profile.isAdmin) {
            appNotificationDao.markAllAdminRead()
        } else {
            appNotificationDao.markAllUserRead(
                userId = uid,
                officerName = officerName
            )
        }
        return unreadIds
    }

    suspend fun clearNotifications(profile: UserProfile): List<String> {
        val snapshot = appNotificationDao.getAllSnapshot()
        val uid = profile.loggedInUserId.trim()
        val officerName = profile.fullName.trim()
        val sessionKey = NotificationLocalStateStore.sessionKeyFor(profile)
        val visibleIds = snapshot.filter { notice ->
            if (profile.isAdmin) {
                notice.recipientScope == "ADMIN" || notice.recipientScope == "ALL"
            } else {
                notice.recipientScope == "ALL" || (
                    notice.recipientScope == "USER" && (
                        (uid.isNotBlank() && notice.targetUserId == uid) ||
                            (officerName.isNotBlank() && notice.targetOfficerName.equals(officerName, ignoreCase = true))
                        )
                    )
            }
        }.map { it.id }

        if (visibleIds.isNotEmpty()) {
            NotificationLocalStateStore.markDismissed(context, visibleIds, sessionKey)
        }

        if (profile.isAdmin) {
            appNotificationDao.clearAdmin()
        } else {
            appNotificationDao.clearForUser(
                userId = uid,
                officerName = officerName
            )
        }
        return visibleIds
    }

    // --- Collection Receipts + Outstanding Reconciliation ---

    suspend fun saveCollectionReceiptAndReconcile(
        receipt: CollectionReceiptRecord,
        actorName: String = "",
        ownerUid: String = ""
    ): Result<CollectionReceiptRecord> {
        val dao = collectionReceiptDao
            ?: return Result.failure(IllegalStateException("Collections storage not configured"))
        return try {
            val cleanDealer = receipt.dealerName.trim()
            require(cleanDealer.isNotEmpty()) { "Dealer / Party name is required" }
            require(receipt.collectedAmount > 0.0) { "Collected amount must be greater than zero" }

            val now = System.currentTimeMillis()
            val resolvedId = receipt.id.ifBlank { UUID.randomUUID().toString() }
            val existingReceipt = if (receipt.id.isNotBlank()) dao.getById(resolvedId) else null
            val createdAt = existingReceipt?.createdAtMillis ?: receipt.createdAtMillis.takeIf { it > 0L } ?: now
            val resolvedOwnerUid = existingReceipt?.ownerUid?.takeIf { it.isNotBlank() }
                ?: receipt.ownerUid.ifBlank { ownerUid }
            val resolvedActor = actorName.ifBlank { receipt.collectedByName }.ifBlank { "Officer" }
            val collectedStamp = receipt.collectedDateTime.ifBlank {
                SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).format(Date(now))
            }

            // Reconcile matching outstanding balance automatically
            val allOutstanding = outstandingDao.getAllSnapshot()
            val normDealer = normalizePersonName(cleanDealer)
            val normMob = normalizeMobile10(receipt.mobileNumber)
            val matchedOutstanding = when {
                receipt.outstandingItemId.isNotBlank() ->
                    allOutstanding.firstOrNull { it.id == receipt.outstandingItemId }
                else -> null
            } ?: allOutstanding.firstOrNull { item ->
                normalizePersonName(item.dealerName) == normDealer ||
                    (normMob.length >= 10 && normalizeMobile10(item.mobileNumber) == normMob)
            }

            val prevDue = if (existingReceipt != null) {
                existingReceipt.previousOutstanding
            } else {
                matchedOutstanding?.outstandingAmount ?: receipt.previousOutstanding
            }
            val newRemaining = (prevDue - receipt.collectedAmount).coerceAtLeast(0.0)

            val savedRecord = receipt.copy(
                id = resolvedId,
                outstandingItemId = matchedOutstanding?.id ?: receipt.outstandingItemId,
                dealerName = cleanDealer,
                mobileNumber = receipt.mobileNumber.ifBlank { matchedOutstanding?.mobileNumber.orEmpty() },
                previousOutstanding = prevDue,
                remainingOutstanding = newRemaining,
                collectedDateTime = collectedStamp,
                collectedByName = resolvedActor,
                ownerUid = resolvedOwnerUid,
                syncStatus = SyncStatusCatalog.PENDING_SYNC,
                syncError = "",
                isDeleted = false,
                syncedAtMillis = existingReceipt?.syncedAtMillis ?: receipt.syncedAtMillis,
                createdAtMillis = createdAt,
                updatedAtMillis = now
            )
            dao.upsert(savedRecord.toEntity(resolvedId, createdAt, now))

            if (matchedOutstanding != null) {
                if (existingReceipt == null) {
                    outstandingDao.upsert(
                        matchedOutstanding.copy(
                            outstandingAmount = newRemaining,
                            updatedByName = resolvedActor,
                            syncStatus = SyncStatusCatalog.PENDING_SYNC,
                            syncError = "",
                            updatedAtMillis = now
                        )
                    )
                } else {
                    val delta = receipt.collectedAmount - existingReceipt.collectedAmount
                    if (kotlin.math.abs(delta) > 0.001) {
                        outstandingDao.upsert(
                            matchedOutstanding.copy(
                                outstandingAmount = (matchedOutstanding.outstandingAmount - delta).coerceAtLeast(0.0),
                                updatedByName = resolvedActor,
                                syncStatus = SyncStatusCatalog.PENDING_SYNC,
                                syncError = "",
                                updatedAtMillis = now
                            )
                        )
                    }
                }
            }
            Result.success(savedRecord)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteCollectionReceipt(id: String, actorName: String = "Owner"): Result<Unit> {
        val dao = collectionReceiptDao
            ?: return Result.failure(IllegalStateException("Collections storage not configured"))
        return try {
            require(id.isNotBlank())
            val existing = dao.getById(id)
            if (existing != null && (existing.ownerUid.isNotBlank() || existing.syncedAtMillis > 0L)) {
                dao.softDeleteById(id, System.currentTimeMillis(), actorName)
            } else {
                dao.deleteById(id)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Daily Opening / Closing KM Punch + Immutability Lock + Audit History ---

    suspend fun punchInOpeningKm(
        userId: String,
        officerName: String,
        designation: String,
        openingKm: Int,
        openingPhotoPath: String,
        routePlaces: String,
        lat: Double,
        lng: Double,
        ownerUid: String = ""
    ): Result<DailyPunchLogRecord> {
        val punchDao = dailyPunchLogDao
            ?: return Result.failure(IllegalStateException("Daily punch storage not configured"))
        return try {
            val cleanOfficer = officerName.trim()
            require(cleanOfficer.isNotEmpty()) { "Officer name is required" }
            require(openingKm > 0) { "Enter valid Opening KM reading" }

            val now = System.currentTimeMillis()
            val cal = Calendar.getInstance().apply { timeInMillis = now }
            val workDateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
            val dateLabel = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(cal.time)
            val uidToken = sanitizeIdToken(userId.ifBlank { normalizePersonName(cleanOfficer) }).ifBlank { "officer" }
            val docId = "dp_${uidToken}_${sanitizeIdToken(workDateKey)}".take(120)

            val existing = punchDao.getById(docId)
            if (existing != null && (existing.isLocked || existing.status == PunchApprovalStatus.PENDING || existing.status == PunchApprovalStatus.APPROVED)) {
                return Result.failure(IllegalStateException("Today's log is ${existing.status} and locked. Ask Admin or ASM to unlock."))
            }

            val createdAt = existing?.createdAtMillis ?: now
            val updated = DailyPunchLogRecord(
                id = docId,
                userId = userId.ifBlank { existing?.userId.orEmpty() },
                ownerUid = existing?.ownerUid?.ifBlank { ownerUid } ?: ownerUid,
                officerName = cleanOfficer,
                designation = designation.ifBlank { existing?.designation.orEmpty() },
                workDateKey = workDateKey,
                dateLabel = dateLabel,
                routePlaces = routePlaces.trim().ifBlank { existing?.routePlaces.orEmpty() },
                openingKm = openingKm,
                openingPhotoPath = openingPhotoPath.ifBlank { existing?.openingPhotoPath.orEmpty() },
                openingLat = if (lat != 0.0) lat else (existing?.openingLat ?: 0.0),
                openingLng = if (lng != 0.0) lng else (existing?.openingLng ?: 0.0),
                openingTimeMillis = existing?.openingTimeMillis?.takeIf { it > 0L } ?: now,
                closingKm = existing?.closingKm ?: 0,
                closingPhotoPath = existing?.closingPhotoPath.orEmpty(),
                closingLat = existing?.closingLat ?: 0.0,
                closingLng = existing?.closingLng ?: 0.0,
                closingTimeMillis = existing?.closingTimeMillis ?: 0L,
                totalKm = OperationsAccessHelper.calculateTotalKm(openingKm, existing?.closingKm ?: 0),
                travelExpenseAmount = existing?.travelExpenseAmount ?: 0.0,
                otherExpenseAmount = existing?.otherExpenseAmount ?: 0.0,
                billPhotoPath = existing?.billPhotoPath.orEmpty(),
                status = PunchApprovalStatus.OPEN,
                isLocked = false,
                reviewedByName = existing?.reviewedByName.orEmpty(),
                reviewedByRole = existing?.reviewedByRole.orEmpty(),
                reviewedAtMillis = existing?.reviewedAtMillis ?: 0L,
                reviewRemark = existing?.reviewRemark.orEmpty(),
                updatedByName = cleanOfficer,
                syncStatus = SyncStatusCatalog.PENDING_SYNC,
                syncError = "",
                isDeleted = false,
                syncedAtMillis = existing?.syncedAtMillis ?: 0L,
                createdAtMillis = createdAt,
                updatedAtMillis = now
            )
            punchDao.upsert(updated.toEntity(docId, createdAt, now))

            approvalHistoryDao?.insertImmutable(
                ApprovalHistoryEntity(
                    id = UUID.randomUUID().toString(),
                    targetRecordId = docId,
                    entityType = "DAILY_PUNCH",
                    officerName = cleanOfficer,
                    workDateKey = workDateKey,
                    action = "PUNCH_IN",
                    actorUserId = userId,
                    actorName = cleanOfficer,
                    actorRole = designation.ifBlank { "Officer" },
                    remarks = "Opening KM: $openingKm" + if (routePlaces.isNotBlank()) " • $routePlaces" else "",
                    createdAtMillis = now,
                    syncStatus = SyncStatusCatalog.PENDING_SYNC
                )
            )

            syncPunchIntoTravelingSheet(updated, now)
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun punchOutClosingKm(
        userId: String,
        officerName: String,
        designation: String,
        closingKm: Int,
        closingPhotoPath: String,
        routePlaces: String,
        travelExpenseAmount: Double,
        otherExpenseAmount: Double,
        billPhotoPath: String,
        lat: Double,
        lng: Double,
        ownerUid: String = "",
        openingKmFallback: Int = 0,
        workDateKeyOverride: String = "",
        expenseType: String = ExpenseCategory.FUEL,
        nowMillis: Long = System.currentTimeMillis(),
        companyId: String = ""
    ): Result<DailyPunchLogRecord> {
        val punchDao = dailyPunchLogDao
            ?: return Result.failure(IllegalStateException("Daily punch storage not configured"))
        return try {
            val cleanOfficer = officerName.trim()
            require(cleanOfficer.isNotEmpty()) { "Officer name is required" }

            val now = nowMillis
            val workDateKey = workDateKeyOverride.trim().ifBlank { DailyWorkPolicy.computeDateKey(now) }
            val dateLabel = DailyWorkPolicy.formatDateLabel(workDateKey)
            val uidToken = sanitizeIdToken(userId.ifBlank { normalizePersonName(cleanOfficer) }).ifBlank { "officer" }
            val docId = "dp_${uidToken}_${sanitizeIdToken(workDateKey)}".take(120)

            val existing = punchDao.getById(docId)
            when (
                val eligibility = DailyWorkPolicy.evaluatePunchOutEligibility(
                    log = existing?.toDomain(),
                    targetWorkDateKey = workDateKey,
                    nowMillis = now
                )
            ) {
                is DailyWorkPolicy.PunchOutEligibility.LockedSubmitted -> {
                    return Result.failure(
                        IllegalStateException(
                            "Daily log ($dateLabel) is ${eligibility.status} and locked. Ask Admin or ASM to unlock."
                        )
                    )
                }
                is DailyWorkPolicy.PunchOutEligibility.MissedWindow -> {
                    return Result.failure(IllegalStateException(eligibility.reason))
                }
                is DailyWorkPolicy.PunchOutEligibility.Allowed -> Unit
            }

            val resolvedOpeningKm = existing?.openingKm?.takeIf { it > 0 } ?: openingKmFallback
            require(resolvedOpeningKm > 0) { "Punch In Opening KM first before Closing KM" }
            require(closingKm >= resolvedOpeningKm) { "Closing KM ($closingKm) cannot be less than Opening KM ($resolvedOpeningKm)" }

            val totalKm = OperationsAccessHelper.calculateTotalKm(resolvedOpeningKm, closingKm)
            val safeTravelExp = travelExpenseAmount.coerceAtLeast(0.0)
            val safeOtherExp = otherExpenseAmount.coerceAtLeast(0.0)
            val resolvedExpType = expenseType.trim().ifBlank {
                existing?.expenseType?.ifBlank { ExpenseCategory.FUEL } ?: ExpenseCategory.FUEL
            }
            val resolvedBill = billPhotoPath.ifBlank { existing?.billPhotoPath.orEmpty() }
            val createdAt = existing?.createdAtMillis ?: now
            val resolvedOwnerUid = existing?.ownerUid?.ifBlank { ownerUid } ?: ownerUid

            val updated = DailyPunchLogRecord(
                id = docId,
                userId = userId.ifBlank { existing?.userId.orEmpty() },
                ownerUid = resolvedOwnerUid,
                officerName = cleanOfficer,
                designation = designation.ifBlank { existing?.designation.orEmpty() },
                workDateKey = workDateKey,
                dateLabel = dateLabel,
                routePlaces = routePlaces.trim().ifBlank { existing?.routePlaces.orEmpty() },
                openingKm = resolvedOpeningKm,
                openingPhotoPath = existing?.openingPhotoPath.orEmpty(),
                openingLat = existing?.openingLat ?: 0.0,
                openingLng = existing?.openingLng ?: 0.0,
                openingTimeMillis = existing?.openingTimeMillis?.takeIf { it > 0L } ?: now,
                closingKm = closingKm,
                closingPhotoPath = closingPhotoPath.ifBlank { existing?.closingPhotoPath.orEmpty() },
                closingLat = if (lat != 0.0) lat else (existing?.closingLat ?: 0.0),
                closingLng = if (lng != 0.0) lng else (existing?.closingLng ?: 0.0),
                closingTimeMillis = now,
                totalKm = totalKm,
                travelExpenseAmount = safeTravelExp,
                otherExpenseAmount = safeOtherExp,
                expenseType = resolvedExpType,
                billPhotoPath = resolvedBill,
                status = PunchApprovalStatus.PENDING,
                isLocked = true,
                missedUnlockRequested = false,
                reviewedByName = "",
                reviewedByRole = "",
                reviewedAtMillis = 0L,
                reviewRemark = "",
                updatedByName = cleanOfficer,
                syncStatus = SyncStatusCatalog.PENDING_SYNC,
                syncError = "",
                isDeleted = false,
                syncedAtMillis = existing?.syncedAtMillis ?: 0L,
                createdAtMillis = createdAt,
                updatedAtMillis = now
            )
            punchDao.upsert(updated.toEntity(docId, createdAt, now))

            approvalHistoryDao?.insertImmutable(
                ApprovalHistoryEntity(
                    id = UUID.randomUUID().toString(),
                    targetRecordId = docId,
                    entityType = "DAILY_PUNCH",
                    officerName = cleanOfficer,
                    workDateKey = workDateKey,
                    action = "SUBMITTED",
                    actorUserId = userId,
                    actorName = cleanOfficer,
                    actorRole = designation.ifBlank { "Officer" },
                    remarks = "Closing KM: $closingKm • Total KM: $totalKm • $resolvedExpType: ₹${(safeTravelExp + safeOtherExp).toInt()}",
                    createdAtMillis = now,
                    syncStatus = SyncStatusCatalog.PENDING_SYNC
                )
            )

            // Policy-driven single-entry Expense creation/upsert
            val expDao = expenseEntryDao
            if (expDao != null && (safeTravelExp + safeOtherExp) > 0.0) {
                val evaluation = ExpensePolicyEvaluator.evaluate(
                    category = resolvedExpType,
                    totalKm = totalKm,
                    travelAmount = safeTravelExp,
                    otherAmount = safeOtherExp,
                    hasBillAttachment = resolvedBill.isNotBlank()
                )
                val expId = "exp_$docId".take(120)
                val prevExp = expDao.getById(expId)
                val expEntity = ExpenseEntryEntity(
                    id = expId,
                    dailyPunchLogId = docId,
                    companyId = companyId.ifBlank { prevExp?.companyId.orEmpty() },
                    userId = updated.userId,
                    ownerUid = resolvedOwnerUid,
                    officerName = cleanOfficer,
                    designation = updated.designation,
                    workDateKey = workDateKey,
                    dateLabel = dateLabel,
                    expenseCategory = resolvedExpType,
                    totalKm = totalKm,
                    travelAmount = safeTravelExp,
                    otherAmount = safeOtherExp,
                    totalAmount = evaluation.totalAmount,
                    billPhotoPath = resolvedBill,
                    status = evaluation.status,
                    policyNote = evaluation.reason,
                    reviewedByName = if (evaluation.status == ExpenseApprovalStatus.AUTO_APPROVED) "Policy Engine" else "",
                    reviewedByRole = if (evaluation.status == ExpenseApprovalStatus.AUTO_APPROVED) "Auto-Policy" else "",
                    reviewedAtMillis = if (evaluation.status == ExpenseApprovalStatus.AUTO_APPROVED) now else 0L,
                    reviewRemark = if (evaluation.status == ExpenseApprovalStatus.AUTO_APPROVED) evaluation.reason else "",
                    updatedByName = cleanOfficer,
                    syncStatus = SyncStatusCatalog.PENDING_SYNC,
                    syncError = "",
                    isDeleted = false,
                    syncedAtMillis = prevExp?.syncedAtMillis ?: 0L,
                    createdAtMillis = prevExp?.createdAtMillis ?: now,
                    updatedAtMillis = now
                )
                expDao.upsert(expEntity)
                approvalHistoryDao?.insertImmutable(
                    ApprovalHistoryEntity(
                        id = UUID.randomUUID().toString(),
                        targetRecordId = expId,
                        entityType = "EXPENSE",
                        officerName = cleanOfficer,
                        workDateKey = workDateKey,
                        action = evaluation.status,
                        actorUserId = userId,
                        actorName = cleanOfficer,
                        actorRole = updated.designation.ifBlank { "Officer" },
                        remarks = "$resolvedExpType ₹${evaluation.totalAmount.toInt()} • ${evaluation.reason}",
                        createdAtMillis = now,
                        syncStatus = SyncStatusCatalog.PENDING_SYNC
                    )
                )
            }

            syncPunchIntoTravelingSheet(updated, now)
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun requestMissedPunchUnlock(
        logId: String,
        userId: String,
        officerName: String,
        designation: String,
        reason: String
    ): Result<DailyPunchLogRecord> {
        val punchDao = dailyPunchLogDao
            ?: return Result.failure(IllegalStateException("Daily punch storage not configured"))
        return try {
            require(logId.isNotBlank()) { "Daily work log ID missing" }
            val existing = punchDao.getById(logId)
                ?: return Result.failure(IllegalArgumentException("Open punch-in log not found for unlock request"))
            val now = System.currentTimeMillis()
            val cleanReason = reason.trim().ifBlank { "Missed 12:00 PM punch-out deadline" }
            val updated = existing.copy(
                status = DailyWorkPolicy.STATUS_MISSED,
                isLocked = true,
                missedUnlockRequested = true,
                reviewRemark = cleanReason,
                updatedByName = officerName.ifBlank { existing.officerName },
                syncStatus = SyncStatusCatalog.PENDING_SYNC,
                syncError = "",
                updatedAtMillis = now
            )
            punchDao.upsert(updated)
            approvalHistoryDao?.insertImmutable(
                ApprovalHistoryEntity(
                    id = UUID.randomUUID().toString(),
                    targetRecordId = existing.id,
                    entityType = "DAILY_PUNCH",
                    officerName = existing.officerName,
                    workDateKey = existing.workDateKey,
                    action = "UNLOCK_REQUESTED",
                    actorUserId = userId.ifBlank { existing.userId },
                    actorName = officerName.ifBlank { existing.officerName },
                    actorRole = designation.ifBlank { existing.designation.ifBlank { "Officer" } },
                    remarks = cleanReason,
                    createdAtMillis = now,
                    syncStatus = SyncStatusCatalog.PENDING_SYNC
                )
            )
            Result.success(updated.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun reviewDailyPunchLog(
        logId: String,
        action: String,
        actorUserId: String,
        actorName: String,
        actorRole: String,
        remark: String = "",
        actorProfile: UserProfile? = null
    ): Result<DailyPunchLogRecord> {
        val punchDao = dailyPunchLogDao
            ?: return Result.failure(IllegalStateException("Daily punch storage not configured"))
        return try {
            if (actorProfile != null && !RoleAccessGuard.canReviewPunchAndExpense(actorProfile)) {
                return Result.failure(SecurityException("Only Admin or ASM can review or unlock daily work logs."))
            }
            require(logId.isNotBlank())
            val existing = punchDao.getById(logId)
                ?: return Result.failure(IllegalArgumentException("Daily log record not found"))
            val now = System.currentTimeMillis()
            val normalizedAction = action.trim().uppercase(Locale.US)
            val (nextStatus, nextLocked) = when (normalizedAction) {
                PunchApprovalStatus.APPROVED -> PunchApprovalStatus.APPROVED to true
                PunchApprovalStatus.REJECTED -> PunchApprovalStatus.REJECTED to false
                "UNLOCK", "UNLOCKED" -> PunchApprovalStatus.OPEN to false
                else -> return Result.failure(IllegalArgumentException("Unsupported approval action: $action"))
            }
            val auditAction = when (normalizedAction) {
                "UNLOCK", "UNLOCKED" -> "UNLOCKED"
                else -> normalizedAction
            }

            val updatedEntity = existing.copy(
                status = nextStatus,
                isLocked = nextLocked,
                missedUnlockRequested = false,
                reviewedByName = actorName.ifBlank { "Reviewer" },
                reviewedByRole = actorRole.ifBlank { "Admin/ASM" },
                reviewedAtMillis = now,
                reviewRemark = remark.trim(),
                updatedByName = actorName.ifBlank { existing.updatedByName },
                syncStatus = SyncStatusCatalog.PENDING_SYNC,
                syncError = "",
                updatedAtMillis = now
            )
            punchDao.upsert(updatedEntity)

            approvalHistoryDao?.insertImmutable(
                ApprovalHistoryEntity(
                    id = UUID.randomUUID().toString(),
                    targetRecordId = existing.id,
                    entityType = "DAILY_PUNCH",
                    officerName = existing.officerName,
                    workDateKey = existing.workDateKey,
                    action = auditAction,
                    actorUserId = actorUserId,
                    actorName = actorName.ifBlank { "Reviewer" },
                    actorRole = actorRole.ifBlank { "Admin/ASM" },
                    remarks = remark.trim(),
                    createdAtMillis = now,
                    syncStatus = SyncStatusCatalog.PENDING_SYNC
                )
            )

            Result.success(updatedEntity.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun reviewExpenseEntry(
        expenseId: String,
        action: String,
        actorProfile: UserProfile,
        remark: String = ""
    ): Result<ExpenseEntryRecord> {
        val dao = expenseEntryDao
            ?: return Result.failure(IllegalStateException("Expense storage not configured"))
        return try {
            if (!RoleAccessGuard.canReviewPunchAndExpense(actorProfile)) {
                return Result.failure(SecurityException("Only ASM or Owner can approve or reject expenses."))
            }
            require(expenseId.isNotBlank())
            val existing = dao.getById(expenseId)
                ?: return Result.failure(IllegalArgumentException("Expense entry not found"))
            val normalizedAction = action.trim().uppercase(Locale.US)
            if (normalizedAction != ExpenseApprovalStatus.APPROVED && normalizedAction != ExpenseApprovalStatus.REJECTED) {
                return Result.failure(IllegalArgumentException("Invalid expense action: $action"))
            }
            val now = System.currentTimeMillis()
            val updated = existing.copy(
                status = normalizedAction,
                reviewedByName = actorProfile.fullName.ifBlank { "Reviewer" },
                reviewedByRole = actorProfile.role.ifBlank { if (actorProfile.isAdmin) "Owner" else "ASM" },
                reviewedAtMillis = now,
                reviewRemark = remark.trim(),
                updatedByName = actorProfile.fullName.ifBlank { existing.updatedByName },
                syncStatus = SyncStatusCatalog.PENDING_SYNC,
                syncError = "",
                updatedAtMillis = now
            )
            dao.upsert(updated)
            approvalHistoryDao?.insertImmutable(
                ApprovalHistoryEntity(
                    id = UUID.randomUUID().toString(),
                    targetRecordId = existing.id,
                    entityType = "EXPENSE",
                    officerName = existing.officerName,
                    workDateKey = existing.workDateKey,
                    action = normalizedAction,
                    actorUserId = actorProfile.loggedInUserId,
                    actorName = actorProfile.fullName.ifBlank { "Reviewer" },
                    actorRole = actorProfile.role.ifBlank { "Admin/ASM" },
                    remarks = remark.trim().ifBlank { "${existing.expenseCategory} ₹${existing.totalAmount.toInt()}" },
                    createdAtMillis = now,
                    syncStatus = SyncStatusCatalog.PENDING_SYNC
                )
            )
            Result.success(updated.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateExpensePaymentStatus(
        expenseIds: List<String>,
        markPaid: Boolean,
        actorProfile: UserProfile
    ): Result<Int> {
        val dao = expenseEntryDao
            ?: return Result.failure(IllegalStateException("Expense storage not configured"))
        return try {
            if (!RoleAccessGuard.canReviewPunchAndExpense(actorProfile)) {
                return Result.failure(SecurityException("Only Admin or ASM can update expense payment status."))
            }
            val cleanIds = expenseIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            if (cleanIds.isEmpty()) return Result.success(0)
            val now = System.currentTimeMillis()
            val actorName = actorProfile.fullName.ifBlank { "Admin" }
            val actorRole = actorProfile.role.ifBlank { if (actorProfile.isAdmin) "Owner" else "ASM" }
            val targetStatus = if (markPaid) ExpensePaymentStatus.PAID else ExpensePaymentStatus.UNPAID
            var updatedCount = 0
            for (expId in cleanIds) {
                val existing = dao.getById(expId) ?: continue
                if (existing.isDeleted) continue
                val updated = existing.copy(
                    paymentStatus = targetStatus,
                    paidAtMillis = if (markPaid) now else 0L,
                    paidByName = if (markPaid) actorName else "",
                    updatedByName = actorName,
                    syncStatus = SyncStatusCatalog.PENDING_SYNC,
                    syncError = "",
                    updatedAtMillis = now
                )
                dao.upsert(updated)
                approvalHistoryDao?.insertImmutable(
                    ApprovalHistoryEntity(
                        id = UUID.randomUUID().toString(),
                        targetRecordId = existing.id,
                        entityType = "EXPENSE_PAYMENT",
                        officerName = existing.officerName,
                        workDateKey = existing.workDateKey,
                        action = targetStatus,
                        actorUserId = actorProfile.loggedInUserId,
                        actorName = actorName,
                        actorRole = actorRole,
                        remarks = "${existing.expenseCategory} ₹${existing.totalAmount.toInt()} marked $targetStatus",
                        createdAtMillis = now,
                        syncStatus = SyncStatusCatalog.PENDING_SYNC
                    )
                )
                updatedCount++
            }
            Result.success(updatedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- End-to-End Order Management (Submit -> Approve -> Pack -> Dispatch -> Deliver) ---

    suspend fun createAndSubmitOrder(
        actorProfile: UserProfile,
        companyId: String = "",
        ownerUid: String = "",
        dealerId: String = "",
        dealerName: String,
        dealerMobile: String = "",
        dealerVillage: String = "",
        items: List<OrderLineItem>,
        orderNotes: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ): Result<OrderRecord> {
        val dao = orderDao
            ?: return Result.failure(IllegalStateException("Order storage not configured"))
        return try {
            val cleanDealer = dealerName.trim()
            require(cleanDealer.isNotEmpty()) { "Dealer / Party name is required" }
            val validItems = items.filter { it.productName.trim().isNotEmpty() && it.qty > 0.0 }
            require(validItems.isNotEmpty()) { "Add at least one product item with quantity > 0" }

            val allExisting = dao.getAllSnapshotIncludingDeleted()
            val maxSerial = allExisting.mapNotNull { ord ->
                Regex("(\\d+)$").find(ord.orderNo.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()
            }.maxOrNull() ?: 99
            val nextNo = "ORD-${maxOf(100, maxSerial + 1)}"

            val subtotal = validItems.sumOf { it.lineSubtotal }
            val gst = validItems.sumOf { it.lineGst }
            val total = subtotal + gst
            val officerName = actorProfile.fullName.trim().ifBlank { "Officer" }
            val officerRole = actorProfile.role.trim().ifBlank { if (actorProfile.isAdmin) "Owner" else "Officer" }
            val resolvedId = UUID.randomUUID().toString()
            val dateKey = DailyWorkPolicy.computeDateKey(nowMillis)

            val record = OrderRecord(
                id = resolvedId,
                orderNo = nextNo,
                companyId = companyId.ifBlank { actorProfile.companyId },
                userId = actorProfile.loggedInUserId,
                ownerUid = ownerUid,
                officerName = officerName,
                officerDesignation = officerRole,
                dealerId = dealerId,
                dealerName = cleanDealer,
                dealerMobile = dealerMobile.filter { it.isDigit() }.take(10),
                dealerVillage = dealerVillage.trim(),
                items = validItems,
                subtotalAmount = subtotal,
                gstAmount = gst,
                totalAmount = total,
                orderNotes = orderNotes.trim(),
                status = OrderStatus.SUBMITTED,
                updatedByName = officerName,
                syncStatus = SyncStatusCatalog.PENDING_SYNC,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis
            )
            dao.upsert(record.toEntity(resolvedId, nowMillis, nowMillis))
            approvalHistoryDao?.insertImmutable(
                ApprovalHistoryEntity(
                    id = UUID.randomUUID().toString(),
                    targetRecordId = resolvedId,
                    entityType = "ORDER",
                    officerName = officerName,
                    workDateKey = dateKey,
                    action = "ORDER_SUBMITTED",
                    actorUserId = actorProfile.loggedInUserId,
                    actorName = officerName,
                    actorRole = officerRole,
                    remarks = "$nextNo • $cleanDealer • ₹${total.toLong()}",
                    createdAtMillis = nowMillis,
                    syncStatus = SyncStatusCatalog.PENDING_SYNC
                )
            )
            Result.success(record)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateOrder(
        orderId: String,
        actorProfile: UserProfile,
        dealerId: String = "",
        dealerName: String,
        dealerMobile: String = "",
        dealerVillage: String = "",
        items: List<OrderLineItem>,
        orderNotes: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ): Result<OrderRecord> {
        val dao = orderDao
            ?: return Result.failure(IllegalStateException("Order storage not configured"))
        return try {
            require(orderId.isNotBlank())
            val existingEntity = dao.getById(orderId)
                ?: return Result.failure(IllegalArgumentException("Order not found"))
            val existing = existingEntity.toDomain()

            if (!RoleAccessGuard.canEditOrder(actorProfile, existing)) {
                val msg = when (existing.status) {
                    OrderStatus.APPROVED -> "Approved orders can only be edited by ASM or Admin."
                    OrderStatus.SUBMITTED -> "Only creator, ASM, or Admin can edit this order."
                    else -> "Only Admin can edit ${existing.status.lowercase(Locale.US)} orders."
                }
                return Result.failure(SecurityException(msg))
            }

            val cleanDealer = dealerName.trim()
            require(cleanDealer.isNotEmpty()) { "Dealer / Party name is required" }
            val validItems = items.filter { it.productName.trim().isNotEmpty() && it.qty > 0.0 }
            require(validItems.isNotEmpty()) { "Add at least one product item with quantity > 0" }

            val subtotal = validItems.sumOf { it.lineSubtotal }
            val gst = validItems.sumOf { it.lineGst }
            val total = subtotal + gst
            val actorName = actorProfile.fullName.trim().ifBlank { "User" }
            val actorRole = actorProfile.role.trim().ifBlank { if (actorProfile.isAdmin) "Owner" else "Officer" }
            val dateKey = DailyWorkPolicy.computeDateKey(nowMillis)

            val updated = existing.copy(
                dealerId = dealerId,
                dealerName = cleanDealer,
                dealerMobile = dealerMobile.filter { it.isDigit() }.take(10),
                dealerVillage = dealerVillage.trim(),
                items = validItems,
                subtotalAmount = subtotal,
                gstAmount = gst,
                totalAmount = total,
                orderNotes = orderNotes.trim(),
                updatedByName = actorName,
                syncStatus = SyncStatusCatalog.PENDING_SYNC,
                syncError = "",
                updatedAtMillis = nowMillis
            )
            dao.upsert(updated.toEntity(orderId, existing.createdAtMillis, nowMillis))
            approvalHistoryDao?.insertImmutable(
                ApprovalHistoryEntity(
                    id = UUID.randomUUID().toString(),
                    targetRecordId = orderId,
                    entityType = "ORDER",
                    officerName = existing.officerName,
                    workDateKey = dateKey,
                    action = "ORDER_EDITED",
                    actorUserId = actorProfile.loggedInUserId,
                    actorName = actorName,
                    actorRole = actorRole,
                    remarks = "${existing.orderNo} • Edited ($cleanDealer • ₹${total.toLong()})",
                    createdAtMillis = nowMillis,
                    syncStatus = SyncStatusCatalog.PENDING_SYNC
                )
            )
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun advanceOrderStage(
        orderId: String,
        nextStatus: String,
        actorProfile: UserProfile,
        packingBoxes: Int = 0,
        packingWeightKg: Double = 0.0,
        packingNotes: String = "",
        lrDocketNo: String = "",
        transporterName: String = "",
        vehicleNo: String = "",
        dispatchNotes: String = "",
        deliveredToName: String = "",
        deliveryNotes: String = "",
        remark: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ): Result<OrderRecord> {
        val dao = orderDao
            ?: return Result.failure(IllegalStateException("Order storage not configured"))
        return try {
            require(orderId.isNotBlank())
            val existingEntity = dao.getById(orderId)
                ?: return Result.failure(IllegalArgumentException("Order not found"))
            val existing = existingEntity.toDomain()
            val targetStatus = nextStatus.trim().uppercase(Locale.US)

            RoleAccessGuard.validateOrderStageTransition(
                actor = actorProfile,
                existingOrder = existing,
                nextStatus = targetStatus
            ).getOrElse { return Result.failure(it) }

            val actorName = actorProfile.fullName.trim().ifBlank { "User" }
            val actorRole = actorProfile.role.trim().ifBlank { if (actorProfile.isAdmin) "Owner" else "Staff" }
            val dateKey = DailyWorkPolicy.computeDateKey(nowMillis)

            val updatedRecord = when (targetStatus) {
                OrderStatus.APPROVED -> existing.copy(
                    status = OrderStatus.APPROVED,
                    approvedByName = actorName,
                    approvedAtMillis = nowMillis,
                    approvalRemark = remark.trim(),
                    updatedByName = actorName,
                    syncStatus = SyncStatusCatalog.PENDING_SYNC,
                    syncError = "",
                    updatedAtMillis = nowMillis
                )
                OrderStatus.REJECTED -> {
                    require(remark.trim().isNotEmpty()) { "Please enter rejection reason" }
                    existing.copy(
                        status = OrderStatus.REJECTED,
                        approvedByName = actorName,
                        approvedAtMillis = nowMillis,
                        approvalRemark = remark.trim(),
                        updatedByName = actorName,
                        syncStatus = SyncStatusCatalog.PENDING_SYNC,
                        syncError = "",
                        updatedAtMillis = nowMillis
                    )
                }
                OrderStatus.PACKING -> existing.copy(
                    status = OrderStatus.PACKING,
                    packingBoxes = packingBoxes.coerceAtLeast(1),
                    packingWeightKg = packingWeightKg.coerceAtLeast(0.0),
                    packingNotes = packingNotes.trim(),
                    packedByName = actorName,
                    packedAtMillis = nowMillis,
                    updatedByName = actorName,
                    syncStatus = SyncStatusCatalog.PENDING_SYNC,
                    syncError = "",
                    updatedAtMillis = nowMillis
                )
                OrderStatus.DISPATCHED -> {
                    val cleanLr = lrDocketNo.trim()
                    val cleanVehicle = vehicleNo.trim()
                    require(cleanLr.isNotEmpty() || cleanVehicle.isNotEmpty()) {
                        "Enter LR / Docket No or Vehicle No before dispatching"
                    }
                    existing.copy(
                        status = OrderStatus.DISPATCHED,
                        lrDocketNo = cleanLr,
                        transporterName = transporterName.trim(),
                        vehicleNo = cleanVehicle,
                        dispatchNotes = dispatchNotes.trim(),
                        dispatchedByName = actorName,
                        dispatchedAtMillis = nowMillis,
                        updatedByName = actorName,
                        syncStatus = SyncStatusCatalog.PENDING_SYNC,
                        syncError = "",
                        updatedAtMillis = nowMillis
                    )
                }
                OrderStatus.DELIVERED -> existing.copy(
                    status = OrderStatus.DELIVERED,
                    deliveredToName = deliveredToName.trim().ifBlank { existing.dealerName },
                    deliveryNotes = deliveryNotes.trim(),
                    deliveredByName = actorName,
                    deliveredAtMillis = nowMillis,
                    updatedByName = actorName,
                    syncStatus = SyncStatusCatalog.PENDING_SYNC,
                    syncError = "",
                    updatedAtMillis = nowMillis
                )
                else -> return Result.failure(IllegalArgumentException("Unsupported order stage: $nextStatus"))
            }

            dao.upsert(updatedRecord.toEntity(orderId, existing.createdAtMillis, nowMillis))
            val auditRemark = when (targetStatus) {
                OrderStatus.APPROVED, OrderStatus.REJECTED -> remark.trim()
                OrderStatus.PACKING -> "Boxes: ${updatedRecord.packingBoxes} ${packingNotes.trim()}".trim()
                OrderStatus.DISPATCHED -> "LR: ${updatedRecord.lrDocketNo} Veh: ${updatedRecord.vehicleNo} ${updatedRecord.transporterName}".trim()
                OrderStatus.DELIVERED -> "Delivered to: ${updatedRecord.deliveredToName} ${deliveryNotes.trim()}".trim()
                else -> remark.trim()
            }
            approvalHistoryDao?.insertImmutable(
                ApprovalHistoryEntity(
                    id = UUID.randomUUID().toString(),
                    targetRecordId = orderId,
                    entityType = "ORDER",
                    officerName = existing.officerName,
                    workDateKey = dateKey,
                    action = "ORDER_$targetStatus",
                    actorUserId = actorProfile.loggedInUserId,
                    actorName = actorName,
                    actorRole = actorRole,
                    remarks = "${existing.orderNo} • $auditRemark".trim(),
                    createdAtMillis = nowMillis,
                    syncStatus = SyncStatusCatalog.PENDING_SYNC
                )
            )
            Result.success(updatedRecord)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteOrder(orderId: String, actorProfile: UserProfile): Result<Unit> {
        val dao = orderDao
            ?: return Result.failure(IllegalStateException("Order storage not configured"))
        return try {
            require(orderId.isNotBlank())
            val existing = dao.getById(orderId) ?: return Result.success(Unit)
            val isCreator = RoleAccessGuard.isOrderCreator(actorProfile, existing.toDomain())
            if (!actorProfile.isAdmin && !(isCreator && (existing.status == OrderStatus.SUBMITTED || existing.status == OrderStatus.REJECTED))) {
                return Result.failure(SecurityException("Only Owner or Creator (before approval) can delete orders."))
            }
            if (existing.ownerUid.isNotBlank() || existing.syncedAtMillis > 0L) {
                dao.softDeleteById(orderId, System.currentTimeMillis(), actorProfile.fullName.ifBlank { "User" })
            } else {
                dao.deleteById(orderId)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun syncPunchIntoTravelingSheet(log: DailyPunchLogRecord, now: Long) {
        val cal = Calendar.getInstance().apply {
            val parts = log.workDateKey.split("-")
            if (parts.size == 3) {
                set(Calendar.YEAR, parts[0].toIntOrNull() ?: get(Calendar.YEAR))
                set(Calendar.MONTH, ((parts[1].toIntOrNull() ?: 1) - 1).coerceIn(0, 11))
                set(Calendar.DAY_OF_MONTH, (parts[2].toIntOrNull() ?: 1).coerceIn(1, 31))
            }
        }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)

        val normLogName = normalizePersonName(log.officerName)
        val allSheets = travelingSheetDao.getAllSnapshot()
        val matchedSheetEntity = allSheets.firstOrNull {
            ((log.userId.isNotBlank() && it.userId == log.userId) ||
                (normLogName.isNotBlank() && normalizePersonName(it.officerName) == normLogName)) &&
                it.yearNumber == year &&
                it.monthNumber == month
        }

        val currentRecord = matchedSheetEntity?.toDomain() ?: TravelingSheetRecord(
            id = if (log.userId.isNotBlank()) defaultTravelingSheetId(log.userId, year, month) else UUID.randomUUID().toString(),
            userId = log.userId,
            officerName = log.officerName,
            designation = log.designation.ifBlank { "Officer" },
            monthNumber = month,
            yearNumber = year,
            monthYearLabel = TravelingSheetRecord.monthTitle(year, month),
            days = TravelingSheetRecord.generateDaysForMonth(year, month),
            ownerUid = log.ownerUid
        )

        val isFuelCategory = log.expenseType.isBlank() ||
            log.expenseType.equals(ExpenseCategory.FUEL, ignoreCase = true)
        val fuelAmountFromPunch = if (isFuelCategory) {
            log.travelExpenseAmount
        } else if (log.travelExpenseAmount > 0.0 && log.otherExpenseAmount > 0.0) {
            log.travelExpenseAmount
        } else {
            0.0
        }
        val otherAmountFromPunch = if (isFuelCategory) {
            log.otherExpenseAmount
        } else {
            if (log.otherExpenseAmount > 0.0) log.otherExpenseAmount else log.travelExpenseAmount
        }
        val otherCategoryLabel = if (isFuelCategory) {
            ExpenseCategory.OTHER
        } else {
            log.expenseType.trim().ifBlank { ExpenseCategory.OTHER }
        }

        val updatedDays = currentRecord.days.map { day ->
            if (day.dayOfMonth == dayOfMonth) {
                val mergedOther = mergeOtherExpenseWithNote(
                    existingAmount = day.otherExpense,
                    existingNote = day.otherExpenseNote,
                    categoryLabel = otherCategoryLabel,
                    addedAmount = otherAmountFromPunch
                )
                day.copy(
                    route = com.example.util.RouteTextFormatter.finalizeRoute(log.routePlaces).ifBlank { day.route },
                    openingKm = if (log.openingKm > 0) log.openingKm else day.openingKm,
                    closingKm = if (log.closingKm > 0) log.closingKm else day.closingKm,
                    amount = if (fuelAmountFromPunch > 0.0) fuelAmountFromPunch else day.amount,
                    otherExpense = mergedOther.first,
                    otherExpenseNote = mergedOther.second
                )
            } else {
                day
            }
        }

        val updatedRecord = currentRecord.copy(
            userId = currentRecord.userId.ifBlank { log.userId },
            officerName = currentRecord.officerName.ifBlank { log.officerName },
            designation = currentRecord.designation.ifBlank { log.designation.ifBlank { "Officer" } },
            days = updatedDays,
            syncStatus = SyncStatusCatalog.PENDING_SYNC,
            syncError = "",
            updatedByName = log.officerName,
            isDeleted = false
        )
        val resolvedId = updatedRecord.id.ifBlank { UUID.randomUUID().toString() }
        val createdAt = matchedSheetEntity?.createdAtMillis ?: now
        travelingSheetDao.upsert(updatedRecord.toEntity(resolvedId, createdAt, now))
    }

    private fun mergeOtherExpenseWithNote(
        existingAmount: Double,
        existingNote: String,
        categoryLabel: String,
        addedAmount: Double
    ): Pair<Double, String> {
        if (addedAmount <= 0.0) return existingAmount to existingNote
        val cleanCat = categoryLabel.trim().ifBlank { ExpenseCategory.OTHER }
        val amountText = if (addedAmount % 1.0 == 0.0) {
            addedAmount.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", addedAmount)
        }
        val newEntryLine = "$cleanCat: ₹$amountText"
        val existingLines = existingNote
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toMutableList()
        val matchIdx = existingLines.indexOfFirst { line ->
            line.startsWith("$cleanCat:", ignoreCase = true)
        }
        val updatedTotal = if (matchIdx >= 0) {
            val prevCatAmount = existingLines[matchIdx]
                .substringAfter('₹', "")
                .trim()
                .toDoubleOrNull() ?: 0.0
            existingLines[matchIdx] = newEntryLine
            (existingAmount - prevCatAmount).coerceAtLeast(0.0) + addedAmount
        } else {
            existingLines.add(newEntryLine)
            if (existingAmount > 0.0 && existingNote.isBlank() && cleanCat.equals(ExpenseCategory.OTHER, ignoreCase = true)) {
                addedAmount
            } else {
                existingAmount + addedAmount
            }
        }
        return updatedTotal to existingLines.joinToString("\n")
    }

    // --- Independent Location Mapping (Strictly Isolated from dealer_forms) ---

    suspend fun saveIndependentLocationPin(
        pin: IndependentLocationPinRecord,
        actorName: String = "",
        ownerUid: String = ""
    ): Result<IndependentLocationPinRecord> {
        val dao = independentLocationPinDao
            ?: return Result.failure(IllegalStateException("Location mapping storage not configured"))
        return try {
            val cleanShop = pin.shopName.trim()
            require(cleanShop.isNotEmpty()) { "Shop / Dealer name is required" }
            require(pin.latitude != 0.0 || pin.longitude != 0.0) { "Capture GPS location first" }

            val now = System.currentTimeMillis()
            val resolvedId = pin.id.ifBlank { UUID.randomUUID().toString() }
            val existing = if (pin.id.isNotBlank()) dao.getById(resolvedId) else null
            val createdAt = existing?.createdAtMillis ?: pin.createdAtMillis.takeIf { it > 0L } ?: now
            val resolvedOwnerUid = existing?.ownerUid?.takeIf { it.isNotBlank() } ?: pin.ownerUid.ifBlank { ownerUid }

            val normalized = pin.copy(
                id = resolvedId,
                shopName = cleanShop,
                proprietorName = pin.proprietorName.trim(),
                licenseGstNo = pin.licenseGstNo.trim().uppercase(),
                mobileNumber = pin.mobileNumber.filter { it.isDigit() }.take(10),
                extraMobileNumbers = pin.extraMobileNumbers
                    .split(',')
                    .map { it.filter { c -> c.isDigit() }.take(10) }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .joinToString(","),
                responsibleName = pin.responsibleName.trim(),
                responsibleMobile = pin.responsibleMobile.filter { it.isDigit() }.take(10),
                employeeName = pin.employeeName.trim(),
                employeeMobile = pin.employeeMobile.filter { it.isDigit() }.take(10),
                isSubBranch = pin.isSubBranch,
                mainDealerName = if (pin.isSubBranch) pin.mainDealerName.trim() else "",
                country = pin.country.trim().ifBlank { "India" },
                state = pin.state.trim().ifBlank { "Maharashtra" },
                village = pin.village.trim(),
                taluka = pin.taluka.trim(),
                district = pin.district.trim(),
                pinCode = pin.pinCode.filter { it.isDigit() }.take(6),
                photoPath = pin.photoPath.trim(),
                notes = pin.notes.trim(),
                capturedByName = pin.capturedByName.ifBlank { actorName }.ifBlank { "Officer" },
                ownerUid = resolvedOwnerUid,
                syncStatus = SyncStatusCatalog.PENDING_SYNC,
                syncError = "",
                isDeleted = false,
                syncedAtMillis = existing?.syncedAtMillis ?: pin.syncedAtMillis,
                createdAtMillis = createdAt,
                updatedAtMillis = now
            )
            // Exclusively persists to independent_location_pins; never creates or edits dealer_forms
            dao.upsert(normalized.toEntity(resolvedId, createdAt, now))
            Result.success(normalized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteIndependentLocationPin(id: String): Result<Unit> {
        val dao = independentLocationPinDao
            ?: return Result.failure(IllegalStateException("Location mapping storage not configured"))
        return try {
            require(id.isNotBlank())
            val existing = dao.getById(id)
            if (existing != null && (existing.ownerUid.isNotBlank() || existing.syncedAtMillis > 0L)) {
                dao.softDeleteById(id, System.currentTimeMillis())
            } else {
                dao.deleteById(id)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Hidden Owner Live Location Snapshots ---

    suspend fun upsertUserLiveLocation(record: UserLiveLocationRecord): Result<Unit> {
        val dao = userLiveLocationDao
            ?: return Result.failure(IllegalStateException("Live location storage not configured"))
        return try {
            if (record.userId.isBlank()) return Result.success(Unit)
            dao.upsert(record.copy(syncStatus = SyncStatusCatalog.PENDING_SYNC).toEntity())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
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
            outstandingDao = outstandingDao,
            collectionReceiptDao = collectionReceiptDao,
            dailyPunchLogDao = dailyPunchLogDao,
            approvalHistoryDao = approvalHistoryDao,
            independentLocationPinDao = independentLocationPinDao,
            expenseEntryDao = expenseEntryDao,
            orderDao = orderDao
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
            outstandingDao = outstandingDao,
            collectionReceiptDao = collectionReceiptDao,
            dailyPunchLogDao = dailyPunchLogDao,
            approvalHistoryDao = approvalHistoryDao,
            independentLocationPinDao = independentLocationPinDao,
            expenseEntryDao = expenseEntryDao,
            orderDao = orderDao
        )
    }

    suspend fun purgeAllLocalData(context: Context, database: BlackwormDatabase) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            database.clearAllTables()
        }
        DataProtectionBackupManager.purgeAllLocalVaultAndPhotos(context)
    }
}
