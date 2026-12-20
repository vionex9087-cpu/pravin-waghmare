package com.example.data

data class AdminRegisterRequest(
    val fullName: String,
    val mobileNumber: String,
    val emailId: String,
    val dateOfBirth: String,
    val loginId: String,
    val password: String,
    val companyName: String = "",
    val requestedCompanyId: String = ""
)

data class AdminRegisterResult(
    val companyId: String,
    val adminUid: String,
    val customToken: String,
    val companyName: String,
    val serverUpdatedAtMillis: Long
)

data class UserProvisionRequest(
    val companyId: String,
    val userId: String,
    val fullName: String,
    val mobileNumber: String,
    val designation: String,
    val loginId: String,
    val password: String,
    val empCode: String = "",
    val autoCodeLabel: String = "",
    val emailId: String = "",
    val accountStatus: String = "ACTIVE",
    val allowedModuleIds: String = "",
    val isOwnerAdmin: Boolean = false,
    val payloadJson: String = "",
    val actorName: String = ""
)

data class UserProvisionResult(
    val userId: String,
    val authUid: String,
    val companyId: String,
    val accountStatus: String,
    val serverUpdatedAtMillis: Long
)

data class LoginWithIdResult(
    val customToken: String,
    val uid: String,
    val companyId: String,
    val userId: String,
    val isAdmin: Boolean,
    val fullName: String,
    val designation: String,
    val empCode: String,
    val loginId: String,
    val emailId: String,
    val allowedModuleIds: String,
    val companyProfile: CompanyProfileInfo,
    val logoBase64: String = "",
    val ownerFullName: String = "",
    val ownerLoginId: String = "",
    val ownerPasswordHash: String = "",
    val ownerMobile: String = "",
    val ownerEmail: String = "",
    val ownerDob: String = "",
    val ownerRole: String = DesignationCatalog.OWNER,
    val autoBackupEnabled: Boolean = true,
    val userPayloadJson: String = ""
)

data class UserStatusResult(
    val userId: String,
    val accountStatus: String,
    val serverUpdatedAtMillis: Long
)

/**
 * Thrown when the backend cannot be reached due to network / transient transport unavailability,
 * distinct from credential rejection (INVALID_ARGUMENT, UNAUTHENTICATED, PERMISSION_DENIED, ALREADY_EXISTS).
 */
class CloudBackendUnavailableException(
    message: String,
    cause: Throwable? = null
) : IllegalStateException(message, cause)

interface CloudAuthBackendClient {
    suspend fun registerCompanyAdmin(req: AdminRegisterRequest): Result<AdminRegisterResult>
    suspend fun createCompanyUser(req: UserProvisionRequest): Result<UserProvisionResult>
    suspend fun loginWithLoginId(loginId: String, password: String): Result<LoginWithIdResult>
    suspend fun setCompanyUserStatus(companyId: String, userId: String, active: Boolean): Result<UserStatusResult>
    suspend fun deleteCompanyUser(companyId: String, userId: String, actorName: String): Result<Unit>
    suspend fun signInWithCustomToken(customToken: String): Result<String>
}
