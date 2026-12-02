package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AccessPermissionResolver
import com.example.data.AppNotificationRecord
import com.example.data.DealerFormRecord
import com.example.data.DesignationCatalog
import com.example.data.FormsRepository
import com.example.data.TargetSheet
import com.example.data.TargetSheetRepository
import com.example.data.TravelingSheetRecord
import com.example.data.UserFormRecord
import com.example.data.UserProfile
import com.example.util.NotificationHelper
import com.example.util.PasswordSecurity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class AppUserViewModel(
    private val appContext: Context,
    private val repository: TargetSheetRepository,
    private val formsRepository: FormsRepository
) : ViewModel() {

    init {
        viewModelScope.launch {
            runCatching { formsRepository.restoreVaultIfEmpty(appContext) }
            runCatching { formsRepository.ensureSheetsForAllUsers() }
            runCatching { formsRepository.syncVaultBackup(appContext) }
        }
    }

    val targetSheetsState: StateFlow<UiState<List<TargetSheet>>> = repository.observeTargetSheets()
        .map<List<TargetSheet>, UiState<List<TargetSheet>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing target sheets", error)
            emit(UiState.Error(error.localizedMessage ?: "Failed to load target sheets"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UiState.Loading
        )

    val userFormsState: StateFlow<UiState<List<UserFormRecord>>> = formsRepository.observeUserForms()
        .map<List<UserFormRecord>, UiState<List<UserFormRecord>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing user forms", error)
            emit(UiState.Error(error.localizedMessage ?: "Failed to load user forms"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UiState.Loading
        )

    val profileState: StateFlow<UserProfile> = combine(
        repository.observeUserProfile()
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing profile", error)
                emit(UserProfile())
            },
        userFormsState
    ) { storedProfile, usersUi ->
        val users = (usersUi as? UiState.Success)?.data
        val activeRecord = if (users != null && storedProfile.loggedInUserId.isNotBlank()) {
            users.firstOrNull { it.id == storedProfile.loggedInUserId }
        } else {
            null
        }

        val devBypassActive = BuildConfig.DEBUG && storedProfile.devLoginBypass

        if (activeRecord != null) {
            val isOwner = activeRecord.isOwnerAdmin || DesignationCatalog.isOwnerDesignation(activeRecord.designation)
            val isStillActive = activeRecord.accountStatus.equals("ACTIVE", ignoreCase = true)
            val liveAllowed = AccessPermissionResolver.resolveAllowedModuleIds(activeRecord)
            storedProfile.copy(
                fullName = activeRecord.fullName.ifBlank { storedProfile.fullName },
                role = activeRecord.designation.ifBlank {
                    activeRecord.systemRole.ifBlank { storedProfile.role }
                },
                employeeCode = activeRecord.empCode.ifBlank { activeRecord.autoCodeLabel },
                isOwnerAdmin = isOwner,
                accessLevel = if (isOwner) "ADMIN" else "USER",
                isAuthenticated = isStillActive && (storedProfile.isAuthenticated || devBypassActive),
                allowedModuleIds = liveAllowed
            )
        } else {
            storedProfile.copy(
                isAuthenticated = storedProfile.isAuthenticated || devBypassActive
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserProfile(isAuthenticated = BuildConfig.DEBUG)
    )

    val dealerFormsState: StateFlow<UiState<List<DealerFormRecord>>> = formsRepository.observeDealerForms()
        .map<List<DealerFormRecord>, UiState<List<DealerFormRecord>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing dealer forms", error)
            emit(UiState.Error(error.localizedMessage ?: "Failed to load dealer forms"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UiState.Loading
        )

    val travelingSheetsState: StateFlow<UiState<List<TravelingSheetRecord>>> = formsRepository.observeTravelingSheets()
        .map<List<TravelingSheetRecord>, UiState<List<TravelingSheetRecord>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing traveling sheets", error)
            emit(UiState.Error(error.localizedMessage ?: "Failed to load traveling sheets"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UiState.Loading
        )

    val visibleNotificationsState: StateFlow<List<AppNotificationRecord>> = combine(
        formsRepository.observeNotifications()
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing notifications", error)
                emit(emptyList())
            },
        profileState
    ) { allNotifications, profile ->
        if (profile.isAdmin) {
            allNotifications.filter { it.recipientScope == "ADMIN" }
        } else {
            allNotifications.filter { n ->
                n.recipientScope == "USER" && (
                    (profile.loggedInUserId.isNotBlank() && n.targetUserId == profile.loggedInUserId) ||
                        (profile.fullName.isNotBlank() && n.targetOfficerName.equals(profile.fullName, ignoreCase = true))
                    )
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    fun updateProfile(
        fullName: String,
        role: String,
        employeeCode: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            onResult(repository.updateUserProfile(fullName, role, employeeCode))
        }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateDarkMode(enabled)
        }
    }

    fun setDevLoginBypass(enabled: Boolean) {
        viewModelScope.launch {
            repository.setDevLoginBypass(enabled)
        }
    }

    fun saveTargetSheet(sheet: TargetSheet, onResult: (Result<String>) -> Unit) {
        val actor = profileState.value
        viewModelScope.launch {
            val result = repository.saveTargetSheet(sheet)
            result.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                val targetName = sheet.officerName.trim()
                val targetUserId = sheet.userId.ifBlank {
                    formsRepository.findUserIdByOfficerName(targetName)
                }
                dispatchUpdateNotifications(
                    actor = actor,
                    moduleName = "Target & Collection Sheet",
                    adminTitle = "${actor.fullName} updated Target Sheet",
                    adminMessage = "Target & Collection Sheet (${sheet.yearLabel}) for $targetName updated by ${actor.fullName}.",
                    userTitle = "Target Sheet Updated",
                    userMessage = "${actor.fullName} (${actor.role}) updated your Target & Collection Sheet (${sheet.yearLabel}).",
                    targetUserId = targetUserId,
                    targetOfficerName = targetName
                )
            }
            onResult(result)
        }
    }

    fun deleteTargetSheet(sheetId: String, onResult: (Result<Unit>) -> Unit) {
        if (!profileState.value.isAdmin) {
            onResult(Result.failure(SecurityException("Only Owner can delete target sheets")))
            return
        }
        viewModelScope.launch {
            val res = repository.deleteTargetSheet(sheetId)
            res.onSuccess { formsRepository.syncVaultBackup(appContext) }
            onResult(res)
        }
    }

    fun saveUserForm(record: UserFormRecord, onResult: (Result<String>) -> Unit) {
        val actor = profileState.value
        viewModelScope.launch {
            val result = formsRepository.saveUserForm(record)
            result.onSuccess { savedId ->
                formsRepository.syncVaultBackup(appContext)
                val targetName = record.fullName.trim()
                val codeDisplay = record.empCode.ifBlank { record.autoCodeLabel }
                dispatchUpdateNotifications(
                    actor = actor,
                    moduleName = "User Form",
                    adminTitle = "${actor.fullName} updated User Form",
                    adminMessage = "User profile for $targetName ($codeDisplay) updated by ${actor.fullName}.",
                    userTitle = "Profile & Access Updated",
                    userMessage = "${actor.fullName} (${actor.role}) updated your User Form ($codeDisplay).",
                    targetUserId = savedId,
                    targetOfficerName = targetName
                )
            }
            onResult(result)
        }
    }

    fun setUserActiveStatus(
        userId: String,
        active: Boolean,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (!profileState.value.isAdmin) {
            onResult(Result.failure(SecurityException("Only Owner can change user status")))
            return
        }
        viewModelScope.launch {
            val res = formsRepository.setUserActiveStatus(userId, active)
            res.onSuccess { formsRepository.syncVaultBackup(appContext) }
            onResult(res)
        }
    }

    fun resetUserPassword(
        userId: String,
        newPassword: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = formsRepository.resetUserPassword(userId, newPassword)
            res.onSuccess { formsRepository.syncVaultBackup(appContext) }
            onResult(res)
        }
    }

    fun updateUserDesignation(
        userId: String,
        newDesignation: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (!profileState.value.isAdmin) {
            onResult(Result.failure(SecurityException("Only Owner can change designation")))
            return
        }
        viewModelScope.launch {
            val res = formsRepository.updateUserDesignation(userId, newDesignation)
            res.onSuccess { formsRepository.syncVaultBackup(appContext) }
            onResult(res)
        }
    }

    fun updateUserPermissions(
        userId: String,
        moduleIds: Set<String>,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (!profileState.value.isAdmin) {
            onResult(Result.failure(SecurityException("Only Owner can change permissions")))
            return
        }
        viewModelScope.launch {
            val res = formsRepository.updateUserPermissions(userId, moduleIds)
            res.onSuccess { formsRepository.syncVaultBackup(appContext) }
            onResult(res)
        }
    }

    fun deleteUserForm(id: String, onResult: (Result<Unit>) -> Unit) {
        if (!profileState.value.isAdmin) {
            onResult(Result.failure(SecurityException("Only Owner can delete user forms")))
            return
        }
        viewModelScope.launch {
            val res = formsRepository.deleteUserForm(id)
            res.onSuccess { formsRepository.syncVaultBackup(appContext) }
            onResult(res)
        }
    }

    fun saveDealerForm(record: DealerFormRecord, onResult: (Result<DealerFormRecord>) -> Unit) {
        val actor = profileState.value
        val recordWithOwner = if (record.userId.isBlank() && actor.loggedInUserId.isNotBlank()) {
            record.copy(userId = actor.loggedInUserId)
        } else {
            record
        }
        viewModelScope.launch {
            val result = formsRepository.saveDealerForm(recordWithOwner)
            result.onSuccess { saved ->
                formsRepository.syncVaultBackup(appContext)
                val dealerName = saved.firmName.ifBlank {
                    saved.proprietorName.ifBlank { "Dealer #${saved.dealerCode}" }
                }
                val loc = listOfNotNull(
                    saved.village.trim().takeIf { it.isNotEmpty() },
                    saved.taluka.trim().takeIf { it.isNotEmpty() },
                    saved.district.trim().takeIf { it.isNotEmpty() }
                ).joinToString(", ")
                val locText = if (loc.isNotEmpty()) " ($loc)" else ""
                val targetName = saved.officerName.trim()
                val targetUserId = saved.userId.ifBlank {
                    formsRepository.findUserIdByOfficerName(targetName)
                }
                dispatchUpdateNotifications(
                    actor = actor,
                    moduleName = "Dealer Management",
                    adminTitle = "${actor.fullName} updated Dealer Form",
                    adminMessage = "Dealer #${saved.dealerCode} - $dealerName$locText updated by ${actor.fullName}.",
                    userTitle = "Dealer Form Updated",
                    userMessage = "${actor.fullName} (${actor.role}) updated Dealer #${saved.dealerCode} - $dealerName$locText.",
                    targetUserId = targetUserId,
                    targetOfficerName = targetName
                )
            }
            onResult(result)
        }
    }

    fun deleteDealerForm(id: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = formsRepository.deleteDealerForm(id)
            res.onSuccess { formsRepository.syncVaultBackup(appContext) }
            onResult(res)
        }
    }

    fun saveTravelingSheet(record: TravelingSheetRecord, onResult: (Result<String>) -> Unit) {
        val actor = profileState.value
        viewModelScope.launch {
            val result = formsRepository.saveTravelingSheet(record)
            result.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                val targetName = record.officerName.trim()
                val targetUserId = record.userId.ifBlank {
                    formsRepository.findUserIdByOfficerName(targetName)
                }
                dispatchUpdateNotifications(
                    actor = actor,
                    moduleName = "Traveling Sheet",
                    adminTitle = "${actor.fullName} updated Traveling Sheet",
                    adminMessage = "Traveling Sheet (${record.monthYearLabel}) for $targetName updated by ${actor.fullName}.",
                    userTitle = "Traveling Sheet Updated",
                    userMessage = "${actor.fullName} (${actor.role}) updated your Traveling Sheet (${record.monthYearLabel}).",
                    targetUserId = targetUserId,
                    targetOfficerName = targetName
                )
            }
            onResult(result)
        }
    }

    fun deleteTravelingSheet(id: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = formsRepository.deleteTravelingSheet(id)
            res.onSuccess { formsRepository.syncVaultBackup(appContext) }
            onResult(res)
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            formsRepository.markNotificationRead(id)
        }
    }

    fun markAllNotificationsRead() {
        val profile = profileState.value
        viewModelScope.launch {
            formsRepository.markAllNotificationsRead(profile)
        }
    }

    fun clearNotifications() {
        val profile = profileState.value
        viewModelScope.launch {
            formsRepository.clearNotifications(profile)
        }
    }

    private suspend fun dispatchUpdateNotifications(
        actor: UserProfile,
        moduleName: String,
        adminTitle: String,
        adminMessage: String,
        userTitle: String,
        userMessage: String,
        targetUserId: String,
        targetOfficerName: String
    ) {
        val actorClean = actor.fullName.trim()
        val actorRoleClean = actor.role.ifBlank { if (actor.isAdmin) "Owner" else "Officer" }
        val targetClean = targetOfficerName.trim()
        val isTargetingSelf =
            (actor.loggedInUserId.isNotBlank() && targetUserId == actor.loggedInUserId) ||
                (actorClean.isNotEmpty() && targetClean.equals(actorClean, ignoreCase = true))

        if (!actor.isAdmin) {
            formsRepository.recordNotification(
                AppNotificationRecord(
                    title = adminTitle,
                    message = adminMessage,
                    moduleName = moduleName,
                    actorName = actorClean,
                    actorRole = actorRoleClean,
                    actorIsAdmin = false,
                    recipientScope = "ADMIN",
                    targetUserId = targetUserId,
                    targetOfficerName = targetClean
                )
            )
            NotificationHelper.showLocalNotification(appContext, adminTitle, adminMessage)
        }

        if ((actor.isAdmin || !isTargetingSelf) && (targetUserId.isNotBlank() || targetClean.isNotEmpty()) && !isTargetingSelf) {
            formsRepository.recordNotification(
                AppNotificationRecord(
                    title = userTitle,
                    message = userMessage,
                    moduleName = moduleName,
                    actorName = actorClean,
                    actorRole = actorRoleClean,
                    actorIsAdmin = actor.isAdmin,
                    recipientScope = "USER",
                    targetUserId = targetUserId,
                    targetOfficerName = targetClean
                )
            )
            NotificationHelper.showLocalNotification(appContext, userTitle, userMessage)
        }
    }

    fun switchToAdmin(
        fullName: String = "",
        role: String = "",
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            onResult(repository.switchToAdmin(fullName, role))
        }
    }

    fun loginAsUser(user: UserFormRecord, onResult: (Result<Unit>) -> Unit = {}) {
        if (!user.accountStatus.equals("ACTIVE", ignoreCase = true)) {
            onResult(Result.failure(IllegalStateException("Account is INACTIVE")))
            return
        }
        viewModelScope.launch {
            onResult(repository.switchToUser(user))
        }
    }

    fun setupOwnerCredentials(
        fullName: String,
        loginId: String,
        rawPassword: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            onResult(repository.setupOwnerCredentials(fullName, loginId, rawPassword))
        }
    }

    fun loginWithCredentials(
        loginId: String,
        password: String,
        users: List<UserFormRecord>,
        onResult: (Result<String>) -> Unit
    ) {
        val cleanId = loginId.trim()
        val cleanPass = password.trim()
        if (cleanId.isEmpty() || cleanPass.isEmpty()) {
            onResult(Result.failure(IllegalArgumentException("Login ID and Password are required")))
            return
        }

        viewModelScope.launch {
            // 1. Check Owner credentials first
            if (repository.verifyOwnerLogin(cleanId, cleanPass)) {
                onResult(Result.success("Logged in as Owner"))
                return@launch
            }

            // 2. Check registered Users / Employees in Room
            val matched = users.firstOrNull { u ->
                (u.loginId.isNotBlank() && u.loginId.equals(cleanId, ignoreCase = true)) ||
                    u.empCode.equals(cleanId, ignoreCase = true) ||
                    u.autoCodeLabel.equals(cleanId, ignoreCase = true)
            }
            if (matched == null) {
                onResult(Result.failure(IllegalArgumentException("Invalid Login ID or Password")))
                return@launch
            }
            if (!matched.accountStatus.equals("ACTIVE", ignoreCase = true)) {
                onResult(Result.failure(IllegalStateException("Account is deactivated. Contact Owner/Admin.")))
                return@launch
            }
            val storedCred = matched.passwordHash.ifBlank { matched.password }
            if (storedCred.isBlank() || !PasswordSecurity.verifyPassword(cleanPass, storedCred)) {
                onResult(Result.failure(IllegalArgumentException("Invalid Login ID or Password")))
                return@launch
            }

            val res = repository.switchToUser(matched)
            res.onSuccess { onResult(Result.success("Logged in as ${matched.fullName}")) }
                .onFailure { onResult(Result.failure(it)) }
        }
    }

    fun logout(onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            onResult(repository.logout())
        }
    }

    fun updateCompanyLogoPath(path: String, onResult: (Result<Unit>) -> Unit = {}) {
        if (!profileState.value.isAdmin) {
            onResult(Result.failure(SecurityException("Only Owner has authority to update logo")))
            return
        }
        viewModelScope.launch {
            onResult(repository.updateCompanyLogoPath(path))
        }
    }

    private companion object {
        const val TAG = "AppUserVM"
    }
}
