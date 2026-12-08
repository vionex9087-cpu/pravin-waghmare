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
import java.io.IOException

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
        val OWNER_LOGIN_ID = stringPreferencesKey("owner_login_id")
        val OWNER_PASSWORD_HASH = stringPreferencesKey("owner_password_hash")
        val OWNER_VAULT_UPDATED_AT = longPreferencesKey("owner_vault_updated_at")
        val DEV_LOGIN_BYPASS = booleanPreferencesKey("dev_login_bypass")
        val ALLOWED_MODULE_IDS = stringPreferencesKey("allowed_module_ids")
        val OWNER_FULL_NAME = stringPreferencesKey("owner_full_name")
        val OWNER_ROLE = stringPreferencesKey("owner_role")
        val OWNER_EMPLOYEE_CODE = stringPreferencesKey("owner_employee_code")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val LAST_CLOUD_SNAPSHOT_AT = longPreferencesKey("last_cloud_snapshot_at")
        val LINKED_EMAIL = stringPreferencesKey("linked_email")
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
            val resolvedOwnerId = prefs[Keys.OWNER_LOGIN_ID]?.takeIf { it.isNotBlank() } ?: DEFAULT_OWNER_LOGIN_ID

            UserProfile(
                fullName = prefs[Keys.FULL_NAME]?.takeIf { it.isNotBlank() } ?: "Pravin Kumar Waghmare",
                role = prefs[Keys.ROLE]?.takeIf { it.isNotBlank() } ?: "Owner",
                employeeCode = prefs[Keys.EMPLOYEE_CODE].orEmpty(),
                darkMode = prefs[Keys.DARK_MODE] ?: false,
                accessLevel = accessLevel,
                loggedInUserId = prefs[Keys.LOGGED_IN_USER_ID].orEmpty(),
                companyLogoPath = prefs[Keys.COMPANY_LOGO_PATH].orEmpty(),
                isOwnerAdmin = isAdmin,
                isAuthenticated = prefs[Keys.IS_AUTHENTICATED] ?: false,
                hasOwnerCredentials = true,
                ownerLoginId = resolvedOwnerId,
                devLoginBypass = prefs[Keys.DEV_LOGIN_BYPASS] ?: false,
                linkedEmail = prefs[Keys.LINKED_EMAIL].orEmpty(),
                allowedModuleIds = parsedModules
            )
        }

    suspend fun ensureDefaultOwnerCredentials() {
        val seededHash = PasswordSecurity.hashPassword(DEFAULT_OWNER_PASSWORD)
        context.profileDataStore.edit { prefs ->
            val currentPassHash = prefs[Keys.OWNER_PASSWORD_HASH].orEmpty()
            val currentLoginId = prefs[Keys.OWNER_LOGIN_ID].orEmpty()
            if (currentPassHash.isBlank()) {
                if (currentLoginId.isBlank() || currentLoginId.equals("owner", ignoreCase = true)) {
                    prefs[Keys.OWNER_LOGIN_ID] = DEFAULT_OWNER_LOGIN_ID
                }
                prefs[Keys.OWNER_PASSWORD_HASH] = seededHash
                if ((prefs[Keys.OWNER_VAULT_UPDATED_AT] ?: 0L) <= 0L) {
                    prefs[Keys.OWNER_VAULT_UPDATED_AT] = 0L
                }
            } else if (currentLoginId.isBlank()) {
                prefs[Keys.OWNER_LOGIN_ID] = DEFAULT_OWNER_LOGIN_ID
            }
        }
    }

    suspend fun getOwnerVaultMetadata(): OwnerVaultMetadata {
        val prefs = context.profileDataStore.data.first()
        return OwnerVaultMetadata(
            ownerFullName = prefs[Keys.OWNER_FULL_NAME]?.takeIf { it.isNotBlank() }
                ?: prefs[Keys.FULL_NAME]?.takeIf { it.isNotBlank() } ?: "Pravin Kumar Waghmare",
            ownerLoginId = prefs[Keys.OWNER_LOGIN_ID]?.takeIf { it.isNotBlank() } ?: DEFAULT_OWNER_LOGIN_ID,
            ownerPasswordHash = prefs[Keys.OWNER_PASSWORD_HASH].orEmpty(),
            ownerRole = prefs[Keys.OWNER_ROLE]?.takeIf { it.isNotBlank() } ?: DesignationCatalog.OWNER,
            autoBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: true,
            lastCloudSnapshotAt = prefs[Keys.LAST_CLOUD_SNAPSHOT_AT] ?: 0L,
            logoUpdatedAt = prefs[Keys.LOGO_UPDATED_AT] ?: 0L,
            companyLogoPath = prefs[Keys.COMPANY_LOGO_PATH].orEmpty(),
            ownerVaultUpdatedAt = prefs[Keys.OWNER_VAULT_UPDATED_AT] ?: 0L
        )
    }

    suspend fun restoreOwnerVaultFromCloud(
        fullName: String,
        loginId: String,
        passwordHash: String,
        role: String,
        autoBackupEnabled: Boolean,
        signInImmediately: Boolean = false,
        remoteUpdatedAtMillis: Long = System.currentTimeMillis()
    ) {
        context.profileDataStore.edit { prefs ->
            if (fullName.isNotBlank()) prefs[Keys.OWNER_FULL_NAME] = fullName.take(100)
            if (loginId.isNotBlank()) prefs[Keys.OWNER_LOGIN_ID] = loginId.take(50)
            if (passwordHash.isNotBlank()) prefs[Keys.OWNER_PASSWORD_HASH] = passwordHash
            if (role.isNotBlank()) prefs[Keys.OWNER_ROLE] = role.take(60)
            prefs[Keys.AUTO_BACKUP_ENABLED] = autoBackupEnabled
            prefs[Keys.OWNER_VAULT_UPDATED_AT] = remoteUpdatedAtMillis.coerceAtLeast(1L)
            if (signInImmediately) {
                prefs[Keys.ACCESS_LEVEL] = "ADMIN"
                prefs[Keys.LOGGED_IN_USER_ID] = ""
                prefs[Keys.IS_AUTHENTICATED] = true
                prefs[Keys.ALLOWED_MODULE_IDS] = AccessPermissionResolver.ALL_MARKER
                prefs[Keys.FULL_NAME] = fullName.ifBlank { "Pravin Kumar Waghmare" }.take(100)
                prefs[Keys.ROLE] = role.ifBlank { DesignationCatalog.OWNER }.take(60)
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
            val cleanName = fullName.trim().ifEmpty { "Pravin Kumar Waghmare" }.take(100)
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
                prefs[Keys.OWNER_FULL_NAME]?.takeIf { it.isNotBlank() } ?: "Pravin Kumar Waghmare"
            }.take(100)
            val restoredRole = role.trim().ifBlank {
                prefs[Keys.OWNER_ROLE]?.takeIf { it.isNotBlank() } ?: "Owner"
            }.take(60)
            val restoredCode = employeeCode.trim().ifBlank {
                prefs[Keys.OWNER_EMPLOYEE_CODE].orEmpty()
            }.take(40)
            prefs[Keys.FULL_NAME] = restoredName
            prefs[Keys.ROLE] = restoredRole
            prefs[Keys.EMPLOYEE_CODE] = restoredCode
            prefs[Keys.LINKED_EMAIL] = ""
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
            prefs[Keys.LINKED_EMAIL] = user.emailId.trim().lowercase(java.util.Locale.US).take(128)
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
        val cleanName = fullName.trim().ifEmpty { "Pravin Kumar Waghmare" }.take(100)
        val cleanLoginId = loginId.trim().ifEmpty { DEFAULT_OWNER_LOGIN_ID }.take(50)
        val hashed = PasswordSecurity.hashPassword(rawPassword)
        val now = System.currentTimeMillis()
        context.profileDataStore.edit { prefs ->
            prefs[Keys.OWNER_LOGIN_ID] = cleanLoginId
            prefs[Keys.OWNER_PASSWORD_HASH] = hashed
            prefs[Keys.OWNER_VAULT_UPDATED_AT] = now
            prefs[Keys.OWNER_FULL_NAME] = cleanName
            prefs[Keys.OWNER_ROLE] = DesignationCatalog.OWNER
            prefs[Keys.ACCESS_LEVEL] = "ADMIN"
            prefs[Keys.LOGGED_IN_USER_ID] = ""
            prefs[Keys.FULL_NAME] = cleanName
            prefs[Keys.ROLE] = DesignationCatalog.OWNER
            prefs[Keys.LINKED_EMAIL] = ""
            prefs[Keys.IS_AUTHENTICATED] = true
            prefs[Keys.ALLOWED_MODULE_IDS] = AccessPermissionResolver.ALL_MARKER
        }
    }

    suspend fun verifyOwnerLogin(loginId: String, rawPassword: String): Boolean {
        val cleanId = loginId.trim()
        val cleanPass = rawPassword.trim()
        val prefs = context.profileDataStore.data.first()
        val rawStoredId = prefs[Keys.OWNER_LOGIN_ID].orEmpty()
        val storedHash = prefs[Keys.OWNER_PASSWORD_HASH].orEmpty()
        val vaultUpdatedAt = prefs[Keys.OWNER_VAULT_UPDATED_AT] ?: 0L

        val storedId = when {
            rawStoredId.isBlank() -> DEFAULT_OWNER_LOGIN_ID
            storedHash.isBlank() && rawStoredId.equals("owner", ignoreCase = true) -> DEFAULT_OWNER_LOGIN_ID
            else -> rawStoredId
        }
        if (!storedId.equals(cleanId, ignoreCase = true)) return false

        val matches = if (storedHash.isBlank()) {
            cleanPass == DEFAULT_OWNER_PASSWORD
        } else {
            PasswordSecurity.verifyPassword(cleanPass, storedHash)
        }
        if (matches) {
            val hashToSave = if (storedHash.isBlank()) PasswordSecurity.hashPassword(DEFAULT_OWNER_PASSWORD) else storedHash
            context.profileDataStore.edit { editPrefs ->
                editPrefs[Keys.OWNER_LOGIN_ID] = storedId
                if (storedHash.isBlank()) {
                    editPrefs[Keys.OWNER_PASSWORD_HASH] = hashToSave
                    if (vaultUpdatedAt <= 0L) editPrefs[Keys.OWNER_VAULT_UPDATED_AT] = 0L
                }
                editPrefs[Keys.ACCESS_LEVEL] = "ADMIN"
                editPrefs[Keys.LOGGED_IN_USER_ID] = ""
                editPrefs[Keys.IS_AUTHENTICATED] = true
                editPrefs[Keys.ALLOWED_MODULE_IDS] = AccessPermissionResolver.ALL_MARKER
                editPrefs[Keys.FULL_NAME] = editPrefs[Keys.OWNER_FULL_NAME]
                    ?.takeIf { it.isNotBlank() } ?: "Pravin Kumar Waghmare"
                editPrefs[Keys.ROLE] = editPrefs[Keys.OWNER_ROLE]
                    ?.takeIf { it.isNotBlank() } ?: DesignationCatalog.OWNER
                editPrefs[Keys.EMPLOYEE_CODE] = editPrefs[Keys.OWNER_EMPLOYEE_CODE].orEmpty()
                editPrefs[Keys.LINKED_EMAIL] = ""
            }
        }
        return matches
    }

    suspend fun logout() {
        context.profileDataStore.edit { prefs ->
            prefs[Keys.IS_AUTHENTICATED] = false
            prefs[Keys.DEV_LOGIN_BYPASS] = false
            prefs[Keys.LINKED_EMAIL] = ""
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

    suspend fun updateDarkMode(enabled: Boolean) {
        context.profileDataStore.edit { prefs ->
            prefs[Keys.DARK_MODE] = enabled
        }
    }

    data class OwnerVaultMetadata(
        val ownerFullName: String = "Pravin Kumar Waghmare",
        val ownerLoginId: String = DEFAULT_OWNER_LOGIN_ID,
        val ownerPasswordHash: String = "",
        val ownerRole: String = DesignationCatalog.OWNER,
        val autoBackupEnabled: Boolean = true,
        val lastCloudSnapshotAt: Long = 0L,
        val logoUpdatedAt: Long = 0L,
        val companyLogoPath: String = "",
        val ownerVaultUpdatedAt: Long = 0L
    )
}
