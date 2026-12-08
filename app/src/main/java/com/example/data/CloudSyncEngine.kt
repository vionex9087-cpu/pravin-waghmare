package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.util.PasswordSecurity
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
            if (FirebaseApp.getApps(ctx).isEmpty()) {
                runCatching { FirebaseApp.initializeApp(ctx) }
            }
            FirebaseFirestore.getInstance(
                ctx.getString(R.string.firestore_database_id)
            )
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
        private const val PREFS_PENDING_NOTICES = "blackworm_pending_notices"
        private const val KEY_PENDING_NOTICE_IDS = "pending_notice_ids"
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

    private suspend fun resolveAdminVaultHash(isCloudAdmin: Boolean, providedHash: String): String {
        if (!isCloudAdmin) return ""
        val direct = providedHash.trim()
        if (direct.isNotBlank()) {
            cachedOwnerVaultHash = direct
            return direct
        }
        if (cachedOwnerVaultHash.isNotBlank()) return cachedOwnerVaultHash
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

    suspend fun syncAll(
        isAdmin: Boolean,
        actorName: String,
        isOnline: Boolean,
        adminVaultHash: String = ""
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
                val isCloudAdmin = isAdmin && canActAsCloudAdmin(uid, currentUser.email, currentUser.isEmailVerified)
                val resolvedAdminHash = resolveAdminVaultHash(isCloudAdmin, adminVaultHash)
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
                                adminUid = uid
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
                                        val resolvedWinnerPw = restoreAdminPasswordFromJson(
                                            remoteObj = remoteObj,
                                            isCloudAdmin = isCloudAdmin,
                                            adminVaultHash = resolvedAdminHash,
                                            adminUid = uid,
                                            fallbackLocalPassword = local.password
                                        )
                                        database.userFormDao().upsert(
                                            winner.copy(
                                                password = resolvedWinnerPw,
                                                photoPath = local.photoPath,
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
                                jsonToDealer(JSONObject(res.remotePayloadJson))?.let { winner ->
                                    database.dealerFormDao().upsert(
                                        winner.copy(
                                            ownerUid = res.remoteOwnerUid,
                                            syncStatus = SyncStatusCatalog.SYNCED,
                                            syncError = "",
                                            syncedAtMillis = res.remoteUpdatedAtMillis
                                        )
                                    )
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
                                jsonToTarget(JSONObject(res.remotePayloadJson))?.let { winner ->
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
                                jsonToTravel(JSONObject(res.remotePayloadJson))?.let { winner ->
                                    database.travelingSheetDao().upsert(
                                        winner.copy(
                                            ownerUid = res.remoteOwnerUid,
                                            syncStatus = SyncStatusCatalog.SYNCED,
                                            syncError = "",
                                            syncedAtMillis = res.remoteUpdatedAtMillis
                                        )
                                    )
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
                        val outcome = pushPriceListItem(local, resolvedOwner, actorName)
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
                        val res = pushConflictRecord(conflict, uid)
                        if (res.isSuccess) {
                            database.syncConflictDao().upsert(conflict.copy(syncStatus = SyncStatusCatalog.SYNCED))
                        }
                    }

                // 8. Push pending Team Notices queued while offline or waiting for Cloud link
                pushed += flushPendingTeamNotices(
                    uid = uid,
                    isCloudAdmin = isCloudAdmin,
                    emailByUserId = emailByUserId,
                    emailByOfficerName = emailByOfficerName
                )

                // 9. Pull remote updates (bidirectional sync — Admin edits come back to user, User edits reach Admin)
                pulled += pullUserForms(uid, verifiedEmail, isCloudAdmin, resolvedAdminHash)
                pulled += pullDealerForms(uid, verifiedEmail, isCloudAdmin)
                pulled += pullTargetSheets(uid, verifiedEmail, isCloudAdmin)
                pulled += pullTravelingSheets(uid, verifiedEmail, isCloudAdmin)
                pulled += pullPriceListItems(isCloudAdmin)
                pulled += pullOutstandingItems(uid, verifiedEmail, isCloudAdmin)
                pullConflicts(uid, isCloudAdmin)
                pulled += pullTeamNotices(uid, verifiedEmail, isCloudAdmin)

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

    suspend fun isCurrentUserCloudAdmin(): Boolean = withContext(Dispatchers.IO) {
        val currentUser = auth.currentUser ?: return@withContext false
        canActAsCloudAdmin(currentUser.uid, currentUser.email, currentUser.isEmailVerified)
    }

    private suspend fun canActAsCloudAdmin(
        uid: String,
        email: String?,
        emailVerified: Boolean
    ): Boolean {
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

                // Check for concurrent modification
                if (syncedAtMillis > 0L && remoteUpdated > syncedAtMillis && safeUpdatedMillis > syncedAtMillis && remotePayload.isNotBlank() && remotePayload != safePayload) {
                    recordConflict(
                        ownerUid = remoteOwnerUid,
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
        actorName: String
    ): Result<Unit> {
        val docPath = "$COL_PRICE_LIST/${local.id}"
        return try {
            val docRef = db.collection(COL_PRICE_LIST).document(local.id)
            val snap = docRef.get().await()
            val safeUpdater = local.updatedByName.ifBlank { actorName }.ifBlank { "User" }.take(120)
            val safeUpdated = local.updatedAtMillis.coerceAtLeast(1L)

            if (!snap.exists()) {
                val createMap = mapOf(
                    "ownerUid" to ownerUid,
                    "appUserId" to local.userId.take(128),
                    "sharedWithTeam" to true,
                    "productName" to local.productName.trim().ifEmpty { "Product" }.take(160),
                    "packSize" to local.packSize.trim().take(80),
                    "mrp" to local.mrp.coerceIn(0.0, 10_000_000.0),
                    "dealerRate" to local.dealerRate.coerceIn(0.0, 10_000_000.0),
                    "gstPercent" to local.gstPercent.coerceIn(0.0, 100.0),
                    "category" to local.category.trim().take(80),
                    "notes" to local.notes.trim().take(500),
                    "updatedByName" to safeUpdater,
                    "clientUpdatedAtMillis" to safeUpdated,
                    "deleted" to local.isDeleted,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createMap).await()
            } else {
                val remoteUpdated = snap.getLong("clientUpdatedAtMillis") ?: 0L
                val remoteOwnerUid = snap.getString("ownerUid").orEmpty().ifBlank { ownerUid }
                if (local.syncedAtMillis > 0L && remoteUpdated > local.syncedAtMillis && safeUpdated > local.syncedAtMillis) {
                    val remoteProd = snap.getString("productName").orEmpty()
                    val remoteRate = snap.getDouble("dealerRate") ?: 0.0
                    recordConflict(
                        ownerUid = remoteOwnerUid,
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
                    "notes" to local.notes.trim().take(500),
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
                if (safeAssignedEmail.isNotBlank()) {
                    createMap["assignedEmail"] = safeAssignedEmail
                }
                docRef.set(createMap).await()
            } else {
                val remoteUpdated = snap.getLong("clientUpdatedAtMillis") ?: 0L
                val remoteOwnerUid = snap.getString("ownerUid").orEmpty().ifBlank { ownerUid }
                if (local.syncedAtMillis > 0L && remoteUpdated > local.syncedAtMillis && safeUpdated > local.syncedAtMillis) {
                    val remoteAmt = snap.getDouble("outstandingAmount") ?: 0.0
                    recordConflict(
                        ownerUid = remoteOwnerUid,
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
        val pushed = pushConflictRecord(conflict, ownerUid)
        if (pushed.isSuccess) {
            database.syncConflictDao().upsert(conflict.copy(syncStatus = SyncStatusCatalog.SYNCED))
        }
    }

    private suspend fun pushConflictRecord(
        conflict: SyncConflictEntity,
        fallbackOwnerUid: String
    ): Result<Unit> {
        val docPath = "$COL_CONFLICTS/${conflict.id}"
        return try {
            val docRef = db.collection(COL_CONFLICTS).document(conflict.id)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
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
                ).await()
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
        nonAdminField: String = "ownerUid",
        nonAdminValue: Any = uid
    ): QuerySnapshot? {
        return try {
            val base = db.collection(collection)
            if (isCloudAdmin) {
                base.get().await()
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
        isCloudAdmin: Boolean
    ): List<com.google.firebase.firestore.DocumentSnapshot> {
        if (isCloudAdmin) {
            return queryCollection(collection, uid, true)?.documents.orEmpty()
        }
        val byId = linkedMapOf<String, com.google.firebase.firestore.DocumentSnapshot>()
        queryCollection(collection, uid, false, "ownerUid", uid)?.documents?.forEach {
            byId[it.id] = it
        }
        if (verifiedEmail.isNotBlank()) {
            queryCollection(collection, uid, false, "assignedEmail", verifiedEmail)?.documents?.forEach {
                byId[it.id] = it
            }
        }
        return byId.values.toList()
    }

    private suspend fun pullUserForms(
        uid: String,
        verifiedEmail: String,
        isCloudAdmin: Boolean,
        adminVaultHash: String = ""
    ): Int {
        val docs = queryUserScopedDocs(COL_USER_FORMS, uid, verifiedEmail, isCloudAdmin)
        return applyUserFormDocs(docs, isCloudAdmin, adminVaultHash, uid)
    }

    private fun restoreAdminPasswordFromJson(
        remoteObj: JSONObject,
        isCloudAdmin: Boolean,
        adminVaultHash: String,
        adminUid: String,
        fallbackLocalPassword: String
    ): String {
        if (!isCloudAdmin || adminVaultHash.isBlank() || adminUid.isBlank()) {
            return fallbackLocalPassword
        }
        val cipher = remoteObj.optString("adminViewPw")
        if (cipher.isNotBlank()) {
            val unsealed = PasswordSecurity.unsealFromAdminCloudSync(cipher, adminVaultHash, adminUid)
            if (unsealed.isNotBlank()) {
                return PasswordSecurity.sealAdminViewPassword(unsealed).ifBlank { fallbackLocalPassword }
            }
        }
        return fallbackLocalPassword
    }

    internal suspend fun applyUserFormDocs(
        docs: List<DocumentSnapshot>,
        isCloudAdmin: Boolean,
        adminVaultHash: String = "",
        adminUid: String = ""
    ): Int {
        var count = 0
        for (doc in docs) {
            val payload = doc.getString("payloadJson") ?: continue
            val remoteUpdated = doc.getLong("clientUpdatedAtMillis") ?: 0L
            val remoteOwnerUid = doc.getString("ownerUid").orEmpty()
            val deleted = doc.getBoolean("deleted") ?: false
            val remoteObj = runCatching { JSONObject(payload) }.getOrNull() ?: continue
            val parsed = runCatching { jsonToUser(remoteObj) }.getOrNull() ?: continue
            val local = database.userFormDao().getById(doc.id)
            val resolvedPassword = restoreAdminPasswordFromJson(
                remoteObj = remoteObj,
                isCloudAdmin = isCloudAdmin,
                adminVaultHash = adminVaultHash,
                adminUid = adminUid,
                fallbackLocalPassword = local?.password.orEmpty()
            )
            val shouldApplyRemote = local == null ||
                remoteUpdated > local.updatedAtMillis ||
                (local.syncStatus == SyncStatusCatalog.SYNCED && (
                    remoteUpdated > local.updatedAtMillis ||
                        (remoteUpdated > 0L && remoteUpdated != local.syncedAtMillis)
                    ))
            if (shouldApplyRemote) {
                database.userFormDao().upsert(
                    parsed.copy(
                        id = doc.id,
                        password = resolvedPassword,
                        passwordHash = parsed.passwordHash.ifBlank { local?.passwordHash.orEmpty() },
                        photoPath = local?.photoPath.orEmpty(),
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

    private suspend fun pullDealerForms(uid: String, verifiedEmail: String, isCloudAdmin: Boolean): Int {
        val docs = queryUserScopedDocs(COL_DEALER_FORMS, uid, verifiedEmail, isCloudAdmin)
        return applyDealerFormDocs(docs)
    }

    internal suspend fun applyDealerFormDocs(docs: List<DocumentSnapshot>): Int {
        var count = 0
        for (doc in docs) {
            val payload = doc.getString("payloadJson") ?: continue
            val remoteUpdated = doc.getLong("clientUpdatedAtMillis") ?: 0L
            val remoteOwnerUid = doc.getString("ownerUid").orEmpty()
            val deleted = doc.getBoolean("deleted") ?: false
            val parsed = runCatching { jsonToDealer(JSONObject(payload)) }.getOrNull() ?: continue
            val local = database.dealerFormDao().getById(doc.id)
            if (local == null ||
                remoteUpdated > local.updatedAtMillis ||
                (local.syncStatus == SyncStatusCatalog.SYNCED && remoteUpdated > 0L && remoteUpdated != local.syncedAtMillis)
            ) {
                database.dealerFormDao().upsert(
                    parsed.copy(
                        id = doc.id,
                        photoPath = local?.photoPath.orEmpty(),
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

    private suspend fun pullTargetSheets(uid: String, verifiedEmail: String, isCloudAdmin: Boolean): Int {
        val docs = queryUserScopedDocs(COL_TARGET_SHEETS, uid, verifiedEmail, isCloudAdmin)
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

    private suspend fun pullTravelingSheets(uid: String, verifiedEmail: String, isCloudAdmin: Boolean): Int {
        val docs = queryUserScopedDocs(COL_TRAVELING_SHEETS, uid, verifiedEmail, isCloudAdmin)
        return applyTravelingSheetDocs(docs)
    }

    internal suspend fun applyTravelingSheetDocs(docs: List<DocumentSnapshot>): Int {
        var count = 0
        for (doc in docs) {
            val payload = doc.getString("payloadJson") ?: continue
            val remoteUpdated = doc.getLong("clientUpdatedAtMillis") ?: 0L
            val remoteOwnerUid = doc.getString("ownerUid").orEmpty()
            val deleted = doc.getBoolean("deleted") ?: false
            val parsed = runCatching { jsonToTravel(JSONObject(payload)) }.getOrNull() ?: continue
            val local = database.travelingSheetDao().getById(doc.id)
            if (local == null ||
                remoteUpdated > local.updatedAtMillis ||
                (local.syncStatus == SyncStatusCatalog.SYNCED && remoteUpdated > 0L && remoteUpdated != local.syncedAtMillis)
            ) {
                database.travelingSheetDao().upsert(
                    parsed.copy(
                        id = doc.id,
                        photoPath = local?.photoPath.orEmpty(),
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

    private suspend fun pullPriceListItems(isCloudAdmin: Boolean): Int {
        val snap = queryCollection(
            collection = COL_PRICE_LIST,
            uid = "",
            isCloudAdmin = isCloudAdmin,
            nonAdminField = "sharedWithTeam",
            nonAdminValue = true
        ) ?: return 0
        return applyPriceListDocs(snap.documents)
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
                val entity = PriceListItemEntity(
                    id = doc.id,
                    userId = doc.getString("appUserId").orEmpty(),
                    ownerUid = doc.getString("ownerUid").orEmpty(),
                    productName = doc.getString("productName").orEmpty(),
                    packSize = doc.getString("packSize").orEmpty(),
                    mrp = doc.getDouble("mrp") ?: 0.0,
                    dealerRate = doc.getDouble("dealerRate") ?: 0.0,
                    gstPercent = doc.getDouble("gstPercent") ?: 0.0,
                    category = doc.getString("category").orEmpty(),
                    notes = doc.getString("notes").orEmpty(),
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

    private suspend fun pullOutstandingItems(uid: String, verifiedEmail: String, isCloudAdmin: Boolean): Int {
        val docs = queryUserScopedDocs(COL_OUTSTANDING, uid, verifiedEmail, isCloudAdmin)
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

    private suspend fun pullConflicts(uid: String, isCloudAdmin: Boolean) {
        val snap = queryCollection(COL_CONFLICTS, uid, isCloudAdmin) ?: return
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

    suspend fun queueOrPushTeamNotice(
        record: AppNotificationRecord,
        assignedEmail: String,
        isOnline: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (record.id.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Notice ID required"))
        }
        markNoticePending(record.id)
        val currentUser = auth.currentUser
        if (currentUser == null || !isOnline) {
            return@withContext Result.success(Unit)
        }
        val isCloudAdmin = canActAsCloudAdmin(
            currentUser.uid,
            currentUser.email,
            currentUser.isEmailVerified
        )
        pushTeamNotice(
            record = record,
            ownerUid = currentUser.uid,
            assignedEmail = assignedEmail,
            isCloudAdmin = isCloudAdmin
        )
    }

    suspend fun pushTeamNotice(
        record: AppNotificationRecord,
        ownerUid: String,
        assignedEmail: String,
        isCloudAdmin: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val noticeId = record.id.trim()
        if (noticeId.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Notice ID missing"))
        }
        if (!isCloudAdmin && (record.recipientScope != "ADMIN" || record.actorIsAdmin)) {
            return@withContext Result.failure(SecurityException("Only Admin can broadcast team notices"))
        }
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
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val cleanAssignedEmail = assignedEmail.trim().lowercase(java.util.Locale.US).take(128)
                if (cleanAssignedEmail.isNotBlank()) {
                    data["assignedEmail"] = cleanAssignedEmail
                }
                docRef.set(data).await()
            }
            unmarkNoticePending(noticeId)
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
                isCloudAdmin = isCloudAdmin
            )
            if (res.isSuccess) pushed++
        }
        return pushed
    }

    private suspend fun pullTeamNotices(
        uid: String,
        verifiedEmail: String,
        isCloudAdmin: Boolean
    ): Int {
        val byId = linkedMapOf<String, com.google.firebase.firestore.DocumentSnapshot>()
        if (isCloudAdmin) {
            queryCollection(COL_TEAM_NOTICES, uid, true)?.documents?.forEach { doc ->
                byId[doc.id] = doc
            }
        } else {
            queryCollection(COL_TEAM_NOTICES, uid, false, "recipientScope", "ALL")?.documents?.forEach { doc ->
                byId[doc.id] = doc
            }
            queryCollection(COL_TEAM_NOTICES, uid, false, "ownerUid", uid)?.documents?.forEach { doc ->
                byId[doc.id] = doc
            }
            if (verifiedEmail.isNotBlank()) {
                queryCollection(COL_TEAM_NOTICES, uid, false, "assignedEmail", verifiedEmail)?.documents?.forEach { doc ->
                    byId[doc.id] = doc
                }
            }
        }
        var count = 0
        applyTeamNoticeDocs(byId.values.toList()) { _ -> count++ }
        return count
    }

    internal suspend fun applyTeamNoticeDocs(
        docs: List<DocumentSnapshot>,
        onInserted: (AppNotificationRecord) -> Unit = {}
    ): Int {
        var count = 0
        for (doc in docs) {
            val existing = database.appNotificationDao().getById(doc.id)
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
                    isRead = false,
                    createdAtMillis = created
                )
                database.appNotificationDao().upsert(entity)
                onInserted(entity.toDomain())
                count++
            }
        }
        return count
    }

    class RealtimeSyncHandle internal constructor(
        private val registrations: List<ListenerRegistration>
    ) {
        fun stop() {
            registrations.forEach { reg ->
                runCatching { reg.remove() }
            }
        }
    }

    suspend fun startRealtimeListeners(
        scope: CoroutineScope,
        isAdmin: Boolean,
        adminVaultHash: String = "",
        onRemoteNotice: (AppNotificationRecord) -> Unit = {},
        onRemoteDataChanged: () -> Unit = {}
    ): RealtimeSyncHandle? = withContext(Dispatchers.IO) {
        val currentUser = runCatching { auth.currentUser }.getOrNull() ?: return@withContext null
        val uid = currentUser.uid
        val verifiedEmail = if (currentUser.isEmailVerified) {
            currentUser.email?.trim()?.lowercase(java.util.Locale.US).orEmpty()
        } else ""
        val isCloudAdmin = isAdmin && canActAsCloudAdmin(uid, currentUser.email, currentUser.isEmailVerified)
        val resolvedAdminHash = resolveAdminVaultHash(isCloudAdmin, adminVaultHash)
        val errHandler = CoroutineExceptionHandler { _, throwable ->
            Log.w(TAG, "Realtime sync callback error", throwable)
        }
        val registrations = mutableListOf<ListenerRegistration>()

        fun attachQuery(
            query: Query,
            label: String,
            handler: suspend (List<DocumentSnapshot>) -> Int
        ) {
            runCatching {
                val reg = query.addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Realtime listener error ($label): ${error.message}")
                        return@addSnapshotListener
                    }
                    val docs = snapshot?.documents ?: return@addSnapshotListener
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

        fun attachScoped(
            collection: String,
            handler: suspend (List<DocumentSnapshot>) -> Int
        ) {
            if (isCloudAdmin) {
                attachQuery(db.collection(collection), "$collection:admin", handler)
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
            }
        }

        attachScoped(COL_USER_FORMS) { docs ->
            applyUserFormDocs(docs, isCloudAdmin, resolvedAdminHash, uid)
        }
        attachScoped(COL_DEALER_FORMS) { docs -> applyDealerFormDocs(docs) }
        attachScoped(COL_TARGET_SHEETS) { docs -> applyTargetSheetDocs(docs) }
        attachScoped(COL_TRAVELING_SHEETS) { docs -> applyTravelingSheetDocs(docs) }
        attachScoped(COL_OUTSTANDING) { docs -> applyOutstandingDocs(docs) }

        if (isCloudAdmin) {
            attachQuery(db.collection(COL_PRICE_LIST), "$COL_PRICE_LIST:admin") { docs ->
                applyPriceListDocs(docs)
            }
            attachQuery(db.collection(COL_CONFLICTS), "$COL_CONFLICTS:admin") { docs ->
                applyConflictDocs(docs)
                0
            }
            attachQuery(db.collection(COL_TEAM_NOTICES), "$COL_TEAM_NOTICES:admin") { docs ->
                applyTeamNoticeDocs(docs) { inserted ->
                    if (inserted.recipientScope == "ADMIN" || inserted.recipientScope == "ALL") {
                        onRemoteNotice(inserted)
                    }
                }
            }
        } else {
            attachQuery(
                db.collection(COL_PRICE_LIST).whereEqualTo("sharedWithTeam", true),
                "$COL_PRICE_LIST:team"
            ) { docs -> applyPriceListDocs(docs) }
            attachQuery(
                db.collection(COL_TEAM_NOTICES).whereEqualTo("recipientScope", "ALL"),
                "$COL_TEAM_NOTICES:all"
            ) { docs ->
                applyTeamNoticeDocs(docs) { onRemoteNotice(it) }
            }
            attachQuery(
                db.collection(COL_TEAM_NOTICES).whereEqualTo("ownerUid", uid),
                "$COL_TEAM_NOTICES:owner"
            ) { docs ->
                applyTeamNoticeDocs(docs) { onRemoteNotice(it) }
            }
            if (verifiedEmail.isNotBlank()) {
                attachQuery(
                    db.collection(COL_TEAM_NOTICES).whereEqualTo("assignedEmail", verifiedEmail),
                    "$COL_TEAM_NOTICES:assigned"
                ) { docs ->
                    applyTeamNoticeDocs(docs) { onRemoteNotice(it) }
                }
            }
        }

        RealtimeSyncHandle(registrations)
    }

    // --- JSON Serialization Helpers ---

    private fun userToJson(
        e: UserFormEntity,
        isCloudAdmin: Boolean = false,
        adminVaultHash: String = "",
        adminUid: String = ""
    ) = JSONObject().apply {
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
        put("passwordHash", e.passwordHash)
        if (isCloudAdmin && adminVaultHash.isNotBlank() && adminUid.isNotBlank()) {
            val rawPw = PasswordSecurity.unsealAdminViewPassword(e.password)
            if (rawPw.isNotBlank()) {
                val adminCipher = PasswordSecurity.sealForAdminCloudSync(rawPw, adminVaultHash, adminUid)
                if (adminCipher.isNotBlank()) {
                    put("adminViewPw", adminCipher)
                }
            }
        }
        put("accountStatus", e.accountStatus)
        put("accessMode", e.accessMode)
        put("allowedModuleIds", e.allowedModuleIds)
        put("isOwnerAdmin", e.isOwnerAdmin)
        put("updatedByName", e.updatedByName)
        put("isDeleted", e.isDeleted)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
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
        put("updatedByName", e.updatedByName)
        put("isDeleted", e.isDeleted)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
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
        put("updatedByName", e.updatedByName)
        put("isDeleted", e.isDeleted)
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
        put("userId", e.userId)
        put("officerName", e.officerName)
        put("designation", e.designation)
        put("monthNumber", e.monthNumber)
        put("yearNumber", e.yearNumber)
        put("monthYearLabel", e.monthYearLabel)
        put("daysJson", e.daysJson)
        put("updatedByName", e.updatedByName)
        put("isDeleted", e.isDeleted)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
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
        put("userId", e.userId)
        put("productName", e.productName)
        put("packSize", e.packSize)
        put("mrp", e.mrp)
        put("dealerRate", e.dealerRate)
        put("gstPercent", e.gstPercent)
        put("category", e.category)
        put("notes", e.notes)
        put("updatedByName", e.updatedByName)
        put("isDeleted", e.isDeleted)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun priceSnapToJson(snap: com.google.firebase.firestore.DocumentSnapshot) = JSONObject().apply {
        put("id", snap.id)
        put("userId", snap.getString("appUserId").orEmpty())
        put("productName", snap.getString("productName").orEmpty())
        put("packSize", snap.getString("packSize").orEmpty())
        put("mrp", snap.getDouble("mrp") ?: 0.0)
        put("dealerRate", snap.getDouble("dealerRate") ?: 0.0)
        put("gstPercent", snap.getDouble("gstPercent") ?: 0.0)
        put("category", snap.getString("category").orEmpty())
        put("notes", snap.getString("notes").orEmpty())
        put("updatedByName", snap.getString("updatedByName").orEmpty())
        put("isDeleted", snap.getBoolean("deleted") ?: false)
        put("updatedAtMillis", snap.getLong("clientUpdatedAtMillis") ?: System.currentTimeMillis())
    }

    private fun jsonToPrice(o: JSONObject): PriceListItemEntity? {
        val id = o.optString("id")
        if (id.isBlank()) return null
        return PriceListItemEntity(
            id = id,
            userId = o.optString("userId"),
            productName = o.optString("productName"),
            packSize = o.optString("packSize"),
            mrp = o.optDouble("mrp", 0.0),
            dealerRate = o.optDouble("dealerRate", 0.0),
            gstPercent = o.optDouble("gstPercent", 0.0),
            category = o.optString("category"),
            notes = o.optString("notes"),
            updatedByName = o.optString("updatedByName"),
            isDeleted = o.optBoolean("isDeleted", false),
            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
        )
    }

    private fun outstandingToJson(e: OutstandingItemEntity) = JSONObject().apply {
        put("id", e.id)
        put("userId", e.userId)
        put("dealerName", e.dealerName)
        put("mobileNumber", e.mobileNumber)
        put("outstandingAmount", e.outstandingAmount)
        put("needsReview", e.needsReview)
        put("reviewNote", e.reviewNote)
        put("updatedByName", e.updatedByName)
        put("isDeleted", e.isDeleted)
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
}
