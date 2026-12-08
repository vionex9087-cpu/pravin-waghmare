package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.util.PhotoStorageHelper
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Handles Cloud Config (`app_config/company_branding`, `app_config/owner_vault`)
 * and Admin-only GZIP Compressed Disaster-Recovery Snapshots (`cloud_backup_snapshots`).
 */
class CloudConfigAndBackupService(
    private val context: Context,
    private val database: BlackwormDatabase,
    private val profileStore: UserProfileStore,
    private val injectedDb: FirebaseFirestore? = null,
    private val injectedAuth: FirebaseAuth? = null
) {
    private val appContext = context.applicationContext

    private val db: FirebaseFirestore by lazy {
        injectedDb ?: run {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                runCatching { FirebaseApp.initializeApp(appContext) }
            }
            FirebaseFirestore.getInstance(
                appContext.getString(R.string.firestore_database_id)
            )
        }
    }

    private val auth: FirebaseAuth by lazy {
        injectedAuth ?: run {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                runCatching { FirebaseApp.initializeApp(appContext) }
            }
            Firebase.auth
        }
    }

    companion object {
        private const val TAG = "CloudBackupSvc"
        const val COL_APP_CONFIG = "app_config"
        const val DOC_BRANDING = "company_branding"
        const val DOC_OWNER_VAULT = "owner_vault"
        const val COL_BACKUP_SNAPSHOTS = "cloud_backup_snapshots"
        private const val MAX_SNAPSHOT_PAYLOAD_CHARS = 740_000
    }

    suspend fun syncBrandingAndOwnerVault(
        isCloudAdmin: Boolean,
        actorName: String,
        signInAdminFromCloudIfMissing: Boolean = false
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        val currentUser = runCatching { auth.currentUser }.getOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Google account not connected"))
        try {
            var restoredAdminSession = false
            val meta = profileStore.getOwnerVaultMetadata()

            // 1. Company Branding (all signed-in users pull; only Admin pushes)
            val brandingRef = db.collection(COL_APP_CONFIG).document(DOC_BRANDING)
            val brandingSnap = runCatching { brandingRef.get().await() }.getOrNull()
            val remoteLogoUpdated = brandingSnap?.getLong("clientUpdatedAtMillis") ?: 0L
            val remoteLogoBase64 = brandingSnap?.getString("logoBase64").orEmpty()

            if (remoteLogoBase64.isNotBlank() && remoteLogoUpdated > meta.logoUpdatedAt) {
                val localPath = PhotoStorageHelper.saveLogoFromBase64(context, remoteLogoBase64)
                if (localPath.isNotBlank()) {
                    profileStore.updateCompanyLogoPath(localPath, remoteLogoUpdated)
                }
            } else if (isCloudAdmin && meta.companyLogoPath.isNotBlank() && meta.logoUpdatedAt > remoteLogoUpdated) {
                val base64 = PhotoStorageHelper.encodeLogoBase64(meta.companyLogoPath)
                if (base64.isNotBlank()) {
                    val now = meta.logoUpdatedAt.coerceAtLeast(1L)
                    if (brandingSnap == null || !brandingSnap.exists()) {
                        brandingRef.set(
                            mapOf(
                                "configType" to "BRANDING",
                                "companyName" to "BLACKWORM AGRITECH PVT LTD",
                                "logoBase64" to base64,
                                "updatedByName" to actorName.ifBlank { "Owner" }.take(120),
                                "clientUpdatedAtMillis" to now,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        brandingRef.update(
                            mapOf(
                                "companyName" to "BLACKWORM AGRITECH PVT LTD",
                                "logoBase64" to base64,
                                "updatedByName" to actorName.ifBlank { "Owner" }.take(120),
                                "clientUpdatedAtMillis" to now,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }

            // 2. Owner Vault (strict Admin-only read/write)
            if (isCloudAdmin) {
                val vaultRef = db.collection(COL_APP_CONFIG).document(DOC_OWNER_VAULT)
                val vaultSnap = runCatching { vaultRef.get().await() }.getOrNull()
                if (vaultSnap != null && vaultSnap.exists()) {
                    val remoteHash = vaultSnap.getString("ownerPasswordHash").orEmpty()
                    val remoteLogin = vaultSnap.getString("ownerLoginId").orEmpty()
                    val remoteName = vaultSnap.getString("ownerFullName").orEmpty()
                    val remoteRole = vaultSnap.getString("ownerRole").orEmpty()
                    val remoteAuto = vaultSnap.getBoolean("autoBackupEnabled") ?: true
                    val remoteUpdated = vaultSnap.getLong("clientUpdatedAtMillis") ?: 0L

                    if (remoteHash.isNotBlank() && (meta.ownerPasswordHash.isBlank() || remoteUpdated > meta.ownerVaultUpdatedAt)) {
                        profileStore.restoreOwnerVaultFromCloud(
                            fullName = remoteName,
                            loginId = remoteLogin,
                            passwordHash = remoteHash,
                            role = remoteRole,
                            autoBackupEnabled = remoteAuto,
                            signInImmediately = signInAdminFromCloudIfMissing,
                            remoteUpdatedAtMillis = remoteUpdated
                        )
                        restoredAdminSession = true
                    } else if (meta.ownerPasswordHash.isNotBlank() && meta.ownerPasswordHash != remoteHash && meta.ownerVaultUpdatedAt >= remoteUpdated) {
                        val now = System.currentTimeMillis()
                        vaultRef.update(
                            mapOf(
                                "ownerFullName" to meta.ownerFullName.take(100),
                                "ownerLoginId" to meta.ownerLoginId.take(60),
                                "ownerPasswordHash" to meta.ownerPasswordHash.take(256),
                                "ownerRole" to meta.ownerRole.take(60),
                                "autoBackupEnabled" to meta.autoBackupEnabled,
                                "updatedByName" to actorName.ifBlank { meta.ownerFullName }.take(120),
                                "clientUpdatedAtMillis" to now,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else if (remoteHash.isNotBlank() && signInAdminFromCloudIfMissing) {
                        profileStore.restoreOwnerVaultFromCloud(
                            fullName = remoteName,
                            loginId = remoteLogin,
                            passwordHash = remoteHash,
                            role = remoteRole,
                            autoBackupEnabled = remoteAuto,
                            signInImmediately = true,
                            remoteUpdatedAtMillis = remoteUpdated
                        )
                        restoredAdminSession = true
                    }
                } else if (meta.ownerPasswordHash.isNotBlank()) {
                    val now = System.currentTimeMillis()
                    vaultRef.set(
                        mapOf(
                            "configType" to "OWNER_VAULT",
                            "ownerUid" to currentUser.uid,
                            "ownerFullName" to meta.ownerFullName.take(100),
                            "ownerLoginId" to meta.ownerLoginId.take(60),
                            "ownerPasswordHash" to meta.ownerPasswordHash.take(256),
                            "ownerRole" to meta.ownerRole.take(60),
                            "autoBackupEnabled" to meta.autoBackupEnabled,
                            "updatedByName" to actorName.ifBlank { meta.ownerFullName }.take(120),
                            "clientUpdatedAtMillis" to now,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            Result.success(restoredAdminSession)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, COL_APP_CONFIG)
            Result.failure(e)
        }
    }

    suspend fun createCloudBackupSnapshot(
        createdByName: String,
        onlyIfDueOrChanged: Boolean = false
    ): Result<CloudBackupSnapshotSummary> = withContext(Dispatchers.IO) {
        val currentUser = auth.currentUser
            ?: return@withContext Result.failure(IllegalStateException("Google account not connected"))
        try {
            val bundle = DataProtectionBackupManager.buildCompressedCloudBundle(
                userFormDao = database.userFormDao(),
                dealerFormDao = database.dealerFormDao(),
                targetSheetDao = database.targetSheetDao(),
                travelingSheetDao = database.travelingSheetDao(),
                priceListDao = database.priceListDao(),
                outstandingDao = database.outstandingDao()
            )
            if (bundle.recordCount == 0 && onlyIfDueOrChanged) {
                return@withContext Result.failure(IllegalStateException("No records to snapshot yet"))
            }
            val meta = profileStore.getOwnerVaultMetadata()
            val sixHoursMs = 6L * 60L * 60L * 1000L
            if (onlyIfDueOrChanged && meta.lastCloudSnapshotAt > 0L && (System.currentTimeMillis() - meta.lastCloudSnapshotAt) < sixHoursMs) {
                return@withContext Result.failure(IllegalStateException("Recent cloud snapshot already up to date"))
            }
            if (bundle.compressedBase64.length > MAX_SNAPSHOT_PAYLOAD_CHARS) {
                return@withContext Result.failure(
                    IllegalStateException("Snapshot size exceeds cloud document cap; use Encrypted Export File")
                )
            }

            val snapId = "snap_${bundle.savedAtMillis}"
            val summaryLabel = "${bundle.recordCount} records (${bundle.savingsPercent}% compressed)"
            val safeCreator = createdByName.trim().ifBlank { "Owner" }.take(120)

            db.collection(COL_BACKUP_SNAPSHOTS).document(snapId).set(
                mapOf(
                    "ownerUid" to currentUser.uid,
                    "compressionAlgo" to "GZIP_BASE64",
                    "sha256Checksum" to bundle.sha256Checksum,
                    "rawBytes" to bundle.rawBytes,
                    "compressedBytes" to bundle.compressedBytes,
                    "recordCount" to bundle.recordCount,
                    "summaryLabel" to summaryLabel.take(240),
                    "createdByName" to safeCreator,
                    "clientUpdatedAtMillis" to bundle.savedAtMillis,
                    "compressedPayloadBase64" to bundle.compressedBase64,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            profileStore.markCloudSnapshotAt(bundle.savedAtMillis)

            Result.success(
                CloudBackupSnapshotSummary(
                    id = snapId,
                    summaryLabel = summaryLabel,
                    recordCount = bundle.recordCount,
                    rawBytes = bundle.rawBytes,
                    compressedBytes = bundle.compressedBytes,
                    sha256Checksum = bundle.sha256Checksum,
                    createdByName = safeCreator,
                    createdAtMillis = bundle.savedAtMillis
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, COL_BACKUP_SNAPSHOTS)
            Result.failure(e)
        }
    }

    suspend fun listCloudBackupSnapshots(): Result<List<CloudBackupSnapshotSummary>> = withContext(Dispatchers.IO) {
        if (auth.currentUser == null) {
            return@withContext Result.failure(IllegalStateException("Google account not connected"))
        }
        try {
            val snap = db.collection(COL_BACKUP_SNAPSHOTS)
                .orderBy("clientUpdatedAtMillis", Query.Direction.DESCENDING)
                .limit(12)
                .get()
                .await()

            val list = snap.documents.map { doc ->
                CloudBackupSnapshotSummary(
                    id = doc.id,
                    summaryLabel = doc.getString("summaryLabel").orEmpty(),
                    recordCount = (doc.getLong("recordCount") ?: 0L).toInt(),
                    rawBytes = doc.getLong("rawBytes") ?: 0L,
                    compressedBytes = doc.getLong("compressedBytes") ?: 0L,
                    sha256Checksum = doc.getString("sha256Checksum").orEmpty(),
                    createdByName = doc.getString("createdByName").orEmpty(),
                    createdAtMillis = doc.getLong("clientUpdatedAtMillis") ?: 0L
                )
            }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed listing cloud snapshots", e)
            handleFirestoreError(e, OperationType.LIST, COL_BACKUP_SNAPSHOTS)
            Result.failure(e)
        }
    }

    suspend fun restoreCloudBackupSnapshot(snapshotId: String): Result<Int> = withContext(Dispatchers.IO) {
        if (auth.currentUser == null) {
            return@withContext Result.failure(IllegalStateException("Google account not connected"))
        }
        try {
            val doc = db.collection(COL_BACKUP_SNAPSHOTS).document(snapshotId).get().await()
            if (!doc.exists()) {
                return@withContext Result.failure(IllegalArgumentException("Cloud snapshot not found"))
            }
            val payload = doc.getString("compressedPayloadBase64").orEmpty()
            val expectedSha = doc.getString("sha256Checksum").orEmpty()
            require(payload.isNotBlank()) { "Snapshot payload is empty" }

            DataProtectionBackupManager.restoreFromCompressedBase64(
                compressedBase64 = payload,
                expectedSha256 = expectedSha,
                userFormDao = database.userFormDao(),
                dealerFormDao = database.dealerFormDao(),
                targetSheetDao = database.targetSheetDao(),
                travelingSheetDao = database.travelingSheetDao(),
                priceListDao = database.priceListDao(),
                outstandingDao = database.outstandingDao()
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "$COL_BACKUP_SNAPSHOTS/$snapshotId")
            Result.failure(e)
        }
    }
}
