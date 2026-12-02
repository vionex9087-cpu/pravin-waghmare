package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.util.PasswordSecurity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.profileDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "blackworm_profile_prefs"
)

class UserProfileStore(private val context: Context) {

    private object Keys {
        val FULL_NAME = stringPreferencesKey("full_name")
        val ROLE = stringPreferencesKey("role")
        val EMPLOYEE_CODE = stringPreferencesKey("employee_code")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val ACCESS_LEVEL = stringPreferencesKey("access_level")
        val LOGGED_IN_USER_ID = stringPreferencesKey("logged_in_user_id")
        val COMPANY_LOGO_PATH = stringPreferencesKey("company_logo_path")
        val IS_AUTHENTICATED = booleanPreferencesKey("is_authenticated")
        val OWNER_LOGIN_ID = stringPreferencesKey("owner_login_id")
        val OWNER_PASSWORD_HASH = stringPreferencesKey("owner_password_hash")
        val DEV_LOGIN_BYPASS = booleanPreferencesKey("dev_login_bypass")
        val ALLOWED_MODULE_IDS = stringPreferencesKey("allowed_module_ids")
        val OWNER_FULL_NAME = stringPreferencesKey("owner_full_name")
        val OWNER_ROLE = stringPreferencesKey("owner_role")
        val OWNER_EMPLOYEE_CODE = stringPreferencesKey("owner_employee_code")
    }

    val userProfile: Flow<UserProfile> = context.profileDataStore.data.map { prefs ->
        val accessLevel = prefs[Keys.ACCESS_LEVEL]?.takeIf { it.isNotBlank() } ?: "ADMIN"
        val isAdmin = accessLevel.equals("ADMIN", ignoreCase = true)
        val rawModules = prefs[Keys.ALLOWED_MODULE_IDS].orEmpty()
        val parsedModules = if (isAdmin || rawModules.isBlank()) {
            AccessPermissionResolver.allModuleIds()
        } else {
            AccessPermissionResolver.parseSerializedModuleIds(rawModules)
        }
        val ownerPassHash = prefs[Keys.OWNER_PASSWORD_HASH].orEmpty()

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
            hasOwnerCredentials = ownerPassHash.isNotBlank(),
            ownerLoginId = prefs[Keys.OWNER_LOGIN_ID]?.takeIf { it.isNotBlank() } ?: "owner",
            devLoginBypass = prefs[Keys.DEV_LOGIN_BYPASS] ?: true,
            allowedModuleIds = parsedModules
        )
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
        val cleanLoginId = loginId.trim().ifEmpty { "owner" }.take(50)
        val hashed = PasswordSecurity.hashPassword(rawPassword)
        context.profileDataStore.edit { prefs ->
            prefs[Keys.OWNER_LOGIN_ID] = cleanLoginId
            prefs[Keys.OWNER_PASSWORD_HASH] = hashed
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
        val prefs = context.profileDataStore.data.first()
        val storedId = prefs[Keys.OWNER_LOGIN_ID]?.takeIf { it.isNotBlank() } ?: "owner"
        val storedHash = prefs[Keys.OWNER_PASSWORD_HASH].orEmpty()
        if (storedHash.isBlank()) return false
        if (!storedId.equals(loginId.trim(), ignoreCase = true)) return false
        val matches = PasswordSecurity.verifyPassword(rawPassword, storedHash)
        if (matches) {
            context.profileDataStore.edit { editPrefs ->
                editPrefs[Keys.ACCESS_LEVEL] = "ADMIN"
                editPrefs[Keys.LOGGED_IN_USER_ID] = ""
                editPrefs[Keys.IS_AUTHENTICATED] = true
                editPrefs[Keys.ALLOWED_MODULE_IDS] = AccessPermissionResolver.ALL_MARKER
                editPrefs[Keys.FULL_NAME] = editPrefs[Keys.OWNER_FULL_NAME]
                    ?.takeIf { it.isNotBlank() } ?: "Pravin Kumar Waghmare"
                editPrefs[Keys.ROLE] = editPrefs[Keys.OWNER_ROLE]
                    ?.takeIf { it.isNotBlank() } ?: DesignationCatalog.OWNER
                editPrefs[Keys.EMPLOYEE_CODE] = editPrefs[Keys.OWNER_EMPLOYEE_CODE].orEmpty()
            }
        }
        return matches
    }

    suspend fun logout() {
        context.profileDataStore.edit { prefs ->
            prefs[Keys.IS_AUTHENTICATED] = false
            prefs[Keys.DEV_LOGIN_BYPASS] = false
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

    suspend fun updateCompanyLogoPath(path: String) {
        context.profileDataStore.edit { prefs ->
            prefs[Keys.COMPANY_LOGO_PATH] = path
        }
    }

    suspend fun updateDarkMode(enabled: Boolean) {
        context.profileDataStore.edit { prefs ->
            prefs[Keys.DARK_MODE] = enabled
        }
    }
}
