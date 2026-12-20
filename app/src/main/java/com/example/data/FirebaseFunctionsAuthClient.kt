package com.example.data

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.functions.functions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Calls secure Firebase Cloud Functions v2 (`asia-south1`) backed by Firebase Admin SDK
 * and exchanges issued Custom Tokens for an authenticated Firebase Auth session.
 */
class FirebaseFunctionsAuthClient(
    private val context: Context,
    private val injectedFunctions: FirebaseFunctions? = null,
    private val injectedAuth: FirebaseAuth? = null
) : CloudAuthBackendClient {

    private val appContext = context.applicationContext

    private val functions: FirebaseFunctions by lazy {
        injectedFunctions ?: run {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                runCatching { FirebaseApp.initializeApp(appContext) }
            }
            Firebase.functions(FUNCTION_REGION)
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

    override suspend fun registerCompanyAdmin(req: AdminRegisterRequest): Result<AdminRegisterResult> =
        withContext(Dispatchers.IO) {
            try {
                val payload = hashMapOf<String, Any>(
                    "fullName" to req.fullName.trim(),
                    "mobileNumber" to req.mobileNumber.trim(),
                    "emailId" to req.emailId.trim().lowercase(java.util.Locale.US),
                    "dateOfBirth" to req.dateOfBirth.trim(),
                    "loginId" to req.loginId.trim(),
                    "password" to req.password.trim(),
                    "companyName" to req.companyName.trim()
                )
                if (req.requestedCompanyId.isNotBlank()) {
                    payload["requestedCompanyId"] = req.requestedCompanyId.trim().uppercase(java.util.Locale.US)
                }

                val res = functions
                    .getHttpsCallable("registerCompanyAdmin")
                    .call(payload)
                    .await()
                val map = asMap(res.getData())
                    ?: return@withContext Result.failure(IllegalStateException("Empty registration response from server."))

                val companyId = map.str("companyId")
                val adminUid = map.str("adminUid")
                val customToken = map.str("customToken")
                if (companyId.isBlank() || customToken.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("Incomplete company registration response from server."))
                }
                Result.success(
                    AdminRegisterResult(
                        companyId = companyId,
                        adminUid = adminUid,
                        customToken = customToken,
                        companyName = map.str("companyName"),
                        serverUpdatedAtMillis = map.long("serverUpdatedAtMillis")
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(mapFunctionsException(e, "Admin registration failed"))
            }
        }

    override suspend fun createCompanyUser(req: UserProvisionRequest): Result<UserProvisionResult> =
        withContext(Dispatchers.IO) {
            try {
                val payload = hashMapOf<String, Any>(
                    "companyId" to req.companyId.trim(),
                    "userId" to req.userId.trim(),
                    "fullName" to req.fullName.trim(),
                    "mobileNumber" to req.mobileNumber.trim(),
                    "designation" to req.designation.trim(),
                    "loginId" to req.loginId.trim(),
                    "password" to req.password.trim(),
                    "empCode" to req.empCode.trim(),
                    "autoCodeLabel" to req.autoCodeLabel.trim(),
                    "emailId" to req.emailId.trim().lowercase(java.util.Locale.US),
                    "accountStatus" to req.accountStatus.trim().ifBlank { "ACTIVE" },
                    "allowedModuleIds" to req.allowedModuleIds.trim(),
                    "isOwnerAdmin" to req.isOwnerAdmin,
                    "payloadJson" to req.payloadJson,
                    "actorName" to req.actorName.trim()
                )
                val res = functions
                    .getHttpsCallable("createCompanyUser")
                    .call(payload)
                    .await()
                val map = asMap(res.getData())
                    ?: return@withContext Result.failure(IllegalStateException("Empty response from server while creating user."))
                val userId = map.str("userId")
                val companyId = map.str("companyId")
                if (userId.isBlank() || companyId.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("Server did not confirm created user ID."))
                }
                Result.success(
                    UserProvisionResult(
                        userId = userId,
                        authUid = map.str("authUid"),
                        companyId = companyId,
                        accountStatus = map.str("accountStatus").ifBlank { "ACTIVE" },
                        serverUpdatedAtMillis = map.long("serverUpdatedAtMillis")
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(mapFunctionsException(e, "Failed to create user on server"))
            }
        }

    override suspend fun loginWithLoginId(loginId: String, password: String): Result<LoginWithIdResult> =
        withContext(Dispatchers.IO) {
            try {
                val payload = hashMapOf<String, Any>(
                    "loginId" to loginId.trim(),
                    "password" to password.trim()
                )
                val res = functions
                    .getHttpsCallable("loginWithLoginId")
                    .call(payload)
                    .await()
                val map = asMap(res.getData())
                    ?: return@withContext Result.failure(IllegalStateException("Empty login response from server."))

                val customToken = map.str("customToken")
                val companyId = map.str("companyId")
                val uid = map.str("uid")
                if (customToken.isBlank() || companyId.isBlank() || uid.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("Incomplete login session from server."))
                }

                val compMap = asMap(map["companyProfile"]) ?: emptyMap<Any?, Any?>()
                val ownerMap = asMap(map["ownerProfile"]) ?: emptyMap<Any?, Any?>()
                val compInfo = CompanyProfileInfo(
                    companyId = compMap.str("companyId").ifBlank { companyId },
                    companyName = compMap.str("companyName").ifBlank { "BLACKWORM AGRITECH PVT LTD" },
                    tagline = compMap.str("tagline").ifBlank { "AGRICULTURE WITH NEW PERSPECTIVE" },
                    cinNumber = compMap.str("cinNumber"),
                    gstNumber = compMap.str("gstNumber"),
                    address = compMap.str("address"),
                    email = compMap.str("email"),
                    mobileNumber = compMap.str("mobileNumber"),
                    customerCareNumber = compMap.str("customerCareNumber"),
                    updatedAtMillis = compMap.long("updatedAtMillis").coerceAtLeast(1L)
                )

                Result.success(
                    LoginWithIdResult(
                        customToken = customToken,
                        uid = uid,
                        companyId = companyId,
                        userId = map.str("userId"),
                        isAdmin = map["isAdmin"] == true,
                        fullName = map.str("fullName"),
                        designation = map.str("designation"),
                        empCode = map.str("empCode"),
                        loginId = map.str("loginId").ifBlank { loginId.trim() },
                        emailId = map.str("emailId"),
                        allowedModuleIds = map.str("allowedModuleIds"),
                        companyProfile = compInfo,
                        logoBase64 = compMap.str("logoBase64"),
                        ownerFullName = ownerMap.str("ownerFullName"),
                        ownerLoginId = ownerMap.str("ownerLoginId"),
                        ownerPasswordHash = ownerMap.str("ownerPasswordHash"),
                        ownerMobile = ownerMap.str("ownerMobile"),
                        ownerEmail = ownerMap.str("ownerEmail"),
                        ownerDob = ownerMap.str("ownerDob"),
                        ownerRole = ownerMap.str("ownerRole").ifBlank { DesignationCatalog.OWNER },
                        autoBackupEnabled = ownerMap["autoBackupEnabled"] != false,
                        userPayloadJson = map.str("userPayloadJson")
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(mapFunctionsException(e, "Login failed"))
            }
        }

    override suspend fun setCompanyUserStatus(
        companyId: String,
        userId: String,
        active: Boolean
    ): Result<UserStatusResult> = withContext(Dispatchers.IO) {
        try {
            val payload = hashMapOf<String, Any>(
                "companyId" to companyId.trim(),
                "userId" to userId.trim(),
                "active" to active
            )
            val res = functions
                .getHttpsCallable("setCompanyUserStatus")
                .call(payload)
                .await()
            val map = asMap(res.getData()) ?: emptyMap<Any?, Any?>()
            Result.success(
                UserStatusResult(
                    userId = map.str("userId").ifBlank { userId },
                    accountStatus = map.str("accountStatus").ifBlank { if (active) "ACTIVE" else "INACTIVE" },
                    serverUpdatedAtMillis = map.long("serverUpdatedAtMillis")
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(mapFunctionsException(e, "Failed to update user status"))
        }
    }

    override suspend fun deleteCompanyUser(
        companyId: String,
        userId: String,
        actorName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val payload = hashMapOf<String, Any>(
                "companyId" to companyId.trim(),
                "userId" to userId.trim(),
                "actorName" to actorName.trim()
            )
            functions
                .getHttpsCallable("deleteCompanyUser")
                .call(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(mapFunctionsException(e, "Failed to delete user on server"))
        }
    }

    override suspend fun signInWithCustomToken(customToken: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val res = auth.signInWithCustomToken(customToken).await()
                val uid = res.user?.uid.orEmpty()
                if (uid.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("Firebase session could not be established."))
                }
                Result.success(uid)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(IllegalStateException(e.localizedMessage ?: "Failed to establish Firebase Auth session", e))
            }
        }

    private fun mapFunctionsException(err: Exception, fallback: String): Exception {
        if (err is FirebaseFunctionsException) {
            val msg = err.message?.trim().orEmpty().ifBlank { fallback }
            return mapFunctionErrorCode(err.code, msg, err)
        }
        val causes = generateSequence<Throwable>(err) { it.cause }
        if (causes.any { it is IOException }) {
            return CloudBackendUnavailableException("Network error while reaching cloud server. Check internet and retry.", err)
        }
        return IllegalStateException(err.localizedMessage ?: fallback, err)
    }

    private fun asMap(raw: Any?): Map<*, *>? = raw as? Map<*, *>

    private fun Map<*, *>.str(key: String): String =
        (this[key] as? String)?.trim().orEmpty()

    private fun Map<*, *>.long(key: String): Long =
        when (val v = this[key]) {
            is Number -> v.toLong()
            is String -> v.toLongOrNull() ?: 0L
            else -> 0L
        }

    companion object {
        const val FUNCTION_REGION = "asia-south1"

        internal fun mapFunctionErrorCode(
            code: FirebaseFunctionsException.Code,
            message: String,
            cause: Throwable? = null
        ): Exception = mapFunctionErrorCodeName(code.name, message, cause)

        internal fun mapFunctionErrorCodeName(
            codeName: String,
            message: String,
            cause: Throwable? = null
        ): Exception {
            val msg = message.trim().ifBlank { "Cloud server error" }
            return when (codeName.trim().uppercase(java.util.Locale.US)) {
                "NOT_FOUND",
                "UNIMPLEMENTED",
                "UNAVAILABLE",
                "DEADLINE_EXCEEDED" ->
                    CloudBackendUnavailableException("Cloud Function unavailable ($msg). Using direct Cloud Firestore.", cause)
                "INVALID_ARGUMENT" ->
                    IllegalArgumentException(msg, cause)
                "ALREADY_EXISTS" ->
                    IllegalStateException(msg, cause)
                "PERMISSION_DENIED" ->
                    SecurityException(msg, cause)
                "UNAUTHENTICATED" ->
                    IllegalStateException(msg, cause)
                else ->
                    IllegalStateException(msg, cause)
            }
        }
    }
}
