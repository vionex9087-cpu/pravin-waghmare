package com.example

import android.content.Context
import com.example.data.AdminRegisterRequest
import com.example.data.AdminRegisterResult
import com.example.data.CloudAuthBackendClient
import com.example.data.CloudBackendUnavailableException
import com.example.data.CompanyProfileInfo
import com.example.data.DesignationCatalog
import com.example.data.LoginWithIdResult
import com.example.data.UserProvisionRequest
import com.example.data.UserProvisionResult
import com.example.data.UserStatusResult
import com.example.util.NetworkMonitor
import com.example.util.PasswordSecurity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class FakeOnlineNetworkMonitor(
    context: Context,
    initialOnline: Boolean = true
) : NetworkMonitor(context) {
    private val _fakeOnline = MutableStateFlow(initialOnline)
    override val isOnline: StateFlow<Boolean> = _fakeOnline.asStateFlow()

    override fun checkCurrentlyOnline(): Boolean = _fakeOnline.value

    fun setOnline(online: Boolean) {
        _fakeOnline.value = online
    }
}

/**
 * In-memory simulation of Cloud Functions (`asia-south1`) + Firebase Auth Admin SDK +
 * central Cloud Firestore credential index for fast Robolectric end-to-end verification.
 */
class InMemoryCloudAuthBackend : CloudAuthBackendClient {

    data class StoredCompany(
        val companyId: String,
        val adminUid: String,
        val ownerFullName: String,
        val ownerLoginId: String,
        val ownerMobile: String,
        val ownerEmail: String,
        val ownerDob: String,
        val ownerPasswordHash: String,
        val companyProfile: CompanyProfileInfo
    )

    data class StoredUser(
        val companyId: String,
        val userId: String,
        val authUid: String,
        val fullName: String,
        val mobileNumber: String,
        val designation: String,
        val loginId: String,
        val passwordHash: String,
        val empCode: String,
        val emailId: String,
        val accountStatus: String,
        val allowedModuleIds: String,
        val isOwnerAdmin: Boolean,
        val payloadJson: String,
        val isDeleted: Boolean = false
    )

    private sealed interface CredTarget {
        data class Admin(val companyId: String) : CredTarget
        data class Employee(val companyId: String, val userId: String) : CredTarget
    }

    private val companies = ConcurrentHashMap<String, StoredCompany>()
    private val users = ConcurrentHashMap<String, StoredUser>()
    private val loginIndex = ConcurrentHashMap<String, CredTarget>()
    private val companySeq = AtomicInteger(100001)
    private val clockSeq = AtomicInteger(1)

    @Volatile
    var failNextCreateWithUnavailable: Boolean = false

    @Volatile
    var failNextLoginWithUnavailable: Boolean = false

    @Volatile
    var activeAuthUid: String? = null

    @Volatile
    var lastCustomTokenSignedIn: String? = null

    val createUserCalls = AtomicInteger(0)

    fun getUserCount(companyId: String): Int =
        users.values.count { it.companyId == companyId && !it.isDeleted }

    fun getStoredUser(companyId: String, userId: String): StoredUser? =
        users["$companyId:$userId"]?.takeIf { !it.isDeleted }

    fun reset() {
        companies.clear()
        users.clear()
        loginIndex.clear()
        failNextCreateWithUnavailable = false
        failNextLoginWithUnavailable = false
        activeAuthUid = null
        lastCustomTokenSignedIn = null
        createUserCalls.set(0)
    }

    override suspend fun registerCompanyAdmin(req: AdminRegisterRequest): Result<AdminRegisterResult> {
        val cleanName = req.fullName.trim()
        val cleanMobile = req.mobileNumber.filter { it.isDigit() }
        val cleanEmail = req.emailId.trim().lowercase(Locale.US)
        val cleanLogin = req.loginId.trim()
        val cleanPass = req.password.trim()
        if (cleanName.isBlank() || cleanMobile.length != 10 || cleanLogin.length < 3 || cleanPass.length < 4) {
            return Result.failure(IllegalArgumentException("Invalid company registration inputs"))
        }
        val key = cleanLogin.lowercase(Locale.US)
        if (loginIndex.containsKey(key)) {
            return Result.failure(IllegalStateException("Login ID '$cleanLogin' is already registered"))
        }

        val companyId = req.requestedCompanyId.trim().uppercase(Locale.US)
            .ifBlank { "BW-${companySeq.getAndIncrement()}" }
        val adminUid = "admin_${companyId.lowercase(Locale.US)}"
        val now = 1_700_000_000_000L + clockSeq.getAndIncrement()
        val compName = req.companyName.trim().ifBlank { "BLACKWORM AGRITECH PVT LTD" }
        val profile = CompanyProfileInfo(
            companyId = companyId,
            companyName = compName,
            tagline = "AGRICULTURE WITH NEW PERSPECTIVE",
            email = cleanEmail,
            mobileNumber = cleanMobile,
            updatedAtMillis = now
        )
        companies[companyId] = StoredCompany(
            companyId = companyId,
            adminUid = adminUid,
            ownerFullName = cleanName,
            ownerLoginId = cleanLogin,
            ownerMobile = cleanMobile,
            ownerEmail = cleanEmail,
            ownerDob = req.dateOfBirth.trim(),
            ownerPasswordHash = PasswordSecurity.hashPassword(cleanPass),
            companyProfile = profile
        )
        loginIndex[key] = CredTarget.Admin(companyId)
        val token = "custom_token::$adminUid::$companyId::ADMIN"
        return Result.success(
            AdminRegisterResult(
                companyId = companyId,
                adminUid = adminUid,
                customToken = token,
                companyName = compName,
                serverUpdatedAtMillis = now
            )
        )
    }

    override suspend fun createCompanyUser(req: UserProvisionRequest): Result<UserProvisionResult> {
        createUserCalls.incrementAndGet()
        if (failNextCreateWithUnavailable) {
            failNextCreateWithUnavailable = false
            return Result.failure(
                CloudBackendUnavailableException("Simulated network drop before confirmation")
            )
        }
        val comp = companies[req.companyId]
            ?: return Result.failure(SecurityException("Unknown company '${req.companyId}'"))
        val cleanName = req.fullName.trim()
        val cleanMobile = req.mobileNumber.filter { it.isDigit() }
        val cleanLogin = req.loginId.trim()
        val cleanPass = req.password.trim()
        if (cleanName.isBlank() || cleanMobile.length != 10 || cleanLogin.length < 3) {
            return Result.failure(IllegalArgumentException("Name, 10-digit Mobile and Login ID (>=3 chars) are required"))
        }

        val compositeKey = "${req.companyId}:${req.userId}"
        val existing = users[compositeKey]?.takeIf { !it.isDeleted }
        if (existing == null && cleanPass.length < 4) {
            return Result.failure(IllegalArgumentException("Password (>=4 chars) required when creating a user"))
        }

        val normLogin = cleanLogin.lowercase(Locale.US)
        val currentOwner = loginIndex[normLogin]
        if (currentOwner != null) {
            val sameTarget = currentOwner is CredTarget.Employee &&
                currentOwner.companyId == req.companyId &&
                currentOwner.userId == req.userId
            if (!sameTarget) {
                return Result.failure(IllegalStateException("Login ID '$cleanLogin' is already in use"))
            }
        }
        if (existing != null && !existing.loginId.equals(cleanLogin, ignoreCase = true)) {
            loginIndex.remove(existing.loginId.trim().lowercase(Locale.US))
        }

        val passwordHash = if (cleanPass.length >= 4) {
            PasswordSecurity.hashPassword(cleanPass)
        } else {
            existing!!.passwordHash
        }
        val authUid = existing?.authUid ?: "usr_${req.companyId.lowercase(Locale.US)}_${req.userId}"
        val stored = StoredUser(
            companyId = req.companyId,
            userId = req.userId,
            authUid = authUid,
            fullName = cleanName,
            mobileNumber = cleanMobile,
            designation = req.designation.trim(),
            loginId = cleanLogin,
            passwordHash = passwordHash,
            empCode = req.empCode.trim(),
            emailId = req.emailId.trim().lowercase(Locale.US),
            accountStatus = req.accountStatus.ifBlank { "ACTIVE" },
            allowedModuleIds = req.allowedModuleIds,
            isOwnerAdmin = req.isOwnerAdmin,
            payloadJson = req.payloadJson,
            isDeleted = false
        )
        users[compositeKey] = stored
        loginIndex[normLogin] = CredTarget.Employee(req.companyId, req.userId)
        val now = 1_700_000_000_000L + clockSeq.getAndIncrement()
        return Result.success(
            UserProvisionResult(
                userId = req.userId,
                authUid = authUid,
                companyId = comp.companyId,
                accountStatus = stored.accountStatus,
                serverUpdatedAtMillis = now
            )
        )
    }

    override suspend fun loginWithLoginId(loginId: String, password: String): Result<LoginWithIdResult> {
        if (failNextLoginWithUnavailable) {
            failNextLoginWithUnavailable = false
            return Result.failure(
                CloudBackendUnavailableException("Simulated temporary server outage")
            )
        }
        val cleanId = loginId.trim()
        val cleanPass = password.trim()
        val target = loginIndex[cleanId.lowercase(Locale.US)]
            ?: return Result.failure(IllegalArgumentException("Invalid Login ID or Password"))

        return when (target) {
            is CredTarget.Admin -> {
                val comp = companies[target.companyId]
                    ?: return Result.failure(IllegalArgumentException("Invalid Login ID or Password"))
                if (!PasswordSecurity.verifyPassword(cleanPass, comp.ownerPasswordHash)) {
                    return Result.failure(IllegalArgumentException("Invalid Login ID or Password"))
                }
                Result.success(
                    LoginWithIdResult(
                        customToken = "custom_token::${comp.adminUid}::${comp.companyId}::ADMIN",
                        uid = comp.adminUid,
                        companyId = comp.companyId,
                        userId = "",
                        isAdmin = true,
                        fullName = comp.ownerFullName,
                        designation = DesignationCatalog.OWNER,
                        empCode = "OWNER",
                        loginId = comp.ownerLoginId,
                        emailId = comp.ownerEmail,
                        allowedModuleIds = "",
                        companyProfile = comp.companyProfile,
                        ownerFullName = comp.ownerFullName,
                        ownerLoginId = comp.ownerLoginId,
                        ownerPasswordHash = comp.ownerPasswordHash,
                        ownerMobile = comp.ownerMobile,
                        ownerEmail = comp.ownerEmail,
                        ownerDob = comp.ownerDob
                    )
                )
            }
            is CredTarget.Employee -> {
                val user = users["${target.companyId}:${target.userId}"]
                val comp = companies[target.companyId]
                if (user == null || user.isDeleted || comp == null) {
                    return Result.failure(IllegalArgumentException("Account has been removed"))
                }
                if (!user.accountStatus.equals("ACTIVE", ignoreCase = true)) {
                    return Result.failure(SecurityException("Account is deactivated. Contact Admin."))
                }
                if (!PasswordSecurity.verifyPassword(cleanPass, user.passwordHash)) {
                    return Result.failure(IllegalArgumentException("Invalid Login ID or Password"))
                }
                Result.success(
                    LoginWithIdResult(
                        customToken = "custom_token::${user.authUid}::${comp.companyId}::USER::${user.userId}",
                        uid = user.authUid,
                        companyId = comp.companyId,
                        userId = user.userId,
                        isAdmin = user.isOwnerAdmin,
                        fullName = user.fullName,
                        designation = user.designation,
                        empCode = user.empCode,
                        loginId = user.loginId,
                        emailId = user.emailId,
                        allowedModuleIds = user.allowedModuleIds,
                        companyProfile = comp.companyProfile,
                        userPayloadJson = user.payloadJson
                    )
                )
            }
        }
    }

    override suspend fun setCompanyUserStatus(
        companyId: String,
        userId: String,
        active: Boolean
    ): Result<UserStatusResult> {
        val key = "$companyId:$userId"
        val user = users[key]?.takeIf { !it.isDeleted }
            ?: return Result.failure(IllegalArgumentException("User not found"))
        val status = if (active) "ACTIVE" else "INACTIVE"
        users[key] = user.copy(accountStatus = status)
        val now = 1_700_000_000_000L + clockSeq.getAndIncrement()
        return Result.success(
            UserStatusResult(
                userId = userId,
                accountStatus = status,
                serverUpdatedAtMillis = now
            )
        )
    }

    override suspend fun deleteCompanyUser(
        companyId: String,
        userId: String,
        actorName: String
    ): Result<Unit> {
        val key = "$companyId:$userId"
        val user = users[key] ?: return Result.failure(IllegalArgumentException("User not found"))
        users[key] = user.copy(isDeleted = true, accountStatus = "INACTIVE")
        loginIndex.remove(user.loginId.trim().lowercase(Locale.US))
        return Result.success(Unit)
    }

    override suspend fun signInWithCustomToken(customToken: String): Result<String> {
        val parts = customToken.split("::")
        if (parts.size < 3 || parts[0] != "custom_token") {
            return Result.failure(IllegalArgumentException("Invalid custom token"))
        }
        val uid = parts[1]
        activeAuthUid = uid
        lastCustomTokenSignedIn = customToken
        return Result.success(uid)
    }
}
