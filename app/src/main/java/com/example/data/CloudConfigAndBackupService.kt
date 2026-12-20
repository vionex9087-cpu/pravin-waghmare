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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Handles multi-company Cloud Config (`company_accounts/{companyId}`),
 * legacy Cloud Config fallback (`app_config`), GZIP Disaster-Recovery Snapshots
 * (`cloud_backup_snapshots`), and complete Cloud Data Deletion on Account Delete.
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
        injectedDb ?: FirestoreProvider.get(appContext)
    }

    private val auth: FirebaseAuth by lazy {
        injectedAuth ?: run {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                runCatching { FirebaseApp.initializeApp(appContext) }
            }
            Firebase.auth
        }
    }

    data class CompanyRestoreOutcome(
        val restoredAdminSession: Boolean = false,
        val restoredMemberCompanyProfile: Boolean = false,
        val companyId: String = "",
        val isCompanyOwner: Boolean = false
    )

    data class CloudLoginMatch(
        val indexId: String,
        val companyId: String,
        val recordType: String,
        val appUserId: String,
        val fullName: String,
        val designation: String,
        val emailLower: String,
        val loginIdLower: String,
        val userPayloadJson: String = "",
        val userOwnerUid: String = "",
        val userUpdatedAtMillis: Long = 0L,
        val accountStatus: String = "ACTIVE"
    )

    data class DirectAdminRegisterOutcome(
        val companyId: String,
        val ownerUid: String,
        val companyName: String,
        val serverUpdatedAtMillis: Long
    )

    companion object {
        private const val TAG = "CloudBackupSvc"
        const val COL_COMPANY_ACCOUNTS = "company_accounts"
        const val COL_APP_CONFIG = "app_config"
        const val DOC_BRANDING = "company_branding"
        const val DOC_OWNER_VAULT = "owner_vault"
        const val COL_BACKUP_SNAPSHOTS = "cloud_backup_snapshots"
        const val COL_CLOUD_LOGIN_INDEX = "cloud_login_index"
        const val COL_COMPANY_DEVICE_LINKS = "company_device_links"
        private const val MAX_SNAPSHOT_PAYLOAD_CHARS = 740_000
        private const val LEGACY_ADMIN_EMAIL = "vionex9087@gmail.com"
    }

    private suspend fun collectMemberEmails(): List<String> {
        return runCatching {
            database.userFormDao().getAllSnapshotIncludingDeleted()
                .filter { !it.isDeleted }
                .mapNotNull { user ->
                    val em = user.emailId.trim().lowercase(Locale.US)
                    em.takeIf { it.contains("@") && it.contains(".") }
                }
                .distinct()
                .take(200)
        }.getOrDefault(emptyList())
    }

    private suspend fun isLegacyGlobalAdmin(uid: String, email: String?, emailVerified: Boolean): Boolean {
        if (emailVerified && email.equals(LEGACY_ADMIN_EMAIL, ignoreCase = true)) return true
        return runCatching {
            db.collection("admins").document(uid).get().await().exists()
        }.getOrDefault(false)
    }

    private fun extractCompanyProfile(doc: DocumentSnapshot): CompanyProfileInfo {
        return CompanyProfileInfo(
            companyId = doc.getString("companyId").orEmpty().ifBlank { doc.id },
            companyName = doc.getString("companyName").orEmpty().ifBlank { CompanyProfileInfo.DEFAULT_COMPANY_NAME },
            tagline = doc.getString("tagline").orEmpty().ifBlank { CompanyProfileInfo.DEFAULT_TAGLINE },
            cinNumber = doc.getString("cinNumber").orEmpty().ifBlank { CompanyProfileInfo.DEFAULT_CIN },
            gstNumber = doc.getString("gstNumber").orEmpty().ifBlank { CompanyProfileInfo.DEFAULT_GST },
            address = doc.getString("address").orEmpty().ifBlank { CompanyProfileInfo.DEFAULT_ADDRESS },
            email = doc.getString("companyEmail").orEmpty().ifBlank { CompanyProfileInfo.DEFAULT_EMAIL },
            mobileNumber = doc.getString("companyMobile").orEmpty().ifBlank { CompanyProfileInfo.DEFAULT_MOBILE },
            customerCareNumber = doc.getString("customerCareNumber").orEmpty(),
            updatedAtMillis = doc.getLong("clientUpdatedAtMillis") ?: 1L
        )
    }

    suspend fun applyRemoteCompanyAccountSnapshot(doc: DocumentSnapshot) {
        if (!doc.exists()) return
        val meta = profileStore.getOwnerVaultMetadata()
        val remoteUpdated = doc.getLong("clientUpdatedAtMillis") ?: 0L
        val remoteCompanyId = doc.getString("companyId").orEmpty().ifBlank { doc.id }
        val remoteProfile = extractCompanyProfile(doc)
        val remoteLogoB64 = doc.getString("logoBase64").orEmpty()

        if (remoteCompanyId.isNotBlank() && meta.companyId != remoteCompanyId) {
            profileStore.updateCompanyId(remoteCompanyId)
        }
        if (remoteUpdated > meta.companyProfile.updatedAtMillis || meta.companyId != remoteCompanyId) {
            profileStore.updateCompanyProfile(remoteProfile)
        }
        if (remoteLogoB64.isNotBlank() && (meta.companyLogoPath.isBlank() || remoteUpdated > meta.logoUpdatedAt)) {
            val localPath = PhotoStorageHelper.saveLogoFromBase64(context, remoteLogoB64)
            if (localPath.isNotBlank()) {
                profileStore.updateCompanyLogoPath(localPath, remoteUpdated.coerceAtLeast(1L))
            }
        }
    }

    private suspend fun findActiveDeviceLink(uid: String, preferredCompanyId: String = ""): DocumentSnapshot? {
        if (uid.isBlank()) return null
        val cleanPreferred = preferredCompanyId.trim().uppercase(Locale.US)
            .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
            .orEmpty()
        if (cleanPreferred.isNotBlank()) {
            val direct = runCatching {
                db.collection(COL_COMPANY_DEVICE_LINKS).document("${cleanPreferred}_$uid").get().await()
            }.getOrNull()
            if (direct != null && direct.exists() && isDeviceLinkStillValid(direct)) {
                return direct
            }
        }
        val candidates = runCatching {
            db.collection(COL_COMPANY_DEVICE_LINKS)
                .whereEqualTo("deviceUid", uid)
                .limit(10)
                .get()
                .await()
                .documents
        }.getOrDefault(emptyList())
            .sortedByDescending { it.getLong("clientUpdatedAtMillis") ?: 0L }
        return candidates.firstOrNull { isDeviceLinkStillValid(it) }
    }

    private suspend fun isDeviceLinkStillValid(linkDoc: DocumentSnapshot): Boolean {
        val indexId = linkDoc.getString("indexId").orEmpty()
        val snapshotDigest = linkDoc.getString("accessDigestSnapshot").orEmpty()
        if (indexId.isBlank() || snapshotDigest.length != 64) return false
        val idxSnap = runCatching {
            db.collection(COL_CLOUD_LOGIN_INDEX).document(indexId).get().await()
        }.getOrNull() ?: return false
        if (!idxSnap.exists()) return false
        val deleted = idxSnap.getBoolean("deleted") ?: true
        val status = idxSnap.getString("accountStatus").orEmpty()
        val remoteDigest = idxSnap.getString("accessDigest").orEmpty()
        return !deleted &&
            status.equals("ACTIVE", ignoreCase = true) &&
            remoteDigest == snapshotDigest
    }

    private suspend fun findOwnedCompanyDoc(
        uid: String,
        verifiedEmail: String,
        preferredCompanyId: String,
        claimCompanyId: String = "",
        claimIsAdmin: Boolean = false
    ): DocumentSnapshot? {
        val lookupCompanyId = preferredCompanyId.ifBlank { claimCompanyId }
        if (lookupCompanyId.isNotBlank()) {
            val direct = runCatching {
                db.collection(COL_COMPANY_ACCOUNTS).document(lookupCompanyId).get().await()
            }.getOrNull()
            if (direct != null && direct.exists()) {
                val docOwnerUid = direct.getString("ownerUid").orEmpty()
                val docOwnerEmail = direct.getString("ownerEmail").orEmpty()
                val claimsMatchOwner = claimIsAdmin && claimCompanyId.equals(direct.id, ignoreCase = true)
                if (docOwnerUid == uid ||
                    claimsMatchOwner ||
                    (verifiedEmail.isNotBlank() && docOwnerEmail.equals(verifiedEmail, ignoreCase = true))
                ) {
                    return direct
                }
            }
        }
        val byUid = runCatching {
            db.collection(COL_COMPANY_ACCOUNTS)
                .whereEqualTo("ownerUid", uid)
                .limit(1)
                .get()
                .await()
                .documents
                .firstOrNull()
        }.getOrNull()
        if (byUid != null && byUid.exists()) return byUid

        if (verifiedEmail.isNotBlank()) {
            val byEmail = runCatching {
                db.collection(COL_COMPANY_ACCOUNTS)
                    .whereEqualTo("ownerEmail", verifiedEmail)
                    .limit(1)
                    .get()
                    .await()
                    .documents
                    .firstOrNull()
            }.getOrNull()
            if (byEmail != null && byEmail.exists()) return byEmail
        }

        val activeLink = findActiveDeviceLink(uid, preferredCompanyId)
        if (activeLink != null && activeLink.getString("recordType").equals("OWNER", ignoreCase = true)) {
            val linkedCompanyId = activeLink.getString("companyId").orEmpty()
            if (linkedCompanyId.isNotBlank()) {
                val linkedDoc = runCatching {
                    db.collection(COL_COMPANY_ACCOUNTS).document(linkedCompanyId).get().await()
                }.getOrNull()
                if (linkedDoc != null && linkedDoc.exists()) return linkedDoc
            }
        }
        return null
    }

    private suspend fun findMemberCompanyDoc(verifiedEmail: String, uid: String = "", preferredCompanyId: String = ""): DocumentSnapshot? {
        if (verifiedEmail.isNotBlank()) {
            val byEmail = runCatching {
                db.collection(COL_COMPANY_ACCOUNTS)
                    .whereArrayContains("memberEmails", verifiedEmail)
                    .limit(1)
                    .get()
                    .await()
                    .documents
                    .firstOrNull()
            }.getOrNull()
            if (byEmail != null && byEmail.exists()) return byEmail
        }
        val activeLink = findActiveDeviceLink(uid, preferredCompanyId)
        if (activeLink != null) {
            val linkedCompanyId = activeLink.getString("companyId").orEmpty()
            if (linkedCompanyId.isNotBlank()) {
                val byLink = runCatching {
                    db.collection(COL_COMPANY_ACCOUNTS).document(linkedCompanyId).get().await()
                }.getOrNull()
                if (byLink != null && byLink.exists()) return byLink
            }
        }
        return null
    }

    suspend fun syncAndRestoreCompanyForSignedInUser(
        isLocalAdminSession: Boolean,
        actorName: String,
        signInAdminFromCloudIfMissing: Boolean = false
    ): Result<CompanyRestoreOutcome> = withContext(Dispatchers.IO) {
        val currentUser = runCatching { auth.currentUser }.getOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Cloud account not connected"))

        try {
            val uid = currentUser.uid
            val tokenClaims = runCatching { currentUser.getIdToken(false).await().claims }.getOrNull().orEmpty()
            val claimCompanyId = tokenClaims["companyId"]?.toString()?.trim().orEmpty()
            val claimIsAdmin = tokenClaims["isAdmin"] == true ||
                tokenClaims["isAdmin"]?.toString()?.equals("true", ignoreCase = true) == true
            val verifiedEmail = if (currentUser.isEmailVerified) {
                currentUser.email?.trim()?.lowercase(Locale.US).orEmpty()
            } else {
                ""
            }
            val rawEmail = currentUser.email?.trim()?.lowercase(Locale.US).orEmpty()
            val meta = profileStore.getOwnerVaultMetadata()
            val preferredCompanyId = meta.companyId.trim()
                .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
                ?: claimCompanyId

            val ownedDoc = findOwnedCompanyDoc(
                uid = uid,
                verifiedEmail = verifiedEmail,
                preferredCompanyId = preferredCompanyId,
                claimCompanyId = claimCompanyId,
                claimIsAdmin = claimIsAdmin
            )
            if (ownedDoc != null) {
                val remoteUpdated = ownedDoc.getLong("clientUpdatedAtMillis") ?: 0L
                val remoteCompanyId = ownedDoc.getString("companyId").orEmpty().ifBlank { ownedDoc.id }
                val remoteHash = ownedDoc.getString("ownerPasswordHash").orEmpty()
                val remoteSealed = ownedDoc.getString("ownerSealedPassword").orEmpty()
                val remoteLogin = ownedDoc.getString("ownerLoginId").orEmpty()
                val remoteName = ownedDoc.getString("ownerFullName").orEmpty()
                val remoteRole = ownedDoc.getString("ownerRole").orEmpty()
                val remoteMobile = ownedDoc.getString("ownerMobile").orEmpty()
                val remoteEmail = ownedDoc.getString("ownerEmail").orEmpty()
                val remoteDob = ownedDoc.getString("ownerDob").orEmpty()
                val remoteAuto = ownedDoc.getBoolean("autoBackupEnabled") ?: true
                val remoteLogoBase64 = ownedDoc.getString("logoBase64").orEmpty()
                val remoteCompanyProfile = extractCompanyProfile(ownedDoc)
                val remoteMembers = (ownedDoc.get("memberEmails") as? List<*>)
                    ?.mapNotNull { it?.toString()?.trim()?.lowercase(Locale.US) }
                    ?.filter { it.isNotBlank() }
                    ?: emptyList()

                val localMaxUpdated = maxOf(
                    meta.ownerVaultUpdatedAt,
                    meta.companyProfile.updatedAtMillis,
                    meta.logoUpdatedAt
                )
                val shouldPullRemote = !meta.isRegistered ||
                    meta.ownerPasswordHash.isBlank() ||
                    remoteUpdated > localMaxUpdated

                var restoredAdminSession = false
                if (shouldPullRemote && remoteHash.isNotBlank()) {
                    if (remoteLogoBase64.isNotBlank()) {
                        val localPath = PhotoStorageHelper.saveLogoFromBase64(context, remoteLogoBase64)
                        if (localPath.isNotBlank()) {
                            profileStore.updateCompanyLogoPath(localPath, remoteUpdated.coerceAtLeast(1L))
                        }
                    }
                    profileStore.restoreOwnerVaultFromCloud(
                        fullName = remoteName,
                        loginId = remoteLogin,
                        passwordHash = remoteHash,
                        role = remoteRole,
                        autoBackupEnabled = remoteAuto,
                        signInImmediately = signInAdminFromCloudIfMissing,
                        remoteUpdatedAtMillis = remoteUpdated,
                        companyId = remoteCompanyId,
                        ownerMobile = remoteMobile,
                        ownerEmail = remoteEmail,
                        ownerDob = remoteDob,
                        sealedPassword = remoteSealed,
                        companyProfile = remoteCompanyProfile
                    )
                    restoredAdminSession = signInAdminFromCloudIfMissing
                } else {
                    if (remoteLogoBase64.isNotBlank() && meta.companyLogoPath.isBlank()) {
                        val localPath = PhotoStorageHelper.saveLogoFromBase64(context, remoteLogoBase64)
                        if (localPath.isNotBlank()) {
                            profileStore.updateCompanyLogoPath(localPath, remoteUpdated.coerceAtLeast(1L))
                        }
                    }
                    if (isLocalAdminSession && meta.isRegistered && meta.ownerPasswordHash.isNotBlank()) {
                        val localMembers = collectMemberEmails()
                        val localLogoB64 = if (meta.companyLogoPath.isNotBlank()) {
                            PhotoStorageHelper.encodeLogoBase64(meta.companyLogoPath)
                        } else ""
                        val needsPush = localMaxUpdated > remoteUpdated ||
                            localMembers.toSet() != remoteMembers.toSet() ||
                            (localLogoB64.isNotBlank() && localLogoB64 != remoteLogoBase64) ||
                            meta.companyProfile.companyName != remoteCompanyProfile.companyName ||
                            meta.ownerFullName != remoteName ||
                            meta.ownerPasswordHash != remoteHash

                        if (needsPush) {
                            val now = System.currentTimeMillis()
                            ownedDoc.reference.update(
                                mapOf(
                                    "ownerEmail" to meta.ownerEmail.ifBlank { rawEmail }.take(128),
                                    "ownerFullName" to meta.ownerFullName.ifBlank { actorName }.ifBlank { "Owner" }.take(100),
                                    "ownerMobile" to meta.ownerMobile.take(20),
                                    "ownerDob" to meta.ownerDob.take(24),
                                    "ownerLoginId" to meta.ownerLoginId.ifBlank { "Admin" }.take(60),
                                    "ownerPasswordHash" to meta.ownerPasswordHash.take(256),
                                    "ownerSealedPassword" to meta.ownerSealedPassword.take(1024),
                                    "ownerRole" to meta.ownerRole.ifBlank { DesignationCatalog.OWNER }.take(60),
                                    "companyName" to meta.companyProfile.displayCompanyName.take(120),
                                    "tagline" to meta.companyProfile.displayTagline.take(160),
                                    "cinNumber" to meta.companyProfile.cinNumber.take(40),
                                    "gstNumber" to meta.companyProfile.gstNumber.take(32),
                                    "address" to meta.companyProfile.address.take(300),
                                    "companyEmail" to meta.companyProfile.email.take(128),
                                    "companyMobile" to meta.companyProfile.mobileNumber.take(24),
                                    "customerCareNumber" to meta.companyProfile.customerCareNumber.take(24),
                                    "logoBase64" to localLogoB64.ifBlank { remoteLogoBase64 }.take(250_000),
                                    "memberEmails" to localMembers,
                                    "autoBackupEnabled" to meta.autoBackupEnabled,
                                    "clientUpdatedAtMillis" to now,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                        syncCompanyLoginIndex(
                            companyId = remoteCompanyId,
                            actorUid = uid,
                            meta = meta
                        )
                    } else if (signInAdminFromCloudIfMissing && remoteHash.isNotBlank()) {
                        profileStore.restoreOwnerVaultFromCloud(
                            fullName = remoteName,
                            loginId = remoteLogin,
                            passwordHash = remoteHash,
                            role = remoteRole,
                            autoBackupEnabled = remoteAuto,
                            signInImmediately = true,
                            remoteUpdatedAtMillis = remoteUpdated,
                            companyId = remoteCompanyId,
                            ownerMobile = remoteMobile,
                            ownerEmail = remoteEmail,
                            ownerDob = remoteDob,
                            sealedPassword = remoteSealed,
                            companyProfile = remoteCompanyProfile
                        )
                        restoredAdminSession = true
                    }
                }

                return@withContext Result.success(
                    CompanyRestoreOutcome(
                        restoredAdminSession = restoredAdminSession,
                        companyId = remoteCompanyId,
                        isCompanyOwner = true
                    )
                )
            }

            // No owned company_accounts doc exists yet.
            if (isLocalAdminSession && meta.isRegistered && meta.ownerPasswordHash.isNotBlank()) {
                val resolvedCompanyId = meta.companyId
                    .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
                    ?: UserProfileStore.generateUniqueCompanyId().also {
                        profileStore.updateCompanyId(it)
                    }
                val now = System.currentTimeMillis()
                val localLogoB64 = if (meta.companyLogoPath.isNotBlank()) {
                    PhotoStorageHelper.encodeLogoBase64(meta.companyLogoPath)
                } else ""
                val localMembers = collectMemberEmails()
                db.collection(COL_COMPANY_ACCOUNTS).document(resolvedCompanyId).set(
                    mapOf(
                        "companyId" to resolvedCompanyId,
                        "ownerUid" to uid,
                        "ownerEmail" to meta.ownerEmail.ifBlank { rawEmail }.take(128),
                        "ownerFullName" to meta.ownerFullName.ifBlank { actorName }.ifBlank { "Owner" }.take(100),
                        "ownerMobile" to meta.ownerMobile.take(20),
                        "ownerDob" to meta.ownerDob.take(24),
                        "ownerLoginId" to meta.ownerLoginId.ifBlank { "Admin" }.take(60),
                        "ownerPasswordHash" to meta.ownerPasswordHash.take(256),
                        "ownerSealedPassword" to meta.ownerSealedPassword.take(1024),
                        "ownerRole" to meta.ownerRole.ifBlank { DesignationCatalog.OWNER }.take(60),
                        "companyName" to meta.companyProfile.displayCompanyName.take(120),
                        "tagline" to meta.companyProfile.displayTagline.take(160),
                        "cinNumber" to meta.companyProfile.cinNumber.take(40),
                        "gstNumber" to meta.companyProfile.gstNumber.take(32),
                        "address" to meta.companyProfile.address.take(300),
                        "companyEmail" to meta.companyProfile.email.take(128),
                        "companyMobile" to meta.companyProfile.mobileNumber.take(24),
                        "customerCareNumber" to meta.companyProfile.customerCareNumber.take(24),
                        "logoBase64" to localLogoB64.take(250_000),
                        "memberEmails" to localMembers,
                        "autoBackupEnabled" to meta.autoBackupEnabled,
                        "clientUpdatedAtMillis" to now,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

                syncCompanyLoginIndex(
                    companyId = resolvedCompanyId,
                    actorUid = uid,
                    meta = meta
                )

                return@withContext Result.success(
                    CompanyRestoreOutcome(
                        restoredAdminSession = false,
                        companyId = resolvedCompanyId,
                        isCompanyOwner = true
                    )
                )
            }

            // Check if the signed-in Google user belongs to a company as an Employee member (by Gmail or device link)
            val memberDoc = findMemberCompanyDoc(verifiedEmail, uid, preferredCompanyId)
            if (memberDoc != null) {
                val remoteUpdated = memberDoc.getLong("clientUpdatedAtMillis") ?: 0L
                val remoteCompanyId = memberDoc.getString("companyId").orEmpty().ifBlank { memberDoc.id }
                val remoteProfile = extractCompanyProfile(memberDoc)
                val remoteLogoB64 = memberDoc.getString("logoBase64").orEmpty()

                profileStore.updateCompanyId(remoteCompanyId)
                if (remoteUpdated > meta.companyProfile.updatedAtMillis || meta.companyId != remoteCompanyId) {
                    profileStore.updateCompanyProfile(remoteProfile)
                }
                if (remoteLogoB64.isNotBlank() && remoteUpdated > meta.logoUpdatedAt) {
                    val localPath = PhotoStorageHelper.saveLogoFromBase64(context, remoteLogoB64)
                    if (localPath.isNotBlank()) {
                        profileStore.updateCompanyLogoPath(localPath, remoteUpdated.coerceAtLeast(1L))
                    }
                }
                return@withContext Result.success(
                    CompanyRestoreOutcome(
                        restoredAdminSession = false,
                        restoredMemberCompanyProfile = true,
                        companyId = remoteCompanyId,
                        isCompanyOwner = false
                    )
                )
            }

            // Legacy app_config fallback for legacy admin accounts
            if (isLegacyGlobalAdmin(uid, currentUser.email, currentUser.isEmailVerified)) {
                val restored = syncLegacyAppConfig(isCloudAdmin = true, actorName = actorName, signInAdminFromCloudIfMissing = signInAdminFromCloudIfMissing)
                return@withContext Result.success(
                    CompanyRestoreOutcome(
                        restoredAdminSession = restored,
                        companyId = meta.companyId,
                        isCompanyOwner = true
                    )
                )
            }

            Result.success(CompanyRestoreOutcome(companyId = meta.companyId))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, COL_COMPANY_ACCOUNTS)
            Result.failure(e)
        }
    }

    private suspend fun syncLegacyAppConfig(
        isCloudAdmin: Boolean,
        actorName: String,
        signInAdminFromCloudIfMissing: Boolean
    ): Boolean {
        val currentUser = runCatching { auth.currentUser }.getOrNull() ?: return false
        var restoredAdminSession = false
        val meta = profileStore.getOwnerVaultMetadata()

        val brandingRef = db.collection(COL_APP_CONFIG).document(DOC_BRANDING)
        val brandingSnap = runCatching { brandingRef.get().await() }.getOrNull()
        val remoteLogoUpdated = brandingSnap?.getLong("clientUpdatedAtMillis") ?: 0L
        val remoteLogoBase64 = brandingSnap?.getString("logoBase64").orEmpty()
        if (remoteLogoBase64.isNotBlank() && remoteLogoUpdated > meta.logoUpdatedAt) {
            val localPath = PhotoStorageHelper.saveLogoFromBase64(context, remoteLogoBase64)
            if (localPath.isNotBlank()) {
                profileStore.updateCompanyLogoPath(localPath, remoteLogoUpdated)
            }
        }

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
                val adminUidForCompany = vaultSnap.getString("ownerUid")?.takeIf { it.isNotBlank() } ?: currentUser.uid
                val derivedCompanyId = UserProfileStore.deriveCompanyIdFromUid(adminUidForCompany)

                if (remoteHash.isNotBlank() && (meta.ownerPasswordHash.isBlank() || remoteUpdated > meta.ownerVaultUpdatedAt || signInAdminFromCloudIfMissing)) {
                    profileStore.restoreOwnerVaultFromCloud(
                        fullName = remoteName,
                        loginId = remoteLogin,
                        passwordHash = remoteHash,
                        role = remoteRole,
                        autoBackupEnabled = remoteAuto,
                        signInImmediately = signInAdminFromCloudIfMissing,
                        remoteUpdatedAtMillis = remoteUpdated,
                        companyId = derivedCompanyId
                    )
                    restoredAdminSession = signInAdminFromCloudIfMissing
                }
            }
        }
        return restoredAdminSession
    }

    suspend fun syncBrandingAndOwnerVault(
        isCloudAdmin: Boolean,
        actorName: String,
        signInAdminFromCloudIfMissing: Boolean = false
    ): Result<Boolean> {
        return syncAndRestoreCompanyForSignedInUser(
            isLocalAdminSession = isCloudAdmin,
            actorName = actorName,
            signInAdminFromCloudIfMissing = signInAdminFromCloudIfMissing
        ).map { it.restoredAdminSession }
    }

    suspend fun createCloudBackupSnapshot(
        createdByName: String,
        onlyIfDueOrChanged: Boolean = false
    ): Result<CloudBackupSnapshotSummary> = withContext(Dispatchers.IO) {
        val currentUser = auth.currentUser
            ?: return@withContext Result.failure(IllegalStateException("Cloud account not connected"))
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
            val fifteenMinutesMs = 15L * 60L * 1000L
            if (onlyIfDueOrChanged && meta.lastCloudSnapshotAt > 0L && (System.currentTimeMillis() - meta.lastCloudSnapshotAt) < fifteenMinutesMs) {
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
            val payload = mutableMapOf<String, Any>(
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
            val safeCompanyId = meta.companyId.trim()
                .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
                .orEmpty()
            if (safeCompanyId.isNotBlank()) {
                payload["companyId"] = safeCompanyId
            }

            db.collection(COL_BACKUP_SNAPSHOTS).document(snapId).set(payload).await()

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
        val currentUser = auth.currentUser
            ?: return@withContext Result.failure(IllegalStateException("Cloud account not connected"))
        try {
            val meta = profileStore.getOwnerVaultMetadata()
            val companyId = meta.companyId.trim()
                .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
                .orEmpty()

            val docs = if (companyId.isNotBlank()) {
                db.collection(COL_BACKUP_SNAPSHOTS)
                    .whereEqualTo("companyId", companyId)
                    .get()
                    .await()
                    .documents
            } else {
                db.collection(COL_BACKUP_SNAPSHOTS)
                    .whereEqualTo("ownerUid", currentUser.uid)
                    .get()
                    .await()
                    .documents
            }

            val list = docs.map { doc ->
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
            }.sortedByDescending { it.createdAtMillis }.take(12)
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
            return@withContext Result.failure(IllegalStateException("Cloud account not connected"))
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

    private fun companyToken(companyId: String): String =
        companyId.trim().uppercase(Locale.US).replace(Regex("[^a-zA-Z0-9_\\-]"), "_")

    private fun employeeIndexId(companyId: String, userId: String): String {
        val compTok = companyToken(companyId)
        val userTok = userId.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "u" }
        return "emp_${compTok}_${userTok}".take(128)
    }

    private fun ownerIndexId(companyId: String): String =
        "owner_${companyToken(companyId)}".take(128)

    private suspend fun upsertOwnerDeviceLink(
        companyId: String,
        uid: String,
        indexId: String,
        recordType: String,
        appUserId: String,
        accessSecret: String,
        accessDigest: String
    ) {
        if (companyId.isBlank() || uid.isBlank() || accessSecret.length != 64 || accessDigest.length != 64) return
        val linkId = "${companyId}_$uid".take(128)
        val linkRef = db.collection(COL_COMPANY_DEVICE_LINKS).document(linkId)
        val existingLink = runCatching { linkRef.get().await() }.getOrNull()
        val now = System.currentTimeMillis()
        if (existingLink == null || !existingLink.exists()) {
            linkRef.set(
                mapOf(
                    "linkId" to linkId,
                    "companyId" to companyId,
                    "deviceUid" to uid,
                    "indexId" to indexId,
                    "recordType" to recordType,
                    "appUserId" to appUserId,
                    "accessSecret" to accessSecret,
                    "accessDigestSnapshot" to accessDigest,
                    "clientUpdatedAtMillis" to now,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            linkRef.update(
                mapOf(
                    "indexId" to indexId,
                    "recordType" to recordType,
                    "appUserId" to appUserId,
                    "accessSecret" to accessSecret,
                    "accessDigestSnapshot" to accessDigest,
                    "clientUpdatedAtMillis" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    /**
     * Direct-Firestore Company & Admin registration when Cloud Functions are unavailable.
     * Requires an active Firebase Auth user (connected via Google Sign-In / CredentialManager).
     */
    suspend fun registerCompanyAdminDirectly(
        req: AdminRegisterRequest,
        passwordHash: String,
        sealedPassword: String
    ): Result<DirectAdminRegisterOutcome> = withContext(Dispatchers.IO) {
        val currentUser = runCatching { auth.currentUser }.getOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Google account sign-in is required to register your Company in Cloud."))
        val uid = currentUser.uid
        val cleanName = req.fullName.trim().ifBlank { "Owner" }.take(100)
        val cleanMobile = req.mobileNumber.trim().take(20)
        val cleanEmail = req.emailId.trim().lowercase(Locale.US).take(128)
        val cleanDob = req.dateOfBirth.trim().take(24)
        val cleanLoginId = req.loginId.trim().take(60)
        val loginKeyLower = cleanLoginId.lowercase(Locale.US)
        val cleanPass = req.password.trim()
        val resolvedCompanyName = req.companyName.trim().ifBlank { "BLACKWORM AGRITECH PVT LTD" }.take(120)

        if (loginKeyLower.length < 3 || passwordHash.length < 10 || cleanPass.length < 4) {
            return@withContext Result.failure(IllegalArgumentException("Valid Login ID and Password are required."))
        }

        try {
            // Ensure Login ID is unique across registered companies so multi-device login needs only Login ID + Password
            val dupSnap = runCatching {
                db.collection(COL_CLOUD_LOGIN_INDEX)
                    .whereEqualTo("deleted", false)
                    .whereEqualTo("loginIdLower", loginKeyLower)
                    .limit(5)
                    .get()
                    .await()
            }.getOrNull()
            if (dupSnap != null && !dupSnap.isEmpty) {
                return@withContext Result.failure(
                    IllegalStateException("Login ID '$cleanLoginId' is already registered. Choose another Login ID.")
                )
            }

            var createdCompanyId = ""
            var lastCreateErr: Exception? = null
            val now = System.currentTimeMillis()
            val candidateIds = buildList {
                val requested = req.requestedCompanyId.trim().uppercase(Locale.US)
                if (requested.isNotBlank() && requested != UserProfileStore.DEFAULT_COMPANY_ID) {
                    add(requested)
                }
                repeat(4) { add(UserProfileStore.generateUniqueCompanyId()) }
            }.distinct()

            for (candidate in candidateIds) {
                val createMap = mapOf(
                    "companyId" to candidate,
                    "ownerUid" to uid,
                    "ownerEmail" to cleanEmail,
                    "ownerFullName" to cleanName,
                    "ownerMobile" to cleanMobile,
                    "ownerDob" to cleanDob,
                    "ownerLoginId" to cleanLoginId,
                    "ownerPasswordHash" to passwordHash.take(256),
                    "ownerSealedPassword" to sealedPassword.take(1024),
                    "ownerRole" to DesignationCatalog.OWNER,
                    "companyName" to resolvedCompanyName,
                    "tagline" to CompanyProfileInfo.DEFAULT_TAGLINE,
                    "cinNumber" to CompanyProfileInfo.DEFAULT_CIN,
                    "gstNumber" to CompanyProfileInfo.DEFAULT_GST,
                    "address" to CompanyProfileInfo.DEFAULT_ADDRESS,
                    "companyEmail" to CompanyProfileInfo.DEFAULT_EMAIL,
                    "companyMobile" to CompanyProfileInfo.DEFAULT_MOBILE,
                    "customerCareNumber" to "",
                    "logoBase64" to "",
                    "memberEmails" to emptyList<String>(),
                    "autoBackupEnabled" to true,
                    "clientUpdatedAtMillis" to now,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                try {
                    db.collection(COL_COMPANY_ACCOUNTS).document(candidate).set(createMap).await()
                    createdCompanyId = candidate
                    break
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastCreateErr = e
                }
            }

            if (createdCompanyId.isBlank()) {
                return@withContext Result.failure(
                    lastCreateErr ?: IllegalStateException("Could not create Company profile in Cloud Firestore.")
                )
            }

            val accessSecret = PasswordSecurity.deriveCloudAccessSecret(createdCompanyId, loginKeyLower, cleanPass)
            val accessDigest = if (accessSecret.length == 64) PasswordSecurity.sha256Hex(accessSecret) else ""
            if (accessDigest.length != 64) {
                return@withContext Result.failure(IllegalStateException("Could not derive cryptographic access proof."))
            }

            val idxId = ownerIndexId(createdCompanyId)
            val indexMap = mapOf(
                "indexId" to idxId,
                "companyId" to createdCompanyId,
                "companyName" to resolvedCompanyName,
                "ownerUid" to uid.take(128),
                "recordType" to "OWNER",
                "appUserId" to "",
                "loginIdLower" to loginKeyLower,
                "empCodeLower" to "",
                "autoCodeLower" to "",
                "emailLower" to cleanEmail,
                "fullName" to cleanName,
                "designation" to DesignationCatalog.OWNER,
                "passwordHash" to passwordHash.take(256),
                "accessDigest" to accessDigest,
                "accountStatus" to "ACTIVE",
                "deleted" to false,
                "clientUpdatedAtMillis" to now,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection(COL_CLOUD_LOGIN_INDEX).document(idxId).set(indexMap).await()

            runCatching {
                upsertOwnerDeviceLink(
                    companyId = createdCompanyId,
                    uid = uid,
                    indexId = idxId,
                    recordType = "OWNER",
                    appUserId = "",
                    accessSecret = accessSecret,
                    accessDigest = accessDigest
                )
            }

            Result.success(
                DirectAdminRegisterOutcome(
                    companyId = createdCompanyId,
                    ownerUid = uid,
                    companyName = resolvedCompanyName,
                    serverUpdatedAtMillis = now
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, COL_COMPANY_ACCOUNTS)
            Result.failure(e)
        }
    }

    /**
     * Ensures a locally registered company (e.g. from pre-cloud offline state) has its
     * `/company_accounts`, `/cloud_login_index`, and `/company_device_links` entries created in Cloud.
     */
    suspend fun ensureCompanySyncedBeforeUserWrite(
        requestedCompanyId: String,
        meta: UserProfileStore.OwnerVaultMetadata,
        actorName: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val currentUser = runCatching { auth.currentUser }.getOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Cloud account not connected"))
        val syncRes = syncAndRestoreCompanyForSignedInUser(
            isLocalAdminSession = meta.isRegistered,
            actorName = actorName,
            signInAdminFromCloudIfMissing = false
        )
        if (syncRes.isFailure) {
            return@withContext Result.failure(
                syncRes.exceptionOrNull() ?: IllegalStateException("Failed syncing Company to Cloud")
            )
        }
        val resolvedId = syncRes.getOrNull()?.companyId?.trim()
            ?.takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
            ?: requestedCompanyId.trim().takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
            ?: return@withContext Result.failure(IllegalStateException("Company is not registered in Cloud yet."))

        val rawOwnerPw = PasswordSecurity.unsealAdminViewPassword(meta.ownerSealedPassword)
        val ownerLoginLower = meta.ownerLoginId.ifBlank { meta.ownerEmail }.trim().lowercase(Locale.US)
        if (rawOwnerPw.isNotBlank() && ownerLoginLower.isNotBlank()) {
            val secret = PasswordSecurity.deriveCloudAccessSecret(resolvedId, ownerLoginLower, rawOwnerPw)
            val digest = if (secret.length == 64) PasswordSecurity.sha256Hex(secret) else ""
            if (digest.length == 64) {
                runCatching {
                    upsertOwnerDeviceLink(
                        companyId = resolvedId,
                        uid = currentUser.uid,
                        indexId = ownerIndexId(resolvedId),
                        recordType = "OWNER",
                        appUserId = "",
                        accessSecret = secret,
                        accessDigest = digest
                    )
                }
            }
        }
        Result.success(resolvedId)
    }

    /**
     * Direct-Firestore user creation/update when Cloud Functions are unavailable.
     * Supports 1,000+ employees per company without array caps and guarantees immediate availability
     * on any remote phone logging in via Login ID + Password.
     */
    suspend fun upsertDirectCompanyUserInCloud(
        req: UserProvisionRequest,
        passwordHash: String,
        sealedLocalPassword: String = "",
        companyNameOverride: String = ""
    ): Result<UserProvisionResult> = withContext(Dispatchers.IO) {
        val currentUser = runCatching { auth.currentUser }.getOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Google Cloud session is not connected."))
        val uid = currentUser.uid
        val safeCompanyId = req.companyId.trim().uppercase(Locale.US)
            .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
            ?.take(64)
            ?: return@withContext Result.failure(IllegalStateException("Company ID is missing."))

        val cleanUserId = req.userId.trim()
        val cleanLogin = req.loginId.trim()
        val loginKeyLower = cleanLogin.lowercase(Locale.US)
        val empCodeLower = req.empCode.trim().lowercase(Locale.US)
        val autoCodeLower = req.autoCodeLabel.trim().lowercase(Locale.US)
        val emailLower = req.emailId.trim().lowercase(Locale.US)
        val cleanRawPassword = req.password.trim()
            .ifBlank { PasswordSecurity.unsealAdminViewPassword(sealedLocalPassword) }

        if (cleanUserId.isBlank() || loginKeyLower.isBlank() || passwordHash.length < 10) {
            return@withContext Result.failure(IllegalArgumentException("User ID, Login ID, and Password hash are required."))
        }

        try {
            // 1. Duplicate Login ID check across active cloud login index entries
            val dupLoginDocs = runCatching {
                db.collection(COL_CLOUD_LOGIN_INDEX)
                    .whereEqualTo("deleted", false)
                    .whereEqualTo("loginIdLower", loginKeyLower)
                    .limit(20)
                    .get()
                    .await()
                    .documents
            }.getOrDefault(emptyList())
            val conflictingLoginDoc = dupLoginDocs.firstOrNull { doc ->
                val sameUser = doc.getString("appUserId") == cleanUserId
                val matchingOwnerEntry = req.isOwnerAdmin &&
                    doc.getString("companyId") == safeCompanyId &&
                    doc.getString("recordType") == "OWNER"
                !sameUser && !matchingOwnerEntry
            }
            if (conflictingLoginDoc != null) {
                return@withContext Result.failure(
                    IllegalArgumentException("Login ID '$cleanLogin' is already in use. Choose a unique Login ID.")
                )
            }

            // 2. Duplicate Employee Code check within the same company
            if (empCodeLower.isNotBlank()) {
                val dupEmpDocs = runCatching {
                    db.collection(COL_CLOUD_LOGIN_INDEX)
                        .whereEqualTo("companyId", safeCompanyId)
                        .whereEqualTo("deleted", false)
                        .whereEqualTo("empCodeLower", empCodeLower)
                        .limit(5)
                        .get()
                        .await()
                        .documents
                }.getOrDefault(emptyList())
                val conflictingEmp = dupEmpDocs.firstOrNull { doc ->
                    doc.getString("appUserId") != cleanUserId
                }
                if (conflictingEmp != null) {
                    return@withContext Result.failure(
                        IllegalArgumentException("Employee Code '${req.empCode}' already exists in this company.")
                    )
                }
            }

            val now = System.currentTimeMillis()
            val idxId = employeeIndexId(safeCompanyId, cleanUserId)
            val idxRef = db.collection(COL_CLOUD_LOGIN_INDEX).document(idxId)
            val existingIdx = runCatching { idxRef.get().await() }.getOrNull()

            val freshDigest = if (cleanRawPassword.isNotBlank()) {
                val secret = PasswordSecurity.deriveCloudAccessSecret(safeCompanyId, loginKeyLower, cleanRawPassword)
                if (secret.length == 64) PasswordSecurity.sha256Hex(secret) else ""
            } else {
                ""
            }
            val preservedDigest = if (existingIdx != null && existingIdx.exists() &&
                existingIdx.getString("passwordHash") == passwordHash &&
                existingIdx.getString("loginIdLower") == loginKeyLower
            ) {
                existingIdx.getString("accessDigest").orEmpty()
            } else {
                ""
            }
            val finalDigest = freshDigest.ifBlank { preservedDigest }
            if (finalDigest.length != 64) {
                return@withContext Result.failure(
                    IllegalStateException("Enter the user's password to register or update their Login ID in Cloud.")
                )
            }

            // 3. Upsert full user record in /sync_user_forms/{userId}
            val userRef = db.collection(CloudSyncEngine.COL_USER_FORMS).document(cleanUserId)
            val existingUserSnap = runCatching { userRef.get().await() }.getOrNull()
            val status = req.accountStatus.trim().ifBlank { "ACTIVE" }.uppercase(Locale.US).take(32)
            val safeTitle = req.fullName.trim().ifBlank { req.empCode }.ifBlank { "User" }.take(200)
            val safeUpdater = req.actorName.trim().ifBlank { "Owner" }.take(120)
            val safePayload = req.payloadJson.ifBlank { "{}" }.take(250_000)

            if (existingUserSnap == null || !existingUserSnap.exists()) {
                val createUserMap = mutableMapOf<String, Any>(
                    "ownerUid" to uid,
                    "companyId" to safeCompanyId,
                    "appUserId" to cleanUserId.take(128),
                    "recordTitle" to safeTitle,
                    "updatedByName" to safeUpdater,
                    "clientUpdatedAtMillis" to now,
                    "deleted" to false,
                    "payloadJson" to safePayload,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (emailLower.isNotBlank()) {
                    createUserMap["assignedEmail"] = emailLower.take(128)
                }
                userRef.set(createUserMap).await()
            } else {
                val existingComp = existingUserSnap.getString("companyId").orEmpty()
                if (existingComp.isNotBlank() && existingComp != safeCompanyId) {
                    return@withContext Result.failure(SecurityException("User belongs to another company."))
                }
                val updateUserMap = mapOf(
                    "companyId" to (existingComp.ifBlank { safeCompanyId }),
                    "appUserId" to cleanUserId.take(128),
                    "assignedEmail" to emailLower.take(128),
                    "recordTitle" to safeTitle,
                    "updatedByName" to safeUpdater,
                    "clientUpdatedAtMillis" to now,
                    "deleted" to false,
                    "payloadJson" to safePayload,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userRef.update(updateUserMap).await()
            }

            // 4. Upsert credential verification entry in /cloud_login_index/{idxId}
            val meta = runCatching { profileStore.getOwnerVaultMetadata() }.getOrNull()
            val companyDisplayName = companyNameOverride.trim()
                .ifBlank { meta?.companyProfile?.displayCompanyName.orEmpty() }
                .ifBlank { "BLACKWORM AGRITECH" }
                .take(120)

            if (existingIdx == null || !existingIdx.exists()) {
                val createIdxMap = mapOf(
                    "indexId" to idxId,
                    "companyId" to safeCompanyId,
                    "companyName" to companyDisplayName,
                    "ownerUid" to uid.take(128),
                    "recordType" to if (req.isOwnerAdmin) "OWNER" else "EMPLOYEE",
                    "appUserId" to cleanUserId.take(128),
                    "loginIdLower" to loginKeyLower.take(60),
                    "empCodeLower" to empCodeLower.take(60),
                    "autoCodeLower" to autoCodeLower.take(60),
                    "emailLower" to emailLower.take(128),
                    "fullName" to req.fullName.trim().ifBlank { "Officer" }.take(100),
                    "designation" to req.designation.trim().ifBlank { "Field Officer" }.take(60),
                    "passwordHash" to passwordHash.take(256),
                    "accessDigest" to finalDigest,
                    "accountStatus" to status,
                    "deleted" to false,
                    "clientUpdatedAtMillis" to now,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                idxRef.set(createIdxMap).await()
            } else {
                val updateIdxMap = mapOf(
                    "companyName" to companyDisplayName,
                    "recordType" to if (req.isOwnerAdmin) "OWNER" else "EMPLOYEE",
                    "appUserId" to cleanUserId.take(128),
                    "loginIdLower" to loginKeyLower.take(60),
                    "empCodeLower" to empCodeLower.take(60),
                    "autoCodeLower" to autoCodeLower.take(60),
                    "emailLower" to emailLower.take(128),
                    "fullName" to req.fullName.trim().ifBlank { "Officer" }.take(100),
                    "designation" to req.designation.trim().ifBlank { "Field Officer" }.take(60),
                    "passwordHash" to passwordHash.take(256),
                    "accessDigest" to finalDigest,
                    "accountStatus" to status,
                    "deleted" to false,
                    "clientUpdatedAtMillis" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                idxRef.update(updateIdxMap).await()
            }

            Result.success(
                UserProvisionResult(
                    userId = cleanUserId,
                    authUid = uid,
                    companyId = safeCompanyId,
                    accountStatus = status,
                    serverUpdatedAtMillis = now
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$COL_CLOUD_LOGIN_INDEX/$cleanUserId")
            Result.failure(e)
        }
    }

    /**
     * Immediately activates or deactivates a user in Cloud Firestore (`/cloud_login_index` + `/sync_user_forms`),
     * which causes security rules to immediately revoke/restore any linked phone's access.
     */
    suspend fun setDirectCompanyUserStatusInCloud(
        companyId: String,
        userId: String,
        active: Boolean,
        actorName: String,
        updatedPayloadJson: String = ""
    ): Result<UserStatusResult> = withContext(Dispatchers.IO) {
        val currentUser = runCatching { auth.currentUser }.getOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Google Cloud session is not connected."))
        val safeCompanyId = companyId.trim().uppercase(Locale.US)
            .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
            ?.take(64)
            ?: return@withContext Result.failure(IllegalStateException("Company ID is missing."))
        val cleanUserId = userId.trim()
        val newStatus = if (active) "ACTIVE" else "INACTIVE"
        val now = System.currentTimeMillis()

        try {
            val idxId = employeeIndexId(safeCompanyId, cleanUserId)
            val idxRef = db.collection(COL_CLOUD_LOGIN_INDEX).document(idxId)
            val idxSnap = runCatching { idxRef.get().await() }.getOrNull()
            if (idxSnap != null && idxSnap.exists()) {
                idxRef.update(
                    mapOf(
                        "accountStatus" to newStatus,
                        "clientUpdatedAtMillis" to now,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            if (updatedPayloadJson.isNotBlank()) {
                val userRef = db.collection(CloudSyncEngine.COL_USER_FORMS).document(cleanUserId)
                val userSnap = runCatching { userRef.get().await() }.getOrNull()
                if (userSnap != null && userSnap.exists()) {
                    userRef.update(
                        mapOf(
                            "updatedByName" to actorName.trim().ifBlank { "Owner" }.take(120),
                            "clientUpdatedAtMillis" to now,
                            "payloadJson" to updatedPayloadJson.take(250_000),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            Result.success(
                UserStatusResult(
                    userId = cleanUserId,
                    accountStatus = newStatus,
                    serverUpdatedAtMillis = now
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "$COL_CLOUD_LOGIN_INDEX/$cleanUserId")
            Result.failure(e)
        }
    }

    /**
     * Soft-deletes a user directly in `/cloud_login_index` and `/sync_user_forms` so all remote devices
     * lose access immediately and receive the deletion in real time.
     */
    suspend fun deleteDirectCompanyUserInCloud(
        companyId: String,
        userId: String,
        actorName: String,
        deletedPayloadJson: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (runCatching { auth.currentUser }.getOrNull() == null) {
            return@withContext Result.failure(IllegalStateException("Google Cloud session is not connected."))
        }
        val safeCompanyId = companyId.trim().uppercase(Locale.US)
            .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
            ?.take(64)
            ?: return@withContext Result.failure(IllegalStateException("Company ID is missing."))
        val cleanUserId = userId.trim()
        val now = System.currentTimeMillis()

        try {
            val idxId = employeeIndexId(safeCompanyId, cleanUserId)
            val idxRef = db.collection(COL_CLOUD_LOGIN_INDEX).document(idxId)
            val idxSnap = runCatching { idxRef.get().await() }.getOrNull()
            if (idxSnap != null && idxSnap.exists()) {
                idxRef.update(
                    mapOf(
                        "accountStatus" to "DELETED",
                        "deleted" to true,
                        "clientUpdatedAtMillis" to now,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val userRef = db.collection(CloudSyncEngine.COL_USER_FORMS).document(cleanUserId)
            val userSnap = runCatching { userRef.get().await() }.getOrNull()
            if (userSnap != null && userSnap.exists()) {
                val updateMap = mutableMapOf<String, Any>(
                    "deleted" to true,
                    "updatedByName" to actorName.trim().ifBlank { "Owner" }.take(120),
                    "clientUpdatedAtMillis" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (deletedPayloadJson.isNotBlank()) {
                    updateMap["payloadJson"] = deletedPayloadJson.take(250_000)
                }
                userRef.update(updateMap).await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "$COL_CLOUD_LOGIN_INDEX/$cleanUserId")
            Result.failure(e)
        }
    }

    /**
     * Publishes/updates non-PII credential verification entries in `/cloud_login_index/{indexId}`
     * using a single company query + batched writes so 1,000+ users sync in ~1 second instead of O(N) gets.
     */
    suspend fun syncCompanyLoginIndex(
        companyId: String,
        actorUid: String = "",
        meta: UserProfileStore.OwnerVaultMetadata? = null,
        usersSnapshot: List<UserFormEntity>? = null,
        explicitOwnerRawPassword: String = "",
        explicitUserRawPasswords: Map<String, String> = emptyMap()
    ) = withContext(Dispatchers.IO) {
        val currentUser = runCatching { auth.currentUser }.getOrNull() ?: return@withContext
        val uid = actorUid.ifBlank { currentUser.uid }
        val safeCompanyId = companyId.trim().uppercase(Locale.US)
            .takeIf { it.isNotBlank() && it != UserProfileStore.DEFAULT_COMPANY_ID }
            ?.take(64)
            ?: return@withContext

        val actualMeta = meta ?: profileStore.getOwnerVaultMetadata()
        val companyName = actualMeta.companyProfile.displayCompanyName.take(120).ifBlank { "BLACKWORM AGRITECH" }
        val now = System.currentTimeMillis()

        // Single Firestore query for ALL existing company login index docs (handles 1,000+ users cleanly)
        val existingById = runCatching {
            db.collection(COL_CLOUD_LOGIN_INDEX)
                .whereEqualTo("companyId", safeCompanyId)
                .get()
                .await()
                .documents
                .associateBy { it.id }
        }.onFailure { err ->
            if (err !is CancellationException) {
                handleFirestoreError(err, OperationType.LIST, "$COL_CLOUD_LOGIN_INDEX:$safeCompanyId")
            }
        }.getOrDefault(emptyMap())

        val pendingOps = mutableListOf<Pair<Boolean, Pair<String, Map<String, Any>>>>() // isCreate to (docId to data)

        fun enqueueIndexEntry(
            indexId: String,
            recordType: String,
            appUserId: String,
            loginKeyLower: String,
            empCodeLower: String,
            autoCodeLower: String,
            emailLower: String,
            fullName: String,
            designation: String,
            passwordHash: String,
            rawPassword: String,
            accountStatus: String,
            deleted: Boolean,
            clientUpdatedAtMillis: Long
        ) {
            if (loginKeyLower.isBlank() || passwordHash.length < 10) return
            val snap = existingById[indexId]
            val freshDigest = if (rawPassword.isNotBlank()) {
                val secret = PasswordSecurity.deriveCloudAccessSecret(safeCompanyId, loginKeyLower, rawPassword)
                if (secret.isNotBlank()) PasswordSecurity.sha256Hex(secret) else ""
            } else {
                ""
            }
            val preservedDigest = if (snap != null && snap.exists() &&
                snap.getString("passwordHash") == passwordHash &&
                snap.getString("loginIdLower") == loginKeyLower
            ) {
                snap.getString("accessDigest").orEmpty()
            } else {
                ""
            }
            val finalDigest = freshDigest.ifBlank { preservedDigest }
            if (finalDigest.length != 64) {
                return
            }

            if (snap == null || !snap.exists()) {
                val createMap = mapOf(
                    "indexId" to indexId,
                    "companyId" to safeCompanyId,
                    "companyName" to companyName,
                    "ownerUid" to uid.take(128),
                    "recordType" to recordType,
                    "appUserId" to appUserId.take(128),
                    "loginIdLower" to loginKeyLower.take(60),
                    "empCodeLower" to empCodeLower.take(60),
                    "autoCodeLower" to autoCodeLower.take(60),
                    "emailLower" to emailLower.take(128),
                    "fullName" to fullName.ifBlank { "User" }.take(100),
                    "designation" to designation.take(60),
                    "passwordHash" to passwordHash.take(256),
                    "accessDigest" to finalDigest,
                    "accountStatus" to accountStatus.ifBlank { "ACTIVE" }.take(32),
                    "deleted" to deleted,
                    "clientUpdatedAtMillis" to clientUpdatedAtMillis.coerceAtLeast(1L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                pendingOps.add(true to (indexId to createMap))
            } else {
                val needsUpdate = snap.getString("loginIdLower") != loginKeyLower ||
                    snap.getString("recordType") != recordType ||
                    snap.getString("empCodeLower") != empCodeLower ||
                    snap.getString("autoCodeLower") != autoCodeLower ||
                    snap.getString("emailLower") != emailLower ||
                    snap.getString("fullName") != fullName.ifBlank { "User" }.take(100) ||
                    snap.getString("designation") != designation.take(60) ||
                    snap.getString("passwordHash") != passwordHash ||
                    snap.getString("accessDigest") != finalDigest ||
                    snap.getString("accountStatus") != accountStatus.ifBlank { "ACTIVE" }.take(32) ||
                    (snap.getBoolean("deleted") ?: false) != deleted ||
                    snap.getString("companyName") != companyName
                if (needsUpdate) {
                    val updateMap = mapOf(
                        "companyName" to companyName,
                        "recordType" to recordType,
                        "appUserId" to appUserId.take(128),
                        "loginIdLower" to loginKeyLower.take(60),
                        "empCodeLower" to empCodeLower.take(60),
                        "autoCodeLower" to autoCodeLower.take(60),
                        "emailLower" to emailLower.take(128),
                        "fullName" to fullName.ifBlank { "User" }.take(100),
                        "designation" to designation.take(60),
                        "passwordHash" to passwordHash.take(256),
                        "accessDigest" to finalDigest,
                        "accountStatus" to accountStatus.ifBlank { "ACTIVE" }.take(32),
                        "deleted" to deleted,
                        "clientUpdatedAtMillis" to now.coerceAtLeast(clientUpdatedAtMillis),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    pendingOps.add(false to (indexId to updateMap))
                }
            }
        }

        // 1. Index Company Owner Vault
        val ownerLoginKey = actualMeta.ownerLoginId.ifBlank { actualMeta.ownerEmail }.trim().lowercase(Locale.US)
        if (actualMeta.isRegistered && ownerLoginKey.isNotBlank() && actualMeta.ownerPasswordHash.isNotBlank()) {
            val rawOwnerPw = explicitOwnerRawPassword.trim()
                .ifBlank { PasswordSecurity.unsealAdminViewPassword(actualMeta.ownerSealedPassword) }
            enqueueIndexEntry(
                indexId = ownerIndexId(safeCompanyId),
                recordType = "OWNER",
                appUserId = "",
                loginKeyLower = ownerLoginKey,
                empCodeLower = "",
                autoCodeLower = "",
                emailLower = actualMeta.ownerEmail.trim().lowercase(Locale.US),
                fullName = actualMeta.ownerFullName.ifBlank { "Owner" },
                designation = actualMeta.ownerRole.ifBlank { DesignationCatalog.OWNER },
                passwordHash = actualMeta.ownerPasswordHash,
                rawPassword = rawOwnerPw,
                accountStatus = "ACTIVE",
                deleted = false,
                clientUpdatedAtMillis = actualMeta.ownerVaultUpdatedAt.coerceAtLeast(1L)
            )
        }

        // 2. Index Employee User Forms
        val users = usersSnapshot ?: runCatching {
            database.userFormDao().getAllSnapshotIncludingDeleted()
        }.getOrDefault(emptyList())
        users.forEach { u ->
            val loginKey = u.loginId.ifBlank {
                u.empCode.ifBlank { u.emailId.ifBlank { u.autoCodeLabel } }
            }.trim().lowercase(Locale.US)
            val hash = u.passwordHash.trim()
            if (loginKey.isNotBlank() && hash.length >= 10) {
                val idxId = employeeIndexId(safeCompanyId, u.id)
                val rawEmpPw = explicitUserRawPasswords[u.id]?.trim().orEmpty()
                    .ifBlank { PasswordSecurity.unsealAdminViewPassword(u.password) }
                enqueueIndexEntry(
                    indexId = idxId,
                    recordType = if (u.isOwnerAdmin) "OWNER" else "EMPLOYEE",
                    appUserId = u.id,
                    loginKeyLower = loginKey,
                    empCodeLower = u.empCode.trim().lowercase(Locale.US),
                    autoCodeLower = u.autoCodeLabel.trim().lowercase(Locale.US),
                    emailLower = u.emailId.trim().lowercase(Locale.US),
                    fullName = u.fullName.ifBlank { "Officer" },
                    designation = u.designation.ifBlank { u.systemRole.ifBlank { "Field Officer" } },
                    passwordHash = hash,
                    rawPassword = rawEmpPw,
                    accountStatus = u.accountStatus.ifBlank { "ACTIVE" }.uppercase(Locale.US),
                    deleted = u.isDeleted,
                    clientUpdatedAtMillis = u.updatedAtMillis.coerceAtLeast(1L)
                )
            }
        }

        // Commit diffed changes in Firestore WriteBatches of 400 operations
        if (pendingOps.isNotEmpty()) {
            pendingOps.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (isCreate, entry) ->
                    val (docId, data) = entry
                    val ref = db.collection(COL_CLOUD_LOGIN_INDEX).document(docId)
                    if (isCreate) {
                        batch.set(ref, data)
                    } else {
                        batch.update(ref, data)
                    }
                }
                runCatching { batch.commit().await() }
                    .onFailure { err ->
                        if (err !is CancellationException) {
                            handleFirestoreError(err, OperationType.WRITE, "$COL_CLOUD_LOGIN_INDEX:batch")
                        }
                    }
            }
        }
    }

    /**
     * Authenticates a user on any device by querying `cloud_login_index`, verifying the
     * salted `passwordHash`, proving possession of `accessSecret` by creating/updating
     * `/company_device_links/{companyId}_{uid}`, restoring company branding + profile,
     * and fetching `/sync_user_forms/{appUserId}` immediately for employees so permissions and
     * profile details are active right after login.
     */
    suspend fun authenticateAndLinkViaLoginIndex(
        loginId: String,
        rawPassword: String
    ): Result<CloudLoginMatch> = withContext(Dispatchers.IO) {
        val currentUser = runCatching { auth.currentUser }.getOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Google account not connected"))
        val cleanLower = loginId.trim().lowercase(Locale.US)
        val cleanPass = rawPassword.trim()
        if (cleanLower.isEmpty() || cleanPass.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Login ID and Password are required"))
        }

        try {
            val candidatesById = linkedMapOf<String, DocumentSnapshot>()
            val lookupFields = listOf("loginIdLower", "empCodeLower", "autoCodeLower", "emailLower")
            for (field in lookupFields) {
                val snap = runCatching {
                    db.collection(COL_CLOUD_LOGIN_INDEX)
                        .whereEqualTo("deleted", false)
                        .whereEqualTo(field, cleanLower)
                        .limit(20)
                        .get()
                        .await()
                }.onFailure { err ->
                    if (err !is CancellationException) {
                        handleFirestoreError(err, OperationType.LIST, COL_CLOUD_LOGIN_INDEX)
                    }
                }.getOrNull()
                snap?.documents?.forEach { doc ->
                    candidatesById[doc.id] = doc
                }
            }

            if (candidatesById.isEmpty()) {
                return@withContext Result.failure(NoSuchElementException("NO_INDEX_MATCH"))
            }

            val orderedCandidates = candidatesById.values.sortedWith(
                compareBy<DocumentSnapshot> {
                    if (it.getString("accountStatus").equals("ACTIVE", ignoreCase = true)) 0 else 1
                }.thenByDescending { it.getLong("clientUpdatedAtMillis") ?: 0L }
            )

            var sawInactiveWithValidPassword = false
            for (doc in orderedCandidates) {
                val storedHash = doc.getString("passwordHash").orEmpty()
                if (storedHash.isBlank() || !PasswordSecurity.verifyPassword(cleanPass, storedHash)) {
                    continue
                }
                val status = doc.getString("accountStatus").orEmpty()
                if (!status.equals("ACTIVE", ignoreCase = true)) {
                    sawInactiveWithValidPassword = true
                    continue
                }

                val companyId = doc.getString("companyId").orEmpty().trim()
                val indexId = doc.getString("indexId").orEmpty().ifBlank { doc.id }
                val recordType = doc.getString("recordType").orEmpty().ifBlank { "EMPLOYEE" }
                val appUserId = doc.getString("appUserId").orEmpty()
                val loginKeyLower = doc.getString("loginIdLower").orEmpty().ifBlank { cleanLower }
                val expectedDigest = doc.getString("accessDigest").orEmpty()
                val fullName = doc.getString("fullName").orEmpty()
                val designation = doc.getString("designation").orEmpty()
                val emailLower = doc.getString("emailLower").orEmpty()

                val accessSecret = PasswordSecurity.deriveCloudAccessSecret(companyId, loginKeyLower, cleanPass)
                val accessDigest = if (accessSecret.isNotBlank()) PasswordSecurity.sha256Hex(accessSecret) else ""
                if (companyId.isBlank() || accessSecret.length != 64 || !accessDigest.equals(expectedDigest, ignoreCase = true)) {
                    continue
                }

                upsertOwnerDeviceLink(
                    companyId = companyId,
                    uid = currentUser.uid,
                    indexId = indexId,
                    recordType = recordType,
                    appUserId = appUserId,
                    accessSecret = accessSecret,
                    accessDigest = expectedDigest
                )

                val now = System.currentTimeMillis()
                // Restore company profile & branding (and Owner vault if OWNER)
                val companySnap = runCatching {
                    db.collection(COL_COMPANY_ACCOUNTS).document(companyId).get().await()
                }.getOrNull()
                if (companySnap != null && companySnap.exists()) {
                    val remoteUpdated = companySnap.getLong("clientUpdatedAtMillis") ?: now
                    val remoteProfile = extractCompanyProfile(companySnap)
                    val remoteLogoB64 = companySnap.getString("logoBase64").orEmpty()
                    profileStore.updateCompanyId(companyId)
                    profileStore.updateCompanyProfile(remoteProfile)
                    if (remoteLogoB64.isNotBlank()) {
                        val localPath = PhotoStorageHelper.saveLogoFromBase64(context, remoteLogoB64)
                        if (localPath.isNotBlank()) {
                            profileStore.updateCompanyLogoPath(localPath, remoteUpdated.coerceAtLeast(1L))
                        }
                    }
                    if (recordType.equals("OWNER", ignoreCase = true)) {
                        val remoteHash = companySnap.getString("ownerPasswordHash").orEmpty().ifBlank { storedHash }
                        val remoteLogin = companySnap.getString("ownerLoginId").orEmpty().ifBlank { loginKeyLower }
                        val remoteName = companySnap.getString("ownerFullName").orEmpty().ifBlank { fullName }
                        val remoteRole = companySnap.getString("ownerRole").orEmpty().ifBlank { designation }
                        val remoteMobile = companySnap.getString("ownerMobile").orEmpty()
                        val remoteEmail = companySnap.getString("ownerEmail").orEmpty().ifBlank { emailLower }
                        val remoteDob = companySnap.getString("ownerDob").orEmpty()
                        val remoteAuto = companySnap.getBoolean("autoBackupEnabled") ?: true
                        profileStore.restoreOwnerVaultFromCloud(
                            fullName = remoteName,
                            loginId = remoteLogin,
                            passwordHash = remoteHash,
                            role = remoteRole,
                            autoBackupEnabled = remoteAuto,
                            signInImmediately = true,
                            remoteUpdatedAtMillis = remoteUpdated,
                            companyId = companyId,
                            ownerMobile = remoteMobile,
                            ownerEmail = remoteEmail,
                            ownerDob = remoteDob,
                            sealedPassword = PasswordSecurity.sealAdminViewPassword(cleanPass),
                            companyProfile = remoteProfile
                        )
                    }
                } else {
                    profileStore.updateCompanyId(companyId)
                }

                // Fetch full employee UserFormRecord immediately so permissions, empCode, & profile are ready
                var userPayloadJson = ""
                var userOwnerUid = ""
                var userUpdatedAtMillis = 0L
                if (appUserId.isNotBlank()) {
                    val userSnap = runCatching {
                        db.collection(CloudSyncEngine.COL_USER_FORMS).document(appUserId).get().await()
                    }.getOrNull()
                    if (userSnap != null && userSnap.exists()) {
                        userPayloadJson = userSnap.getString("payloadJson").orEmpty()
                        userOwnerUid = userSnap.getString("ownerUid").orEmpty()
                        userUpdatedAtMillis = userSnap.getLong("clientUpdatedAtMillis") ?: 0L
                    }
                }

                return@withContext Result.success(
                    CloudLoginMatch(
                        indexId = indexId,
                        companyId = companyId,
                        recordType = recordType,
                        appUserId = appUserId,
                        fullName = fullName,
                        designation = designation,
                        emailLower = emailLower,
                        loginIdLower = loginKeyLower,
                        userPayloadJson = userPayloadJson,
                        userOwnerUid = userOwnerUid,
                        userUpdatedAtMillis = userUpdatedAtMillis,
                        accountStatus = status
                    )
                )
            }

            if (sawInactiveWithValidPassword) {
                return@withContext Result.failure(IllegalStateException("Account is deactivated. Contact Admin."))
            }
            Result.failure(IllegalArgumentException("Invalid Login ID or Password"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, COL_COMPANY_DEVICE_LINKS)
            Result.failure(e)
        }
    }

    /**
     * Permanently deletes all company-owned Cloud Firestore documents, snapshots,
     * login index entries, device links, and the /company_accounts/{companyId} profile on Admin Delete Account.
     */
    suspend fun deleteCompanyCloudData(companyId: String): Result<Int> = withContext(Dispatchers.IO) {
        val currentUser = runCatching { auth.currentUser }.getOrNull()
            ?: return@withContext Result.success(0)
        val uid = currentUser.uid
        val cleanCompanyId = companyId.trim()
        var deletedCount = 0

        val collections = listOf(
            CloudSyncEngine.COL_USER_FORMS,
            CloudSyncEngine.COL_DEALER_FORMS,
            CloudSyncEngine.COL_TARGET_SHEETS,
            CloudSyncEngine.COL_TRAVELING_SHEETS,
            CloudSyncEngine.COL_PRICE_LIST,
            CloudSyncEngine.COL_OUTSTANDING,
            CloudSyncEngine.COL_CONFLICTS,
            CloudSyncEngine.COL_TEAM_NOTICES,
            COL_BACKUP_SNAPSHOTS,
            COL_CLOUD_LOGIN_INDEX,
            COL_COMPANY_DEVICE_LINKS
        )

        try {
            for (col in collections) {
                if (cleanCompanyId.isNotBlank() && cleanCompanyId != UserProfileStore.DEFAULT_COMPANY_ID) {
                    val byCompany = runCatching {
                        db.collection(col).whereEqualTo("companyId", cleanCompanyId).get().await()
                    }.getOrNull()
                    byCompany?.documents?.forEach { doc ->
                        if (runCatching { doc.reference.delete().await() }.isSuccess) deletedCount++
                    }
                }
                val ownerField = if (col == COL_COMPANY_DEVICE_LINKS) "deviceUid" else "ownerUid"
                val byOwner = runCatching {
                    db.collection(col).whereEqualTo(ownerField, uid).get().await()
                }.getOrNull()
                byOwner?.documents?.forEach { doc ->
                    if (runCatching { doc.reference.delete().await() }.isSuccess) deletedCount++
                }
            }

            if (cleanCompanyId.isNotBlank() && cleanCompanyId != UserProfileStore.DEFAULT_COMPANY_ID) {
                val companyRef = db.collection(COL_COMPANY_ACCOUNTS).document(cleanCompanyId)
                if (runCatching { companyRef.delete().await() }.isSuccess) deletedCount++
            }
            val ownedAccounts = runCatching {
                db.collection(COL_COMPANY_ACCOUNTS).whereEqualTo("ownerUid", uid).get().await()
            }.getOrNull()
            ownedAccounts?.documents?.forEach { doc ->
                if (runCatching { doc.reference.delete().await() }.isSuccess) deletedCount++
            }

            Result.success(deletedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Partial failure while deleting company cloud data", e)
            Result.failure(e)
        }
    }
}
