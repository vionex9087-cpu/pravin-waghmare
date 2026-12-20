package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.util.PasswordSecurity
import com.example.util.PhotoStorageHelper
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

class CloudSyncEngine private constructor(
    private val appContext: Context?,
    private val database: BlackwormDatabase,
    private val injectedDb: FirebaseFirestore?,
    private val injectedAuth: FirebaseAuth?
) {
    constructor(
        database: BlackwormDatabase,
        db: FirebaseFirestore,
        auth: FirebaseAuth = Firebase.auth
    ) : this(
        appContext = null,
        database = database,
        injectedDb = db,
        injectedAuth = auth
    )

    constructor(context: Context, database: BlackwormDatabase) : this(
        appContext = context.applicationContext,
        database = database,
        injectedDb = null,
        injectedAuth = null
    )

    private val db: FirebaseFirestore by lazy {
        injectedDb ?: run {
            val ctx = requireNotNull(appContext) { "Context required for Firestore init" }
            FirestoreProvider.get(ctx)
        }
    }

    private val auth: FirebaseAuth by lazy {
        injectedAuth ?: run {
            appContext?.let { ctx ->
                if (FirebaseApp.getApps(ctx).isEmpty()) {
                    runCatching { FirebaseApp.initializeApp(ctx) }
                }
            }
            Firebase.auth
        }
    }

    private val syncMutex = Mutex()
    private val _realtimeTelemetry = MutableStateFlow(RealtimeSyncTelemetry())
    val realtimeTelemetry: StateFlow<RealtimeSyncTelemetry> = _realtimeTelemetry.asStateFlow()

    companion object {
        private const val TAG = "CloudSyncEngine"
        const val COL_USER_FORMS = "sync_user_forms"
        const val COL_DEALER_FORMS = "sync_dealer_forms"
        const val COL_TARGET_SHEETS = "sync_target_sheets"
        const val COL_TRAVELING_SHEETS = "sync_traveling_sheets"
        const val COL_PRICE_LIST = "price_list_items"
        const val COL_OUTSTANDING = "outstanding_items"
        const val COL_CONFLICTS = "sync_conflicts"
        const val COL_TEAM_NOTICES = "team_notices"
        const val COL_COLLECTIONS = "sync_collections"
        const val COL_DAILY_PUNCHES = "sync_daily_punches"
        const val COL_LOCATION_PINS = "sync_location_pins"
        const val COL_APPROVAL_HISTORY = "approval_history_logs"
        const val COL_USER_LIVE_LOCATIONS = "user_live_locations"
        const val COL_EXPENSES = "sync_expenses"
        const val COL_ORDERS = "sync_orders"
        private const val PREFS_PENDING_NOTICES = "blackworm_pending_notices"
        private const val KEY_PENDING_NOTICE_IDS = "pending_notice_ids"
        private const val KEY_PENDING_READ_NOTICE_IDS = "pending_read_notice_ids"
        private const val ADMIN_EMAIL = "vionex9087@gmail.com"
    }

    data class SyncRunResult(
        val pushedCount: Int,
        val pulledCount: Int,
        val conflictCount: Int,
        val failedCount: Int,
        val lastError: String = ""
    )

    @Volatile
    private var cachedOwnerVaultHash: String = ""

    private suspend fun resolveAdminVaultHash(
        isCloudAdmin: Boolean,
        providedHash: String,
        companyId: String
    ): String {
        if (!isCloudAdmin) return ""
        val direct = providedHash.trim()
        if (direct.isNotBlank()) {
            cachedOwnerVaultHash = direct
            return direct
        }
        if (cachedOwnerVaultHash.isNotBlank()) return cachedOwnerVaultHash
        if (companyId.isNotBlank()) {
            val companyHash = runCatching {
                db.collection(CloudConfigAndBackupService.COL_COMPANY_ACCOUNTS)
                    .document(companyId)
                    .get()
                    .await()
                    .getString("ownerPasswordHash")
                    .orEmpty()
            }.getOrDefault("")
            if (companyHash.isNotBlank()) {
                cachedOwnerVaultHash = companyHash
                return companyHash
            }
        }
        val remote = runCatching {
            db.collection(CloudConfigAndBackupService.COL_APP_CONFIG)
                .document(CloudConfigAndBackupService.DOC_OWNER_VAULT)
                .get()
                .await()
                .getString("ownerPasswordHash")
                .orEmpty()
        }.getOrDefault("")
        if (remote.isNotBlank()) {
            cachedOwnerVaultHash = remote
        }
        return remote
    }

    private suspend fun readCustomAuthClaims(): Map<String, Any> {
        val currentUser = runCatching { auth.currentUser }.getOrNull() ?: return emptyMap()
        return runCatching {
            currentUser.getIdToken(false).await().claims
        }.getOrDefault(emptyMap())
    }

    private suspend fun resolveEffectiveCompanyId(
        uid: String,
        verifiedEmail: String,
        providedCompanyId: String
    ): String {
        val clean = providedCompanyId.trim()
            .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
            .orEmpty()
        if (clean.isNotBlank()) return clean

        val claimCompanyId = readCustomAuthClaims()["companyId"]?.toString()?.trim()
            ?.takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
            .orEmpty()
        if (claimCompanyId.isNotBlank()) return claimCompanyId

        val ownedByUid = runCatching {
            db.collection(CloudConfigAndBackupService.COL_COMPANY_ACCOUNTS)
                .whereEqualTo("ownerUid", uid)
                .limit(1)
                .get()
                .await()
                .documents
                .firstOrNull()
                ?.id
                .orEmpty()
        }.getOrDefault("")
        if (ownedByUid.isNotBlank()) return ownedByUid

        if (verifiedEmail.isNotBlank()) {
            val ownedByEmail = runCatching {
                db.collection(CloudConfigAndBackupService.COL_COMPANY_ACCOUNTS)
                    .whereEqualTo("ownerEmail", verifiedEmail)
                    .limit(1)
                    .get()
                    .await()
                    .documents
                    .firstOrNull()
                    ?.id
                    .orEmpty()
            }.getOrDefault("")
            if (ownedByEmail.isNotBlank()) return ownedByEmail

            val memberCompany = runCatching {
                db.collection(CloudConfigAndBackupService.COL_COMPANY_ACCOUNTS)
                    .whereArrayContains("memberEmails", verifiedEmail)
                    .limit(1)
                    .get()
                    .await()
                    .documents
                    .firstOrNull()
                    ?.id
                    .orEmpty()
            }.getOrDefault("")
            if (memberCompany.isNotBlank()) return memberCompany
        }
        val linkedCompany = runCatching {
            db.collection(CloudConfigAndBackupService.COL_COMPANY_DEVICE_LINKS)
                .whereEqualTo("deviceUid", uid)
                .limit(5)
                .get()
                .await()
                .documents
                .sortedByDescending { it.getLong("clientUpdatedAtMillis") ?: 0L }
                .firstNotNullOfOrNull { it.getString("companyId")?.takeIf { cid -> cid.isNotBlank() } }
                .orEmpty()
        }.getOrDefault("")
        if (linkedCompany.isNotBlank()) return linkedCompany

        return ""
    }

    suspend fun syncAll(
        isAdmin: Boolean,
        actorName: String,
        isOnline: Boolean,
        adminVaultHash: String = "",
        companyId: String = "",
        linkedAppUserId: String = "",
        onCompanyIdSynced: (String) -> Unit = {}
    ): Result<SyncRunResult> = withContext(Dispatchers.IO) {
        val currentUser = auth.currentUser
            ?: return@withContext Result.failure(IllegalStateException("Google account not connected for cloud sync"))
        if (!isOnline) {
            return@withContext Result.failure(IllegalStateException("Device is offline; changes remain queued locally"))
        }

        syncMutex.withLock {
            try {
                val uid = currentUser.uid
                val verifiedEmail = if (currentUser.isEmailVerified) {
                    currentUser.email?.trim()?.lowercase(java.util.Locale.US).orEmpty()
                } else ""
                val effectiveCompanyId = resolveEffectiveCompanyId(uid, verifiedEmail, companyId)
                if (effectiveCompanyId.isNotBlank()) {
                    onCompanyIdSynced(effectiveCompanyId)
                }
                val isCloudAdmin = isAdmin && canActAsCloudAdmin(
                    uid = uid,
                    email = currentUser.email,
                    emailVerified = currentUser.isEmailVerified,
                    companyId = effectiveCompanyId
                )
                val resolvedAdminHash = resolveAdminVaultHash(isCloudAdmin, adminVaultHash, effectiveCompanyId)
                var pushed = 0
                var pulled = 0
                var conflicts = 0
                var failed = 0
                var lastErr = ""

                // Build employee email lookup maps so Admin's records created for an officer are accessible on that officer's device
                val knownUsers = database.userFormDao().getAllSnapshotIncludingDeleted()
                val emailByUserId = mutableMapOf<String, String>()
                val emailByOfficerName = mutableMapOf<String, String>()
                knownUsers.forEach { u ->
                    val em = u.emailId.trim().lowercase(java.util.Locale.US)
                    if (em.isNotBlank()) {
                        if (u.id.isNotBlank()) emailByUserId[u.id] = em
                        val nm = u.fullName.trim().lowercase(java.util.Locale.US)
                        if (nm.isNotBlank()) emailByOfficerName[nm] = em
                    }
                }
                fun resolveAssignedEmail(appUserId: String, officerName: String, fallbackEmail: String = ""): String {
                    val direct = fallbackEmail.trim().lowercase(java.util.Locale.US)
                    if (direct.isNotBlank()) return direct
                    if (appUserId.isNotBlank()) {
                        emailByUserId[appUserId]?.let { return it }
                    }
                    val cleanName = officerName.trim().lowercase(java.util.Locale.US)
                    if (cleanName.isNotBlank()) {
                        emailByOfficerName[cleanName]?.let { return it }
                    }
                    return ""
                }

                // 1. Push pending User Forms
                database.userFormDao().getAllSnapshotIncludingDeleted()
                    .filter { it.syncStatus != SyncStatusCatalog.SYNCED }
                    .forEach { local ->
                        val resolvedOwner = local.ownerUid.ifBlank { uid }
                        val assignedEmail = local.emailId.trim().lowercase(java.util.Locale.US)
                        val res = pushEnvelope(
                            collection = COL_USER_FORMS,
                            recordId = local.id,
                            ownerUid = resolvedOwner,
                            companyId = effectiveCompanyId,
                            appUserId = local.id,
                            assignedEmail = assignedEmail,
                            canWriteAssignedEmail = isCloudAdmin,
                            recordTitle = local.fullName.ifBlank { local.empCode }.ifBlank { "User" },
                            updatedByName = local.updatedByName.ifBlank { actorName }.ifBlank { "User" },
                            clientUpdatedAtMillis = local.updatedAtMillis,
                            syncedAtMillis = local.syncedAtMillis,
                            deleted = local.isDeleted,
                            payloadJson = userToJson(
                                e = local,
                                isCloudAdmin = isCloudAdmin,
                                adminVaultHash = resolvedAdminHash,
                                adminUid = uid,
                                companyId = effectiveCompanyId
                            ).toString(),
                            entityType = "USER_FORM",
                            localSummary = "Name: ${local.fullName}, Status: ${local.accountStatus}, Desig: ${local.designation}"
                        )
                        when (res) {
                            is EnvelopePushOutcome.Pushed -> {
                                val updated = local.copy(
                                    ownerUid = resolvedOwner,
                                    syncStatus = SyncStatusCatalog.SYNCED,
                                    syncError = "",
                                    syncedAtMillis = res.syncedAt
                                )
                                database.userFormDao().upsert(updated)
                                pushed++
                            }
                            is EnvelopePushOutcome.PulledWinner -> {
                                conflicts++
                                runCatching { JSONObject(res.remotePayloadJson) }.getOrNull()?.let { remoteObj ->
                                    jsonToUser(remoteObj)?.let { winner ->
                                        val remoteCompanyId = remoteObj.optString("companyId").trim()
                                        if (remoteCompanyId.isNotBlank()) {
                                            onCompanyIdSynced(remoteCompanyId)
                                        }
                                        val resolvedWinnerPw = restoreAdminPasswordFromJson(
                                            remoteObj = remoteObj,
                                            isCloudAdmin = isCloudAdmin,
                                            adminVaultHash = resolvedAdminHash,
                                            adminUid = uid,
                                            companyId = remoteCompanyId.ifBlank { effectiveCompanyId },
                                            remoteOwnerUid = res.remoteOwnerUid,
                                            fallbackLocalPassword = local.password
                                        )
                                        val syncedPhotoPath = resolveSyncedPhotoPath(
                                            remoteObj = remoteObj,
                                            prefix = "user_${local.id.take(12)}",
                                            existingPath = local.photoPath
                                        )
                                        database.userFormDao().upsert(
                                            winner.copy(
                                                password = resolvedWinnerPw,
                                                photoPath = syncedPhotoPath,
                                                ownerUid = res.remoteOwnerUid,
                                                syncStatus = SyncStatusCatalog.SYNCED,
                                                syncError = "",
                                                syncedAtMillis = res.remoteUpdatedAtMillis
                                            )
                                        )
                                    }
                                }
                            }
                            is EnvelopePushOutcome.Failed -> {
                                failed++
                                lastErr = res.message
                                database.userFormDao().updateSyncState(
                                    local.id,
                                    SyncStatusCatalog.SYNC_FAILED,
                                    res.message,
                                    local.syncedAtMillis
                                )
                            }
                        }
                    }

                // 2. Push pending Dealer Forms
                database.dealerFormDao().getAllSnapshotIncludingDeleted()
                    .filter { it.syncStatus != SyncStatusCatalog.SYNCED }
                    .forEach { local ->
                        val resolvedOwner = local.ownerUid.ifBlank { uid }
                        val assignedEmail = resolveAssignedEmail(local.userId, local.officerName)
                        val title = local.firmName.ifBlank { local.proprietorName }.ifBlank { "Dealer #${local.dealerCode}" }
                        val res = pushEnvelope(
                            collection = COL_DEALER_FORMS,
                            recordId = local.id,
                            ownerUid = resolvedOwner,
                            companyId = effectiveCompanyId,
                            appUserId = local.userId,
                            assignedEmail = assignedEmail,
                            canWriteAssignedEmail = isCloudAdmin,
                            recordTitle = title,
                            updatedByName = local.updatedByName.ifBlank { local.officerName }.ifBlank { actorName }.ifBlank { "Officer" },
                            clientUpdatedAtMillis = local.updatedAtMillis,
                            syncedAtMillis = local.syncedAtMillis,
                            deleted = local.isDeleted,
                            payloadJson = dealerToJson(local).toString(),
                            entityType = "DEALER_FORM",
                            localSummary = "#${local.dealerCode} $title (${local.village})"
                        )
                        when (res) {
                            is EnvelopePushOutcome.Pushed -> {
                                database.dealerFormDao().upsert(
                                    local.copy(
                                        ownerUid = resolvedOwner,
                                        syncStatus = SyncStatusCatalog.SYNCED,
                                        syncError = "",
                                        syncedAtMillis = res.syncedAt
                                    )
                                )
                                pushed++
                            }
                            is EnvelopePushOutcome.PulledWinner -> {
                                conflicts++
                                runCatching { JSONObject(res.remotePayloadJson) }.getOrNull()?.let { remoteObj ->
                                    jsonToDealer(remoteObj)?.let { winner ->
                                        val syncedPhotoPath = resolveSyncedPhotoPath(
                                            remoteObj = remoteObj,
                                            prefix = "dealer_${local.id.take(12)}",
                                            existingPath = local.photoPath
                                        )
                                        database.dealerFormDao().upsert(
                                            winner.copy(
                                                photoPath = syncedPhotoPath,
                                                ownerUid = res.remoteOwnerUid,
                                                syncStatus = SyncStatusCatalog.SYNCED,
                                                syncError = "",
                                                syncedAtMillis = res.remoteUpdatedAtMillis
                                            )
                                        )
                                    }
                                }
                            }
                            is EnvelopePushOutcome.Failed -> {
                                failed++
                                lastErr = res.message
                                database.dealerFormDao().updateSyncState(
                                    local.id,
                                    SyncStatusCatalog.SYNC_FAILED,
                                    res.message,
                                    local.syncedAtMillis
                                )
                            }
                        }
                    }

                // 3. Push pending Target Sheets
                database.targetSheetDao().getAllSnapshotIncludingDeleted()
                    .filter { it.syncStatus != SyncStatusCatalog.SYNCED }
                    .forEach { local ->
                        val resolvedOwner = local.ownerUid.ifBlank { uid }
                        val assignedEmail = resolveAssignedEmail(local.userId, local.officerName)
                        val title = "${local.officerName} (${local.yearLabel})".trim()
                        val res = pushEnvelope(
                            collection = COL_TARGET_SHEETS,
                            recordId = local.id,
                            ownerUid = resolvedOwner,
                            companyId = effectiveCompanyId,
                            appUserId = local.userId,
                            assignedEmail = assignedEmail,
                            canWriteAssignedEmail = isCloudAdmin,
                            recordTitle = title.ifBlank { "Target Sheet" },
                            updatedByName = local.updatedByName.ifBlank { local.officerName }.ifBlank { actorName }.ifBlank { "Officer" },
                            clientUpdatedAtMillis = local.updatedAtMillis,
                            syncedAtMillis = local.syncedAtMillis,
                            deleted = local.isDeleted,
                            payloadJson = targetToJson(local).toString(),
                            entityType = "TARGET_SHEET",
                            localSummary = "$title Target: ${local.targetLakh}L"
                        )
                        when (res) {
                            is EnvelopePushOutcome.Pushed -> {
                                database.targetSheetDao().upsert(
                                    local.copy(
                                        ownerUid = resolvedOwner,
                                        syncStatus = SyncStatusCatalog.SYNCED,
                                        syncError = "",
                                        syncedAtMillis = res.syncedAt
                                    )
                                )
                                pushed++
                            }
                            is EnvelopePushOutcome.PulledWinner -> {
                                conflicts++
                                runCatching { JSONObject(res.remotePayloadJson) }.getOrNull()?.let { remoteObj ->
                                    jsonToTarget(remoteObj)?.let { winner ->
                                        database.targetSheetDao().upsert(
                                            winner.copy(
                                                ownerUid = res.remoteOwnerUid,
                                                syncStatus = SyncStatusCatalog.SYNCED,
                                                syncError = "",
                                                syncedAtMillis = res.remoteUpdatedAtMillis
                                            )
                                        )
                                    }
                                }
                            }
                            is EnvelopePushOutcome.Failed -> {
                                failed++
                                lastErr = res.message
                                database.targetSheetDao().updateSyncState(
                                    local.id,
                                    SyncStatusCatalog.SYNC_FAILED,
                                    res.message,
                                    local.syncedAtMillis
                                )
                            }
                        }
                    }

                // 4. Push pending Traveling Sheets
                database.travelingSheetDao().getAllSnapshotIncludingDeleted()
                    .filter { it.syncStatus != SyncStatusCatalog.SYNCED }
                    .forEach { local ->
                        val resolvedOwner = local.ownerUid.ifBlank { uid }
                        val assignedEmail = resolveAssignedEmail(local.userId, local.officerName)
                        val title = "${local.officerName} (${local.monthYearLabel})".trim()
                        val res = pushEnvelope(
                            collection = COL_TRAVELING_SHEETS,
                            recordId = local.id,
                            ownerUid = resolvedOwner,
                            companyId = effectiveCompanyId,
                            appUserId = local.userId,
                            assignedEmail = assignedEmail,
                            canWriteAssignedEmail = isCloudAdmin,
                            recordTitle = title.ifBlank { "Traveling Sheet" },
                            updatedByName = local.updatedByName.ifBlank { local.officerName }.ifBlank { actorName }.ifBlank { "Officer" },
                            clientUpdatedAtMillis = local.updatedAtMillis,
                            syncedAtMillis = local.syncedAtMillis,
                            deleted = local.isDeleted,
                            payloadJson = travelToJson(local).toString(),
                            entityType = "TRAVELING_SHEET",
                            localSummary = title
                        )
                        when (res) {
                            is EnvelopePushOutcome.Pushed -> {
                                database.travelingSheetDao().upsert(
                                    local.copy(
                                        ownerUid = resolvedOwner,
                                        syncStatus = SyncStatusCatalog.SYNCED,
                                        syncError = "",
                                        syncedAtMillis = res.syncedAt
                                    )
                                )
                                pushed++
                            }
                            is EnvelopePushOutcome.PulledWinner -> {
                                conflicts++
                                runCatching { JSONObject(res.remotePayloadJson) }.getOrNull()?.let { remoteObj ->
                                    jsonToTravel(remoteObj)?.let { winner ->
                                        val syncedPhotoPath = resolveSyncedPhotoPath(
                                            remoteObj = remoteObj,
                                            prefix = "travel_${local.id.take(12)}",
                                            existingPath = local.photoPath
                                        )
                                        database.travelingSheetDao().upsert(
                                            winner.copy(
                                                photoPath = syncedPhotoPath,
                                                ownerUid = res.remoteOwnerUid,
                                                syncStatus = SyncStatusCatalog.SYNCED,
                                                syncError = "",
                                                syncedAtMillis = res.remoteUpdatedAtMillis
                                            )
                                        )
                                    }
                                }
                            }
                            is EnvelopePushOutcome.Failed -> {
                                failed++
                                lastErr = res.message
                                database.travelingSheetDao().updateSyncState(
                                    local.id,
                                    SyncStatusCatalog.SYNC_FAILED,
                                    res.message,
                                    local.syncedAtMillis
                                )
                            }
                        }
                    }

                // 5. Push pending Price List items
                database.priceListDao().getAllSnapshotIncludingDeleted()
                    .filter { it.syncStatus != SyncStatusCatalog.SYNCED }
                    .forEach { local ->
                        val resolvedOwner = local.ownerUid.ifBlank { uid }
                        val outcome = pushPriceListItem(local, resolvedOwner, effectiveCompanyId, actorName)
                        if (outcome.isSuccess) {
                            database.priceListDao().upsert(
                                local.copy(
                                    ownerUid = resolvedOwner,
                                    syncStatus = SyncStatusCatalog.SYNCED,
                                    syncError = "",
                                    syncedAtMillis = local.updatedAtMillis
                                )
                            )
                            pushed++
                        } else {
                            failed++
                            val msg = outcome.exceptionOrNull()?.localizedMessage ?: "Sync error"
                            lastErr = msg
                            database.priceListDao().updateSyncState(
                                local.id,
                                SyncStatusCatalog.SYNC_FAILED,
                                msg,
                                local.syncedAtMillis
                            )
                        }
                    }

                // 6. Push pending Outstanding items
                database.outstandingDao().getAllSnapshotIncludingDeleted()
                    .filter { it.syncStatus != SyncStatusCatalog.SYNCED }
                    .forEach { local ->
                        val resolvedOwner = local.ownerUid.ifBlank { uid }
                        val assignedEmail = resolveAssignedEmail(local.userId, local.updatedByName)
                        val outcome = pushOutstandingItem(
                            local = local,
                            ownerUid = resolvedOwner,
                            companyId = effectiveCompanyId,
                            assignedEmail = assignedEmail,
                            canWriteAssignedEmail = isCloudAdmin,
                            actorName = actorName
                        )
                        if (outcome.isSuccess) {
                            database.outstandingDao().upsert(
                                local.copy(
                                    ownerUid = resolvedOwner,
                                    syncStatus = SyncStatusCatalog.SYNCED,
                                    syncError = "",
                                    syncedAtMillis = local.updatedAtMillis
                                )
                            )
                            pushed++
                        } else {
                            failed++
                            val msg = outcome.exceptionOrNull()?.localizedMessage ?: "Sync error"
                            lastErr = msg
                            database.outstandingDao().updateSyncState(
                                local.id,
                                SyncStatusCatalog.SYNC_FAILED,
                                msg,
                                local.syncedAtMillis
                            )
                        }
                    }

                // 7. Push pending conflict resolutions
                database.syncConflictDao().getAllSnapshot()
                    .filter { it.syncStatus != SyncStatusCatalog.SYNCED }
                    .forEach { conflict ->
                        val res = pushConflictRecord(conflict, uid, effectiveCompanyId)
                        if (res.isSuccess) {
                            database.syncConflictDao().upsert(conflict.copy(syncStatus = SyncStatusCatalog.SYNCED))
                        }
                    }

                // 8. Push pending Team Notices queued while offline or waiting for Cloud link
                pushed += flushPendingTeamNotices(
                    uid = uid,
                    companyId = effectiveCompanyId,
                    isCloudAdmin = isCloudAdmin,
                    emailByUserId = emailByUserId,
                    emailByOfficerName = emailByOfficerName
                )

                // 8b. Push pending Collections, Daily Punches, Location Pins, Approval History, Live Locations (lightweight, local photos stay local)
                val isAsmReviewer = isLinkedUserAsm(knownUsers, linkedAppUserId)
                database.collectionReceiptDao().getAllSnapshotIncludingDeleted()
                    .filter { it.syncStatus != SyncStatusCatalog.SYNCED }
                    .forEach { local ->
                        val resolvedOwner = local.ownerUid.ifBlank { uid }
                        val res = pushEnvelope(
                            collection = COL_COLLECTIONS,
                            recordId = local.id,
                            ownerUid = resolvedOwner,
                            companyId = effectiveCompanyId,
                            appUserId = local.userId,
                            assignedEmail = resolveAssignedEmail(local.userId, local.collectedByName),
                            canWriteAssignedEmail = isCloudAdmin,
                            recordTitle = "${local.dealerName} (₹${local.collectedAmount.toLong()})".take(200),
                            updatedByName = local.collectedByName.ifBlank { actorName }.ifBlank { "Officer" },
                            clientUpdatedAtMillis = local.updatedAtMillis,
                            syncedAtMillis = local.syncedAtMillis,
                            deleted = local.isDeleted,
                            payloadJson = collectionToJson(local).toString(),
                            entityType = "COLLECTION",
                            localSummary = "${local.dealerName}: ₹${local.collectedAmount.toLong()}"
                        )
                        when (res) {
                            is EnvelopePushOutcome.Pushed -> {
                                database.collectionReceiptDao().upsert(
                                    local.copy(ownerUid = resolvedOwner, syncStatus = SyncStatusCatalog.SYNCED, syncError = "", syncedAtMillis = res.syncedAt)
                                )
                                pushed++
                            }
                            is EnvelopePushOutcome.PulledWinner -> {
                                conflicts++
                                runCatching { JSONObject(res.remotePayloadJson) }.getOrNull()?.let { obj ->
                                    jsonToCollection(obj)?.let { winner ->
                                        database.collectionReceiptDao().upsert(
                                            winner.copy(
                                                receiptPhotoPath = local.receiptPhotoPath,
                                                ownerUid = res.remoteOwnerUid,
                                                syncStatus = SyncStatusCatalog.SYNCED,
                                                syncError = "",
                                                syncedAtMillis = res.remoteUpdatedAtMillis
                                            )
                                        )
                                    }
                                }
                            }
                            is EnvelopePushOutcome.Failed -> {
                                failed++
                                lastErr = res.message
                                database.collectionReceiptDao().updateSyncState(local.id, SyncStatusCatalog.SYNC_FAILED, res.message, local.syncedAtMillis)
                            }
                        }
                    }

                database.dailyPunchLogDao().getAllSnapshotIncludingDeleted()
                    .filter { it.syncStatus != SyncStatusCatalog.SYNCED }
                    .forEach { local ->
                        val resolvedOwner = local.ownerUid.ifBlank { uid }
                        val res = pushEnvelope(
                            collection = COL_DAILY_PUNCHES,
                            recordId = local.id,
                            ownerUid = resolvedOwner,
                            companyId = effectiveCompanyId,
                            appUserId = local.userId,
                            assignedEmail = resolveAssignedEmail(local.userId, local.officerName),
                            canWriteAssignedEmail = isCloudAdmin,
                            recordTitle = "${local.officerName} ${local.workDateKey} (${local.status})".take(200),
                            updatedByName = local.updatedByName.ifBlank { local.officerName }.ifBlank { actorName }.ifBlank { "Officer" },
                            clientUpdatedAtMillis = local.updatedAtMillis,
                            syncedAtMillis = local.syncedAtMillis,
                            deleted = local.isDeleted,
                            payloadJson = dailyPunchToJson(local).toString(),
                            entityType = "DAILY_PUNCH",
                            localSummary = "${local.officerName}: ${local.openingKm}-${local.closingKm} (${local.status})"
                        )
                        when (res) {
                            is EnvelopePushOutcome.Pushed -> {
                                database.dailyPunchLogDao().upsert(
                                    local.copy(ownerUid = resolvedOwner, syncStatus = SyncStatusCatalog.SYNCED, syncError = "", syncedAtMillis = res.syncedAt)
                                )
                                pushed++
                            }
                            is EnvelopePushOutcome.PulledWinner -> {
                                conflicts++
                                runCatching { JSONObject(res.remotePayloadJson) }.getOrNull()?.let { obj ->
                                    jsonToDailyPunch(obj)?.let { winner ->
                                        database.dailyPunchLogDao().upsert(
                                            winner.copy(
                                                openingPhotoPath = local.openingPhotoPath,
                                                closingPhotoPath = local.closingPhotoPath,
                                                billPhotoPath = local.billPhotoPath,
                                                ownerUid = res.remoteOwnerUid,
                                                syncStatus = SyncStatusCatalog.SYNCED,
                                                syncError = "",
                                                syncedAtMillis = res.remoteUpdatedAtMillis
                                            )
                                        )
                                    }
                                }
                            }
                            is EnvelopePushOutcome.Failed -> {
                                failed++
                                lastErr = res.message
                                database.dailyPunchLogDao().updateSyncState(local.id, SyncStatusCatalog.SYNC_FAILED, res.message, local.syncedAtMillis)
                            }
                        }
                    }

                database.independentLocationPinDao().getAllSnapshotIncludingDeleted()
                    .filter { it.syncStatus != SyncStatusCatalog.SYNCED }
                    .forEach { local ->
                        val resolvedOwner = local.ownerUid.ifBlank { uid }
                        val res = pushEnvelope(
                            collection = COL_LOCATION_PINS,
                            recordId = local.id,
                            ownerUid = resolvedOwner,
                            companyId = effectiveCompanyId,
                            appUserId = local.userId,
                            assignedEmail = resolveAssignedEmail(local.userId, local.capturedByName),
                            canWriteAssignedEmail = isCloudAdmin,
                            recordTitle = "${local.shopName} (${local.village})".take(200),
                            updatedByName = local.capturedByName.ifBlank { actorName }.ifBlank { "Officer" },
                            clientUpdatedAtMillis = local.updatedAtMillis,
                            syncedAtMillis = local.syncedAtMillis,
                            deleted = local.isDeleted,
                            payloadJson = locationPinToJson(local).toString(),
                            entityType = "LOCATION_PIN",
                            localSummary = "${local.shopName} ${local.village}"
                        )
                        when (res) {
                            is EnvelopePushOutcome.Pushed -> {
                                database.independentLocationPinDao().upsert(
                                    local.copy(ownerUid = resolvedOwner, syncStatus = SyncStatusCatalog.SYNCED, syncError = "", syncedAtMillis = res.syncedAt)
                                )
                                pushed++
                            }
                            is EnvelopePushOutcome.PulledWinner -> {
                                conflicts++
                                runCatching { JSONObject(res.remotePayloadJson) }.getOrNull()?.let { obj ->
                                    jsonToLocationPin(obj)?.let { winner ->
                                        database.independentLocationPinDao().upsert(
                                            winner.copy(
                                                ownerUid = res.remoteOwnerUid,
                                                syncStatus = SyncStatusCatalog.SYNCED,
                                                syncError = "",
                                                syncedAtMillis = res.remoteUpdatedAtMillis
                                            )
                                        )
                                    }
                                }
                            }
                            is EnvelopePushOutcome.Failed -> {
                                failed++
                                lastErr = res.message
                                database.independentLocationPinDao().updateSyncState(local.id, SyncStatusCatalog.SYNC_FAILED, res.message, local.syncedAtMillis)
                            }
                        }
                    }

                database.approvalHistoryDao().getAllSnapshot()
                    .filter { it.syncStatus != SyncStatusCatalog.SYNCED }
                    .forEach { log ->
                        if (pushApprovalHistory(log, uid, effectiveCompanyId, linkedAppUserId).isSuccess) {
                            database.approvalHistoryDao().updateSyncState(log.id, SyncStatusCatalog.SYNCED)
                            pushed++
                        }
                    }

                database.userLiveLocationDao().getAllSnapshot()
                    .filter { it.syncStatus != SyncStatusCatalog.SYNCED }
                    .forEach { loc ->
                        if (pushLiveLocation(loc, uid, effectiveCompanyId).isSuccess) {
                            database.userLiveLocationDao().updateSyncState(loc.userId, SyncStatusCatalog.SYNCED)
                            pushed++
                        }
                    }

                val isDispatchUser = isLinkedUserDispatch(knownUsers, linkedAppUserId)
                database.expenseEntryDao().getAllSnapshotIncludingDeleted()
                    .filter { it.syncStatus != SyncStatusCatalog.SYNCED }
                    .forEach { local ->
                        val resolvedOwner = local.ownerUid.ifBlank { uid }
                        val res = pushEnvelope(
                            collection = COL_EXPENSES,
                            recordId = local.id,
                            ownerUid = resolvedOwner,
                            companyId = effectiveCompanyId,
                            appUserId = local.userId,
                            assignedEmail = resolveAssignedEmail(local.userId, local.officerName),
                            canWriteAssignedEmail = isCloudAdmin,
                            recordTitle = "${local.officerName} ${local.expenseCategory} ₹${local.totalAmount.toInt()}".take(200),
                            updatedByName = local.updatedByName.ifBlank { local.officerName }.ifBlank { actorName }.ifBlank { "Officer" },
                            clientUpdatedAtMillis = local.updatedAtMillis,
                            syncedAtMillis = local.syncedAtMillis,
                            deleted = local.isDeleted,
                            payloadJson = expenseToJson(local).toString(),
                            entityType = "EXPENSE",
                            localSummary = "${local.officerName}: ${local.expenseCategory} ₹${local.totalAmount.toInt()} (${local.status})"
                        )
                        when (res) {
                            is EnvelopePushOutcome.Pushed -> {
                                database.expenseEntryDao().upsert(
                                    local.copy(ownerUid = resolvedOwner, syncStatus = SyncStatusCatalog.SYNCED, syncError = "", syncedAtMillis = res.syncedAt)
                                )
                                pushed++
                            }
                            is EnvelopePushOutcome.PulledWinner -> {
                                conflicts++
                                runCatching { JSONObject(res.remotePayloadJson) }.getOrNull()?.let { obj ->
                                    jsonToExpense(obj)?.let { winner ->
                                        database.expenseEntryDao().upsert(
                                            winner.copy(
                                                billPhotoPath = local.billPhotoPath,
                                                ownerUid = res.remoteOwnerUid,
                                                syncStatus = SyncStatusCatalog.SYNCED,
                                                syncError = "",
                                                syncedAtMillis = res.remoteUpdatedAtMillis
                                            )
                                        )
                                    }
                                }
                            }
                            is EnvelopePushOutcome.Failed -> {
                                failed++
                                lastErr = res.message
                                database.expenseEntryDao().updateSyncState(local.id, SyncStatusCatalog.SYNC_FAILED, res.message, local.syncedAtMillis)
                            }
                        }
                    }

                database.orderDao().getAllSnapshotIncludingDeleted()
                    .filter { it.syncStatus != SyncStatusCatalog.SYNCED }
                    .forEach { local ->
                        val resolvedOwner = local.ownerUid.ifBlank { uid }
                        val res = pushEnvelope(
                            collection = COL_ORDERS,
                            recordId = local.id,
                            ownerUid = resolvedOwner,
                            companyId = effectiveCompanyId,
                            appUserId = local.userId,
                            assignedEmail = resolveAssignedEmail(local.userId, local.officerName),
                            canWriteAssignedEmail = isCloudAdmin,
                            recordTitle = "${local.orderNo} • ${local.dealerName} (${local.status})".take(200),
                            updatedByName = local.updatedByName.ifBlank { local.officerName }.ifBlank { actorName }.ifBlank { "Officer" },
                            clientUpdatedAtMillis = local.updatedAtMillis,
                            syncedAtMillis = local.syncedAtMillis,
                            deleted = local.isDeleted,
                            payloadJson = orderToJson(local).toString(),
                            entityType = "ORDER",
                            localSummary = "${local.orderNo}: ${local.dealerName} ₹${local.totalAmount.toLong()} (${local.status})"
                        )
                        when (res) {
                            is EnvelopePushOutcome.Pushed -> {
                                database.orderDao().upsert(
                                    local.copy(ownerUid = resolvedOwner, syncStatus = SyncStatusCatalog.SYNCED, syncError = "", syncedAtMillis = res.syncedAt)
                                )
                                pushed++
                            }
                            is EnvelopePushOutcome.PulledWinner -> {
                                conflicts++
                                runCatching { JSONObject(res.remotePayloadJson) }.getOrNull()?.let { obj ->
                                    jsonToOrder(obj)?.let { winner ->
                                        database.orderDao().upsert(
                                            winner.copy(
                                                ownerUid = res.remoteOwnerUid,
                                                syncStatus = SyncStatusCatalog.SYNCED,
                                                syncError = "",
                                                syncedAtMillis = res.remoteUpdatedAtMillis
                                            )
                                        )
                                    }
                                }
                            }
                            is EnvelopePushOutcome.Failed -> {
                                failed++
                                lastErr = res.message
                                database.orderDao().updateSyncState(local.id, SyncStatusCatalog.SYNC_FAILED, res.message, local.syncedAtMillis)
                            }
                        }
                    }

                // 9. Pull remote updates (bidirectional sync — Admin edits come back to user, User edits reach Admin)
                pulled += pullUserForms(uid, verifiedEmail, isCloudAdmin, effectiveCompanyId, linkedAppUserId, resolvedAdminHash, onCompanyIdSynced)
                pulled += pullDealerForms(uid, verifiedEmail, isCloudAdmin, effectiveCompanyId, linkedAppUserId)
                pulled += pullTargetSheets(uid, verifiedEmail, isCloudAdmin, effectiveCompanyId, linkedAppUserId)
                pulled += pullTravelingSheets(uid, verifiedEmail, isCloudAdmin, effectiveCompanyId, linkedAppUserId)
                pulled += pullPriceListItems(isCloudAdmin, effectiveCompanyId)
                pulled += pullOutstandingItems(uid, verifiedEmail, isCloudAdmin, effectiveCompanyId, linkedAppUserId)
                pullConflicts(uid, isCloudAdmin, effectiveCompanyId)
                pulled += pullTeamNotices(uid, verifiedEmail, isCloudAdmin, effectiveCompanyId, linkedAppUserId)
                pulled += pullCollectionReceipts(uid, verifiedEmail, isCloudAdmin, effectiveCompanyId, linkedAppUserId)
                pulled += pullDailyPunchLogs(uid, verifiedEmail, isCloudAdmin || isAsmReviewer, effectiveCompanyId, linkedAppUserId)
                pulled += pullLocationPins(uid, verifiedEmail, isCloudAdmin || isAsmReviewer, effectiveCompanyId, linkedAppUserId)
                pulled += pullApprovalHistoryLogs(uid, isCloudAdmin || isAsmReviewer, effectiveCompanyId, linkedAppUserId)
                pulled += pullExpenses(uid, verifiedEmail, isCloudAdmin || isAsmReviewer, effectiveCompanyId, linkedAppUserId)
                pulled += pullOrders(uid, verifiedEmail, isCloudAdmin || isAsmReviewer || isDispatchUser, effectiveCompanyId, linkedAppUserId)
                if (isCloudAdmin) {
                    pulled += pullLiveLocations(uid, effectiveCompanyId)
                }

                Result.success(
                    SyncRunResult(
                        pushedCount = pushed,
                        pulledCount = pulled,
                        conflictCount = conflicts,
                        failedCount = failed,
                        lastError = lastErr
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Sync run failed", e)
                Result.failure(e)
            }
        }
    }

    suspend fun isCurrentUserCloudAdmin(companyId: String = ""): Boolean = withContext(Dispatchers.IO) {
        val currentUser = auth.currentUser ?: return@withContext false
        canActAsCloudAdmin(currentUser.uid, currentUser.email, currentUser.isEmailVerified, companyId)
    }

    private suspend fun isLinkedOwnerLinkActive(linkDoc: DocumentSnapshot): Boolean {
        if (!linkDoc.exists()) return false
        if (!linkDoc.getString("recordType").equals("OWNER", ignoreCase = true)) return false
        val indexId = linkDoc.getString("indexId").orEmpty()
        val digest = linkDoc.getString("accessDigestSnapshot").orEmpty()
        if (indexId.isBlank() || digest.length != 64) return false
        val idxDoc = runCatching {
            db.collection(CloudConfigAndBackupService.COL_CLOUD_LOGIN_INDEX)
                .document(indexId)
                .get()
                .await()
        }.getOrNull() ?: return false
        return idxDoc.exists() &&
            idxDoc.getBoolean("deleted") == false &&
            idxDoc.getString("accountStatus").equals("ACTIVE", ignoreCase = true) &&
            idxDoc.getString("accessDigest") == digest
    }

    private suspend fun canActAsCloudAdmin(
        uid: String,
        email: String?,
        emailVerified: Boolean,
        companyId: String = ""
    ): Boolean {
        val cleanCompanyId = companyId.trim()
            .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
            .orEmpty()
        val claims = readCustomAuthClaims()
        val claimIsAdmin = claims["isAdmin"] == true ||
            claims["isAdmin"]?.toString()?.equals("true", ignoreCase = true) == true
        val claimCompanyId = claims["companyId"]?.toString()?.trim().orEmpty()
        if (claimIsAdmin && (cleanCompanyId.isBlank() || claimCompanyId.equals(cleanCompanyId, ignoreCase = true))) {
            return true
        }
        val verifiedEmail = if (emailVerified) email?.trim()?.lowercase(java.util.Locale.US).orEmpty() else ""

        if (cleanCompanyId.isNotBlank()) {
            val ownsCompany = runCatching {
                val doc = db.collection(CloudConfigAndBackupService.COL_COMPANY_ACCOUNTS)
                    .document(cleanCompanyId)
                    .get()
                    .await()
                if (!doc.exists()) {
                    false
                } else {
                    val docOwnerUid = doc.getString("ownerUid").orEmpty()
                    val docOwnerEmail = doc.getString("ownerEmail").orEmpty()
                    docOwnerUid == uid || (verifiedEmail.isNotBlank() && docOwnerEmail.equals(verifiedEmail, ignoreCase = true))
                }
            }.getOrDefault(false)
            if (ownsCompany) return true

            val linkedOwner = runCatching {
                val link = db.collection(CloudConfigAndBackupService.COL_COMPANY_DEVICE_LINKS)
                    .document("${cleanCompanyId}_$uid")
                    .get()
                    .await()
                isLinkedOwnerLinkActive(link)
            }.getOrDefault(false)
            if (linkedOwner) return true
        }

        val ownsAnyCompany = runCatching {
            val byUid = db.collection(CloudConfigAndBackupService.COL_COMPANY_ACCOUNTS)
                .whereEqualTo("ownerUid", uid)
                .limit(1)
                .get()
                .await()
            if (!byUid.isEmpty) {
                true
            } else if (verifiedEmail.isNotBlank()) {
                !db.collection(CloudConfigAndBackupService.COL_COMPANY_ACCOUNTS)
                    .whereEqualTo("ownerEmail", verifiedEmail)
                    .limit(1)
                    .get()
                    .await()
                    .isEmpty
            } else {
                false
            }
        }.getOrDefault(false)
        if (ownsAnyCompany) return true

        val anyLinkedOwner = runCatching {
            db.collection(CloudConfigAndBackupService.COL_COMPANY_DEVICE_LINKS)
                .whereEqualTo("deviceUid", uid)
                .limit(5)
                .get()
                .await()
                .documents
                .any { isLinkedOwnerLinkActive(it) }
        }.getOrDefault(false)
        if (anyLinkedOwner) return true

        if (emailVerified && email.equals(ADMIN_EMAIL, ignoreCase = true)) {
            return true
        }
        return runCatching {
            db.collection("admins").document(uid).get().await().exists()
        }.getOrDefault(false)
    }

    private sealed interface EnvelopePushOutcome {
        data class Pushed(val syncedAt: Long) : EnvelopePushOutcome
        data class PulledWinner(
            val remoteOwnerUid: String,
            val remoteUpdatedAtMillis: Long,
            val remotePayloadJson: String
        ) : EnvelopePushOutcome
        data class Failed(val message: String) : EnvelopePushOutcome
    }

    private suspend fun pushEnvelope(
        collection: String,
        recordId: String,
        ownerUid: String,
        companyId: String,
        appUserId: String,
        assignedEmail: String,
        canWriteAssignedEmail: Boolean,
        recordTitle: String,
        updatedByName: String,
        clientUpdatedAtMillis: Long,
        syncedAtMillis: Long,
        deleted: Boolean,
        payloadJson: String,
        entityType: String,
        localSummary: String
    ): EnvelopePushOutcome {
        val docPath = "$collection/$recordId"
        return try {
            val docRef = db.collection(collection).document(recordId)
            val existingSnap = docRef.get().await()
            val safeUpdatedMillis = clientUpdatedAtMillis.coerceAtLeast(1L)
            val safeTitle = recordTitle.trim().ifEmpty { "Record" }.take(200)
            val safeUpdater = updatedByName.trim().ifEmpty { "User" }.take(120)
            val safePayload = payloadJson.take(250000)
            val safeAssignedEmail = assignedEmail.trim().lowercase(java.util.Locale.US).take(128)
            val safeCompanyId = companyId.trim()
                .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
                .orEmpty()
                .take(64)

            if (!existingSnap.exists()) {
                val createMap = mutableMapOf<String, Any>(
                    "ownerUid" to ownerUid,
                    "appUserId" to appUserId.take(128),
                    "recordTitle" to safeTitle,
                    "updatedByName" to safeUpdater,
                    "clientUpdatedAtMillis" to safeUpdatedMillis,
                    "deleted" to deleted,
                    "payloadJson" to safePayload,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeCompanyId.isNotBlank()) {
                    createMap["companyId"] = safeCompanyId
                }
                if (safeAssignedEmail.isNotBlank()) {
                    createMap["assignedEmail"] = safeAssignedEmail
                }
                docRef.set(createMap).await()
                EnvelopePushOutcome.Pushed(safeUpdatedMillis)
            } else {
                val remoteUpdated = existingSnap.getLong("clientUpdatedAtMillis") ?: 0L
                val remoteUpdater = existingSnap.getString("updatedByName").orEmpty().ifBlank { "Server" }
                val remotePayload = existingSnap.getString("payloadJson").orEmpty()
                val remoteOwnerUid = existingSnap.getString("ownerUid").orEmpty().ifBlank { ownerUid }
                val remoteCompanyId = existingSnap.getString("companyId").orEmpty()

                // Check for concurrent modification
                if (syncedAtMillis > 0L && remoteUpdated > syncedAtMillis && safeUpdatedMillis > syncedAtMillis && remotePayload.isNotBlank() && remotePayload != safePayload) {
                    recordConflict(
                        ownerUid = remoteOwnerUid,
                        companyId = remoteCompanyId.ifBlank { safeCompanyId },
                        entityType = entityType,
                        recordId = recordId,
                        recordTitle = safeTitle,
                        localUserName = safeUpdater,
                        localUpdatedAtMillis = safeUpdatedMillis,
                        remoteUpdatedAtMillis = remoteUpdated,
                        localSummary = "$localSummary ($safeUpdater)",
                        remoteSummary = "Server update by $remoteUpdater",
                        localPayloadJson = safePayload,
                        remotePayloadJson = remotePayload
                    )
                    if (remoteUpdated > safeUpdatedMillis) {
                        return EnvelopePushOutcome.PulledWinner(
                            remoteOwnerUid = remoteOwnerUid,
                            remoteUpdatedAtMillis = remoteUpdated,
                            remotePayloadJson = remotePayload
                        )
                    }
                }

                val updateMap = mutableMapOf<String, Any>(
                    "appUserId" to appUserId.take(128),
                    "recordTitle" to safeTitle,
                    "updatedByName" to safeUpdater,
                    "clientUpdatedAtMillis" to safeUpdatedMillis,
                    "deleted" to deleted,
                    "payloadJson" to safePayload,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (canWriteAssignedEmail) {
                    updateMap["assignedEmail"] = safeAssignedEmail
                }
                docRef.update(updateMap).await()
                EnvelopePushOutcome.Pushed(safeUpdatedMillis)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            EnvelopePushOutcome.Failed(e.localizedMessage ?: "Sync failed")
        }
    }

    private suspend fun pushPriceListItem(
        local: PriceListItemEntity,
        ownerUid: String,
        companyId: String,
        actorName: String
    ): Result<Unit> {
        val docPath = "$COL_PRICE_LIST/${local.id}"
        return try {
            val docRef = db.collection(COL_PRICE_LIST).document(local.id)
            val snap = docRef.get().await()
            val safeUpdater = local.updatedByName.ifBlank { actorName }.ifBlank { "User" }.take(120)
            val safeUpdated = local.updatedAtMillis.coerceAtLeast(1L)
            val safeCompanyId = companyId.trim()
                .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
                .orEmpty()
                .take(64)

            if (!snap.exists()) {
                val createMap = mutableMapOf<String, Any>(
                    "ownerUid" to ownerUid,
                    "appUserId" to local.userId.take(128),
                    "sharedWithTeam" to true,
                    "productName" to local.productName.trim().ifEmpty { "Product" }.take(160),
                    "packSize" to local.packSize.trim().take(80),
                    "mrp" to local.mrp.coerceIn(0.0, 10_000_000.0),
                    "dealerRate" to local.dealerRate.coerceIn(0.0, 10_000_000.0),
                    "gstPercent" to local.gstPercent.coerceIn(0.0, 100.0),
                    "category" to local.category.trim().take(80),
                    "notes" to PriceListMetaCodec.encodeSyncNotes(local).take(500),
                    "updatedByName" to safeUpdater,
                    "clientUpdatedAtMillis" to safeUpdated,
                    "deleted" to local.isDeleted,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeCompanyId.isNotBlank()) {
                    createMap["companyId"] = safeCompanyId
                }
                docRef.set(createMap).await()
            } else {
                val remoteUpdated = snap.getLong("clientUpdatedAtMillis") ?: 0L
                val remoteOwnerUid = snap.getString("ownerUid").orEmpty().ifBlank { ownerUid }
                val remoteCompanyId = snap.getString("companyId").orEmpty()
                if (local.syncedAtMillis > 0L && remoteUpdated > local.syncedAtMillis && safeUpdated > local.syncedAtMillis) {
                    val remoteProd = snap.getString("productName").orEmpty()
                    val remoteRate = snap.getDouble("dealerRate") ?: 0.0
                    recordConflict(
                        ownerUid = remoteOwnerUid,
                        companyId = remoteCompanyId.ifBlank { safeCompanyId },
                        entityType = "PRICE_LIST",
                        recordId = local.id,
                        recordTitle = local.productName.ifBlank { remoteProd },
                        localUserName = safeUpdater,
                        localUpdatedAtMillis = safeUpdated,
                        remoteUpdatedAtMillis = remoteUpdated,
                        localSummary = "${local.productName}: Rate ₹${local.dealerRate}",
                        remoteSummary = "$remoteProd: Rate ₹$remoteRate",
                        localPayloadJson = priceToJson(local).toString(),
                        remotePayloadJson = priceSnapToJson(snap).toString()
                    )
                }
                val updateMap = mapOf(
                    "appUserId" to local.userId.take(128),
                    "sharedWithTeam" to true,
                    "productName" to local.productName.trim().ifEmpty { "Product" }.take(160),
                    "packSize" to local.packSize.trim().take(80),
                    "mrp" to local.mrp.coerceIn(0.0, 10_000_000.0),
                    "dealerRate" to local.dealerRate.coerceIn(0.0, 10_000_000.0),
                    "gstPercent" to local.gstPercent.coerceIn(0.0, 100.0),
                    "category" to local.category.trim().take(80),
                    "notes" to PriceListMetaCodec.encodeSyncNotes(local).take(500),
                    "updatedByName" to safeUpdater,
                    "clientUpdatedAtMillis" to safeUpdated,
                    "deleted" to local.isDeleted,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updateMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun pushOutstandingItem(
        local: OutstandingItemEntity,
        ownerUid: String,
        companyId: String,
        assignedEmail: String,
        canWriteAssignedEmail: Boolean,
        actorName: String
    ): Result<Unit> {
        val docPath = "$COL_OUTSTANDING/${local.id}"
        return try {
            val docRef = db.collection(COL_OUTSTANDING).document(local.id)
            val snap = docRef.get().await()
            val safeUpdater = local.updatedByName.ifBlank { actorName }.ifBlank { "User" }.take(120)
            val safeUpdated = local.updatedAtMillis.coerceAtLeast(1L)
            val safeAssignedEmail = assignedEmail.trim().lowercase(java.util.Locale.US).take(128)
            val safeCompanyId = companyId.trim()
                .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
                .orEmpty()
                .take(64)

            if (!snap.exists()) {
                val createMap = mutableMapOf<String, Any>(
                    "ownerUid" to ownerUid,
                    "appUserId" to local.userId.take(128),
                    "dealerName" to local.dealerName.trim().ifEmpty { "Dealer" }.take(200),
                    "mobileNumber" to local.mobileNumber.trim().take(24),
                    "outstandingAmount" to local.outstandingAmount.coerceIn(0.0, 1_000_000_000.0),
                    "needsReview" to local.needsReview,
                    "reviewNote" to local.reviewNote.trim().take(300),
                    "updatedByName" to safeUpdater,
                    "clientUpdatedAtMillis" to safeUpdated,
                    "deleted" to local.isDeleted,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeCompanyId.isNotBlank()) {
                    createMap["companyId"] = safeCompanyId
                }
                if (safeAssignedEmail.isNotBlank()) {
                    createMap["assignedEmail"] = safeAssignedEmail
                }
                docRef.set(createMap).await()
            } else {
                val remoteUpdated = snap.getLong("clientUpdatedAtMillis") ?: 0L
                val remoteOwnerUid = snap.getString("ownerUid").orEmpty().ifBlank { ownerUid }
                val remoteCompanyId = snap.getString("companyId").orEmpty()
                if (local.syncedAtMillis > 0L && remoteUpdated > local.syncedAtMillis && safeUpdated > local.syncedAtMillis) {
                    val remoteAmt = snap.getDouble("outstandingAmount") ?: 0.0
                    recordConflict(
                        ownerUid = remoteOwnerUid,
                        companyId = remoteCompanyId.ifBlank { safeCompanyId },
                        entityType = "OUTSTANDING",
                        recordId = local.id,
                        recordTitle = local.dealerName,
                        localUserName = safeUpdater,
                        localUpdatedAtMillis = safeUpdated,
                        remoteUpdatedAtMillis = remoteUpdated,
                        localSummary = "${local.dealerName}: ₹${local.outstandingAmount} (${local.mobileNumber})",
                        remoteSummary = "${snap.getString("dealerName").orEmpty()}: ₹$remoteAmt (${snap.getString("mobileNumber").orEmpty()})",
                        localPayloadJson = outstandingToJson(local).toString(),
                        remotePayloadJson = outstandingSnapToJson(snap).toString()
                    )
                }
                val updateMap = mutableMapOf<String, Any>(
                    "appUserId" to local.userId.take(128),
                    "dealerName" to local.dealerName.trim().ifEmpty { "Dealer" }.take(200),
                    "mobileNumber" to local.mobileNumber.trim().take(24),
                    "outstandingAmount" to local.outstandingAmount.coerceIn(0.0, 1_000_000_000.0),
                    "needsReview" to local.needsReview,
                    "reviewNote" to local.reviewNote.trim().take(300),
                    "updatedByName" to safeUpdater,
                    "clientUpdatedAtMillis" to safeUpdated,
                    "deleted" to local.isDeleted,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (canWriteAssignedEmail) {
                    updateMap["assignedEmail"] = safeAssignedEmail
                }
                docRef.update(updateMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun recordConflict(
        ownerUid: String,
        companyId: String,
        entityType: String,
        recordId: String,
        recordTitle: String,
        localUserName: String,
        localUpdatedAtMillis: Long,
        remoteUpdatedAtMillis: Long,
        localSummary: String,
        remoteSummary: String,
        localPayloadJson: String,
        remotePayloadJson: String
    ) {
        val conflictId = "${entityType}_${recordId}_${System.currentTimeMillis()}"
        val now = System.currentTimeMillis()
        val conflict = SyncConflictEntity(
            id = conflictId,
            ownerUid = ownerUid,
            entityType = entityType,
            recordId = recordId,
            recordTitle = recordTitle.take(200),
            localUserName = localUserName.ifBlank { "User" }.take(120),
            localUpdatedAtMillis = localUpdatedAtMillis,
            remoteUpdatedAtMillis = remoteUpdatedAtMillis,
            localSummary = localSummary.take(1000),
            remoteSummary = remoteSummary.take(1000),
            localPayloadJson = localPayloadJson.take(250000),
            remotePayloadJson = remotePayloadJson.take(250000),
            status = "OPEN",
            resolvedByName = "",
            syncStatus = SyncStatusCatalog.PENDING_SYNC,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        database.syncConflictDao().upsert(conflict)
        val pushed = pushConflictRecord(conflict, ownerUid, companyId)
        if (pushed.isSuccess) {
            database.syncConflictDao().upsert(conflict.copy(syncStatus = SyncStatusCatalog.SYNCED))
        }
    }

    private suspend fun pushConflictRecord(
        conflict: SyncConflictEntity,
        fallbackOwnerUid: String,
        companyId: String = ""
    ): Result<Unit> {
        val docPath = "$COL_CONFLICTS/${conflict.id}"
        return try {
            val docRef = db.collection(COL_CONFLICTS).document(conflict.id)
            val snap = docRef.get().await()
            val safeCompanyId = companyId.trim()
                .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
                .orEmpty()
                .take(64)
            if (!snap.exists()) {
                val createMap = mutableMapOf<String, Any>(
                    "ownerUid" to conflict.ownerUid.ifBlank { fallbackOwnerUid },
                    "entityType" to conflict.entityType.take(40),
                    "recordId" to conflict.recordId.take(128),
                    "recordTitle" to conflict.recordTitle.take(200),
                    "localUserName" to conflict.localUserName.ifBlank { "User" }.take(120),
                    "localUpdatedAtMillis" to conflict.localUpdatedAtMillis.coerceAtLeast(0L),
                    "remoteUpdatedAtMillis" to conflict.remoteUpdatedAtMillis.coerceAtLeast(0L),
                    "localSummary" to conflict.localSummary.take(1000),
                    "remoteSummary" to conflict.remoteSummary.take(1000),
                    "localPayloadJson" to conflict.localPayloadJson.take(250000),
                    "remotePayloadJson" to conflict.remotePayloadJson.take(250000),
                    "status" to conflict.status,
                    "resolvedByName" to conflict.resolvedByName.take(120),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeCompanyId.isNotBlank()) {
                    createMap["companyId"] = safeCompanyId
                }
                docRef.set(createMap).await()
            } else {
                docRef.update(
                    mapOf(
                        "status" to conflict.status,
                        "resolvedByName" to conflict.resolvedByName.take(120),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun resolveConflict(
        conflictId: String,
        keepLocal: Boolean,
        resolverName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val conflict = database.syncConflictDao().getById(conflictId)
                ?: return@withContext Result.failure(IllegalArgumentException("Conflict not found"))
            val chosenJson = if (keepLocal) conflict.localPayloadJson else conflict.remotePayloadJson
            val obj = JSONObject(chosenJson)
            val now = System.currentTimeMillis()
            val updater = resolverName.ifBlank { "Owner" }

            when (conflict.entityType) {
                "USER_FORM" -> jsonToUser(obj)?.let {
                    database.userFormDao().upsert(
                        it.copy(
                            syncStatus = SyncStatusCatalog.PENDING_SYNC,
                            updatedByName = updater,
                            updatedAtMillis = now
                        )
                    )
                }
                "DEALER_FORM" -> jsonToDealer(obj)?.let {
                    database.dealerFormDao().upsert(
                        it.copy(
                            syncStatus = SyncStatusCatalog.PENDING_SYNC,
                            updatedByName = updater,
                            updatedAtMillis = now
                        )
                    )
                }
                "TARGET_SHEET" -> jsonToTarget(obj)?.let {
                    database.targetSheetDao().upsert(
                        it.copy(
                            syncStatus = SyncStatusCatalog.PENDING_SYNC,
                            updatedByName = updater,
                            updatedAtMillis = now
                        )
                    )
                }
                "TRAVELING_SHEET" -> jsonToTravel(obj)?.let {
                    database.travelingSheetDao().upsert(
                        it.copy(
                            syncStatus = SyncStatusCatalog.PENDING_SYNC,
                            updatedByName = updater,
                            updatedAtMillis = now
                        )
                    )
                }
                "PRICE_LIST" -> jsonToPrice(obj)?.let {
                    database.priceListDao().upsert(
                        it.copy(
                            syncStatus = SyncStatusCatalog.PENDING_SYNC,
                            updatedByName = updater,
                            updatedAtMillis = now
                        )
                    )
                }
                "OUTSTANDING" -> jsonToOutstanding(obj)?.let {
                    database.outstandingDao().upsert(
                        it.copy(
                            syncStatus = SyncStatusCatalog.PENDING_SYNC,
                            updatedByName = updater,
                            updatedAtMillis = now
                        )
                    )
                }
            }

            database.syncConflictDao().updateResolution(
                id = conflictId,
                status = if (keepLocal) "RESOLVED_LOCAL" else "RESOLVED_REMOTE",
                resolvedBy = updater,
                syncStatus = SyncStatusCatalog.PENDING_SYNC,
                updatedAt = now
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun queryCollection(
        collection: String,
        uid: String,
        isCloudAdmin: Boolean,
        companyId: String = "",
        nonAdminField: String = "ownerUid",
        nonAdminValue: Any = uid
    ): QuerySnapshot? {
        return try {
            val base = db.collection(collection)
            val cleanCompanyId = companyId.trim()
                .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
                .orEmpty()
            if (isCloudAdmin) {
                if (cleanCompanyId.isNotBlank()) {
                    base.whereEqualTo("companyId", cleanCompanyId).get().await()
                } else {
                    base.get().await()
                }
            } else {
                base.whereEqualTo(nonAdminField, nonAdminValue).get().await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, collection)
            null
        }
    }

    private suspend fun queryUserScopedDocs(
        collection: String,
        uid: String,
        verifiedEmail: String,
        isCloudAdmin: Boolean,
        companyId: String = "",
        linkedAppUserId: String = ""
    ): List<DocumentSnapshot> {
        val byId = linkedMapOf<String, DocumentSnapshot>()
        val cleanCompanyId = companyId.trim()
            .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
            .orEmpty()
        val cleanLinkedAppUserId = linkedAppUserId.trim()
        if (isCloudAdmin) {
            queryCollection(collection, uid, true, companyId = cleanCompanyId)?.documents?.forEach {
                byId[it.id] = it
            }
            if (cleanCompanyId.isNotBlank()) {
                queryCollection(collection, uid, false, nonAdminField = "ownerUid", nonAdminValue = uid)?.documents?.forEach {
                    byId[it.id] = it
                }
            }
            return byId.values.toList()
        }
        queryCollection(collection, uid, false, nonAdminField = "ownerUid", nonAdminValue = uid)?.documents?.forEach {
            byId[it.id] = it
        }
        if (verifiedEmail.isNotBlank()) {
            queryCollection(collection, uid, false, nonAdminField = "assignedEmail", nonAdminValue = verifiedEmail)?.documents?.forEach {
                byId[it.id] = it
            }
        }
        if (cleanCompanyId.isNotBlank() && cleanLinkedAppUserId.isNotBlank()) {
            runCatching {
                db.collection(collection)
                    .whereEqualTo("companyId", cleanCompanyId)
                    .whereEqualTo("appUserId", cleanLinkedAppUserId)
                    .get()
                    .await()
                    .documents
                    .forEach { byId[it.id] = it }
            }.onFailure { err ->
                if (err !is CancellationException) {
                    handleFirestoreError(err, OperationType.LIST, "$collection:linked_app_user")
                }
            }
        }
        return byId.values.toList()
    }

    private suspend fun pullUserForms(
        uid: String,
        verifiedEmail: String,
        isCloudAdmin: Boolean,
        companyId: String = "",
        linkedAppUserId: String = "",
        adminVaultHash: String = "",
        onCompanyIdSynced: (String) -> Unit = {}
    ): Int {
        val docs = queryUserScopedDocs(COL_USER_FORMS, uid, verifiedEmail, isCloudAdmin, companyId, linkedAppUserId)
        return applyUserFormDocs(docs, isCloudAdmin, adminVaultHash, uid, onCompanyIdSynced)
    }

    internal fun restoreAdminPasswordFromJson(
        remoteObj: JSONObject,
        isCloudAdmin: Boolean,
        adminVaultHash: String,
        adminUid: String,
        companyId: String = "",
        remoteOwnerUid: String = "",
        fallbackLocalPassword: String
    ): String {
        if (!isCloudAdmin || adminVaultHash.isBlank()) {
            return fallbackLocalPassword
        }
        val cipher = remoteObj.optString("adminViewPw")
        if (cipher.isNotBlank()) {
            val candidateScopes = listOf(companyId, remoteOwnerUid, adminUid)
                .map { it.trim() }
                .filter { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
                .distinct()
            for (scopeId in candidateScopes) {
                val unsealed = PasswordSecurity.unsealFromAdminCloudSync(cipher, adminVaultHash, scopeId)
                if (unsealed.isNotBlank()) {
                    return PasswordSecurity.sealAdminViewPassword(unsealed).ifBlank { fallbackLocalPassword }
                }
            }
        }
        return fallbackLocalPassword
    }

    internal suspend fun applyUserFormDocs(
        docs: List<DocumentSnapshot>,
        isCloudAdmin: Boolean,
        adminVaultHash: String = "",
        adminUid: String = "",
        onCompanyIdSynced: (String) -> Unit = {}
    ): Int {
        var count = 0
        for (doc in docs) {
            val payload = doc.getString("payloadJson") ?: continue
            val remoteUpdated = doc.getLong("clientUpdatedAtMillis") ?: 0L
            val remoteOwnerUid = doc.getString("ownerUid").orEmpty()
            val deleted = doc.getBoolean("deleted") ?: false
            val remoteObj = runCatching { JSONObject(payload) }.getOrNull() ?: continue
            val parsed = runCatching { jsonToUser(remoteObj) }.getOrNull() ?: continue
            val remoteCompanyId = doc.getString("companyId").orEmpty().trim()
                .ifBlank { remoteObj.optString("companyId").trim() }
            if (remoteCompanyId.isNotBlank()) {
                onCompanyIdSynced(remoteCompanyId)
            }
            val local = database.userFormDao().getById(doc.id)
            val resolvedPassword = restoreAdminPasswordFromJson(
                remoteObj = remoteObj,
                isCloudAdmin = isCloudAdmin,
                adminVaultHash = adminVaultHash,
                adminUid = adminUid,
                companyId = remoteCompanyId,
                remoteOwnerUid = remoteOwnerUid,
                fallbackLocalPassword = local?.password.orEmpty()
            )
            val shouldApplyRemote = local == null ||
                remoteUpdated > local.updatedAtMillis ||
                (local.syncStatus == SyncStatusCatalog.SYNCED && (
                    remoteUpdated > local.updatedAtMillis ||
                        (remoteUpdated > 0L && remoteUpdated != local.syncedAtMillis)
                    ))
            if (shouldApplyRemote) {
                val syncedPhotoPath = if (!deleted) {
                    resolveSyncedPhotoPath(
                        remoteObj = remoteObj,
                        prefix = "user_${doc.id.take(12)}",
                        existingPath = local?.photoPath.orEmpty()
                    )
                } else {
                    local?.photoPath.orEmpty()
                }
                database.userFormDao().upsert(
                    parsed.copy(
                        id = doc.id,
                        password = resolvedPassword,
                        passwordHash = parsed.passwordHash.ifBlank { local?.passwordHash.orEmpty() },
                        photoPath = syncedPhotoPath,
                        ownerUid = remoteOwnerUid,
                        isDeleted = deleted,
                        syncStatus = SyncStatusCatalog.SYNCED,
                        syncError = "",
                        syncedAtMillis = remoteUpdated,
                        updatedAtMillis = maxOf(parsed.updatedAtMillis, remoteUpdated)
                    )
                )
                count++
            } else if (isCloudAdmin && local.password.isBlank() && resolvedPassword.isNotBlank()) {
                database.userFormDao().upsert(local.copy(password = resolvedPassword))
                count++
            }
        }
        return count
    }

    private suspend fun pullDealerForms(uid: String, verifiedEmail: String, isCloudAdmin: Boolean, companyId: String = "", linkedAppUserId: String = ""): Int {
        val docs = queryUserScopedDocs(COL_DEALER_FORMS, uid, verifiedEmail, isCloudAdmin, companyId, linkedAppUserId)
        return applyDealerFormDocs(docs)
    }

    internal suspend fun applyDealerFormDocs(docs: List<DocumentSnapshot>): Int {
        var count = 0
        for (doc in docs) {
            val payload = doc.getString("payloadJson") ?: continue
            val remoteUpdated = doc.getLong("clientUpdatedAtMillis") ?: 0L
            val remoteOwnerUid = doc.getString("ownerUid").orEmpty()
            val deleted = doc.getBoolean("deleted") ?: false
            val remoteObj = runCatching { JSONObject(payload) }.getOrNull() ?: continue
            val parsed = runCatching { jsonToDealer(remoteObj) }.getOrNull() ?: continue
            val local = database.dealerFormDao().getById(doc.id)
            if (local == null ||
                remoteUpdated > local.updatedAtMillis ||
                (local.syncStatus == SyncStatusCatalog.SYNCED && remoteUpdated > 0L && remoteUpdated != local.syncedAtMillis)
            ) {
                val syncedPhotoPath = if (!deleted) {
                    resolveSyncedPhotoPath(
                        remoteObj = remoteObj,
                        prefix = "dealer_${doc.id.take(12)}",
                        existingPath = local?.photoPath.orEmpty()
                    )
                } else {
                    local?.photoPath.orEmpty()
                }
                database.dealerFormDao().upsert(
                    parsed.copy(
                        id = doc.id,
                        photoPath = syncedPhotoPath,
                        ownerUid = remoteOwnerUid,
                        isDeleted = deleted,
                        syncStatus = SyncStatusCatalog.SYNCED,
                        syncError = "",
                        syncedAtMillis = remoteUpdated,
                        updatedAtMillis = maxOf(parsed.updatedAtMillis, remoteUpdated)
                    )
                )
                count++
            }
        }
        return count
    }

    private suspend fun pullTargetSheets(uid: String, verifiedEmail: String, isCloudAdmin: Boolean, companyId: String = "", linkedAppUserId: String = ""): Int {
        val docs = queryUserScopedDocs(COL_TARGET_SHEETS, uid, verifiedEmail, isCloudAdmin, companyId, linkedAppUserId)
        return applyTargetSheetDocs(docs)
    }

    internal suspend fun applyTargetSheetDocs(docs: List<DocumentSnapshot>): Int {
        var count = 0
        for (doc in docs) {
            val payload = doc.getString("payloadJson") ?: continue
            val remoteUpdated = doc.getLong("clientUpdatedAtMillis") ?: 0L
            val remoteOwnerUid = doc.getString("ownerUid").orEmpty()
            val deleted = doc.getBoolean("deleted") ?: false
            val parsed = runCatching { jsonToTarget(JSONObject(payload)) }.getOrNull() ?: continue
            val local = database.targetSheetDao().getById(doc.id)
            if (local == null ||
                remoteUpdated > local.updatedAtMillis ||
                (local.syncStatus == SyncStatusCatalog.SYNCED && remoteUpdated > 0L && remoteUpdated != local.syncedAtMillis)
            ) {
                if (!deleted && parsed.userId.isNotBlank()) {
                    database.targetSheetDao().getAllSnapshot()
                        .filter { other ->
                            other.id != doc.id &&
                                other.userId == parsed.userId &&
                                other.yearLabel.equals(parsed.yearLabel, ignoreCase = true) &&
                                other.syncStatus != SyncStatusCatalog.SYNCED &&
                                other.syncedAtMillis == 0L
                        }
                        .forEach { clone ->
                            database.targetSheetDao().deleteById(clone.id)
                        }
                }
                database.targetSheetDao().upsert(
                    parsed.copy(
                        id = doc.id,
                        ownerUid = remoteOwnerUid,
                        isDeleted = deleted,
                        syncStatus = SyncStatusCatalog.SYNCED,
                        syncError = "",
                        syncedAtMillis = remoteUpdated,
                        updatedAtMillis = maxOf(parsed.updatedAtMillis, remoteUpdated)
                    )
                )
                count++
            }
        }
        return count
    }

    private suspend fun pullTravelingSheets(uid: String, verifiedEmail: String, isCloudAdmin: Boolean, companyId: String = "", linkedAppUserId: String = ""): Int {
        val docs = queryUserScopedDocs(COL_TRAVELING_SHEETS, uid, verifiedEmail, isCloudAdmin, companyId, linkedAppUserId)
        return applyTravelingSheetDocs(docs)
    }

    internal suspend fun applyTravelingSheetDocs(docs: List<DocumentSnapshot>): Int {
        var count = 0
        for (doc in docs) {
            val payload = doc.getString("payloadJson") ?: continue
            val remoteUpdated = doc.getLong("clientUpdatedAtMillis") ?: 0L
            val remoteOwnerUid = doc.getString("ownerUid").orEmpty()
            val deleted = doc.getBoolean("deleted") ?: false
            val remoteObj = runCatching { JSONObject(payload) }.getOrNull() ?: continue
            val parsed = runCatching { jsonToTravel(remoteObj) }.getOrNull() ?: continue
            val local = database.travelingSheetDao().getById(doc.id)
            if (local == null ||
                remoteUpdated > local.updatedAtMillis ||
                (local.syncStatus == SyncStatusCatalog.SYNCED && remoteUpdated > 0L && remoteUpdated != local.syncedAtMillis)
            ) {
                if (!deleted && parsed.userId.isNotBlank()) {
                    database.travelingSheetDao().getAllSnapshot()
                        .filter { other ->
                            other.id != doc.id &&
                                other.userId == parsed.userId &&
                                other.yearNumber == parsed.yearNumber &&
                                other.monthNumber == parsed.monthNumber &&
                                other.syncStatus != SyncStatusCatalog.SYNCED &&
                                other.syncedAtMillis == 0L
                        }
                        .forEach { clone ->
                            database.travelingSheetDao().deleteById(clone.id)
                        }
                }
                val syncedPhotoPath = if (!deleted) {
                    resolveSyncedPhotoPath(
                        remoteObj = remoteObj,
                        prefix = "travel_${doc.id.take(12)}",
                        existingPath = local?.photoPath.orEmpty()
                    )
                } else {
                    local?.photoPath.orEmpty()
                }
                database.travelingSheetDao().upsert(
                    parsed.copy(
                        id = doc.id,
                        photoPath = syncedPhotoPath,
                        ownerUid = remoteOwnerUid,
                        isDeleted = deleted,
                        syncStatus = SyncStatusCatalog.SYNCED,
                        syncError = "",
                        syncedAtMillis = remoteUpdated,
                        updatedAtMillis = maxOf(parsed.updatedAtMillis, remoteUpdated)
                    )
                )
                count++
            }
        }
        return count
    }

    private suspend fun pullPriceListItems(isCloudAdmin: Boolean, companyId: String = ""): Int {
        val cleanCompanyId = companyId.trim()
            .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
            .orEmpty()
        val docs = runCatching {
            val base = db.collection(COL_PRICE_LIST)
            when {
                isCloudAdmin && cleanCompanyId.isNotBlank() ->
                    base.whereEqualTo("companyId", cleanCompanyId).get().await().documents
                isCloudAdmin ->
                    base.get().await().documents
                cleanCompanyId.isNotBlank() ->
                    base.whereEqualTo("companyId", cleanCompanyId)
                        .whereEqualTo("sharedWithTeam", true)
                        .get()
                        .await()
                        .documents
                else ->
                    base.whereEqualTo("sharedWithTeam", true).get().await().documents
            }
        }.onFailure { err ->
            if (err !is CancellationException) {
                handleFirestoreError(err, OperationType.LIST, COL_PRICE_LIST)
            }
        }.getOrDefault(emptyList())
        return applyPriceListDocs(docs)
    }

    internal suspend fun applyPriceListDocs(docs: List<DocumentSnapshot>): Int {
        var count = 0
        for (doc in docs) {
            val remoteUpdated = doc.getLong("clientUpdatedAtMillis") ?: 0L
            val local = database.priceListDao().getById(doc.id)
            if (local == null ||
                remoteUpdated > local.updatedAtMillis ||
                (local.syncStatus == SyncStatusCatalog.SYNCED && remoteUpdated > 0L && remoteUpdated != local.syncedAtMillis)
            ) {
                val decoded = PriceListMetaCodec.decodeSyncNotes(doc.getString("notes").orEmpty())
                val entity = PriceListItemEntity(
                    id = doc.id,
                    userId = doc.getString("appUserId").orEmpty(),
                    ownerUid = doc.getString("ownerUid").orEmpty(),
                    srNo = decoded.srNo,
                    productName = doc.getString("productName").orEmpty(),
                    productGrade = decoded.productGrade,
                    packSize = doc.getString("packSize").orEmpty(),
                    basicRate = decoded.basicRate,
                    mrp = doc.getDouble("mrp") ?: 0.0,
                    dealerRate = doc.getDouble("dealerRate") ?: 0.0,
                    gstPercent = doc.getDouble("gstPercent") ?: 0.0,
                    category = doc.getString("category").orEmpty(),
                    effectivePeriod = decoded.effectivePeriod,
                    sortOrder = decoded.sortOrder,
                    notes = decoded.visibleNotes,
                    updatedByName = doc.getString("updatedByName").orEmpty(),
                    syncStatus = SyncStatusCatalog.SYNCED,
                    syncError = "",
                    isDeleted = doc.getBoolean("deleted") ?: false,
                    syncedAtMillis = remoteUpdated,
                    createdAtMillis = local?.createdAtMillis ?: remoteUpdated,
                    updatedAtMillis = remoteUpdated
                )
                database.priceListDao().upsert(entity)
                count++
            }
        }
        return count
    }

    private suspend fun pullOutstandingItems(uid: String, verifiedEmail: String, isCloudAdmin: Boolean, companyId: String = "", linkedAppUserId: String = ""): Int {
        val docs = queryUserScopedDocs(COL_OUTSTANDING, uid, verifiedEmail, isCloudAdmin, companyId, linkedAppUserId)
        return applyOutstandingDocs(docs)
    }

    internal suspend fun applyOutstandingDocs(docs: List<DocumentSnapshot>): Int {
        var count = 0
        for (doc in docs) {
            val remoteUpdated = doc.getLong("clientUpdatedAtMillis") ?: 0L
            val local = database.outstandingDao().getById(doc.id)
            if (local == null ||
                remoteUpdated > local.updatedAtMillis ||
                (local.syncStatus == SyncStatusCatalog.SYNCED && remoteUpdated > 0L && remoteUpdated != local.syncedAtMillis)
            ) {
                val entity = OutstandingItemEntity(
                    id = doc.id,
                    userId = doc.getString("appUserId").orEmpty(),
                    ownerUid = doc.getString("ownerUid").orEmpty(),
                    dealerName = doc.getString("dealerName").orEmpty(),
                    mobileNumber = doc.getString("mobileNumber").orEmpty(),
                    outstandingAmount = doc.getDouble("outstandingAmount") ?: 0.0,
                    needsReview = doc.getBoolean("needsReview") ?: false,
                    reviewNote = doc.getString("reviewNote").orEmpty(),
                    updatedByName = doc.getString("updatedByName").orEmpty(),
                    syncStatus = SyncStatusCatalog.SYNCED,
                    syncError = "",
                    isDeleted = doc.getBoolean("deleted") ?: false,
                    syncedAtMillis = remoteUpdated,
                    createdAtMillis = local?.createdAtMillis ?: remoteUpdated,
                    updatedAtMillis = remoteUpdated
                )
                database.outstandingDao().upsert(entity)
                count++
            }
        }
        return count
    }

    private suspend fun pullConflicts(uid: String, isCloudAdmin: Boolean, companyId: String = "") {
        val snap = queryCollection(COL_CONFLICTS, uid, isCloudAdmin, companyId = companyId) ?: return
        applyConflictDocs(snap.documents)
    }

    internal suspend fun applyConflictDocs(docs: List<DocumentSnapshot>) {
        for (doc in docs) {
            val remoteUpdated = doc.getLong("remoteUpdatedAtMillis") ?: System.currentTimeMillis()
            val entity = SyncConflictEntity(
                id = doc.id,
                ownerUid = doc.getString("ownerUid").orEmpty(),
                entityType = doc.getString("entityType").orEmpty(),
                recordId = doc.getString("recordId").orEmpty(),
                recordTitle = doc.getString("recordTitle").orEmpty(),
                localUserName = doc.getString("localUserName").orEmpty(),
                localUpdatedAtMillis = doc.getLong("localUpdatedAtMillis") ?: 0L,
                remoteUpdatedAtMillis = remoteUpdated,
                localSummary = doc.getString("localSummary").orEmpty(),
                remoteSummary = doc.getString("remoteSummary").orEmpty(),
                localPayloadJson = doc.getString("localPayloadJson").orEmpty(),
                remotePayloadJson = doc.getString("remotePayloadJson").orEmpty(),
                status = doc.getString("status").orEmpty().ifBlank { "OPEN" },
                resolvedByName = doc.getString("resolvedByName").orEmpty(),
                syncStatus = SyncStatusCatalog.SYNCED,
                createdAtMillis = System.currentTimeMillis(),
                updatedAtMillis = System.currentTimeMillis()
            )
            val existing = database.syncConflictDao().getById(doc.id)
            if (existing == null || existing.syncStatus == SyncStatusCatalog.SYNCED) {
                database.syncConflictDao().upsert(entity)
            }
        }
    }

    private fun markNoticePending(noticeId: String) {
        val ctx = appContext ?: return
        if (noticeId.isBlank()) return
        runCatching {
            val prefs = ctx.getSharedPreferences(PREFS_PENDING_NOTICES, Context.MODE_PRIVATE)
            val updated = (prefs.getStringSet(KEY_PENDING_NOTICE_IDS, emptySet()) ?: emptySet()) + noticeId
            prefs.edit().putStringSet(KEY_PENDING_NOTICE_IDS, updated).apply()
        }
    }

    private fun unmarkNoticePending(noticeId: String) {
        val ctx = appContext ?: return
        if (noticeId.isBlank()) return
        runCatching {
            val prefs = ctx.getSharedPreferences(PREFS_PENDING_NOTICES, Context.MODE_PRIVATE)
            val current = prefs.getStringSet(KEY_PENDING_NOTICE_IDS, emptySet()) ?: emptySet()
            if (noticeId in current) {
                prefs.edit().putStringSet(KEY_PENDING_NOTICE_IDS, current - noticeId).apply()
            }
        }
    }

    private fun getPendingNoticeIds(): Set<String> {
        val ctx = appContext ?: return emptySet()
        return runCatching {
            ctx.getSharedPreferences(PREFS_PENDING_NOTICES, Context.MODE_PRIVATE)
                .getStringSet(KEY_PENDING_NOTICE_IDS, emptySet())
                ?.toSet()
                ?: emptySet()
        }.getOrDefault(emptySet())
    }

    private fun markNoticesReadPending(noticeIds: List<String>) {
        val ctx = appContext ?: return
        val clean = noticeIds.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return
        runCatching {
            val prefs = ctx.getSharedPreferences(PREFS_PENDING_NOTICES, Context.MODE_PRIVATE)
            val updated = (prefs.getStringSet(KEY_PENDING_READ_NOTICE_IDS, emptySet()) ?: emptySet()) + clean
            prefs.edit().putStringSet(KEY_PENDING_READ_NOTICE_IDS, updated).apply()
        }
    }

    private fun unmarkNoticeReadPending(noticeId: String) {
        val ctx = appContext ?: return
        if (noticeId.isBlank()) return
        runCatching {
            val prefs = ctx.getSharedPreferences(PREFS_PENDING_NOTICES, Context.MODE_PRIVATE)
            val current = prefs.getStringSet(KEY_PENDING_READ_NOTICE_IDS, emptySet()) ?: emptySet()
            if (noticeId in current) {
                prefs.edit().putStringSet(KEY_PENDING_READ_NOTICE_IDS, current - noticeId).apply()
            }
        }
    }

    private fun getPendingReadNoticeIds(): Set<String> {
        val ctx = appContext ?: return emptySet()
        return runCatching {
            ctx.getSharedPreferences(PREFS_PENDING_NOTICES, Context.MODE_PRIVATE)
                .getStringSet(KEY_PENDING_READ_NOTICE_IDS, emptySet())
                ?.toSet()
                ?: emptySet()
        }.getOrDefault(emptySet())
    }

    suspend fun pushTeamNoticeReadStates(
        noticeIds: List<String>,
        isOnline: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanIds = noticeIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanIds.isEmpty()) return@withContext Result.success(Unit)
        markNoticesReadPending(cleanIds)
        val currentUser = runCatching { auth.currentUser }.getOrNull()
        if (currentUser == null || !isOnline) {
            return@withContext Result.success(Unit)
        }
        val readAt = System.currentTimeMillis()
        var lastError: Exception? = null
        for (id in cleanIds) {
            try {
                val docRef = db.collection(COL_TEAM_NOTICES).document(id)
                val snap = docRef.get().await()
                if (!snap.exists()) {
                    unmarkNoticeReadPending(id)
                    continue
                }
                if (snap.getBoolean("isRead") != true) {
                    docRef.update(
                        mapOf(
                            "isRead" to true,
                            "readAtMillis" to readAt,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                unmarkNoticeReadPending(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "Failed to sync notice read state for $id", e)
            }
        }
        if (lastError == null) Result.success(Unit) else Result.failure(lastError)
    }

    suspend fun queueOrPushTeamNotice(
        record: AppNotificationRecord,
        assignedEmail: String,
        isOnline: Boolean,
        companyId: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (record.id.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Notice ID required"))
        }
        markNoticePending(record.id)
        val currentUser = auth.currentUser
        if (currentUser == null || !isOnline) {
            return@withContext Result.success(Unit)
        }
        val verifiedEmail = if (currentUser.isEmailVerified) {
            currentUser.email?.trim()?.lowercase(java.util.Locale.US).orEmpty()
        } else ""
        val effectiveCompanyId = resolveEffectiveCompanyId(currentUser.uid, verifiedEmail, companyId)
        val isCloudAdmin = canActAsCloudAdmin(
            currentUser.uid,
            currentUser.email,
            currentUser.isEmailVerified,
            effectiveCompanyId
        )
        pushTeamNotice(
            record = record,
            ownerUid = currentUser.uid,
            assignedEmail = assignedEmail,
            isCloudAdmin = isCloudAdmin,
            companyId = effectiveCompanyId
        )
    }

    suspend fun pushTeamNotice(
        record: AppNotificationRecord,
        ownerUid: String,
        assignedEmail: String,
        isCloudAdmin: Boolean,
        companyId: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val noticeId = record.id.trim()
        if (noticeId.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Notice ID missing"))
        }
        if (!isCloudAdmin && (record.recipientScope != "ADMIN" || record.actorIsAdmin)) {
            return@withContext Result.failure(SecurityException("Only Admin can broadcast team notices"))
        }
        val safeCompanyId = companyId.trim()
            .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
            .orEmpty()
            .take(64)
        val docPath = "$COL_TEAM_NOTICES/$noticeId"
        try {
            val docRef = db.collection(COL_TEAM_NOTICES).document(noticeId)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val data = mutableMapOf<String, Any>(
                    "ownerUid" to ownerUid.take(128),
                    "recipientScope" to record.recipientScope.ifBlank { "ALL" },
                    "targetUserId" to record.targetUserId.take(128),
                    "targetOfficerName" to record.targetOfficerName.take(120),
                    "title" to record.title.trim().ifEmpty { "Team Notice" }.take(200),
                    "message" to record.message.trim().ifEmpty { "Update" }.take(2000),
                    "moduleName" to record.moduleName.trim().take(80),
                    "actorName" to record.actorName.trim().ifEmpty { "User" }.take(120),
                    "actorRole" to record.actorRole.trim().take(60),
                    "actorIsAdmin" to record.actorIsAdmin,
                    "clientCreatedAtMillis" to record.createdAtMillis.coerceAtLeast(1L),
                    "isRead" to record.isRead,
                    "readAtMillis" to if (record.isRead) System.currentTimeMillis() else 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeCompanyId.isNotBlank()) {
                    data["companyId"] = safeCompanyId
                }
                val cleanAssignedEmail = assignedEmail.trim().lowercase(java.util.Locale.US).take(128)
                if (cleanAssignedEmail.isNotBlank()) {
                    data["assignedEmail"] = cleanAssignedEmail
                }
                docRef.set(data).await()
            } else if (record.isRead && existing.getBoolean("isRead") != true) {
                docRef.update(
                    mapOf(
                        "isRead" to true,
                        "readAtMillis" to System.currentTimeMillis(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            unmarkNoticePending(noticeId)
            if (record.isRead) unmarkNoticeReadPending(noticeId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun flushPendingTeamNotices(
        uid: String,
        companyId: String,
        isCloudAdmin: Boolean,
        emailByUserId: Map<String, String>,
        emailByOfficerName: Map<String, String>
    ): Int {
        val pendingIds = getPendingNoticeIds()
        if (pendingIds.isEmpty()) return 0
        var pushed = 0
        for (noticeId in pendingIds) {
            val local = database.appNotificationDao().getById(noticeId)
            if (local == null) {
                unmarkNoticePending(noticeId)
                continue
            }
            val assignedEmail = when {
                local.targetUserId.isNotBlank() -> emailByUserId[local.targetUserId].orEmpty()
                local.targetOfficerName.isNotBlank() ->
                    emailByOfficerName[local.targetOfficerName.trim().lowercase(java.util.Locale.US)].orEmpty()
                else -> ""
            }
            val res = pushTeamNotice(
                record = local.toDomain(),
                ownerUid = uid,
                assignedEmail = assignedEmail,
                isCloudAdmin = isCloudAdmin,
                companyId = companyId
            )
            if (res.isSuccess) pushed++
        }
        val pendingReadIds = getPendingReadNoticeIds().toList()
        if (pendingReadIds.isNotEmpty()) {
            pushTeamNoticeReadStates(pendingReadIds, isOnline = true)
        }
        return pushed
    }

    private suspend fun pullTeamNotices(
        uid: String,
        verifiedEmail: String,
        isCloudAdmin: Boolean,
        companyId: String = "",
        linkedAppUserId: String = ""
    ): Int {
        val cleanCompanyId = companyId.trim()
            .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
            .orEmpty()
        val cleanLinkedUserId = linkedAppUserId.trim()
        val byId = linkedMapOf<String, DocumentSnapshot>()
        if (isCloudAdmin) {
            queryCollection(COL_TEAM_NOTICES, uid, true, companyId = cleanCompanyId)?.documents?.forEach { doc ->
                byId[doc.id] = doc
            }
        } else {
            runCatching {
                val broadcastQuery = if (cleanCompanyId.isNotBlank()) {
                    db.collection(COL_TEAM_NOTICES)
                        .whereEqualTo("companyId", cleanCompanyId)
                        .whereEqualTo("recipientScope", "ALL")
                } else {
                    db.collection(COL_TEAM_NOTICES)
                        .whereEqualTo("recipientScope", "ALL")
                }
                broadcastQuery.get().await().documents.forEach { doc ->
                    byId[doc.id] = doc
                }
            }
            queryCollection(COL_TEAM_NOTICES, uid, false, nonAdminField = "ownerUid", nonAdminValue = uid)?.documents?.forEach { doc ->
                byId[doc.id] = doc
            }
            if (verifiedEmail.isNotBlank()) {
                queryCollection(COL_TEAM_NOTICES, uid, false, nonAdminField = "assignedEmail", nonAdminValue = verifiedEmail)?.documents?.forEach { doc ->
                    byId[doc.id] = doc
                }
            }
            if (cleanCompanyId.isNotBlank() && cleanLinkedUserId.isNotBlank()) {
                runCatching {
                    db.collection(COL_TEAM_NOTICES)
                        .whereEqualTo("companyId", cleanCompanyId)
                        .whereEqualTo("recipientScope", "USER")
                        .whereEqualTo("targetUserId", cleanLinkedUserId)
                        .get()
                        .await()
                        .documents
                        .forEach { doc -> byId[doc.id] = doc }
                }
            }
        }
        val sessionKey = NotificationLocalStateStore.sessionKeyFor(
            isAdmin = isCloudAdmin,
            userId = cleanLinkedUserId
        )
        var count = 0
        applyTeamNoticeDocs(byId.values.toList(), sessionKey = sessionKey) { _ -> count++ }
        return count
    }

    internal suspend fun applyTeamNoticeDocs(
        docs: List<DocumentSnapshot>,
        sessionKey: String = "",
        onInserted: (AppNotificationRecord) -> Unit = {}
    ): Int {
        var count = 0
        val pendingReadIds = getPendingReadNoticeIds()
        for (doc in docs) {
            if (NotificationLocalStateStore.isDismissed(appContext, doc.id, sessionKey)) {
                continue
            }
            val remoteIsRead = doc.getBoolean("isRead") ?: false
            val localPersistedRead = (doc.id in pendingReadIds) ||
                NotificationLocalStateStore.isRead(appContext, doc.id, sessionKey)
            val existing = database.appNotificationDao().getById(doc.id)
            val effectiveRead = remoteIsRead || localPersistedRead || (existing?.isRead == true)
            if (existing == null) {
                val created = doc.getLong("clientCreatedAtMillis") ?: System.currentTimeMillis()
                val entity = AppNotificationEntity(
                    id = doc.id,
                    title = doc.getString("title").orEmpty(),
                    message = doc.getString("message").orEmpty(),
                    moduleName = doc.getString("moduleName").orEmpty(),
                    actorName = doc.getString("actorName").orEmpty(),
                    actorRole = doc.getString("actorRole").orEmpty(),
                    actorIsAdmin = doc.getBoolean("actorIsAdmin") ?: false,
                    recipientScope = doc.getString("recipientScope").orEmpty().ifBlank { "ALL" },
                    targetUserId = doc.getString("targetUserId").orEmpty(),
                    targetOfficerName = doc.getString("targetOfficerName").orEmpty(),
                    isRead = effectiveRead,
                    createdAtMillis = created
                )
                database.appNotificationDao().upsert(entity)
                if (!effectiveRead) {
                    onInserted(entity.toDomain())
                }
                count++
            } else if (effectiveRead && !existing.isRead) {
                database.appNotificationDao().markRead(doc.id)
                count++
            }
        }
        return count
    }

    class RealtimeSyncHandle internal constructor(
        private val registrations: List<ListenerRegistration>,
        private val onStop: () -> Unit = {}
    ) {
        fun stop() {
            registrations.forEach { reg ->
                runCatching { reg.remove() }
            }
            onStop()
        }
    }

    suspend fun startRealtimeListeners(
        scope: CoroutineScope,
        isAdmin: Boolean,
        adminVaultHash: String = "",
        companyId: String = "",
        linkedAppUserId: String = "",
        onCompanyIdSynced: (String) -> Unit = {},
        onCompanyAccountUpdated: suspend (DocumentSnapshot) -> Unit = {},
        onRemoteNotice: (AppNotificationRecord) -> Unit = {},
        onRemoteDataChanged: () -> Unit = {}
    ): RealtimeSyncHandle? = withContext(Dispatchers.IO) {
        val currentUser = runCatching { auth.currentUser }.getOrNull() ?: return@withContext null
        val uid = currentUser.uid
        val claims = readCustomAuthClaims()
        val verifiedEmail = if (currentUser.isEmailVerified) {
            currentUser.email?.trim()?.lowercase(java.util.Locale.US).orEmpty()
        } else ""
        val effectiveCompanyId = resolveEffectiveCompanyId(uid, verifiedEmail, companyId)
        val cleanLinkedUserId = linkedAppUserId.trim()
            .ifBlank { claims["userId"]?.toString()?.trim().orEmpty() }
        if (effectiveCompanyId.isNotBlank()) {
            onCompanyIdSynced(effectiveCompanyId)
        }
        val isCloudAdmin = isAdmin && canActAsCloudAdmin(
            uid = uid,
            email = currentUser.email,
            emailVerified = currentUser.isEmailVerified,
            companyId = effectiveCompanyId
        )
        val resolvedAdminHash = resolveAdminVaultHash(isCloudAdmin, adminVaultHash, effectiveCompanyId)
        val errHandler = CoroutineExceptionHandler { _, throwable ->
            Log.w(TAG, "Realtime sync callback error", throwable)
        }
        val registrations = mutableListOf<ListenerRegistration>()
        val pendingByListener = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

        fun updateTelemetry(
            label: String,
            hasPending: Boolean,
            fromCache: Boolean
        ) {
            pendingByListener[label] = hasPending
            val anyPending = pendingByListener.values.any { it }
            val current = _realtimeTelemetry.value
            val ackMillis = if (!hasPending && !fromCache) {
                System.currentTimeMillis()
            } else {
                current.lastServerAckMillis
            }
            _realtimeTelemetry.value = RealtimeSyncTelemetry(
                isActive = registrations.isNotEmpty(),
                activeListenerCount = registrations.size,
                hasPendingWrites = anyPending,
                isFromCache = fromCache,
                lastServerAckMillis = ackMillis
            )
        }

        fun attachQuery(
            query: Query,
            label: String,
            handler: suspend (List<DocumentSnapshot>) -> Int
        ) {
            runCatching {
                val reg = query.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Realtime listener error ($label): ${error.message}")
                        return@addSnapshotListener
                    }
                    val snap = snapshot ?: return@addSnapshotListener
                    updateTelemetry(
                        label = label,
                        hasPending = snap.metadata.hasPendingWrites(),
                        fromCache = snap.metadata.isFromCache
                    )
                    val docs = snap.documents
                    scope.launch(Dispatchers.IO + errHandler) {
                        val applied = runCatching { handler(docs) }.getOrDefault(0)
                        if (applied > 0) {
                            onRemoteDataChanged()
                        }
                    }
                }
                registrations.add(reg)
            }.onFailure { err ->
                Log.w(TAG, "Could not register listener ($label)", err)
            }
        }

        // Listen to company profile & branding updates in real time
        if (effectiveCompanyId.isNotBlank()) {
            runCatching {
                val reg = db.collection(CloudConfigAndBackupService.COL_COMPANY_ACCOUNTS)
                    .document(effectiveCompanyId)
                    .addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
                        if (error != null || snap == null || !snap.exists()) return@addSnapshotListener
                        updateTelemetry(
                            label = "company_account",
                            hasPending = snap.metadata.hasPendingWrites(),
                            fromCache = snap.metadata.isFromCache
                        )
                        scope.launch(Dispatchers.IO + errHandler) {
                            runCatching { onCompanyAccountUpdated(snap) }
                        }
                    }
                registrations.add(reg)
            }
        }

        fun attachScoped(
            collection: String,
            handler: suspend (List<DocumentSnapshot>) -> Int
        ) {
            if (isCloudAdmin) {
                val q = if (effectiveCompanyId.isNotBlank()) {
                    db.collection(collection).whereEqualTo("companyId", effectiveCompanyId)
                } else {
                    db.collection(collection).whereEqualTo("ownerUid", uid)
                }
                attachQuery(q, "$collection:admin", handler)
            } else {
                attachQuery(
                    db.collection(collection).whereEqualTo("ownerUid", uid),
                    "$collection:owner",
                    handler
                )
                if (verifiedEmail.isNotBlank()) {
                    attachQuery(
                        db.collection(collection).whereEqualTo("assignedEmail", verifiedEmail),
                        "$collection:assigned",
                        handler
                    )
                }
                if (effectiveCompanyId.isNotBlank() && cleanLinkedUserId.isNotBlank()) {
                    attachQuery(
                        db.collection(collection)
                            .whereEqualTo("companyId", effectiveCompanyId)
                            .whereEqualTo("appUserId", cleanLinkedUserId),
                        "$collection:linked_user",
                        handler
                    )
                }
            }
        }

        attachScoped(COL_USER_FORMS) { docs ->
            applyUserFormDocs(docs, isCloudAdmin, resolvedAdminHash, uid, onCompanyIdSynced)
        }
        attachScoped(COL_DEALER_FORMS) { docs -> applyDealerFormDocs(docs) }
        attachScoped(COL_TARGET_SHEETS) { docs -> applyTargetSheetDocs(docs) }
        attachScoped(COL_TRAVELING_SHEETS) { docs -> applyTravelingSheetDocs(docs) }
        attachScoped(COL_OUTSTANDING) { docs -> applyOutstandingDocs(docs) }
        attachScoped(COL_COLLECTIONS) { docs -> applyCollectionDocs(docs) }

        val knownUsersForRt = runCatching { database.userFormDao().getAllSnapshotIncludingDeleted() }.getOrDefault(emptyList())
        val isReviewerRt = isCloudAdmin || isLinkedUserAsm(knownUsersForRt, cleanLinkedUserId)
        val isDispatchRt = isReviewerRt || isLinkedUserDispatch(knownUsersForRt, cleanLinkedUserId)
        if (isReviewerRt && effectiveCompanyId.isNotBlank()) {
            attachQuery(
                db.collection(COL_DAILY_PUNCHES).whereEqualTo("companyId", effectiveCompanyId),
                "$COL_DAILY_PUNCHES:reviewer"
            ) { docs -> applyDailyPunchDocs(docs) }
            attachQuery(
                db.collection(COL_LOCATION_PINS).whereEqualTo("companyId", effectiveCompanyId),
                "$COL_LOCATION_PINS:reviewer"
            ) { docs -> applyLocationPinDocs(docs) }
            attachQuery(
                db.collection(COL_APPROVAL_HISTORY).whereEqualTo("companyId", effectiveCompanyId),
                "$COL_APPROVAL_HISTORY:reviewer"
            ) { docs -> applyApprovalHistoryDocs(docs) }
            attachQuery(
                db.collection(COL_EXPENSES).whereEqualTo("companyId", effectiveCompanyId),
                "$COL_EXPENSES:reviewer"
            ) { docs -> applyExpenseDocs(docs) }
        } else {
            attachScoped(COL_DAILY_PUNCHES) { docs -> applyDailyPunchDocs(docs) }
            attachScoped(COL_LOCATION_PINS) { docs -> applyLocationPinDocs(docs) }
            attachScoped(COL_EXPENSES) { docs -> applyExpenseDocs(docs) }
        }
        if (isDispatchRt && effectiveCompanyId.isNotBlank()) {
            attachQuery(
                db.collection(COL_ORDERS).whereEqualTo("companyId", effectiveCompanyId),
                "$COL_ORDERS:workflow"
            ) { docs -> applyOrderDocs(docs) }
        } else {
            attachScoped(COL_ORDERS) { docs -> applyOrderDocs(docs) }
        }
        if (isCloudAdmin && effectiveCompanyId.isNotBlank()) {
            attachQuery(
                db.collection(COL_USER_LIVE_LOCATIONS).whereEqualTo("companyId", effectiveCompanyId),
                "$COL_USER_LIVE_LOCATIONS:owner"
            ) { docs -> applyLiveLocationDocs(docs) }
        }

        if (isCloudAdmin) {
            val priceQuery = if (effectiveCompanyId.isNotBlank()) {
                db.collection(COL_PRICE_LIST).whereEqualTo("companyId", effectiveCompanyId)
            } else {
                db.collection(COL_PRICE_LIST)
            }
            attachQuery(priceQuery, "$COL_PRICE_LIST:admin") { docs ->
                applyPriceListDocs(docs)
            }
            val conflictQuery = if (effectiveCompanyId.isNotBlank()) {
                db.collection(COL_CONFLICTS).whereEqualTo("companyId", effectiveCompanyId)
            } else {
                db.collection(COL_CONFLICTS)
            }
            attachQuery(conflictQuery, "$COL_CONFLICTS:admin") { docs ->
                applyConflictDocs(docs)
                0
            }
            val noticeQuery = if (effectiveCompanyId.isNotBlank()) {
                db.collection(COL_TEAM_NOTICES).whereEqualTo("companyId", effectiveCompanyId)
            } else {
                db.collection(COL_TEAM_NOTICES)
            }
            val adminNoticeSessionKey = NotificationLocalStateStore.sessionKeyFor(isAdmin = true)
            attachQuery(noticeQuery, "$COL_TEAM_NOTICES:admin") { docs ->
                applyTeamNoticeDocs(docs, sessionKey = adminNoticeSessionKey) { inserted ->
                    if (inserted.recipientScope == "ADMIN" || inserted.recipientScope == "ALL") {
                        onRemoteNotice(inserted)
                    }
                }
            }
        } else {
            val userNoticeSessionKey = NotificationLocalStateStore.sessionKeyFor(isAdmin = false, userId = cleanLinkedUserId)
            val teamPriceQuery = if (effectiveCompanyId.isNotBlank()) {
                db.collection(COL_PRICE_LIST)
                    .whereEqualTo("companyId", effectiveCompanyId)
                    .whereEqualTo("sharedWithTeam", true)
            } else {
                db.collection(COL_PRICE_LIST).whereEqualTo("sharedWithTeam", true)
            }
            attachQuery(teamPriceQuery, "$COL_PRICE_LIST:team") { docs ->
                applyPriceListDocs(docs)
            }
            val teamBroadcastQuery = if (effectiveCompanyId.isNotBlank()) {
                db.collection(COL_TEAM_NOTICES)
                    .whereEqualTo("companyId", effectiveCompanyId)
                    .whereEqualTo("recipientScope", "ALL")
            } else {
                db.collection(COL_TEAM_NOTICES).whereEqualTo("recipientScope", "ALL")
            }
            attachQuery(teamBroadcastQuery, "$COL_TEAM_NOTICES:all") { docs ->
                applyTeamNoticeDocs(docs, sessionKey = userNoticeSessionKey) { onRemoteNotice(it) }
            }
            attachQuery(
                db.collection(COL_TEAM_NOTICES).whereEqualTo("ownerUid", uid),
                "$COL_TEAM_NOTICES:owner"
            ) { docs ->
                applyTeamNoticeDocs(docs, sessionKey = userNoticeSessionKey) { onRemoteNotice(it) }
            }
            if (verifiedEmail.isNotBlank()) {
                attachQuery(
                    db.collection(COL_TEAM_NOTICES).whereEqualTo("assignedEmail", verifiedEmail),
                    "$COL_TEAM_NOTICES:assigned"
                ) { docs ->
                    applyTeamNoticeDocs(docs, sessionKey = userNoticeSessionKey) { onRemoteNotice(it) }
                }
            }
            if (effectiveCompanyId.isNotBlank() && cleanLinkedUserId.isNotBlank()) {
                attachQuery(
                    db.collection(COL_TEAM_NOTICES)
                        .whereEqualTo("companyId", effectiveCompanyId)
                        .whereEqualTo("recipientScope", "USER")
                        .whereEqualTo("targetUserId", cleanLinkedUserId),
                    "$COL_TEAM_NOTICES:linked_user"
                ) { docs ->
                    applyTeamNoticeDocs(docs, sessionKey = userNoticeSessionKey) { onRemoteNotice(it) }
                }
            }
        }

        _realtimeTelemetry.value = RealtimeSyncTelemetry(
            isActive = registrations.isNotEmpty(),
            activeListenerCount = registrations.size,
            hasPendingWrites = false,
            isFromCache = false,
            lastServerAckMillis = _realtimeTelemetry.value.lastServerAckMillis
        )
        RealtimeSyncHandle(registrations) {
            _realtimeTelemetry.value = RealtimeSyncTelemetry()
        }
    }

    // --- Compact JSON Serialization & Photo Sync Helpers ---

    private fun JSONObject.putIfNotBlank(key: String, value: String) {
        if (value.isNotBlank()) put(key, value)
    }

    private fun JSONObject.appendPhotoBase64Compact(photoPath: String, maxPayloadChars: Int = 235_000) {
        if (photoPath.isBlank()) return
        val b64Primary = PhotoStorageHelper.encodeSyncPhotoBase64(photoPath, maxSizePx = 640, maxBytes = 85_000)
        if (b64Primary.isBlank()) return
        put("photoBase64", b64Primary)
        if (toString().length > maxPayloadChars) {
            remove("photoBase64")
            val b64Smaller = PhotoStorageHelper.encodeSyncPhotoBase64(photoPath, maxSizePx = 420, maxBytes = 42_000)
            if (b64Smaller.isNotBlank()) {
                put("photoBase64", b64Smaller)
                if (toString().length > maxPayloadChars) {
                    remove("photoBase64")
                }
            }
        }
    }

    private suspend fun resolveSyncedPhotoPath(
        remoteObj: JSONObject,
        prefix: String,
        existingPath: String
    ): String {
        val ctx = appContext ?: return existingPath
        val b64 = remoteObj.optString("photoBase64")
        if (b64.isBlank()) return existingPath
        return PhotoStorageHelper.saveSyncPhotoFromBase64(ctx, b64, prefix).ifBlank { existingPath }
    }

    fun buildSanitizedUserPayloadJson(
        record: UserFormRecord,
        createdAtMillis: Long,
        updatedAtMillis: Long,
        isCloudAdmin: Boolean,
        adminVaultHash: String,
        adminUid: String,
        companyId: String
    ): String {
        val entity = record.toEntity(
            resolvedId = record.id,
            createdAt = createdAtMillis,
            updatedAt = updatedAtMillis
        )
        return userToJson(
            e = entity,
            isCloudAdmin = isCloudAdmin,
            adminVaultHash = adminVaultHash,
            adminUid = adminUid,
            companyId = companyId
        ).toString()
    }

    fun parseUserFormFromPayloadJson(payloadJson: String): UserFormRecord? {
        if (payloadJson.isBlank()) return null
        val obj = runCatching { JSONObject(payloadJson) }.getOrNull() ?: return null
        return jsonToUser(obj)?.toDomain()
    }

    private fun userToJson(
        e: UserFormEntity,
        isCloudAdmin: Boolean = false,
        adminVaultHash: String = "",
        adminUid: String = "",
        companyId: String = ""
    ) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("companyId", companyId)
        putIfNotBlank("empCode", e.empCode)
        putIfNotBlank("autoCodeLabel", e.autoCodeLabel)
        putIfNotBlank("joiningDate", e.joiningDate)
        putIfNotBlank("fullName", e.fullName)
        putIfNotBlank("designation", e.designation)
        putIfNotBlank("centerHq", e.centerHq)
        putIfNotBlank("systemRole", e.systemRole)
        putIfNotBlank("mobileNo", e.mobileNo)
        putIfNotBlank("altWhatsapp", e.altWhatsapp)
        putIfNotBlank("emailId", e.emailId)
        putIfNotBlank("state", e.state)
        putIfNotBlank("fullAddress", e.fullAddress)
        putIfNotBlank("villageCity", e.villageCity)
        putIfNotBlank("talukaTehsil", e.talukaTehsil)
        putIfNotBlank("district", e.district)
        putIfNotBlank("pinCode", e.pinCode)
        putIfNotBlank("dateOfBirth", e.dateOfBirth)
        putIfNotBlank("aadhaarNo", e.aadhaarNo)
        putIfNotBlank("panCardNo", e.panCardNo)
        putIfNotBlank("bankName", e.bankName)
        putIfNotBlank("bankAddress", e.bankAddress)
        putIfNotBlank("accountNo", e.accountNo)
        putIfNotBlank("ifscCode", e.ifscCode)
        putIfNotBlank("securityCheque", e.securityCheque)
        putIfNotBlank("chequeNo", e.chequeNo)
        putIfNotBlank("loginId", e.loginId)
        val sealScopeId = companyId.trim()
            .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
            ?: adminUid.trim()
        if (isCloudAdmin && adminVaultHash.isNotBlank() && sealScopeId.isNotBlank()) {
            val rawPw = PasswordSecurity.unsealAdminViewPassword(e.password)
            if (rawPw.isNotBlank()) {
                val adminCipher = PasswordSecurity.sealForAdminCloudSync(rawPw, adminVaultHash, sealScopeId)
                putIfNotBlank("adminViewPw", adminCipher)
            }
        }
        putIfNotBlank("accountStatus", e.accountStatus)
        putIfNotBlank("accessMode", e.accessMode)
        putIfNotBlank("allowedModuleIds", e.allowedModuleIds)
        if (e.isOwnerAdmin) put("isOwnerAdmin", true)
        putIfNotBlank("updatedByName", e.updatedByName)
        if (e.isDeleted) put("isDeleted", true)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
        if (!e.isDeleted) appendPhotoBase64Compact(e.photoPath)
    }

    private fun jsonToUser(o: JSONObject): UserFormEntity? {
        val id = o.optString("id")
        if (id.isBlank()) return null
        return UserFormEntity(
            id = id,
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
            password = "",
            passwordHash = o.optString("passwordHash"),
            accountStatus = o.optString("accountStatus", "ACTIVE"),
            accessMode = o.optString("accessMode"),
            allowedModuleIds = o.optString("allowedModuleIds"),
            isOwnerAdmin = o.optBoolean("isOwnerAdmin", false),
            photoPath = "",
            updatedByName = o.optString("updatedByName"),
            isDeleted = o.optBoolean("isDeleted", false),
            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
        )
    }

    private fun dealerToJson(e: DealerFormEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("userId", e.userId)
        putIfNotBlank("center", e.center)
        putIfNotBlank("formDate", e.formDate)
        putIfNotBlank("dealerCode", e.dealerCode)
        putIfNotBlank("village", e.village)
        putIfNotBlank("deposit", e.deposit)
        putIfNotBlank("depositAmount", e.depositAmount)
        putIfNotBlank("depositMode", e.depositMode)
        putIfNotBlank("depositRefNo", e.depositRefNo)
        putIfNotBlank("depositNotes", e.depositNotes)
        putIfNotBlank("firmName", e.firmName)
        putIfNotBlank("proprietorName", e.proprietorName)
        putIfNotBlank("contact", e.contact)
        putIfNotBlank("state", e.state)
        putIfNotBlank("emailId", e.emailId)
        putIfNotBlank("taluka", e.taluka)
        putIfNotBlank("responsiblePerson", e.responsiblePerson)
        putIfNotBlank("responsibleContact", e.responsibleContact)
        putIfNotBlank("aadhaarNo", e.aadhaarNo)
        putIfNotBlank("district", e.district)
        putIfNotBlank("panNo", e.panNo)
        putIfNotBlank("dob", e.dob)
        putIfNotBlank("gstNo", e.gstNo)
        putIfNotBlank("pinCode", e.pinCode)
        putIfNotBlank("bankName", e.bankName)
        putIfNotBlank("bankAddress", e.bankAddress)
        putIfNotBlank("accountNo", e.accountNo)
        putIfNotBlank("ifscCode", e.ifscCode)
        putIfNotBlank("chequeNo", e.chequeNo)
        putIfNotBlank("place", e.place)
        putIfNotBlank("signDateTime", e.signDateTime)
        putIfNotBlank("remarks", e.remarks)
        putIfNotBlank("officerName", e.officerName)
        putIfNotBlank("updatedByName", e.updatedByName)
        if (e.isDeleted) put("isDeleted", true)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
        if (!e.isDeleted) appendPhotoBase64Compact(e.photoPath)
    }

    private fun jsonToDealer(o: JSONObject): DealerFormEntity? {
        val id = o.optString("id")
        if (id.isBlank()) return null
        return DealerFormEntity(
            id = id,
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
            photoPath = "",
            updatedByName = o.optString("updatedByName"),
            isDeleted = o.optBoolean("isDeleted", false),
            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
        )
    }

    private fun targetToJson(e: TargetSheetEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("userId", e.userId)
        putIfNotBlank("docRef", e.docRef)
        putIfNotBlank("officerName", e.officerName)
        putIfNotBlank("centerHq", e.centerHq)
        putIfNotBlank("yearLabel", e.yearLabel)
        if (e.lySaleLakh != 0.0) put("lySaleLakh", e.lySaleLakh)
        if (e.targetLakh != 0.0) put("targetLakh", e.targetLakh)
        if (e.lyOutstdLakh != 0.0) put("lyOutstdLakh", e.lyOutstdLakh)
        if (e.lyCollLakh != 0.0) put("lyCollLakh", e.lyCollLakh)
        if (e.currOutstdLakh != 0.0) put("currOutstdLakh", e.currOutstdLakh)
        put("collTargetPercent", e.collTargetPercent)
        putIfNotBlank("monthsJson", e.monthsJson)
        putIfNotBlank("updatedByName", e.updatedByName)
        if (e.isDeleted) put("isDeleted", true)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToTarget(o: JSONObject): TargetSheetEntity? {
        val id = o.optString("id")
        if (id.isBlank()) return null
        return TargetSheetEntity(
            id = id,
            userId = o.optString("userId"),
            docRef = o.optString("docRef", "BW/TS/2026-27"),
            officerName = o.optString("officerName"),
            centerHq = o.optString("centerHq"),
            yearLabel = o.optString("yearLabel", "2026-27"),
            lySaleLakh = o.optDouble("lySaleLakh", 0.0),
            targetLakh = o.optDouble("targetLakh", 0.0),
            lyOutstdLakh = o.optDouble("lyOutstdLakh", 0.0),
            lyCollLakh = o.optDouble("lyCollLakh", 0.0),
            currOutstdLakh = o.optDouble("currOutstdLakh", 0.0),
            collTargetPercent = o.optDouble("collTargetPercent", 50.0),
            monthsJson = o.optString("monthsJson"),
            updatedByName = o.optString("updatedByName"),
            isDeleted = o.optBoolean("isDeleted", false),
            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
        )
    }

    private fun travelToJson(e: TravelingSheetEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("userId", e.userId)
        putIfNotBlank("officerName", e.officerName)
        putIfNotBlank("designation", e.designation)
        put("monthNumber", e.monthNumber)
        put("yearNumber", e.yearNumber)
        putIfNotBlank("monthYearLabel", e.monthYearLabel)
        putIfNotBlank("daysJson", e.daysJson)
        putIfNotBlank("updatedByName", e.updatedByName)
        if (e.isDeleted) put("isDeleted", true)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
        if (!e.isDeleted) appendPhotoBase64Compact(e.photoPath)
    }

    private fun jsonToTravel(o: JSONObject): TravelingSheetEntity? {
        val id = o.optString("id")
        if (id.isBlank()) return null
        return TravelingSheetEntity(
            id = id,
            userId = o.optString("userId"),
            officerName = o.optString("officerName"),
            designation = o.optString("designation"),
            monthNumber = o.optInt("monthNumber", 1),
            yearNumber = o.optInt("yearNumber", 2026),
            monthYearLabel = o.optString("monthYearLabel"),
            photoPath = "",
            daysJson = o.optString("daysJson"),
            updatedByName = o.optString("updatedByName"),
            isDeleted = o.optBoolean("isDeleted", false),
            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
        )
    }

    private fun priceToJson(e: PriceListItemEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("userId", e.userId)
        putIfNotBlank("srNo", e.srNo)
        putIfNotBlank("productName", e.productName)
        putIfNotBlank("productGrade", e.productGrade)
        putIfNotBlank("packSize", e.packSize)
        if (e.basicRate != 0.0) put("basicRate", e.basicRate)
        if (e.mrp != 0.0) put("mrp", e.mrp)
        if (e.dealerRate != 0.0) put("dealerRate", e.dealerRate)
        if (e.gstPercent != 0.0) put("gstPercent", e.gstPercent)
        putIfNotBlank("category", e.category)
        putIfNotBlank("effectivePeriod", e.effectivePeriod)
        if (e.sortOrder != 0) put("sortOrder", e.sortOrder)
        putIfNotBlank("notes", PriceListMetaCodec.stripMeta(e.notes))
        putIfNotBlank("updatedByName", e.updatedByName)
        if (e.isDeleted) put("isDeleted", true)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun priceSnapToJson(snap: com.google.firebase.firestore.DocumentSnapshot) = JSONObject().apply {
        val decoded = PriceListMetaCodec.decodeSyncNotes(snap.getString("notes").orEmpty())
        put("id", snap.id)
        putIfNotBlank("userId", snap.getString("appUserId").orEmpty())
        putIfNotBlank("srNo", decoded.srNo)
        putIfNotBlank("productName", snap.getString("productName").orEmpty())
        putIfNotBlank("productGrade", decoded.productGrade)
        putIfNotBlank("packSize", snap.getString("packSize").orEmpty())
        if (decoded.basicRate != 0.0) put("basicRate", decoded.basicRate)
        val mrp = snap.getDouble("mrp") ?: 0.0
        if (mrp != 0.0) put("mrp", mrp)
        val dealerRate = snap.getDouble("dealerRate") ?: 0.0
        if (dealerRate != 0.0) put("dealerRate", dealerRate)
        val gst = snap.getDouble("gstPercent") ?: 0.0
        if (gst != 0.0) put("gstPercent", gst)
        putIfNotBlank("category", snap.getString("category").orEmpty())
        putIfNotBlank("effectivePeriod", decoded.effectivePeriod)
        if (decoded.sortOrder != 0) put("sortOrder", decoded.sortOrder)
        putIfNotBlank("notes", decoded.visibleNotes)
        putIfNotBlank("updatedByName", snap.getString("updatedByName").orEmpty())
        if (snap.getBoolean("deleted") == true) put("isDeleted", true)
        put("updatedAtMillis", snap.getLong("clientUpdatedAtMillis") ?: System.currentTimeMillis())
    }

    private fun jsonToPrice(o: JSONObject): PriceListItemEntity? {
        val id = o.optString("id")
        if (id.isBlank()) return null
        val decoded = PriceListMetaCodec.decodeSyncNotes(o.optString("notes"))
        return PriceListItemEntity(
            id = id,
            userId = o.optString("userId"),
            srNo = o.optString("srNo").ifBlank { decoded.srNo },
            productName = o.optString("productName"),
            productGrade = o.optString("productGrade").ifBlank { decoded.productGrade },
            packSize = o.optString("packSize"),
            basicRate = o.optDouble("basicRate", 0.0).takeIf { !it.isNaN() && it > 0.0 } ?: decoded.basicRate,
            mrp = o.optDouble("mrp", 0.0),
            dealerRate = o.optDouble("dealerRate", 0.0),
            gstPercent = o.optDouble("gstPercent", 0.0),
            category = o.optString("category"),
            effectivePeriod = o.optString("effectivePeriod").ifBlank { decoded.effectivePeriod },
            sortOrder = o.optInt("sortOrder", decoded.sortOrder),
            notes = decoded.visibleNotes,
            updatedByName = o.optString("updatedByName"),
            isDeleted = o.optBoolean("isDeleted", false),
            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
        )
    }

    private fun outstandingToJson(e: OutstandingItemEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("userId", e.userId)
        putIfNotBlank("dealerName", e.dealerName)
        putIfNotBlank("mobileNumber", e.mobileNumber)
        if (e.outstandingAmount != 0.0) put("outstandingAmount", e.outstandingAmount)
        if (e.needsReview) put("needsReview", true)
        putIfNotBlank("reviewNote", e.reviewNote)
        putIfNotBlank("updatedByName", e.updatedByName)
        if (e.isDeleted) put("isDeleted", true)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun outstandingSnapToJson(snap: com.google.firebase.firestore.DocumentSnapshot) = JSONObject().apply {
        put("id", snap.id)
        put("userId", snap.getString("appUserId").orEmpty())
        put("dealerName", snap.getString("dealerName").orEmpty())
        put("mobileNumber", snap.getString("mobileNumber").orEmpty())
        put("outstandingAmount", snap.getDouble("outstandingAmount") ?: 0.0)
        put("needsReview", snap.getBoolean("needsReview") ?: false)
        put("reviewNote", snap.getString("reviewNote").orEmpty())
        put("updatedByName", snap.getString("updatedByName").orEmpty())
        put("isDeleted", snap.getBoolean("deleted") ?: false)
        put("updatedAtMillis", snap.getLong("clientUpdatedAtMillis") ?: System.currentTimeMillis())
    }

    private fun jsonToOutstanding(o: JSONObject): OutstandingItemEntity? {
        val id = o.optString("id")
        if (id.isBlank()) return null
        return OutstandingItemEntity(
            id = id,
            userId = o.optString("userId"),
            dealerName = o.optString("dealerName"),
            mobileNumber = o.optString("mobileNumber"),
            outstandingAmount = o.optDouble("outstandingAmount", 0.0),
            needsReview = o.optBoolean("needsReview", false),
            reviewNote = o.optString("reviewNote"),
            updatedByName = o.optString("updatedByName"),
            isDeleted = o.optBoolean("isDeleted", false),
            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
        )
    }

    private fun isLinkedUserAsm(knownUsers: List<UserFormEntity>, linkedAppUserId: String): Boolean {
        val cleanId = linkedAppUserId.trim()
        if (cleanId.isEmpty()) return false
        val matched = knownUsers.firstOrNull { it.id == cleanId } ?: return false
        val role = matched.designation.ifBlank { matched.systemRole }.trim().lowercase(java.util.Locale.US)
        return role == "asm" || role.contains("asm") || role.contains("area sales manager")
    }

    private fun isLinkedUserDispatch(knownUsers: List<UserFormEntity>, linkedAppUserId: String): Boolean {
        val cleanId = linkedAppUserId.trim()
        if (cleanId.isEmpty()) return false
        val matched = knownUsers.firstOrNull { it.id == cleanId } ?: return false
        return OperationsAccessHelper.isDispatchRole(matched.designation.ifBlank { matched.systemRole })
    }

    private suspend fun pullCollectionReceipts(
        uid: String,
        verifiedEmail: String,
        isCloudAdmin: Boolean,
        companyId: String,
        linkedAppUserId: String
    ): Int {
        val docs = queryUserScopedDocs(COL_COLLECTIONS, uid, verifiedEmail, isCloudAdmin, companyId, linkedAppUserId)
        return applyCollectionDocs(docs)
    }

    private suspend fun applyCollectionDocs(docs: List<DocumentSnapshot>): Int {
        var count = 0
        for (doc in docs) {
            val payload = doc.getString("payloadJson") ?: continue
            val remoteUpdated = doc.getLong("clientUpdatedAtMillis") ?: 0L
            val remoteOwnerUid = doc.getString("ownerUid").orEmpty()
            val deleted = doc.getBoolean("deleted") ?: false
            val obj = runCatching { JSONObject(payload) }.getOrNull() ?: continue
            val parsed = jsonToCollection(obj) ?: continue
            val local = database.collectionReceiptDao().getById(doc.id)
            if (local == null ||
                remoteUpdated > local.updatedAtMillis ||
                (local.syncStatus == SyncStatusCatalog.SYNCED && remoteUpdated > 0L && remoteUpdated != local.syncedAtMillis)
            ) {
                database.collectionReceiptDao().upsert(
                    parsed.copy(
                        id = doc.id,
                        receiptPhotoPath = local?.receiptPhotoPath.orEmpty(),
                        ownerUid = remoteOwnerUid,
                        isDeleted = deleted,
                        syncStatus = SyncStatusCatalog.SYNCED,
                        syncError = "",
                        syncedAtMillis = remoteUpdated,
                        updatedAtMillis = maxOf(parsed.updatedAtMillis, remoteUpdated)
                    )
                )
                count++
            }
        }
        return count
    }

    private suspend fun pullDailyPunchLogs(
        uid: String,
        verifiedEmail: String,
        canReadCompanyAll: Boolean,
        companyId: String,
        linkedAppUserId: String
    ): Int {
        val docs = queryUserScopedDocs(COL_DAILY_PUNCHES, uid, verifiedEmail, canReadCompanyAll, companyId, linkedAppUserId)
        return applyDailyPunchDocs(docs)
    }

    private suspend fun applyDailyPunchDocs(docs: List<DocumentSnapshot>): Int {
        var count = 0
        for (doc in docs) {
            val remoteUpdated = doc.getLong("clientUpdatedAtMillis") ?: 0L
            val deleted = doc.getBoolean("deleted") ?: false
            val local = database.dailyPunchLogDao().getById(doc.id)
            if (local != null &&
                local.status == PunchApprovalStatus.APPROVED &&
                local.isLocked &&
                !deleted &&
                (remoteUpdated <= local.updatedAtMillis || remoteUpdated == local.syncedAtMillis)
            ) {
                continue
            }
            val payload = doc.getString("payloadJson") ?: continue
            val remoteOwnerUid = doc.getString("ownerUid").orEmpty()
            val obj = runCatching { JSONObject(payload) }.getOrNull() ?: continue
            val parsed = jsonToDailyPunch(obj) ?: continue
            if (local == null ||
                remoteUpdated > local.updatedAtMillis ||
                (local.syncStatus == SyncStatusCatalog.SYNCED && remoteUpdated > 0L && remoteUpdated != local.syncedAtMillis)
            ) {
                database.dailyPunchLogDao().upsert(
                    parsed.copy(
                        id = doc.id,
                        openingPhotoPath = local?.openingPhotoPath.orEmpty(),
                        closingPhotoPath = local?.closingPhotoPath.orEmpty(),
                        billPhotoPath = local?.billPhotoPath.orEmpty(),
                        ownerUid = remoteOwnerUid,
                        isDeleted = deleted,
                        syncStatus = SyncStatusCatalog.SYNCED,
                        syncError = "",
                        syncedAtMillis = remoteUpdated,
                        updatedAtMillis = maxOf(parsed.updatedAtMillis, remoteUpdated)
                    )
                )
                count++
            }
        }
        return count
    }

    private suspend fun pullLocationPins(
        uid: String,
        verifiedEmail: String,
        canReadCompanyAll: Boolean,
        companyId: String,
        linkedAppUserId: String
    ): Int {
        val docs = queryUserScopedDocs(COL_LOCATION_PINS, uid, verifiedEmail, canReadCompanyAll, companyId, linkedAppUserId)
        return applyLocationPinDocs(docs)
    }

    private suspend fun applyLocationPinDocs(docs: List<DocumentSnapshot>): Int {
        var count = 0
        for (doc in docs) {
            val payload = doc.getString("payloadJson") ?: continue
            val remoteUpdated = doc.getLong("clientUpdatedAtMillis") ?: 0L
            val remoteOwnerUid = doc.getString("ownerUid").orEmpty()
            val deleted = doc.getBoolean("deleted") ?: false
            val obj = runCatching { JSONObject(payload) }.getOrNull() ?: continue
            val parsed = jsonToLocationPin(obj) ?: continue
            val local = database.independentLocationPinDao().getById(doc.id)
            if (local == null ||
                remoteUpdated > local.updatedAtMillis ||
                (local.syncStatus == SyncStatusCatalog.SYNCED && remoteUpdated > 0L && remoteUpdated != local.syncedAtMillis)
            ) {
                database.independentLocationPinDao().upsert(
                    parsed.copy(
                        id = doc.id,
                        photoPath = local?.photoPath.orEmpty().ifBlank { parsed.photoPath },
                        ownerUid = remoteOwnerUid,
                        isDeleted = deleted,
                        syncStatus = SyncStatusCatalog.SYNCED,
                        syncError = "",
                        syncedAtMillis = remoteUpdated,
                        updatedAtMillis = maxOf(parsed.updatedAtMillis, remoteUpdated)
                    )
                )
                count++
            }
        }
        return count
    }

    private suspend fun pushApprovalHistory(
        log: ApprovalHistoryEntity,
        uid: String,
        companyId: String,
        linkedAppUserId: String
    ): Result<Unit> {
        val safeCompanyId = companyId.trim().takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }.orEmpty().take(64)
        return try {
            val ref = db.collection(COL_APPROVAL_HISTORY).document(log.id)
            if (!ref.get().await().exists()) {
                val data = mutableMapOf<String, Any>(
                    "ownerUid" to uid.take(128),
                    "appUserId" to log.actorUserId.ifBlank { linkedAppUserId }.take(128),
                    "targetRecordId" to log.targetRecordId.take(128),
                    "entityType" to log.entityType.take(40),
                    "officerName" to log.officerName.take(120),
                    "workDateKey" to log.workDateKey.take(24),
                    "action" to log.action.take(40),
                    "actorUserId" to log.actorUserId.take(128),
                    "actorName" to log.actorName.ifBlank { "Officer" }.take(120),
                    "actorRole" to log.actorRole.take(60),
                    "remarks" to log.remarks.take(500),
                    "clientCreatedAtMillis" to log.createdAtMillis.coerceAtLeast(1L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeCompanyId.isNotBlank()) data["companyId"] = safeCompanyId
                ref.set(data).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun pullApprovalHistoryLogs(
        uid: String,
        canReadCompanyAll: Boolean,
        companyId: String,
        linkedAppUserId: String
    ): Int {
        val docs = queryUserScopedDocs(COL_APPROVAL_HISTORY, uid, "", canReadCompanyAll, companyId, linkedAppUserId)
        return applyApprovalHistoryDocs(docs)
    }

    private suspend fun applyApprovalHistoryDocs(docs: List<DocumentSnapshot>): Int {
        var count = 0
        for (doc in docs) {
            if (database.approvalHistoryDao().getById(doc.id) == null) {
                database.approvalHistoryDao().insertImmutable(
                    ApprovalHistoryEntity(
                        id = doc.id,
                        targetRecordId = doc.getString("targetRecordId").orEmpty(),
                        entityType = doc.getString("entityType").orEmpty().ifBlank { "DAILY_PUNCH" },
                        officerName = doc.getString("officerName").orEmpty(),
                        workDateKey = doc.getString("workDateKey").orEmpty(),
                        action = doc.getString("action").orEmpty(),
                        actorUserId = doc.getString("actorUserId").orEmpty(),
                        actorName = doc.getString("actorName").orEmpty(),
                        actorRole = doc.getString("actorRole").orEmpty(),
                        remarks = doc.getString("remarks").orEmpty(),
                        createdAtMillis = doc.getLong("clientCreatedAtMillis") ?: System.currentTimeMillis(),
                        syncStatus = SyncStatusCatalog.SYNCED
                    )
                )
                count++
            }
        }
        return count
    }

    private suspend fun pushLiveLocation(
        loc: UserLiveLocationEntity,
        uid: String,
        companyId: String
    ): Result<Unit> {
        val safeCompanyId = companyId.trim().takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }.orEmpty().take(64)
        val docId = loc.userId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120).ifBlank { uid }
        return try {
            val ref = db.collection(COL_USER_LIVE_LOCATIONS).document(docId)
            val snap = ref.get().await()
            val payload = mutableMapOf<String, Any>(
                "ownerUid" to uid.take(128),
                "appUserId" to loc.userId.take(128),
                "fullName" to loc.fullName.take(120),
                "designation" to loc.designation.take(60),
                "latitude" to loc.latitude,
                "longitude" to loc.longitude,
                "accuracyMeters" to loc.accuracyMeters.toDouble(),
                "addressHint" to loc.addressHint.take(300),
                "clientUpdatedAtMillis" to loc.updatedAtMillis.coerceAtLeast(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safeCompanyId.isNotBlank()) payload["companyId"] = safeCompanyId
            if (!snap.exists()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                ref.set(payload).await()
            } else {
                payload.remove("ownerUid")
                payload.remove("companyId")
                ref.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun pullLiveLocations(uid: String, companyId: String): Int {
        val snap = queryCollection(COL_USER_LIVE_LOCATIONS, uid, true, companyId = companyId) ?: return 0
        return applyLiveLocationDocs(snap.documents)
    }

    private suspend fun applyLiveLocationDocs(docs: List<DocumentSnapshot>): Int {
        var count = 0
        for (doc in docs) {
            val userId = doc.getString("appUserId").orEmpty().ifBlank { doc.id }
            val remoteUpdated = doc.getLong("clientUpdatedAtMillis") ?: 0L
            val local = database.userLiveLocationDao().getById(userId)
            if (local == null || remoteUpdated > local.updatedAtMillis) {
                database.userLiveLocationDao().upsert(
                    UserLiveLocationEntity(
                        userId = userId,
                        fullName = doc.getString("fullName").orEmpty(),
                        designation = doc.getString("designation").orEmpty(),
                        latitude = doc.getDouble("latitude") ?: 0.0,
                        longitude = doc.getDouble("longitude") ?: 0.0,
                        accuracyMeters = (doc.getDouble("accuracyMeters") ?: 0.0).toFloat(),
                        addressHint = doc.getString("addressHint").orEmpty(),
                        updatedAtMillis = remoteUpdated,
                        syncStatus = SyncStatusCatalog.SYNCED
                    )
                )
                count++
            }
        }
        return count
    }

    private fun collectionToJson(e: CollectionReceiptEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("companyId", e.companyId)
        putIfNotBlank("userId", e.userId)
        putIfNotBlank("outstandingItemId", e.outstandingItemId)
        putIfNotBlank("dealerName", e.dealerName)
        putIfNotBlank("mobileNumber", e.mobileNumber)
        put("previousOutstanding", e.previousOutstanding)
        put("collectedAmount", e.collectedAmount)
        put("remainingOutstanding", e.remainingOutstanding)
        putIfNotBlank("paymentMode", e.paymentMode)
        putIfNotBlank("referenceNo", e.referenceNo)
        putIfNotBlank("remarks", e.remarks)
        putIfNotBlank("collectedDateTime", e.collectedDateTime)
        putIfNotBlank("collectedByName", e.collectedByName)
        if (e.isDeleted) put("isDeleted", true)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToCollection(o: JSONObject): CollectionReceiptEntity? {
        val id = o.optString("id")
        if (id.isBlank()) return null
        return CollectionReceiptEntity(
            id = id,
            companyId = o.optString("companyId"),
            userId = o.optString("userId"),
            outstandingItemId = o.optString("outstandingItemId"),
            dealerName = o.optString("dealerName"),
            mobileNumber = o.optString("mobileNumber"),
            previousOutstanding = o.optDouble("previousOutstanding", 0.0),
            collectedAmount = o.optDouble("collectedAmount", 0.0),
            remainingOutstanding = o.optDouble("remainingOutstanding", 0.0),
            paymentMode = o.optString("paymentMode", "Cash"),
            referenceNo = o.optString("referenceNo"),
            remarks = o.optString("remarks"),
            collectedDateTime = o.optString("collectedDateTime"),
            collectedByName = o.optString("collectedByName"),
            isDeleted = o.optBoolean("isDeleted", false),
            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
        )
    }

    private fun dailyPunchToJson(e: DailyPunchLogEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("userId", e.userId)
        putIfNotBlank("officerName", e.officerName)
        putIfNotBlank("designation", e.designation)
        putIfNotBlank("workDateKey", e.workDateKey)
        putIfNotBlank("dateLabel", e.dateLabel)
        putIfNotBlank("routePlaces", e.routePlaces)
        put("openingKm", e.openingKm)
        put("openingLat", e.openingLat)
        put("openingLng", e.openingLng)
        put("openingTimeMillis", e.openingTimeMillis)
        put("closingKm", e.closingKm)
        put("closingLat", e.closingLat)
        put("closingLng", e.closingLng)
        put("closingTimeMillis", e.closingTimeMillis)
        put("totalKm", e.totalKm)
        put("travelExpenseAmount", e.travelExpenseAmount)
        put("otherExpenseAmount", e.otherExpenseAmount)
        putIfNotBlank("expenseType", e.expenseType)
        putIfNotBlank("status", e.status)
        put("isLocked", e.isLocked)
        if (e.missedUnlockRequested) put("missedUnlockRequested", true)
        putIfNotBlank("reviewedByName", e.reviewedByName)
        putIfNotBlank("reviewedByRole", e.reviewedByRole)
        put("reviewedAtMillis", e.reviewedAtMillis)
        putIfNotBlank("reviewRemark", e.reviewRemark)
        putIfNotBlank("updatedByName", e.updatedByName)
        if (e.isDeleted) put("isDeleted", true)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToDailyPunch(o: JSONObject): DailyPunchLogEntity? {
        val id = o.optString("id")
        if (id.isBlank()) return null
        return DailyPunchLogEntity(
            id = id,
            userId = o.optString("userId"),
            officerName = o.optString("officerName"),
            designation = o.optString("designation"),
            workDateKey = o.optString("workDateKey"),
            dateLabel = o.optString("dateLabel"),
            routePlaces = o.optString("routePlaces"),
            openingKm = o.optInt("openingKm", 0),
            openingLat = o.optDouble("openingLat", 0.0),
            openingLng = o.optDouble("openingLng", 0.0),
            openingTimeMillis = o.optLong("openingTimeMillis", 0L),
            closingKm = o.optInt("closingKm", 0),
            closingLat = o.optDouble("closingLat", 0.0),
            closingLng = o.optDouble("closingLng", 0.0),
            closingTimeMillis = o.optLong("closingTimeMillis", 0L),
            totalKm = o.optInt("totalKm", 0),
            travelExpenseAmount = o.optDouble("travelExpenseAmount", 0.0),
            otherExpenseAmount = o.optDouble("otherExpenseAmount", 0.0),
            expenseType = o.optString("expenseType", ExpenseCategory.FUEL),
            status = o.optString("status", PunchApprovalStatus.OPEN),
            isLocked = o.optBoolean("isLocked", false),
            missedUnlockRequested = o.optBoolean("missedUnlockRequested", false),
            reviewedByName = o.optString("reviewedByName"),
            reviewedByRole = o.optString("reviewedByRole"),
            reviewedAtMillis = o.optLong("reviewedAtMillis", 0L),
            reviewRemark = o.optString("reviewRemark"),
            updatedByName = o.optString("updatedByName"),
            isDeleted = o.optBoolean("isDeleted", false),
            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
        )
    }

    private fun locationPinToJson(e: IndependentLocationPinEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("userId", e.userId)
        putIfNotBlank("shopName", e.shopName)
        putIfNotBlank("proprietorName", e.proprietorName)
        putIfNotBlank("licenseGstNo", e.licenseGstNo)
        putIfNotBlank("mobileNumber", e.mobileNumber)
        putIfNotBlank("extraMobileNumbers", e.extraMobileNumbers)
        putIfNotBlank("responsibleName", e.responsibleName)
        putIfNotBlank("responsibleMobile", e.responsibleMobile)
        putIfNotBlank("employeeName", e.employeeName)
        putIfNotBlank("employeeMobile", e.employeeMobile)
        if (e.isSubBranch) put("isSubBranch", true)
        putIfNotBlank("mainDealerName", e.mainDealerName)
        putIfNotBlank("country", e.country)
        putIfNotBlank("state", e.state)
        putIfNotBlank("village", e.village)
        putIfNotBlank("taluka", e.taluka)
        putIfNotBlank("district", e.district)
        putIfNotBlank("pinCode", e.pinCode)
        putIfNotBlank("notes", e.notes)
        put("latitude", e.latitude)
        put("longitude", e.longitude)
        put("accuracyMeters", e.accuracyMeters.toDouble())
        putIfNotBlank("capturedByName", e.capturedByName)
        putIfNotBlank("capturedByDesignation", e.capturedByDesignation)
        if (e.isDeleted) put("isDeleted", true)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToLocationPin(o: JSONObject): IndependentLocationPinEntity? {
        val id = o.optString("id")
        if (id.isBlank()) return null
        return IndependentLocationPinEntity(
            id = id,
            userId = o.optString("userId"),
            shopName = o.optString("shopName"),
            proprietorName = o.optString("proprietorName"),
            licenseGstNo = o.optString("licenseGstNo"),
            mobileNumber = o.optString("mobileNumber"),
            extraMobileNumbers = o.optString("extraMobileNumbers"),
            responsibleName = o.optString("responsibleName"),
            responsibleMobile = o.optString("responsibleMobile"),
            employeeName = o.optString("employeeName"),
            employeeMobile = o.optString("employeeMobile"),
            isSubBranch = o.optBoolean("isSubBranch", false),
            mainDealerName = o.optString("mainDealerName"),
            country = o.optString("country").ifBlank { "India" },
            state = o.optString("state").ifBlank { "Maharashtra" },
            village = o.optString("village"),
            taluka = o.optString("taluka"),
            district = o.optString("district"),
            pinCode = o.optString("pinCode"),
            notes = o.optString("notes"),
            latitude = o.optDouble("latitude", 0.0),
            longitude = o.optDouble("longitude", 0.0),
            accuracyMeters = o.optDouble("accuracyMeters", 0.0).toFloat(),
            capturedByName = o.optString("capturedByName"),
            capturedByDesignation = o.optString("capturedByDesignation"),
            isDeleted = o.optBoolean("isDeleted", false),
            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
        )
    }

    private suspend fun pullExpenses(
        uid: String,
        verifiedEmail: String,
        canReadCompanyAll: Boolean,
        companyId: String,
        linkedAppUserId: String
    ): Int {
        val docs = queryUserScopedDocs(COL_EXPENSES, uid, verifiedEmail, canReadCompanyAll, companyId, linkedAppUserId)
        return applyExpenseDocs(docs)
    }

    private suspend fun applyExpenseDocs(docs: List<DocumentSnapshot>): Int {
        var count = 0
        for (doc in docs) {
            val remoteUpdated = doc.getLong("clientUpdatedAtMillis") ?: 0L
            val deleted = doc.getBoolean("deleted") ?: false
            val local = database.expenseEntryDao().getById(doc.id)
            if (local != null &&
                (local.status == ExpenseApprovalStatus.APPROVED || local.status == ExpenseApprovalStatus.AUTO_APPROVED) &&
                !deleted &&
                (remoteUpdated <= local.updatedAtMillis || remoteUpdated == local.syncedAtMillis)
            ) {
                continue
            }
            val payload = doc.getString("payloadJson") ?: continue
            val remoteOwnerUid = doc.getString("ownerUid").orEmpty()
            val obj = runCatching { JSONObject(payload) }.getOrNull() ?: continue
            val parsed = jsonToExpense(obj) ?: continue
            if (local == null ||
                remoteUpdated > local.updatedAtMillis ||
                (local.syncStatus == SyncStatusCatalog.SYNCED && remoteUpdated > 0L && remoteUpdated != local.syncedAtMillis)
            ) {
                database.expenseEntryDao().upsert(
                    parsed.copy(
                        id = doc.id,
                        billPhotoPath = local?.billPhotoPath.orEmpty(),
                        ownerUid = remoteOwnerUid,
                        isDeleted = deleted,
                        syncStatus = SyncStatusCatalog.SYNCED,
                        syncError = "",
                        syncedAtMillis = remoteUpdated,
                        updatedAtMillis = maxOf(parsed.updatedAtMillis, remoteUpdated)
                    )
                )
                count++
            }
        }
        return count
    }

    private suspend fun pullOrders(
        uid: String,
        verifiedEmail: String,
        canReadCompanyAll: Boolean,
        companyId: String,
        linkedAppUserId: String
    ): Int {
        val docs = queryUserScopedDocs(COL_ORDERS, uid, verifiedEmail, canReadCompanyAll, companyId, linkedAppUserId)
        return applyOrderDocs(docs)
    }

    private suspend fun applyOrderDocs(docs: List<DocumentSnapshot>): Int {
        var count = 0
        for (doc in docs) {
            val payload = doc.getString("payloadJson") ?: continue
            val remoteUpdated = doc.getLong("clientUpdatedAtMillis") ?: 0L
            val remoteOwnerUid = doc.getString("ownerUid").orEmpty()
            val deleted = doc.getBoolean("deleted") ?: false
            val obj = runCatching { JSONObject(payload) }.getOrNull() ?: continue
            val parsed = jsonToOrder(obj) ?: continue
            val local = database.orderDao().getById(doc.id)
            if (local == null ||
                remoteUpdated > local.updatedAtMillis ||
                (local.syncStatus == SyncStatusCatalog.SYNCED && remoteUpdated > 0L && remoteUpdated != local.syncedAtMillis)
            ) {
                database.orderDao().upsert(
                    parsed.copy(
                        id = doc.id,
                        ownerUid = remoteOwnerUid,
                        isDeleted = deleted,
                        syncStatus = SyncStatusCatalog.SYNCED,
                        syncError = "",
                        syncedAtMillis = remoteUpdated,
                        updatedAtMillis = maxOf(parsed.updatedAtMillis, remoteUpdated)
                    )
                )
                count++
            }
        }
        return count
    }

    private fun expenseToJson(e: ExpenseEntryEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("dailyPunchLogId", e.dailyPunchLogId)
        putIfNotBlank("companyId", e.companyId)
        putIfNotBlank("userId", e.userId)
        putIfNotBlank("officerName", e.officerName)
        putIfNotBlank("designation", e.designation)
        putIfNotBlank("workDateKey", e.workDateKey)
        putIfNotBlank("dateLabel", e.dateLabel)
        putIfNotBlank("expenseCategory", e.expenseCategory)
        put("totalKm", e.totalKm)
        put("travelAmount", e.travelAmount)
        put("otherAmount", e.otherAmount)
        put("totalAmount", e.totalAmount)
        putIfNotBlank("status", e.status)
        putIfNotBlank("paymentStatus", e.paymentStatus)
        if (e.paidAtMillis != 0L) put("paidAtMillis", e.paidAtMillis)
        putIfNotBlank("paidByName", e.paidByName)
        putIfNotBlank("policyNote", e.policyNote)
        putIfNotBlank("reviewedByName", e.reviewedByName)
        putIfNotBlank("reviewedByRole", e.reviewedByRole)
        put("reviewedAtMillis", e.reviewedAtMillis)
        putIfNotBlank("reviewRemark", e.reviewRemark)
        putIfNotBlank("updatedByName", e.updatedByName)
        if (e.isDeleted) put("isDeleted", true)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToExpense(o: JSONObject): ExpenseEntryEntity? {
        val id = o.optString("id")
        if (id.isBlank()) return null
        return ExpenseEntryEntity(
            id = id,
            dailyPunchLogId = o.optString("dailyPunchLogId"),
            companyId = o.optString("companyId"),
            userId = o.optString("userId"),
            officerName = o.optString("officerName"),
            designation = o.optString("designation"),
            workDateKey = o.optString("workDateKey"),
            dateLabel = o.optString("dateLabel"),
            expenseCategory = o.optString("expenseCategory", ExpenseCategory.FUEL),
            totalKm = o.optInt("totalKm", 0),
            travelAmount = o.optDouble("travelAmount", 0.0),
            otherAmount = o.optDouble("otherAmount", 0.0),
            totalAmount = o.optDouble("totalAmount", 0.0),
            status = o.optString("status", ExpenseApprovalStatus.PENDING),
            paymentStatus = o.optString("paymentStatus", ExpensePaymentStatus.UNPAID).ifBlank { ExpensePaymentStatus.UNPAID },
            paidAtMillis = o.optLong("paidAtMillis", 0L),
            paidByName = o.optString("paidByName"),
            policyNote = o.optString("policyNote"),
            reviewedByName = o.optString("reviewedByName"),
            reviewedByRole = o.optString("reviewedByRole"),
            reviewedAtMillis = o.optLong("reviewedAtMillis", 0L),
            reviewRemark = o.optString("reviewRemark"),
            updatedByName = o.optString("updatedByName"),
            isDeleted = o.optBoolean("isDeleted", false),
            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
        )
    }

    private fun orderToJson(e: OrderEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("orderNo", e.orderNo)
        putIfNotBlank("companyId", e.companyId)
        putIfNotBlank("userId", e.userId)
        putIfNotBlank("officerName", e.officerName)
        putIfNotBlank("officerDesignation", e.officerDesignation)
        putIfNotBlank("dealerId", e.dealerId)
        putIfNotBlank("dealerName", e.dealerName)
        putIfNotBlank("dealerMobile", e.dealerMobile)
        putIfNotBlank("dealerVillage", e.dealerVillage)
        putIfNotBlank("itemsJson", e.itemsJson)
        putIfNotBlank("itemsSummary", e.itemsSummary)
        put("subtotalAmount", e.subtotalAmount)
        put("gstAmount", e.gstAmount)
        put("totalAmount", e.totalAmount)
        putIfNotBlank("orderNotes", e.orderNotes)
        putIfNotBlank("status", e.status)
        putIfNotBlank("approvedByName", e.approvedByName)
        put("approvedAtMillis", e.approvedAtMillis)
        putIfNotBlank("approvalRemark", e.approvalRemark)
        put("packingBoxes", e.packingBoxes)
        put("packingWeightKg", e.packingWeightKg)
        putIfNotBlank("packingNotes", e.packingNotes)
        putIfNotBlank("packedByName", e.packedByName)
        put("packedAtMillis", e.packedAtMillis)
        putIfNotBlank("lrDocketNo", e.lrDocketNo)
        putIfNotBlank("transporterName", e.transporterName)
        putIfNotBlank("vehicleNo", e.vehicleNo)
        putIfNotBlank("dispatchNotes", e.dispatchNotes)
        putIfNotBlank("dispatchedByName", e.dispatchedByName)
        put("dispatchedAtMillis", e.dispatchedAtMillis)
        putIfNotBlank("deliveredToName", e.deliveredToName)
        putIfNotBlank("deliveryNotes", e.deliveryNotes)
        putIfNotBlank("deliveredByName", e.deliveredByName)
        put("deliveredAtMillis", e.deliveredAtMillis)
        putIfNotBlank("updatedByName", e.updatedByName)
        if (e.isDeleted) put("isDeleted", true)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToOrder(o: JSONObject): OrderEntity? {
        val id = o.optString("id")
        if (id.isBlank()) return null
        return OrderEntity(
            id = id,
            orderNo = o.optString("orderNo"),
            companyId = o.optString("companyId"),
            userId = o.optString("userId"),
            officerName = o.optString("officerName"),
            officerDesignation = o.optString("officerDesignation"),
            dealerId = o.optString("dealerId"),
            dealerName = o.optString("dealerName"),
            dealerMobile = o.optString("dealerMobile"),
            dealerVillage = o.optString("dealerVillage"),
            itemsJson = o.optString("itemsJson", "[]"),
            itemsSummary = o.optString("itemsSummary"),
            subtotalAmount = o.optDouble("subtotalAmount", 0.0),
            gstAmount = o.optDouble("gstAmount", 0.0),
            totalAmount = o.optDouble("totalAmount", 0.0),
            orderNotes = o.optString("orderNotes"),
            status = o.optString("status", OrderStatus.SUBMITTED),
            approvedByName = o.optString("approvedByName"),
            approvedAtMillis = o.optLong("approvedAtMillis", 0L),
            approvalRemark = o.optString("approvalRemark"),
            packingBoxes = o.optInt("packingBoxes", 0),
            packingWeightKg = o.optDouble("packingWeightKg", 0.0),
            packingNotes = o.optString("packingNotes"),
            packedByName = o.optString("packedByName"),
            packedAtMillis = o.optLong("packedAtMillis", 0L),
            lrDocketNo = o.optString("lrDocketNo"),
            transporterName = o.optString("transporterName"),
            vehicleNo = o.optString("vehicleNo"),
            dispatchNotes = o.optString("dispatchNotes"),
            dispatchedByName = o.optString("dispatchedByName"),
            dispatchedAtMillis = o.optLong("dispatchedAtMillis", 0L),
            deliveredToName = o.optString("deliveredToName"),
            deliveryNotes = o.optString("deliveryNotes"),
            deliveredByName = o.optString("deliveredByName"),
            deliveredAtMillis = o.optLong("deliveredAtMillis", 0L),
            updatedByName = o.optString("updatedByName"),
            isDeleted = o.optBoolean("isDeleted", false),
            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
        )
    }
}
