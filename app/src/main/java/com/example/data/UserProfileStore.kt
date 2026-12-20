package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.util.PasswordSecurity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import java.util.Locale

private val Context.profileDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "blackworm_profile_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler(
        produceNewData = { emptyPreferences() }
    )
)

class UserProfileStore(private val context: Context) {

    init {
        PasswordSecurity.init(context)
    }

    companion object {
        const val DEFAULT_OWNER_LOGIN_ID = "Admin"
        const val DEFAULT_OWNER_PASSWORD = "123456"
        const val DEFAULT_COMPANY_ID = "BW-IND-101"

        fun deriveCompanyIdFromUid(ownerUid: String): String {
            val clean = ownerUid.trim()
            if (clean.isEmpty()) return DEFAULT_COMPANY_ID
            return runCatching {
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(clean.toByteArray(Charsets.UTF_8))
                val hex = digest.take(3).joinToString("") { "%02X".format(it) }
                "BW-$hex"
            }.getOrDefault(DEFAULT_COMPANY_ID)
        }

        fun generateUniqueCompanyId(): String {
            val bytes = ByteArray(3)
            SecureRandom().nextBytes(bytes)
            val hex = bytes.joinToString("") { "%02X".format(it) }
            return "BW-$hex"
        }
    }

    private object Keys {
        val FULL_NAME = stringPreferencesKey("full_name")
        val ROLE = stringPreferencesKey("role")
        val EMPLOYEE_CODE = stringPreferencesKey("employee_code")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val ACCESS_LEVEL = stringPreferencesKey("access_level")
        val LOGGED_IN_USER_ID = stringPreferencesKey("logged_in_user_id")
        val COMPANY_LOGO_PATH = stringPreferencesKey("company_logo_path")
        val LOGO_UPDATED_AT = longPreferencesKey("logo_updated_at")
        val IS_AUTHENTICATED = booleanPreferencesKey("is_authenticated")
        val IS_REGISTERED = booleanPreferencesKey("is_registered")
        val OWNER_LOGIN_ID = stringPreferencesKey("owner_login_id")
        val OWNER_PASSWORD_HASH = stringPreferencesKey("owner_password_hash")
        val OWNER_SEALED_PASSWORD = stringPreferencesKey("owner_sealed_password")
        val OWNER_VAULT_UPDATED_AT = longPreferencesKey("owner_vault_updated_at")
        val DEV_LOGIN_BYPASS = booleanPreferencesKey("dev_login_bypass")
        val ALLOWED_MODULE_IDS = stringPreferencesKey("allowed_module_ids")
        val OWNER_FULL_NAME = stringPreferencesKey("owner_full_name")
        val OWNER_ROLE = stringPreferencesKey("owner_role")
        val OWNER_EMPLOYEE_CODE = stringPreferencesKey("owner_employee_code")
        val OWNER_MOBILE = stringPreferencesKey("owner_mobile")
        val OWNER_EMAIL = stringPreferencesKey("owner_email")
        val OWNER_DOB = stringPreferencesKey("owner_dob")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val LAST_CLOUD_SNAPSHOT_AT = longPreferencesKey("last_cloud_snapshot_at")
        val LINKED_EMAIL = stringPreferencesKey("linked_email")
        val COMPANY_ID = stringPreferencesKey("company_id")
        val COMPANY_NAME = stringPreferencesKey("company_name")
        val COMPANY_TAGLINE = stringPreferencesKey("company_tagline")
        val COMPANY_CIN = stringPreferencesKey("company_cin")
        val COMPANY_GST = stringPreferencesKey("company_gst")
        val COMPANY_ADDRESS = stringPreferencesKey("company_address")
        val COMPANY_EMAIL = stringPreferencesKey("company_email")
        val COMPANY_MOBILE = stringPreferencesKey("company_mobile")
        val COMPANY_CUSTOMER_CARE = stringPreferencesKey("company_customer_care")
        val COMPANY_BANK_HOLDER = stringPreferencesKey("company_bank_holder")
        val COMPANY_BANK_NAME = stringPreferencesKey("company_bank_name")
        val COMPANY_BANK_BRANCH = stringPreferencesKey("company_bank_branch")
        val COMPANY_BANK_ACCOUNT = stringPreferencesKey("company_bank_account")
        val COMPANY_BANK_IFSC = stringPreferencesKey("company_bank_ifsc")
        val COMPANY_BANK_TYPE = stringPreferencesKey("company_bank_type")
        val COMPANY_BANK_UPI = stringPreferencesKey("company_bank_upi")
        val COMPANY_BANK_UPDATED_BY = stringPreferencesKey("company_bank_updated_by")
        val COMPANY_INFO_UPDATED_AT = longPreferencesKey("company_info_updated_at")
    }

    private fun readCompanyProfile(prefs: Preferences): CompanyProfileInfo {
        val companyId = prefs[Keys.COMPANY_ID]?.takeIf { it.isNotBlank() } ?: DEFAULT_COMPANY_ID
        return CompanyProfileInfo(
            companyId = companyId,
            companyName = prefs[Keys.COMPANY_NAME]?.takeIf { it.isNotBlank() } ?: CompanyProfileInfo.DEFAULT_COMPANY_NAME,
            tagline = prefs[Keys.COMPANY_TAGLINE]?.takeIf { it.isNotBlank() } ?: CompanyProfileInfo.DEFAULT_TAGLINE,
            cinNumber = prefs[Keys.COMPANY_CIN]?.takeIf { it.isNotBlank() } ?: CompanyProfileInfo.DEFAULT_CIN,
            gstNumber = prefs[Keys.COMPANY_GST]?.takeIf { it.isNotBlank() } ?: CompanyProfileInfo.DEFAULT_GST,
            address = prefs[Keys.COMPANY_ADDRESS]?.takeIf { it.isNotBlank() } ?: CompanyProfileInfo.DEFAULT_ADDRESS,
            email = prefs[Keys.COMPANY_EMAIL]?.takeIf { it.isNotBlank() } ?: CompanyProfileInfo.DEFAULT_EMAIL,
            mobileNumber = prefs[Keys.COMPANY_MOBILE]?.takeIf { it.isNotBlank() } ?: CompanyProfileInfo.DEFAULT_MOBILE,
            customerCareNumber = prefs[Keys.COMPANY_CUSTOMER_CARE].orEmpty(),
            bankAccountHolderName = prefs[Keys.COMPANY_BANK_HOLDER].orEmpty(),
            bankName = prefs[Keys.COMPANY_BANK_NAME].orEmpty(),
            bankBranchName = prefs[Keys.COMPANY_BANK_BRANCH].orEmpty(),
            bankAccountNumber = prefs[Keys.COMPANY_BANK_ACCOUNT].orEmpty(),
            bankIfscCode = prefs[Keys.COMPANY_BANK_IFSC].orEmpty(),
            bankAccountType = prefs[Keys.COMPANY_BANK_TYPE]?.takeIf { it.isNotBlank() } ?: "Current",
            bankUpiId = prefs[Keys.COMPANY_BANK_UPI].orEmpty(),
            bankUpdatedBy = prefs[Keys.COMPANY_BANK_UPDATED_BY].orEmpty(),
            updatedAtMillis = prefs[Keys.COMPANY_INFO_UPDATED_AT] ?: 0L
        )
    }

    val userProfile: Flow<UserProfile> = context.profileDataStore.data
        .catch { err ->
            if (err is IOException) {
                emit(emptyPreferences())
            } else {
                throw err
            }
        }
        .map { prefs ->
            val accessLevel = prefs[Keys.ACCESS_LEVEL]?.takeIf { it.isNotBlank() } ?: "ADMIN"
            val isAdmin = accessLevel.equals("ADMIN", ignoreCase = true)
            val rawModules = prefs[Keys.ALLOWED_MODULE_IDS].orEmpty()
            val parsedModules = if (isAdmin || rawModules.isBlank()) {
                AccessPermissionResolver.allModuleIds()
            } else {
                AccessPermissionResolver.parseSerializedModuleIds(rawModules)
            }
            val ownerPassHash = prefs[Keys.OWNER_PASSWORD_HASH].orEmpty()
            val isRegistered = (prefs[Keys.IS_REGISTERED] ?: false) || ownerPassHash.isNotBlank()
            val resolvedOwnerId = prefs[Keys.OWNER_LOGIN_ID].orEmpty()
            val companyProfile = readCompanyProfile(prefs)

            UserProfile(
                fullName = prefs[Keys.FULL_NAME].orEmpty(),
                role = prefs[Keys.ROLE]?.takeIf { it.isNotBlank() } ?: "Owner",
                employeeCode = prefs[Keys.EMPLOYEE_CODE].orEmpty(),
                darkMode = prefs[Keys.DARK_MODE] ?: false,
                accessLevel = accessLevel,
                loggedInUserId = prefs[Keys.LOGGED_IN_USER_ID].orEmpty(),
                companyLogoPath = prefs[Keys.COMPANY_LOGO_PATH].orEmpty(),
                isOwnerAdmin = isAdmin,
                isAuthenticated = prefs[Keys.IS_AUTHENTICATED] ?: false,
                isRegistered = isRegistered,
                hasOwnerCredentials = isRegistered && ownerPassHash.isNotBlank(),
                ownerLoginId = resolvedOwnerId,
                ownerMobile = prefs[Keys.OWNER_MOBILE].orEmpty(),
                ownerEmail = prefs[Keys.OWNER_EMAIL].orEmpty(),
                ownerDob = prefs[Keys.OWNER_DOB].orEmpty(),
                devLoginBypass = prefs[Keys.DEV_LOGIN_BYPASS] ?: false,
                linkedEmail = prefs[Keys.LINKED_EMAIL].orEmpty(),
                companyId = prefs[Keys.COMPANY_ID].orEmpty(),
                companyProfile = companyProfile,
                allowedModuleIds = parsedModules
            )
        }

    suspend fun getOwnerVaultMetadata(): OwnerVaultMetadata {
        val prefs = runCatching { context.profileDataStore.data.first() }.getOrElse { emptyPreferences() }
        val ownerPassHash = prefs[Keys.OWNER_PASSWORD_HASH].orEmpty()
        val isRegistered = (prefs[Keys.IS_REGISTERED] ?: false) || ownerPassHash.isNotBlank()
        return OwnerVaultMetadata(
            isRegistered = isRegistered,
            ownerFullName = prefs[Keys.OWNER_FULL_NAME]?.takeIf { it.isNotBlank() }
                ?: prefs[Keys.FULL_NAME].orEmpty(),
            ownerLoginId = prefs[Keys.OWNER_LOGIN_ID].orEmpty(),
            ownerPasswordHash = ownerPassHash,
            ownerSealedPassword = prefs[Keys.OWNER_SEALED_PASSWORD].orEmpty(),
            ownerRole = prefs[Keys.OWNER_ROLE]?.takeIf { it.isNotBlank() } ?: DesignationCatalog.OWNER,
            ownerMobile = prefs[Keys.OWNER_MOBILE].orEmpty(),
            ownerEmail = prefs[Keys.OWNER_EMAIL].orEmpty(),
            ownerDob = prefs[Keys.OWNER_DOB].orEmpty(),
            autoBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: true,
            lastCloudSnapshotAt = prefs[Keys.LAST_CLOUD_SNAPSHOT_AT] ?: 0L,
            logoUpdatedAt = prefs[Keys.LOGO_UPDATED_AT] ?: 0L,
            companyLogoPath = prefs[Keys.COMPANY_LOGO_PATH].orEmpty(),
            ownerVaultUpdatedAt = prefs[Keys.OWNER_VAULT_UPDATED_AT] ?: 0L,
            companyId = prefs[Keys.COMPANY_ID]?.takeIf { it.isNotBlank() } ?: DEFAULT_COMPANY_ID,
            companyProfile = readCompanyProfile(prefs)
        )
    }

    suspend fun registerCompanyAdmin(
        fullName: String,
        mobileNumber: String,
        emailId: String,
        dateOfBirth: String,
        loginId: String,
        rawPassword: String,
        companyName: String = "",
        companyId: String = ""
    ): String {
        val cleanName = fullName.trim().take(100)
        val cleanMobile = mobileNumber.filter { it.isDigit() }.take(10)
        val cleanEmail = emailId.trim().lowercase(Locale.US).take(128)
        val cleanDob = dateOfBirth.trim().take(24)
        val cleanLoginId = loginId.trim().take(50)
        val cleanPass = rawPassword.trim()

        require(cleanName.isNotEmpty()) { "Full Name is required" }
        require(cleanMobile.length == 10) { "Enter valid 10-digit Mobile Number" }
        require(cleanEmail.contains("@") && cleanEmail.contains(".")) { "Enter valid Email ID" }
        require(cleanDob.isNotEmpty()) { "Date of Birth is required" }
        require(cleanLoginId.length >= 3) { "Login ID must be at least 3 characters" }
        require(cleanPass.length >= 4) { "Password must be at least 4 characters" }

        val resolvedCompanyId = companyId.trim().uppercase(Locale.US).ifBlank { generateUniqueCompanyId() }
        val resolvedCompanyName = companyName.trim().ifBlank { "BLACKWORM AGRITECH PVT LTD" }.take(120)
        val hashed = PasswordSecurity.hashPassword(cleanPass)
        val sealed = PasswordSecurity.sealAdminViewPassword(cleanPass)
        val now = System.currentTimeMillis()

        context.profileDataStore.edit { prefs ->
            prefs[Keys.IS_REGISTERED] = true
            prefs[Keys.IS_AUTHENTICATED] = true
            prefs[Keys.DEV_LOGIN_BYPASS] = false
            prefs[Keys.ACCESS_LEVEL] = "ADMIN"
            prefs[Keys.LOGGED_IN_USER_ID] = ""
            prefs[Keys.ALLOWED_MODULE_IDS] = AccessPermissionResolver.ALL_MARKER

            prefs[Keys.OWNER_FULL_NAME] = cleanName
            prefs[Keys.OWNER_ROLE] = DesignationCatalog.OWNER
            prefs[Keys.OWNER_MOBILE] = cleanMobile
            prefs[Keys.OWNER_EMAIL] = cleanEmail
            prefs[Keys.OWNER_DOB] = cleanDob
            prefs[Keys.OWNER_LOGIN_ID] = cleanLoginId
            prefs[Keys.OWNER_PASSWORD_HASH] = hashed
            prefs[Keys.OWNER_SEALED_PASSWORD] = sealed
            prefs[Keys.OWNER_VAULT_UPDATED_AT] = now

            prefs[Keys.FULL_NAME] = cleanName
            prefs[Keys.ROLE] = DesignationCatalog.OWNER
            prefs[Keys.LINKED_EMAIL] = cleanEmail

            prefs[Keys.COMPANY_ID] = resolvedCompanyId
            prefs[Keys.COMPANY_NAME] = resolvedCompanyName
            if (prefs[Keys.COMPANY_TAGLINE].isNullOrBlank()) {
                prefs[Keys.COMPANY_TAGLINE] = CompanyProfileInfo.DEFAULT_TAGLINE
            }
            if (prefs[Keys.COMPANY_CIN].isNullOrBlank()) {
                prefs[Keys.COMPANY_CIN] = CompanyProfileInfo.DEFAULT_CIN
            }
            if (prefs[Keys.COMPANY_GST].isNullOrBlank()) {
                prefs[Keys.COMPANY_GST] = CompanyProfileInfo.DEFAULT_GST
            }
            if (prefs[Keys.COMPANY_ADDRESS].isNullOrBlank()) {
                prefs[Keys.COMPANY_ADDRESS] = CompanyProfileInfo.DEFAULT_ADDRESS
            }
            if (prefs[Keys.COMPANY_EMAIL].isNullOrBlank()) {
                prefs[Keys.COMPANY_EMAIL] = CompanyProfileInfo.DEFAULT_EMAIL
            }
            if (prefs[Keys.COMPANY_MOBILE].isNullOrBlank()) {
                prefs[Keys.COMPANY_MOBILE] = CompanyProfileInfo.DEFAULT_MOBILE
            }
            prefs[Keys.COMPANY_INFO_UPDATED_AT] = now
        }
        return resolvedCompanyId
    }

    suspend fun resetOwnerPassword(newRawPassword: String): Boolean {
        val cleanPass = newRawPassword.trim()
        require(cleanPass.length >= 4) { "Password must be at least 4 characters" }
        val prefs = context.profileDataStore.data.first()
        val isReg = (prefs[Keys.IS_REGISTERED] ?: false) || prefs[Keys.OWNER_PASSWORD_HASH].orEmpty().isNotBlank()
        if (!isReg) return false

        val hashed = PasswordSecurity.hashPassword(cleanPass)
        val sealed = PasswordSecurity.sealAdminViewPassword(cleanPass)
        val now = System.currentTimeMillis()
        context.profileDataStore.edit { editPrefs ->
            editPrefs[Keys.OWNER_PASSWORD_HASH] = hashed
            editPrefs[Keys.OWNER_SEALED_PASSWORD] = sealed
            editPrefs[Keys.OWNER_VAULT_UPDATED_AT] = now
        }
        return true
    }

    suspend fun getDecryptedOwnerPassword(): String {
        val prefs = context.profileDataStore.data.first()
        val sealed = prefs[Keys.OWNER_SEALED_PASSWORD].orEmpty()
        return PasswordSecurity.unsealAdminViewPassword(sealed)
    }

    suspend fun verifyCurrentOwnerPassword(rawPassword: String): Boolean {
        val cleanPass = rawPassword.trim()
        if (cleanPass.isEmpty()) return false
        val prefs = context.profileDataStore.data.first()
        val storedHash = prefs[Keys.OWNER_PASSWORD_HASH].orEmpty()
        if (storedHash.isBlank()) return false
        return PasswordSecurity.verifyPassword(cleanPass, storedHash)
    }

    suspend fun cacheLocalOwnerSealedPasswordIfMatches(rawPassword: String) {
        val cleanPass = rawPassword.trim()
        if (cleanPass.isEmpty()) return
        val prefs = context.profileDataStore.data.first()
        val storedHash = prefs[Keys.OWNER_PASSWORD_HASH].orEmpty()
        if (storedHash.isNotBlank() && PasswordSecurity.verifyPassword(cleanPass, storedHash)) {
            context.profileDataStore.edit { editPrefs ->
                editPrefs[Keys.OWNER_SEALED_PASSWORD] = PasswordSecurity.sealAdminViewPassword(cleanPass)
            }
        }
    }

    suspend fun updateAdminPersonalProfile(
        fullName: String,
        mobileNumber: String,
        emailId: String,
        dateOfBirth: String,
        loginId: String,
        newRawPassword: String = ""
    ) {
        val cleanName = fullName.trim().take(100)
        val cleanMobile = mobileNumber.filter { it.isDigit() }.take(10)
        val cleanEmail = emailId.trim().lowercase(Locale.US).take(128)
        val cleanDob = dateOfBirth.trim().take(24)
        val cleanLoginId = loginId.trim().take(50)
        val cleanNewPass = newRawPassword.trim()

        require(cleanName.isNotEmpty()) { "Full Name is required" }
        require(cleanMobile.length == 10) { "Enter valid 10-digit Mobile Number" }
        require(cleanEmail.contains("@") && cleanEmail.contains(".")) { "Enter valid Email ID" }
        require(cleanDob.isNotEmpty()) { "Date of Birth is required" }
        require(cleanLoginId.length >= 3) { "Login ID must be at least 3 characters" }
        if (cleanNewPass.isNotEmpty()) {
            require(cleanNewPass.length >= 4) { "New password must be at least 4 characters" }
        }

        val now = System.currentTimeMillis()
        context.profileDataStore.edit { prefs ->
            prefs[Keys.IS_REGISTERED] = true
            prefs[Keys.OWNER_FULL_NAME] = cleanName
            prefs[Keys.OWNER_MOBILE] = cleanMobile
            prefs[Keys.OWNER_EMAIL] = cleanEmail
            prefs[Keys.OWNER_DOB] = cleanDob
            prefs[Keys.OWNER_LOGIN_ID] = cleanLoginId
            if (cleanNewPass.isNotEmpty()) {
                prefs[Keys.OWNER_PASSWORD_HASH] = PasswordSecurity.hashPassword(cleanNewPass)
                prefs[Keys.OWNER_SEALED_PASSWORD] = PasswordSecurity.sealAdminViewPassword(cleanNewPass)
            }
            prefs[Keys.OWNER_VAULT_UPDATED_AT] = now

            val isAdminSession = (prefs[Keys.ACCESS_LEVEL] ?: "ADMIN").equals("ADMIN", ignoreCase = true)
            if (isAdminSession && prefs[Keys.LOGGED_IN_USER_ID].isNullOrBlank()) {
                prefs[Keys.FULL_NAME] = cleanName
                prefs[Keys.LINKED_EMAIL] = cleanEmail
            }
        }
    }

    suspend fun updateCompanyProfile(info: CompanyProfileInfo) {
        val cleanName = info.companyName.trim().take(120)
        require(cleanName.isNotEmpty()) { "Company Name is required" }
        val now = System.currentTimeMillis()
        context.profileDataStore.edit { prefs ->
            if (info.companyId.isNotBlank()) {
                prefs[Keys.COMPANY_ID] = info.companyId.trim().uppercase(Locale.US).take(24)
            }
            prefs[Keys.COMPANY_NAME] = cleanName
            prefs[Keys.COMPANY_TAGLINE] = info.tagline.trim().take(160)
            prefs[Keys.COMPANY_CIN] = info.cinNumber.trim().uppercase(Locale.US).take(40)
            prefs[Keys.COMPANY_GST] = info.gstNumber.trim().uppercase(Locale.US).take(32)
            prefs[Keys.COMPANY_ADDRESS] = info.address.trim().take(300)
            prefs[Keys.COMPANY_EMAIL] = info.email.trim().lowercase(Locale.US).take(128)
            prefs[Keys.COMPANY_MOBILE] = info.mobileNumber.trim().take(24)
            prefs[Keys.COMPANY_CUSTOMER_CARE] = info.customerCareNumber.trim().take(24)
            prefs[Keys.COMPANY_BANK_HOLDER] = info.bankAccountHolderName.trim().take(120)
            prefs[Keys.COMPANY_BANK_NAME] = info.bankName.trim().take(100)
            prefs[Keys.COMPANY_BANK_BRANCH] = info.bankBranchName.trim().take(100)
            prefs[Keys.COMPANY_BANK_ACCOUNT] = info.bankAccountNumber.trim().filter { !it.isWhitespace() }.take(24)
            prefs[Keys.COMPANY_BANK_IFSC] = info.bankIfscCode.trim().uppercase(Locale.US).take(16)
            prefs[Keys.COMPANY_BANK_TYPE] = info.bankAccountType.trim().ifBlank { "Current" }.take(24)
            prefs[Keys.COMPANY_BANK_UPI] = info.bankUpiId.trim().take(80)
            prefs[Keys.COMPANY_BANK_UPDATED_BY] = info.bankUpdatedBy.trim().take(80)
            prefs[Keys.COMPANY_INFO_UPDATED_AT] = now
        }
    }

    suspend fun restoreOwnerVaultFromCloud(
        fullName: String,
        loginId: String,
        passwordHash: String,
        role: String,
        autoBackupEnabled: Boolean,
        signInImmediately: Boolean = false,
        remoteUpdatedAtMillis: Long = System.currentTimeMillis(),
        companyId: String = "",
        ownerMobile: String = "",
        ownerEmail: String = "",
        ownerDob: String = "",
        sealedPassword: String = "",
        companyProfile: CompanyProfileInfo? = null
    ) {
        context.profileDataStore.edit { prefs ->
            prefs[Keys.IS_REGISTERED] = true
            if (fullName.isNotBlank()) prefs[Keys.OWNER_FULL_NAME] = fullName.take(100)
            if (loginId.isNotBlank()) prefs[Keys.OWNER_LOGIN_ID] = loginId.take(50)
            if (passwordHash.isNotBlank()) prefs[Keys.OWNER_PASSWORD_HASH] = passwordHash
            if (sealedPassword.isNotBlank()) prefs[Keys.OWNER_SEALED_PASSWORD] = sealedPassword
            if (role.isNotBlank()) prefs[Keys.OWNER_ROLE] = role.take(60)
            if (ownerMobile.isNotBlank()) prefs[Keys.OWNER_MOBILE] = ownerMobile.take(20)
            if (ownerEmail.isNotBlank()) prefs[Keys.OWNER_EMAIL] = ownerEmail.trim().lowercase(Locale.US).take(128)
            if (ownerDob.isNotBlank()) prefs[Keys.OWNER_DOB] = ownerDob.take(24)
            if (companyId.isNotBlank()) prefs[Keys.COMPANY_ID] = companyId.trim().uppercase(Locale.US).take(24)
            if (companyProfile != null) {
                if (companyProfile.companyName.isNotBlank()) prefs[Keys.COMPANY_NAME] = companyProfile.companyName.take(120)
                if (companyProfile.tagline.isNotBlank()) prefs[Keys.COMPANY_TAGLINE] = companyProfile.tagline.take(160)
                if (companyProfile.cinNumber.isNotBlank()) prefs[Keys.COMPANY_CIN] = companyProfile.cinNumber.take(40)
                if (companyProfile.gstNumber.isNotBlank()) prefs[Keys.COMPANY_GST] = companyProfile.gstNumber.take(32)
                if (companyProfile.address.isNotBlank()) prefs[Keys.COMPANY_ADDRESS] = companyProfile.address.take(300)
                if (companyProfile.email.isNotBlank()) prefs[Keys.COMPANY_EMAIL] = companyProfile.email.take(128)
                if (companyProfile.mobileNumber.isNotBlank()) prefs[Keys.COMPANY_MOBILE] = companyProfile.mobileNumber.take(24)
                if (companyProfile.customerCareNumber.isNotBlank()) prefs[Keys.COMPANY_CUSTOMER_CARE] = companyProfile.customerCareNumber.take(24)
                prefs[Keys.COMPANY_INFO_UPDATED_AT] = companyProfile.updatedAtMillis.coerceAtLeast(1L)
            }
            prefs[Keys.AUTO_BACKUP_ENABLED] = autoBackupEnabled
            prefs[Keys.OWNER_VAULT_UPDATED_AT] = remoteUpdatedAtMillis.coerceAtLeast(1L)
            if (signInImmediately) {
                prefs[Keys.ACCESS_LEVEL] = "ADMIN"
                prefs[Keys.LOGGED_IN_USER_ID] = ""
                prefs[Keys.IS_AUTHENTICATED] = true
                prefs[Keys.ALLOWED_MODULE_IDS] = AccessPermissionResolver.ALL_MARKER
                prefs[Keys.FULL_NAME] = fullName.ifBlank { "Owner" }.take(100)
                prefs[Keys.ROLE] = role.ifBlank { DesignationCatalog.OWNER }.take(60)
                if (ownerEmail.isNotBlank()) {
                    prefs[Keys.LINKED_EMAIL] = ownerEmail.trim().lowercase(Locale.US).take(128)
                }
            }
        }
    }

    suspend fun markCloudSnapshotAt(timestampMillis: Long) {
        context.profileDataStore.edit { prefs ->
            prefs[Keys.LAST_CLOUD_SNAPSHOT_AT] = timestampMillis
        }
    }

    suspend fun updateProfile(fullName: String, role: String, employeeCode: String) {
        context.profileDataStore.edit { prefs ->
            val cleanName = fullName.trim().ifEmpty { "Owner" }.take(100)
            val cleanRole = role.trim().ifEmpty { "Owner" }.take(60)
            val cleanCode = employeeCode.trim().take(40)
            prefs[Keys.FULL_NAME] = cleanName
            prefs[Keys.ROLE] = cleanRole
            prefs[Keys.EMPLOYEE_CODE] = cleanCode
            val isAdmin = (prefs[Keys.ACCESS_LEVEL] ?: "ADMIN").equals("ADMIN", ignoreCase = true)
            if (isAdmin && prefs[Keys.LOGGED_IN_USER_ID].isNullOrBlank()) {
                prefs[Keys.OWNER_FULL_NAME] = cleanName
                prefs[Keys.OWNER_ROLE] = cleanRole
                prefs[Keys.OWNER_EMPLOYEE_CODE] = cleanCode
                prefs[Keys.OWNER_VAULT_UPDATED_AT] = System.currentTimeMillis()
            }
        }
    }

    suspend fun switchToAdmin(
        fullName: String = "",
        role: String = "",
        employeeCode: String = ""
    ) {
        context.profileDataStore.edit { prefs ->
            prefs[Keys.ACCESS_LEVEL] = "ADMIN"
            prefs[Keys.LOGGED_IN_USER_ID] = ""
            prefs[Keys.IS_AUTHENTICATED] = true
            prefs[Keys.ALLOWED_MODULE_IDS] = AccessPermissionResolver.ALL_MARKER
            val restoredName = fullName.trim().ifBlank {
                prefs[Keys.OWNER_FULL_NAME]?.takeIf { it.isNotBlank() } ?: "Owner"
            }.take(100)
            val restoredRole = role.trim().ifBlank {
                prefs[Keys.OWNER_ROLE]?.takeIf { it.isNotBlank() } ?: DesignationCatalog.OWNER
            }.take(60)
            val restoredCode = employeeCode.trim().ifBlank {
                prefs[Keys.OWNER_EMPLOYEE_CODE].orEmpty()
            }.take(40)
            prefs[Keys.FULL_NAME] = restoredName
            prefs[Keys.ROLE] = restoredRole
            prefs[Keys.EMPLOYEE_CODE] = restoredCode
            prefs[Keys.LINKED_EMAIL] = prefs[Keys.OWNER_EMAIL].orEmpty()
        }
    }

    suspend fun switchToUser(user: UserFormRecord) {
        val allowed = AccessPermissionResolver.resolveAllowedModuleIds(user)
        val isOwner = user.isOwnerAdmin || DesignationCatalog.isOwnerDesignation(user.designation)
        context.profileDataStore.edit { prefs ->
            prefs[Keys.ACCESS_LEVEL] = if (isOwner) "ADMIN" else "USER"
            prefs[Keys.LOGGED_IN_USER_ID] = user.id
            prefs[Keys.IS_AUTHENTICATED] = true
            prefs[Keys.FULL_NAME] = user.fullName.trim().ifEmpty { "Field Officer" }.take(100)
            prefs[Keys.ROLE] = user.designation.trim().ifEmpty {
                user.systemRole.trim().ifEmpty { "Field Officer" }
            }.take(60)
            prefs[Keys.EMPLOYEE_CODE] = user.empCode.ifBlank { user.autoCodeLabel }.take(40)
            prefs[Keys.LINKED_EMAIL] = user.emailId.trim().lowercase(Locale.US).take(128)
            prefs[Keys.ALLOWED_MODULE_IDS] = if (isOwner) {
                AccessPermissionResolver.ALL_MARKER
            } else {
                AccessPermissionResolver.serializeModuleIds(allowed)
            }
        }
    }

    suspend fun setupOwnerCredentials(
        fullName: String,
        loginId: String,
        rawPassword: String
    ) {
        val cleanName = fullName.trim().ifEmpty { "Owner" }.take(100)
        val cleanLoginId = loginId.trim().ifEmpty { DEFAULT_OWNER_LOGIN_ID }.take(50)
        val cleanPass = rawPassword.trim()
        val hashed = PasswordSecurity.hashPassword(cleanPass)
        val sealed = PasswordSecurity.sealAdminViewPassword(cleanPass)
        val now = System.currentTimeMillis()
        context.profileDataStore.edit { prefs ->
            prefs[Keys.IS_REGISTERED] = true
            prefs[Keys.OWNER_LOGIN_ID] = cleanLoginId
            prefs[Keys.OWNER_PASSWORD_HASH] = hashed
            prefs[Keys.OWNER_SEALED_PASSWORD] = sealed
            prefs[Keys.OWNER_VAULT_UPDATED_AT] = now
            prefs[Keys.OWNER_FULL_NAME] = cleanName
            prefs[Keys.OWNER_ROLE] = DesignationCatalog.OWNER
            prefs[Keys.ACCESS_LEVEL] = "ADMIN"
            prefs[Keys.LOGGED_IN_USER_ID] = ""
            prefs[Keys.FULL_NAME] = cleanName
            prefs[Keys.ROLE] = DesignationCatalog.OWNER
            prefs[Keys.IS_AUTHENTICATED] = true
            prefs[Keys.ALLOWED_MODULE_IDS] = AccessPermissionResolver.ALL_MARKER
        }
    }

    suspend fun verifyOwnerLogin(loginId: String, rawPassword: String): Boolean {
        val cleanId = loginId.trim()
        val cleanPass = rawPassword.trim()
        if (cleanId.isEmpty() || cleanPass.isEmpty()) return false

        val prefs = context.profileDataStore.data.first()
        val storedId = prefs[Keys.OWNER_LOGIN_ID].orEmpty()
        val storedEmail = prefs[Keys.OWNER_EMAIL].orEmpty()
        val storedHash = prefs[Keys.OWNER_PASSWORD_HASH].orEmpty()
        val isRegistered = (prefs[Keys.IS_REGISTERED] ?: false) || storedHash.isNotBlank()

        if (!isRegistered || storedHash.isBlank() || storedId.isBlank()) {
            return false
        }
        val idMatches = storedId.equals(cleanId, ignoreCase = true) ||
            (storedEmail.isNotBlank() && storedEmail.equals(cleanId, ignoreCase = true))
        if (!idMatches) return false

        val matches = PasswordSecurity.verifyPassword(cleanPass, storedHash)
        if (matches) {
            context.profileDataStore.edit { editPrefs ->
                editPrefs[Keys.IS_REGISTERED] = true
                if (editPrefs[Keys.OWNER_SEALED_PASSWORD].isNullOrBlank()) {
                    editPrefs[Keys.OWNER_SEALED_PASSWORD] = PasswordSecurity.sealAdminViewPassword(cleanPass)
                }
                editPrefs[Keys.ACCESS_LEVEL] = "ADMIN"
                editPrefs[Keys.LOGGED_IN_USER_ID] = ""
                editPrefs[Keys.IS_AUTHENTICATED] = true
                editPrefs[Keys.ALLOWED_MODULE_IDS] = AccessPermissionResolver.ALL_MARKER
                editPrefs[Keys.FULL_NAME] = editPrefs[Keys.OWNER_FULL_NAME]
                    ?.takeIf { it.isNotBlank() } ?: "Owner"
                editPrefs[Keys.ROLE] = editPrefs[Keys.OWNER_ROLE]
                    ?.takeIf { it.isNotBlank() } ?: DesignationCatalog.OWNER
                editPrefs[Keys.EMPLOYEE_CODE] = editPrefs[Keys.OWNER_EMPLOYEE_CODE].orEmpty()
                editPrefs[Keys.LINKED_EMAIL] = editPrefs[Keys.OWNER_EMAIL].orEmpty()
            }
        }
        return matches
    }

    suspend fun logout() {
        context.profileDataStore.edit { prefs ->
            prefs[Keys.IS_AUTHENTICATED] = false
            prefs[Keys.DEV_LOGIN_BYPASS] = false
            prefs[Keys.LINKED_EMAIL] = ""
            prefs[Keys.LOGGED_IN_USER_ID] = ""
            prefs[Keys.FULL_NAME] = ""
            prefs[Keys.ROLE] = ""
            prefs[Keys.EMPLOYEE_CODE] = ""
        }
    }

    suspend fun wipeAllRegistrationAndPrefs() {
        val oldLogoPath = runCatching {
            context.profileDataStore.data.first()[Keys.COMPANY_LOGO_PATH].orEmpty()
        }.getOrDefault("")
        if (oldLogoPath.isNotBlank()) {
            runCatching { File(oldLogoPath).delete() }
        }
        context.profileDataStore.edit { prefs ->
            prefs.clear()
        }
    }

    suspend fun setDevLoginBypass(enabled: Boolean) {
        context.profileDataStore.edit { prefs ->
            prefs[Keys.DEV_LOGIN_BYPASS] = enabled
            if (enabled) {
                prefs[Keys.IS_AUTHENTICATED] = true
            }
        }
    }

    suspend fun updateCompanyLogoPath(path: String, updatedAtMillis: Long = System.currentTimeMillis()) {
        context.profileDataStore.edit { prefs ->
            prefs[Keys.COMPANY_LOGO_PATH] = path
            prefs[Keys.LOGO_UPDATED_AT] = updatedAtMillis
        }
    }

    suspend fun updateCompanyId(companyId: String) {
        val clean = companyId.trim().uppercase(Locale.US).take(24)
        if (clean.isBlank()) return
        context.profileDataStore.edit { prefs ->
            prefs[Keys.COMPANY_ID] = clean
        }
    }

    suspend fun updateDarkMode(enabled: Boolean) {
        context.profileDataStore.edit { prefs ->
            prefs[Keys.DARK_MODE] = enabled
        }
    }

    data class OwnerVaultMetadata(
        val isRegistered: Boolean = false,
        val ownerFullName: String = "",
        val ownerLoginId: String = "",
        val ownerPasswordHash: String = "",
        val ownerSealedPassword: String = "",
        val ownerRole: String = DesignationCatalog.OWNER,
        val ownerMobile: String = "",
        val ownerEmail: String = "",
        val ownerDob: String = "",
        val autoBackupEnabled: Boolean = true,
        val lastCloudSnapshotAt: Long = 0L,
        val logoUpdatedAt: Long = 0L,
        val companyLogoPath: String = "",
        val ownerVaultUpdatedAt: Long = 0L,
        val companyId: String = DEFAULT_COMPANY_ID,
        val companyProfile: CompanyProfileInfo = CompanyProfileInfo()
    )
}
