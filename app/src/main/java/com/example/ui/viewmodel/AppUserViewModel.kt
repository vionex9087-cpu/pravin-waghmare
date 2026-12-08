package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AccessPermissionResolver
import com.example.data.AppNotificationRecord
import com.example.data.BackupCompressionStats
import com.example.data.BlackwormDatabase
import com.example.data.CloudBackupSnapshotSummary
import com.example.data.CloudConfigAndBackupService
import com.example.data.CloudSyncEngine
import com.example.data.DataProtectionBackupManager
import com.example.data.DealerFormRecord
import com.example.data.DesignationCatalog
import com.example.data.FormsRepository
import com.example.data.OutstandingItemRecord
import com.example.data.PriceListItemRecord
import com.example.data.RestoreVerificationReport
import com.example.data.SyncConflictRecord
import com.example.data.SyncOverviewState
import com.example.data.SyncStatusCatalog
import com.example.data.SyncSummaryItem
import com.example.data.TargetSheet
import com.example.data.TargetSheetRepository
import com.example.data.TravelingSheetRecord
import com.example.data.UserFormRecord
import com.example.data.UserProfile
import com.example.data.UserProfileStore
import com.example.data.toDomain
import com.example.util.DocumentImportParser
import com.example.util.GoogleAuthHelper
import com.example.util.ImportedOutstandingRow
import com.example.util.ImportedPriceRow
import com.example.util.NetworkMonitor
import com.example.util.NotificationHelper
import com.example.util.PasswordSecurity
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface GoogleSignInOutcome {
    data class LoggedIn(val message: String) : GoogleSignInOutcome
    data class NeedsAccountSetup(
        val email: String,
        val suggestedName: String,
        val suggestedLoginId: String,
        val isCloudAdmin: Boolean,
        val existingUserFormId: String = ""
    ) : GoogleSignInOutcome
}

private data class SyncMetaState(
    val isSyncing: Boolean = false,
    val lastSyncedAtMillis: Long = 0L,
    val lastError: String = ""
)

class AppUserViewModel(
    private val appContext: Context,
    private val repository: TargetSheetRepository,
    private val formsRepository: FormsRepository,
    private val database: BlackwormDatabase,
    private val profileStore: UserProfileStore,
    private val networkMonitor: NetworkMonitor
) : ViewModel() {

    private val safeCoroutineHandler = CoroutineExceptionHandler { _, throwable ->
        Log.w(TAG, "Non-fatal background coroutine error", throwable)
    }

    private val cloudSyncEngine = CloudSyncEngine(appContext, database)
    private val cloudBackupService = CloudConfigAndBackupService(appContext, database, profileStore)
    private val syncMetaFlow = MutableStateFlow(SyncMetaState())
    private var syncJob: Job? = null
    private var realtimeHandle: CloudSyncEngine.RealtimeSyncHandle? = null
    @Volatile
    private var pendingResyncRequested: Boolean = false

    private val _backupStatsState = MutableStateFlow(BackupCompressionStats())
    val backupStatsState: StateFlow<BackupCompressionStats> = _backupStatsState.asStateFlow()

    private val _cloudSnapshotsState = MutableStateFlow<List<CloudBackupSnapshotSummary>>(emptyList())
    val cloudSnapshotsState: StateFlow<List<CloudBackupSnapshotSummary>> = _cloudSnapshotsState.asStateFlow()

    private val _restoreTestReportState = MutableStateFlow<RestoreVerificationReport?>(null)
    val restoreTestReportState: StateFlow<RestoreVerificationReport?> = _restoreTestReportState.asStateFlow()

    private fun currentFirebaseUser(): FirebaseUser? = runCatching { Firebase.auth.currentUser }.getOrNull()

    private val firebaseUserFlow: Flow<FirebaseUser?> = callbackFlow {
        val auth = runCatching { Firebase.auth }.getOrNull()
        if (auth == null) {
            trySend(null)
            awaitClose {}
            return@callbackFlow
        }
        trySend(runCatching { auth.currentUser }.getOrNull())
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(runCatching { firebaseAuth.currentUser }.getOrNull())
        }
        runCatching { auth.addAuthStateListener(listener) }
        awaitClose { runCatching { auth.removeAuthStateListener(listener) } }
    }.catch { error ->
        if (error is CancellationException) throw error
        Log.w(TAG, "Error observing Firebase auth state", error)
        emit(null)
    }

    val isOnlineState: StateFlow<Boolean> = networkMonitor.isOnline

    fun refreshBackupStats() {
        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            runCatching {
                _backupStatsState.value = DataProtectionBackupManager.readVaultStats(appContext)
            }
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
            started = SharingStarted.WhileSubscribed(5_000L),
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
                linkedEmail = activeRecord.emailId.trim().lowercase(java.util.Locale.US),
                isOwnerAdmin = isOwner,
                accessLevel = if (isOwner) "ADMIN" else "USER",
                isAuthenticated = isStillActive && (storedProfile.isAuthenticated || devBypassActive),
                allowedModuleIds = liveAllowed
            )
        } else {
            val ownerRecord = if (storedProfile.isAdmin &&
                storedProfile.loggedInUserId.isBlank() &&
                users != null &&
                storedProfile.fullName == "Pravin Kumar Waghmare"
            ) {
                users.firstOrNull {
                    !it.isDeleted &&
                        (it.isOwnerAdmin || DesignationCatalog.isOwnerDesignation(it.designation)) &&
                        it.fullName.isNotBlank()
                }
            } else {
                null
            }
            storedProfile.copy(
                fullName = ownerRecord?.fullName?.ifBlank { storedProfile.fullName } ?: storedProfile.fullName,
                role = ownerRecord?.designation?.ifBlank { storedProfile.role } ?: storedProfile.role,
                isAuthenticated = storedProfile.isAuthenticated || devBypassActive
            )
        }
    }.catch { error ->
        if (error is CancellationException) throw error
        Log.w(TAG, "Error computing profileState", error)
        emit(UserProfile(isAuthenticated = false))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserProfile(isAuthenticated = false)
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
            started = SharingStarted.WhileSubscribed(5_000L),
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
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UiState.Loading
        )

    val priceListState: StateFlow<UiState<List<PriceListItemRecord>>> = formsRepository.observePriceList()
        .map<List<PriceListItemRecord>, UiState<List<PriceListItemRecord>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing price list", error)
            emit(UiState.Error(error.localizedMessage ?: "Failed to load price list"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UiState.Loading
        )

    val outstandingItemsState: StateFlow<UiState<List<OutstandingItemRecord>>> = formsRepository.observeOutstandingItems()
        .map<List<OutstandingItemRecord>, UiState<List<OutstandingItemRecord>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing outstanding items", error)
            emit(UiState.Error(error.localizedMessage ?: "Failed to load outstanding list"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UiState.Loading
        )

    val syncConflictsState: StateFlow<List<SyncConflictRecord>> = formsRepository.observeSyncConflicts()
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing sync conflicts", error)
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    private val rawSyncRecordsFlow: Flow<List<SyncSummaryItem>> = combine(
        targetSheetsState,
        userFormsState,
        dealerFormsState,
        travelingSheetsState,
        priceListState
    ) { targetsUi, usersUi, dealersUi, travelsUi, pricesUi ->
        val list = mutableListOf<SyncSummaryItem>()
        (targetsUi as? UiState.Success)?.data?.forEach {
            list.add(
                SyncSummaryItem(
                    id = "TS_${it.id}",
                    entityType = "Target Sheet",
                    title = "${it.officerName} (${it.yearLabel})",
                    updatedByName = it.updatedByName.ifBlank { it.officerName },
                    updatedAtMillis = it.updatedAtMillis,
                    syncStatus = it.syncStatus,
                    syncError = it.syncError
                )
            )
        }
        (usersUi as? UiState.Success)?.data?.forEach {
            list.add(
                SyncSummaryItem(
                    id = "UF_${it.id}",
                    entityType = "User Form",
                    title = it.fullName.ifBlank { it.empCode },
                    updatedByName = it.updatedByName.ifBlank { it.fullName },
                    updatedAtMillis = it.updatedAtMillis,
                    syncStatus = it.syncStatus,
                    syncError = it.syncError
                )
            )
        }
        (dealersUi as? UiState.Success)?.data?.forEach {
            list.add(
                SyncSummaryItem(
                    id = "DF_${it.id}",
                    entityType = "Dealer Form",
                    title = "#${it.dealerCode} ${it.firmName.ifBlank { it.proprietorName }}",
                    updatedByName = it.updatedByName.ifBlank { it.officerName },
                    updatedAtMillis = it.updatedAtMillis,
                    syncStatus = it.syncStatus,
                    syncError = it.syncError
                )
            )
        }
        (travelsUi as? UiState.Success)?.data?.forEach {
            list.add(
                SyncSummaryItem(
                    id = "TR_${it.id}",
                    entityType = "Traveling Sheet",
                    title = "${it.officerName} (${it.monthYearLabel})",
                    updatedByName = it.updatedByName.ifBlank { it.officerName },
                    updatedAtMillis = it.updatedAtMillis,
                    syncStatus = it.syncStatus,
                    syncError = it.syncError
                )
            )
        }
        (pricesUi as? UiState.Success)?.data?.forEach {
            list.add(
                SyncSummaryItem(
                    id = "PL_${it.id}",
                    entityType = "Price List",
                    title = it.productName,
                    updatedByName = it.updatedByName,
                    updatedAtMillis = it.updatedAtMillis,
                    syncStatus = it.syncStatus,
                    syncError = it.syncError
                )
            )
        }
        list.toList()
    }

    val syncItemsSummaryState: StateFlow<List<SyncSummaryItem>> = combine(
        rawSyncRecordsFlow,
        outstandingItemsState,
        profileState
    ) { baseItems, outstandingUi, profile ->
        val outstandingItems = (outstandingUi as? UiState.Success)?.data.orEmpty().map {
            SyncSummaryItem(
                id = "OL_${it.id}",
                entityType = "Outstanding",
                title = "${it.dealerName} (₹${it.outstandingAmount.toLong()})",
                updatedByName = it.updatedByName,
                updatedAtMillis = it.updatedAtMillis,
                syncStatus = it.syncStatus,
                syncError = it.syncError
            )
        }
        val combined = baseItems + outstandingItems
        val scoped = if (profile.isAdmin) {
            combined
        } else {
            combined.filter { item ->
                item.updatedByName.equals(profile.fullName, ignoreCase = true) ||
                    item.title.contains(profile.fullName, ignoreCase = true)
            }
        }
        scoped.sortedWith(
            compareBy<SyncSummaryItem> {
                when (it.syncStatus) {
                    SyncStatusCatalog.SYNC_FAILED -> 0
                    SyncStatusCatalog.PENDING_SYNC -> 1
                    else -> 2
                }
            }.thenByDescending { it.updatedAtMillis }
        )
    }.catch { error ->
        if (error is CancellationException) throw error
        Log.w(TAG, "Error computing sync summary", error)
        emit(emptyList())
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList()
    )

    val syncOverviewState: StateFlow<SyncOverviewState> = combine(
        networkMonitor.isOnline,
        firebaseUserFlow,
        syncMetaFlow,
        syncItemsSummaryState,
        syncConflictsState
    ) { isOnline, cloudUser, meta, items, conflicts ->
        SyncOverviewState(
            isOnline = isOnline,
            isCloudLinked = cloudUser != null,
            cloudEmail = cloudUser?.email.orEmpty(),
            cloudUid = cloudUser?.uid.orEmpty(),
            isSyncing = meta.isSyncing,
            syncedCount = items.count { it.syncStatus == SyncStatusCatalog.SYNCED },
            pendingCount = items.count { it.syncStatus == SyncStatusCatalog.PENDING_SYNC },
            failedCount = items.count { it.syncStatus == SyncStatusCatalog.SYNC_FAILED },
            openConflictCount = conflicts.count { it.status == "OPEN" },
            lastSyncedAtMillis = meta.lastSyncedAtMillis,
            lastError = meta.lastError
        )
    }.catch { error ->
        if (error is CancellationException) throw error
        Log.w(TAG, "Error computing sync overview", error)
        emit(SyncOverviewState(isOnline = networkMonitor.checkCurrentlyOnline()))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SyncOverviewState(isOnline = networkMonitor.checkCurrentlyOnline())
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
            allNotifications.filter { it.recipientScope == "ADMIN" || it.recipientScope == "ALL" }
        } else {
            allNotifications.filter { n ->
                n.recipientScope == "ALL" || (
                    n.recipientScope == "USER" && (
                        (profile.loggedInUserId.isNotBlank() && n.targetUserId == profile.loggedInUserId) ||
                            (profile.fullName.isNotBlank() && n.targetOfficerName.equals(profile.fullName, ignoreCase = true))
                        )
                    )
            }
        }
    }.catch { error ->
        if (error is CancellationException) throw error
        Log.w(TAG, "Error filtering notifications", error)
        emit(emptyList())
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    init {
        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            runCatching { repository.ensureDefaultOwnerCredentials() }
            val restored = runCatching { formsRepository.restoreVaultIfEmpty(appContext) }.getOrDefault(false)
            val created = runCatching { formsRepository.ensureSheetsForAllUsers() }.getOrDefault(false)
            if (restored || created) {
                runCatching { formsRepository.syncVaultBackup(appContext) }
            }
            runCatching { refreshBackupStats() }
        }

        // Automatically sync & maintain live Firestore listeners when online + Google session is active
        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            combine(
                networkMonitor.isOnline,
                firebaseUserFlow,
                profileState.map { it.isAuthenticated to it.isAdmin }
            ) { online, user, authPair ->
                Triple(online, user?.uid.orEmpty(), authPair)
            }
                .distinctUntilChanged()
                .catch { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "Auto-sync/realtime observer error", error)
                }
                .collect { (online, uid, authPair) ->
                    val (isAuth, isAdmin) = authPair
                    realtimeHandle?.stop()
                    realtimeHandle = null
                    if (online && uid.isNotBlank()) {
                        triggerBackgroundSync()
                        if (isAuth) {
                            val adminVaultHash = if (isAdmin) {
                                runCatching { profileStore.getOwnerVaultMetadata().ownerPasswordHash }
                                    .getOrDefault("")
                            } else {
                                ""
                            }
                            realtimeHandle = runCatching {
                                cloudSyncEngine.startRealtimeListeners(
                                    scope = viewModelScope,
                                    isAdmin = isAdmin,
                                    adminVaultHash = adminVaultHash,
                                    onRemoteNotice = { notice ->
                                        val activeProfile = profileState.value
                                        val shouldNotify = if (activeProfile.isAdmin) {
                                            notice.recipientScope == "ADMIN" || notice.recipientScope == "ALL"
                                        } else {
                                            notice.recipientScope == "ALL" || (
                                                notice.recipientScope == "USER" && (
                                                    (activeProfile.loggedInUserId.isNotBlank() &&
                                                        notice.targetUserId == activeProfile.loggedInUserId) ||
                                                        (activeProfile.fullName.isNotBlank() &&
                                                            notice.targetOfficerName.equals(activeProfile.fullName, ignoreCase = true))
                                                    )
                                                )
                                        }
                                        if (shouldNotify) {
                                            runCatching {
                                                NotificationHelper.showLocalNotification(
                                                    appContext,
                                                    notice.title.ifBlank { "Blackworm Update" },
                                                    notice.message
                                                )
                                            }
                                        }
                                    },
                                    onRemoteDataChanged = {
                                        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
                                            runCatching { formsRepository.syncVaultBackup(appContext) }
                                            refreshBackupStats()
                                        }
                                    }
                                )
                            }.getOrNull()
                        }
                    }
                }
        }
    }

    private fun currentOwnerUid(): String = currentFirebaseUser()?.uid.orEmpty()

    fun triggerBackgroundSync() {
        val currentUser = currentFirebaseUser() ?: return
        if (!networkMonitor.isOnline.value) return
        if (syncJob?.isActive == true) {
            pendingResyncRequested = true
            return
        }
        val profile = profileState.value
        val actorName = profile.fullName.ifBlank { currentUser.displayName.orEmpty() }.ifBlank { "User" }
        syncJob = viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            pendingResyncRequested = false
            syncMetaFlow.value = syncMetaFlow.value.copy(isSyncing = true, lastError = "")
            val isCloudAdmin = profile.isAdmin && cloudSyncEngine.isCurrentUserCloudAdmin()
            runCatching {
                cloudBackupService.syncBrandingAndOwnerVault(
                    isCloudAdmin = isCloudAdmin,
                    actorName = actorName,
                    signInAdminFromCloudIfMissing = false
                )
            }
            val adminVaultHash = if (isCloudAdmin) {
                runCatching { profileStore.getOwnerVaultMetadata().ownerPasswordHash }.getOrDefault("")
            } else {
                ""
            }
            val result = cloudSyncEngine.syncAll(
                isAdmin = profile.isAdmin,
                actorName = actorName,
                isOnline = networkMonitor.isOnline.value,
                adminVaultHash = adminVaultHash
            )
            result.onSuccess { res ->
                if (res.pulledCount > 0 || res.pushedCount > 0) {
                    runCatching { formsRepository.syncVaultBackup(appContext) }
                    refreshBackupStats()
                }
                if (isCloudAdmin) {
                    val autoEnabled = runCatching { profileStore.getOwnerVaultMetadata().autoBackupEnabled }.getOrDefault(true)
                    if (autoEnabled) {
                        runCatching {
                            cloudBackupService.createCloudBackupSnapshot(
                                createdByName = actorName,
                                onlyIfDueOrChanged = true
                            )
                        }
                    }
                    refreshCloudSnapshots()
                }
                syncMetaFlow.value = SyncMetaState(
                    isSyncing = false,
                    lastSyncedAtMillis = System.currentTimeMillis(),
                    lastError = res.lastError
                )
            }.onFailure { err ->
                syncMetaFlow.value = syncMetaFlow.value.copy(
                    isSyncing = false,
                    lastError = err.localizedMessage ?: "Sync error"
                )
            }
            if (pendingResyncRequested) {
                pendingResyncRequested = false
                triggerBackgroundSync()
            }
        }
    }

    fun syncNow(onResult: (Result<CloudSyncEngine.SyncRunResult>) -> Unit = {}) {
        val profile = profileState.value
        val online = networkMonitor.checkCurrentlyOnline()
        val actorName = profile.fullName.ifBlank { "User" }
        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            syncMetaFlow.value = syncMetaFlow.value.copy(isSyncing = true, lastError = "")
            val isCloudAdmin = profile.isAdmin && cloudSyncEngine.isCurrentUserCloudAdmin()
            if (currentFirebaseUser() != null && online) {
                runCatching {
                    cloudBackupService.syncBrandingAndOwnerVault(
                        isCloudAdmin = isCloudAdmin,
                        actorName = actorName,
                        signInAdminFromCloudIfMissing = false
                    )
                }
            }
            val adminVaultHash = if (isCloudAdmin) {
                runCatching { profileStore.getOwnerVaultMetadata().ownerPasswordHash }.getOrDefault("")
            } else {
                ""
            }
            val result = cloudSyncEngine.syncAll(
                isAdmin = profile.isAdmin,
                actorName = actorName,
                isOnline = online,
                adminVaultHash = adminVaultHash
            )
            result.onSuccess { res ->
                runCatching { formsRepository.syncVaultBackup(appContext) }
                refreshBackupStats()
                if (isCloudAdmin) {
                    refreshCloudSnapshots()
                }
                syncMetaFlow.value = SyncMetaState(
                    isSyncing = false,
                    lastSyncedAtMillis = System.currentTimeMillis(),
                    lastError = res.lastError
                )
            }.onFailure { err ->
                syncMetaFlow.value = syncMetaFlow.value.copy(
                    isSyncing = false,
                    lastError = err.localizedMessage ?: "Sync failed"
                )
            }
            onResult(result)
        }
    }

    fun signInGoogleForSync(activityContext: Context, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val authRes = GoogleAuthHelper.signInWithGoogle(activityContext)
            authRes.onSuccess { user ->
                syncNow()
                onResult(Result.success(user.email ?: "Connected"))
            }.onFailure { err ->
                onResult(Result.failure(err))
            }
        }
    }

    fun unlinkGoogleSync(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            GoogleAuthHelper.signOutCloud(appContext)
            _cloudSnapshotsState.value = emptyList()
            onDone()
        }
    }

    fun resolveConflict(conflictId: String, keepLocal: Boolean, onResult: (Result<Unit>) -> Unit) {
        val resolver = profileState.value.fullName.ifBlank { "Owner" }
        viewModelScope.launch {
            val res = cloudSyncEngine.resolveConflict(conflictId, keepLocal, resolver)
            res.onSuccess { triggerBackgroundSync() }
            onResult(res)
        }
    }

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
        val ownerUid = currentOwnerUid()
        viewModelScope.launch {
            val result = repository.saveTargetSheet(
                sheet = sheet,
                actorName = actor.fullName,
                ownerUid = ownerUid
            )
            result.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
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
        val actor = profileState.value
        if (!actor.isAdmin) {
            onResult(Result.failure(SecurityException("Only Owner can delete target sheets")))
            return
        }
        viewModelScope.launch {
            val res = repository.deleteTargetSheet(sheetId, actor.fullName.ifBlank { "Owner" })
            res.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
            }
            onResult(res)
        }
    }

    fun saveUserForm(record: UserFormRecord, onResult: (Result<String>) -> Unit) {
        val actor = profileState.value
        val ownerUid = currentOwnerUid()
        viewModelScope.launch {
            val result = formsRepository.saveUserForm(
                record = record,
                actorName = actor.fullName,
                ownerUid = ownerUid
            )
            result.onSuccess { savedId ->
                if (actor.isAdmin &&
                    (record.isOwnerAdmin || DesignationCatalog.isOwnerDesignation(record.designation))
                ) {
                    val cleanOwnerName = record.fullName.trim()
                    val cleanOwnerRole = record.designation.trim().ifBlank { DesignationCatalog.OWNER }
                    val cleanEmpCode = record.empCode.trim()
                    if (cleanOwnerName.isNotEmpty()) {
                        runCatching {
                            repository.updateUserProfile(cleanOwnerName, cleanOwnerRole, cleanEmpCode)
                        }
                    }
                }
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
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
            res.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
            }
            onResult(res)
        }
    }

    fun resetUserPassword(
        userId: String,
        newPassword: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (!profileState.value.isAdmin) {
            onResult(Result.failure(SecurityException("Only Owner can reset passwords")))
            return
        }
        viewModelScope.launch(safeCoroutineHandler) {
            val res = formsRepository.resetUserPassword(userId, newPassword)
            res.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
            }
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
            res.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
            }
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
            res.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
            }
            onResult(res)
        }
    }

    fun deleteUserForm(id: String, onResult: (Result<Unit>) -> Unit) {
        val actor = profileState.value
        if (!actor.isAdmin) {
            onResult(Result.failure(SecurityException("Only Owner can delete user forms")))
            return
        }
        viewModelScope.launch {
            val res = formsRepository.deleteUserForm(id, actor.fullName.ifBlank { "Owner" })
            res.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
            }
            onResult(res)
        }
    }

    fun saveDealerForm(record: DealerFormRecord, onResult: (Result<DealerFormRecord>) -> Unit) {
        val actor = profileState.value
        val ownerUid = currentOwnerUid()
        val recordWithOwner = if (record.userId.isBlank() && actor.loggedInUserId.isNotBlank()) {
            record.copy(userId = actor.loggedInUserId)
        } else {
            record
        }
        viewModelScope.launch {
            val result = formsRepository.saveDealerForm(
                record = recordWithOwner,
                actorName = actor.fullName,
                ownerUid = ownerUid
            )
            result.onSuccess { saved ->
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
                val dealerName = saved.firmName.ifBlank {
                    saved.proprietorName.ifBlank { "Dealer #${saved.dealerCode}" }
                }
                val loc = listOfNotNull(
                    saved.state.trim().takeIf { it.isNotEmpty() },
                    saved.district.trim().takeIf { it.isNotEmpty() },
                    saved.taluka.trim().takeIf { it.isNotEmpty() },
                    saved.village.trim().takeIf { it.isNotEmpty() },
                    saved.pinCode.trim().takeIf { it.isNotEmpty() }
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
        val actor = profileState.value
        viewModelScope.launch {
            val res = formsRepository.deleteDealerForm(id, actor.fullName.ifBlank { "Officer" })
            res.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
            }
            onResult(res)
        }
    }

    fun saveTravelingSheet(record: TravelingSheetRecord, onResult: (Result<String>) -> Unit) {
        val actor = profileState.value
        val ownerUid = currentOwnerUid()
        viewModelScope.launch {
            val result = formsRepository.saveTravelingSheet(
                record = record,
                actorName = actor.fullName,
                ownerUid = ownerUid
            )
            result.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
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
        val actor = profileState.value
        viewModelScope.launch {
            val res = formsRepository.deleteTravelingSheet(id, actor.fullName.ifBlank { "Officer" })
            res.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
            }
            onResult(res)
        }
    }

    // --- Price List Operations ---

    fun savePriceListItem(item: PriceListItemRecord, onResult: (Result<String>) -> Unit) {
        val actor = profileState.value
        val ownerUid = currentOwnerUid()
        val withUser = if (item.userId.isBlank() && actor.loggedInUserId.isNotBlank()) {
            item.copy(userId = actor.loggedInUserId)
        } else item
        viewModelScope.launch {
            val res = formsRepository.savePriceListItem(
                item = withUser,
                actorName = actor.fullName.ifBlank { "User" },
                ownerUid = ownerUid
            )
            res.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
            }
            onResult(res)
        }
    }

    fun saveImportedPriceList(rows: List<ImportedPriceRow>, onResult: (Result<Int>) -> Unit) {
        val actor = profileState.value
        val ownerUid = currentOwnerUid()
        val records = rows.filter { it.productName.isNotBlank() }.map { row ->
            PriceListItemRecord(
                userId = actor.loggedInUserId,
                ownerUid = ownerUid,
                productName = row.productName.trim(),
                packSize = row.packSize.trim(),
                mrp = row.mrp.replace(",", "").toDoubleOrNull() ?: 0.0,
                dealerRate = row.dealerRate.replace(",", "").toDoubleOrNull() ?: 0.0,
                gstPercent = row.gstPercent.replace(",", "").toDoubleOrNull() ?: 0.0,
                category = row.category.trim(),
                notes = row.notes.trim(),
                updatedByName = actor.fullName.ifBlank { "User" }
            )
        }
        viewModelScope.launch {
            val res = formsRepository.savePriceListBatch(
                items = records,
                actorName = actor.fullName.ifBlank { "User" },
                ownerUid = ownerUid
            )
            res.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
            }
            onResult(res)
        }
    }

    fun deletePriceListItem(id: String, onResult: (Result<Unit>) -> Unit) {
        val actor = profileState.value
        viewModelScope.launch {
            val res = formsRepository.deletePriceListItem(id, actor.fullName.ifBlank { "User" })
            res.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
            }
            onResult(res)
        }
    }

    // --- Outstanding List Operations ---

    fun saveOutstandingItem(item: OutstandingItemRecord, onResult: (Result<String>) -> Unit) {
        val actor = profileState.value
        val ownerUid = currentOwnerUid()
        val cleanMobile = DocumentImportParser.sanitizeMobileNumber(item.mobileNumber)
        val normalized = item.copy(
            userId = item.userId.ifBlank { actor.loggedInUserId },
            mobileNumber = cleanMobile,
            needsReview = cleanMobile.length != 10 || item.outstandingAmount <= 0.0,
            reviewNote = if (cleanMobile.length != 10) "Mobile number should be 10 digits" else ""
        )
        viewModelScope.launch {
            val res = formsRepository.saveOutstandingItem(
                item = normalized,
                actorName = actor.fullName.ifBlank { "User" },
                ownerUid = ownerUid
            )
            res.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
            }
            onResult(res)
        }
    }

    fun saveImportedOutstandingList(rows: List<ImportedOutstandingRow>, onResult: (Result<Int>) -> Unit) {
        val actor = profileState.value
        val ownerUid = currentOwnerUid()
        val records = rows.filter { it.dealerName.isNotBlank() }.map { row ->
            val cleanMobile = DocumentImportParser.sanitizeMobileNumber(row.mobileNumber)
            val amount = row.outstandingAmount.replace(",", "").toDoubleOrNull() ?: 0.0
            OutstandingItemRecord(
                userId = actor.loggedInUserId,
                ownerUid = ownerUid,
                dealerName = row.dealerName.trim(),
                mobileNumber = cleanMobile,
                outstandingAmount = amount,
                needsReview = cleanMobile.length != 10 || amount <= 0.0,
                reviewNote = if (cleanMobile.length != 10) "Verify 10-digit mobile number" else "",
                updatedByName = actor.fullName.ifBlank { "User" }
            )
        }
        viewModelScope.launch {
            val res = formsRepository.saveOutstandingBatch(
                items = records,
                actorName = actor.fullName.ifBlank { "User" },
                ownerUid = ownerUid
            )
            res.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
            }
            onResult(res)
        }
    }

    fun deleteOutstandingItem(id: String, onResult: (Result<Unit>) -> Unit) {
        val actor = profileState.value
        viewModelScope.launch {
            val res = formsRepository.deleteOutstandingItem(id, actor.fullName.ifBlank { "User" })
            res.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
            }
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

    fun sendTeamNotice(
        title: String,
        message: String,
        targetUser: UserFormRecord?,
        onResult: (Result<Unit>) -> Unit
    ) {
        val actor = profileState.value
        if (!actor.isAdmin) {
            onResult(Result.failure(SecurityException("Only Admin can send team notices")))
            return
        }
        val cleanTitle = title.trim()
        val cleanMessage = message.trim()
        if (cleanTitle.isEmpty() || cleanMessage.isEmpty()) {
            onResult(Result.failure(IllegalArgumentException("Title and message are required")))
            return
        }
        viewModelScope.launch {
            val saved = formsRepository.recordNotification(
                AppNotificationRecord(
                    title = cleanTitle,
                    message = cleanMessage,
                    moduleName = "Admin Notice",
                    actorName = actor.fullName.ifBlank { "Owner" },
                    actorRole = actor.role.ifBlank { "Owner" },
                    actorIsAdmin = true,
                    recipientScope = if (targetUser == null) "ALL" else "USER",
                    targetUserId = targetUser?.id.orEmpty(),
                    targetOfficerName = targetUser?.fullName.orEmpty()
                )
            )
            NotificationHelper.showLocalNotification(appContext, cleanTitle, cleanMessage)
            val pushRes = cloudSyncEngine.queueOrPushTeamNotice(
                record = saved,
                assignedEmail = targetUser?.emailId.orEmpty(),
                isOnline = networkMonitor.checkCurrentlyOnline()
            )
            if (pushRes.isFailure) {
                onResult(
                    Result.failure(
                        pushRes.exceptionOrNull()
                            ?: IllegalStateException("Saved locally; connect Cloud Sync to deliver.")
                    )
                )
            } else {
                onResult(Result.success(Unit))
            }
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
            val savedAdmin = formsRepository.recordNotification(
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
            runCatching {
                cloudSyncEngine.queueOrPushTeamNotice(
                    record = savedAdmin,
                    assignedEmail = "",
                    isOnline = networkMonitor.isOnline.value
                )
            }
        }

        if ((actor.isAdmin || !isTargetingSelf) && (targetUserId.isNotBlank() || targetClean.isNotEmpty()) && !isTargetingSelf) {
            val savedUser = formsRepository.recordNotification(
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
            val assignedEmail = runCatching {
                when {
                    targetUserId.isNotBlank() ->
                        database.userFormDao().getById(targetUserId)?.emailId.orEmpty()
                    targetClean.isNotBlank() ->
                        database.userFormDao().getAllSnapshot()
                            .firstOrNull { it.fullName.trim().equals(targetClean, ignoreCase = true) }
                            ?.emailId.orEmpty()
                    else -> ""
                }
            }.getOrDefault("")
            runCatching {
                cloudSyncEngine.queueOrPushTeamNotice(
                    record = savedUser,
                    assignedEmail = assignedEmail,
                    isOnline = networkMonitor.isOnline.value
                )
            }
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
            val res = repository.setupOwnerCredentials(fullName, loginId, rawPassword)
            if (res.isSuccess && currentFirebaseUser() != null && networkMonitor.checkCurrentlyOnline()) {
                val isCloudAdmin = cloudSyncEngine.isCurrentUserCloudAdmin()
                if (isCloudAdmin) {
                    runCatching {
                        cloudBackupService.syncBrandingAndOwnerVault(
                            isCloudAdmin = true,
                            actorName = fullName.ifBlank { "Owner" },
                            signInAdminFromCloudIfMissing = false
                        )
                    }
                }
            }
            onResult(res)
        }
    }

    fun loginWithCredentialsUnified(
        activityContext: Context,
        loginId: String,
        password: String,
        onResult: (Result<String>) -> Unit
    ) {
        val cleanId = loginId.trim()
        val cleanPass = password.trim()
        if (cleanId.isEmpty() || cleanPass.isEmpty()) {
            onResult(Result.failure(IllegalArgumentException("Login ID and Password are required")))
            return
        }

        viewModelScope.launch(safeCoroutineHandler) {
            // 1. Check local Owner/Admin credentials first
            if (repository.verifyOwnerLogin(cleanId, cleanPass)) {
                viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
                    if (currentFirebaseUser() == null && networkMonitor.checkCurrentlyOnline()) {
                        GoogleAuthHelper.trySilentRestore(appContext)
                    }
                    triggerBackgroundSync()
                }
                onResult(Result.success("Logged in as Admin"))
                return@launch
            }

            fun findUserByLogin(list: List<UserFormRecord>): UserFormRecord? = list.firstOrNull { u ->
                (u.loginId.isNotBlank() && u.loginId.equals(cleanId, ignoreCase = true)) ||
                    (u.emailId.isNotBlank() && u.emailId.equals(cleanId, ignoreCase = true)) ||
                    u.empCode.equals(cleanId, ignoreCase = true) ||
                    u.autoCodeLabel.equals(cleanId, ignoreCase = true)
            }

            suspend fun syncWithCurrentCloudSession(): Boolean {
                val isCloudAdmin = cloudSyncEngine.isCurrentUserCloudAdmin()
                runCatching {
                    cloudBackupService.syncBrandingAndOwnerVault(
                        isCloudAdmin = isCloudAdmin,
                        actorName = cleanId,
                        signInAdminFromCloudIfMissing = false
                    )
                }
                val adminVaultHash = if (isCloudAdmin) {
                    runCatching { profileStore.getOwnerVaultMetadata().ownerPasswordHash }.getOrDefault("")
                } else {
                    ""
                }
                cloudSyncEngine.syncAll(
                    isAdmin = isCloudAdmin,
                    actorName = cleanId,
                    isOnline = true,
                    adminVaultHash = adminVaultHash
                )
                return if (isCloudAdmin && repository.verifyOwnerLogin(cleanId, cleanPass)) {
                    runCatching { formsRepository.syncVaultBackup(appContext) }
                    refreshBackupStats()
                    triggerBackgroundSync()
                    true
                } else {
                    false
                }
            }

            var users = database.userFormDao().getAllSnapshot().map { it.toDomain() }
            var matched = findUserByLogin(users)

            // 2. If found locally, authenticate directly with Login ID + Password without redundant Email prompts
            if (matched != null) {
                if (!matched.accountStatus.equals("ACTIVE", ignoreCase = true)) {
                    onResult(Result.failure(IllegalStateException("Account is deactivated. Contact Admin.")))
                    return@launch
                }
                val storedCred = matched.passwordHash.ifBlank { matched.password }
                if (storedCred.isNotBlank() && PasswordSecurity.verifyPassword(cleanPass, storedCred)) {
                    val registeredEmail = matched.emailId.trim().lowercase(java.util.Locale.US)
                    val currentCloud = currentFirebaseUser()
                    val currentEmail = currentCloud?.email?.trim()?.lowercase(java.util.Locale.US).orEmpty()
                    val isCloudAdmin = currentCloud != null && cloudSyncEngine.isCurrentUserCloudAdmin()
                    val hasMismatchedEmployeeEmail =
                        registeredEmail.isNotBlank() &&
                            currentCloud != null &&
                            !isCloudAdmin &&
                            currentEmail != registeredEmail

                    if (hasMismatchedEmployeeEmail) {
                        if (networkMonitor.checkCurrentlyOnline()) {
                            GoogleAuthHelper.signOutCloud(appContext)
                            val authRes = GoogleAuthHelper.signInWithGoogle(activityContext)
                            if (authRes.isFailure) {
                                onResult(
                                    Result.failure(
                                        IllegalStateException(
                                            authRes.exceptionOrNull()?.localizedMessage
                                                ?: "Select registered Gmail '$registeredEmail' to sync this profile."
                                        )
                                    )
                                )
                                return@launch
                            }
                            val pickedEmail = authRes.getOrNull()?.email?.trim()?.lowercase(java.util.Locale.US).orEmpty()
                            if (pickedEmail != registeredEmail && !cloudSyncEngine.isCurrentUserCloudAdmin()) {
                                GoogleAuthHelper.signOutCloud(appContext)
                                onResult(
                                    Result.failure(
                                        IllegalArgumentException(
                                            "Login ID '$cleanId' is registered to '$registeredEmail', not '$pickedEmail'. Select your registered Gmail ID."
                                        )
                                    )
                                )
                                return@launch
                            }
                            syncWithCurrentCloudSession()
                            users = database.userFormDao().getAllSnapshot().map { it.toDomain() }
                            matched = findUserByLogin(users) ?: matched
                        } else {
                            // Clear mismatched Firebase session so background sync never pushes under another employee's email
                            GoogleAuthHelper.signOutCloud(appContext)
                        }
                    }

                    val finalMatched = matched
                    val switchRes = repository.switchToUser(finalMatched)
                    switchRes.onSuccess {
                        runCatching { formsRepository.syncVaultBackup(appContext) }
                        refreshBackupStats()
                        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
                            val activeCloud = currentFirebaseUser()
                                ?: GoogleAuthHelper.trySilentRestore(appContext)
                            if (activeCloud != null && networkMonitor.checkCurrentlyOnline()) {
                                triggerBackgroundSync()
                            }
                        }
                        onResult(Result.success("Logged in as ${finalMatched.fullName}"))
                    }.onFailure { err ->
                        onResult(Result.failure(err))
                    }
                    return@launch
                }
                // Password didn't match local cache: if online & cloud session exists, refresh silently once
                if (networkMonitor.checkCurrentlyOnline()) {
                    val silentCloud = currentFirebaseUser()
                        ?: GoogleAuthHelper.trySilentRestore(appContext)
                    if (silentCloud != null) {
                        if (syncWithCurrentCloudSession()) {
                            onResult(Result.success("Logged in as Admin"))
                            return@launch
                        }
                        users = database.userFormDao().getAllSnapshot().map { it.toDomain() }
                        matched = findUserByLogin(users)
                    }
                }
            }

            // 3. On a fresh device anywhere in India, sync from Cloud using Google Sign-In matching Admin's registered Email ID
            if (matched == null) {
                val online = networkMonitor.checkCurrentlyOnline()
                if (!online) {
                    onResult(
                        Result.failure(
                            IllegalStateException("User not found on this device. Connect to Internet to sync from Cloud.")
                        )
                    )
                    return@launch
                }

                val existingOrSilentUser = currentFirebaseUser()
                    ?: GoogleAuthHelper.trySilentRestore(appContext)
                if (existingOrSilentUser != null) {
                    if (syncWithCurrentCloudSession()) {
                        onResult(Result.success("Logged in as Admin"))
                        return@launch
                    }
                    users = database.userFormDao().getAllSnapshot().map { it.toDomain() }
                    matched = findUserByLogin(users)
                }

                var triedAccountPicker = false
                var pickedEmail = ""
                if (matched == null) {
                    triedAccountPicker = true
                    // Clear any stale/different Gmail credential so employee can pick their registered Gmail cleanly
                    GoogleAuthHelper.signOutCloud(appContext)
                    val authRes = GoogleAuthHelper.signInWithGoogle(activityContext)
                    if (authRes.isFailure) {
                        val errMsg = authRes.exceptionOrNull()?.localizedMessage
                            ?: "Unable to verify Gmail for Login ID '$cleanId'."
                        onResult(Result.failure(IllegalStateException(errMsg)))
                        return@launch
                    }
                    pickedEmail = authRes.getOrNull()?.email?.trim()?.lowercase(java.util.Locale.US).orEmpty()
                    if (syncWithCurrentCloudSession()) {
                        onResult(Result.success("Logged in as Admin"))
                        return@launch
                    }
                    users = database.userFormDao().getAllSnapshot().map { it.toDomain() }
                    matched = findUserByLogin(users)
                }

                if (matched == null && triedAccountPicker) {
                    GoogleAuthHelper.signOutCloud(appContext)
                    onResult(
                        Result.failure(
                            IllegalArgumentException(
                                if (pickedEmail.isNotBlank()) {
                                    "No profile found for Login ID '$cleanId' with Gmail '$pickedEmail'. Verify your Login ID and registered Email ID with Admin."
                                } else {
                                    "No profile found for Login ID '$cleanId'. Ask Admin to create/sync your profile."
                                }
                            )
                        )
                    )
                    return@launch
                }
            }

            val targetUser = matched ?: run {
                onResult(Result.failure(IllegalArgumentException("Invalid Login ID or Password")))
                return@launch
            }
            if (!targetUser.accountStatus.equals("ACTIVE", ignoreCase = true)) {
                onResult(Result.failure(IllegalStateException("Account is deactivated. Contact Admin.")))
                return@launch
            }

            val registeredEmail = targetUser.emailId.trim().lowercase(java.util.Locale.US)
            val currentCloud = currentFirebaseUser()
            val currentEmail = currentCloud?.email?.trim()?.lowercase(java.util.Locale.US).orEmpty()
            val isCloudAdmin = currentCloud != null && cloudSyncEngine.isCurrentUserCloudAdmin()
            if (registeredEmail.isNotBlank() && currentCloud != null && !isCloudAdmin && currentEmail != registeredEmail) {
                GoogleAuthHelper.signOutCloud(appContext)
                onResult(
                    Result.failure(
                        IllegalArgumentException(
                            "Login ID '$cleanId' belongs to Gmail '$registeredEmail', not '$currentEmail'."
                        )
                    )
                )
                return@launch
            }

            val storedCred = targetUser.passwordHash.ifBlank { targetUser.password }
            if (storedCred.isBlank() || !PasswordSecurity.verifyPassword(cleanPass, storedCred)) {
                onResult(Result.failure(IllegalArgumentException("Invalid Login ID or Password")))
                return@launch
            }

            val switchRes = repository.switchToUser(targetUser)
            switchRes.onSuccess {
                runCatching { formsRepository.syncVaultBackup(appContext) }
                refreshBackupStats()
                if (currentFirebaseUser() != null && networkMonitor.checkCurrentlyOnline()) {
                    triggerBackgroundSync()
                }
                onResult(Result.success("Logged in as ${targetUser.fullName}"))
            }.onFailure { err ->
                onResult(Result.failure(err))
            }
        }
    }

    /**
     * Triggers Android's saved-email Google account picker directly (zero manual email typing).
     * Selecting any Gmail ID immediately restores existing Admin/User data or auto-creates & signs in the user.
     */
    fun signInWithPhoneEmail(
        activityContext: Context,
        onResult: (Result<GoogleSignInOutcome>) -> Unit
    ) {
        viewModelScope.launch {
            // Clear any cached credential state so all Gmail IDs on the phone are listed directly
            GoogleAuthHelper.signOutCloud(appContext)
            val authRes = GoogleAuthHelper.signInWithGoogle(activityContext)
            if (authRes.isFailure) {
                onResult(
                    Result.failure(
                        authRes.exceptionOrNull() ?: IllegalStateException("Google Sign-In failed")
                    )
                )
                return@launch
            }
            val user = authRes.getOrNull()!!
            val email = user.email.orEmpty().trim()
            val displayName = user.displayName.orEmpty().trim()
            val isCloudAdmin = cloudSyncEngine.isCurrentUserCloudAdmin()
            val online = networkMonitor.checkCurrentlyOnline()

            if (online) {
                runCatching {
                    cloudBackupService.syncBrandingAndOwnerVault(
                        isCloudAdmin = isCloudAdmin,
                        actorName = displayName.ifBlank { email }.ifBlank { "User" },
                        signInAdminFromCloudIfMissing = isCloudAdmin
                    )
                }
                runCatching {
                    cloudSyncEngine.syncAll(
                        isAdmin = isCloudAdmin,
                        actorName = displayName.ifBlank { email }.ifBlank { "User" },
                        isOnline = true
                    )
                }
                runCatching { formsRepository.syncVaultBackup(appContext) }
                refreshBackupStats()
                if (isCloudAdmin) {
                    refreshCloudSnapshots()
                }
            }

            if (isCloudAdmin) {
                val meta = profileStore.getOwnerVaultMetadata()
                val resolvedName = meta.ownerFullName.takeIf { it.isNotBlank() }
                    ?: displayName.ifBlank { "Pravin Kumar Waghmare" }
                val resolvedRole = meta.ownerRole.ifBlank { DesignationCatalog.OWNER }
                val switchRes = repository.switchToAdmin(resolvedName, resolvedRole)
                switchRes.onSuccess {
                    onResult(Result.success(GoogleSignInOutcome.LoggedIn("Signed in as $resolvedName")))
                }.onFailure { err ->
                    onResult(Result.failure(err))
                }
                return@launch
            }

            val existingUsers = database.userFormDao().getAllSnapshot().map { it.toDomain() }
            val matchedByEmail = existingUsers.firstOrNull {
                email.isNotBlank() && it.emailId.equals(email, ignoreCase = true)
            }
            if (matchedByEmail != null) {
                if (!matchedByEmail.accountStatus.equals("ACTIVE", ignoreCase = true)) {
                    onResult(Result.failure(IllegalStateException("Account is deactivated. Contact Admin.")))
                    return@launch
                }
                val switchRes = repository.switchToUser(matchedByEmail)
                switchRes.onSuccess {
                    onResult(Result.success(GoogleSignInOutcome.LoggedIn("Signed in as ${matchedByEmail.fullName}")))
                }.onFailure { err ->
                    onResult(Result.failure(err))
                }
                return@launch
            }

            // Do NOT silently create standalone company profiles on employee phones.
            // Every employee must belong to the company profile configured by Admin.
            GoogleAuthHelper.signOutCloud(appContext)
            onResult(
                Result.failure(
                    IllegalStateException(
                        if (!online) {
                            "Internet connection required to verify your company profile for '$email'."
                        } else {
                            "No company profile found for '$email'. Ask Admin to add this Gmail ID in User Form and tap Sync Now once."
                        }
                    )
                )
            )
        }
    }

    fun completeGoogleAccountCreation(
        fullName: String,
        email: String,
        loginId: String,
        password: String,
        isCloudAdmin: Boolean,
        existingUserFormId: String,
        onResult: (Result<String>) -> Unit
    ) {
        val cleanName = fullName.trim()
        val cleanLoginId = loginId.trim()
        val cleanPass = password.trim()
        if (cleanName.isEmpty()) {
            onResult(Result.failure(IllegalArgumentException("Full Name is required")))
            return
        }
        if (cleanLoginId.isEmpty()) {
            onResult(Result.failure(IllegalArgumentException("Login ID is required")))
            return
        }
        if (cleanPass.length < 4) {
            onResult(Result.failure(IllegalArgumentException("Password must be at least 4 characters")))
            return
        }

        viewModelScope.launch {
            val verifiedCloudAdmin = isCloudAdmin && cloudSyncEngine.isCurrentUserCloudAdmin()
            if (verifiedCloudAdmin) {
                val res = repository.setupOwnerCredentials(cleanName, cleanLoginId, cleanPass)
                res.onSuccess {
                    if (currentFirebaseUser() != null && networkMonitor.checkCurrentlyOnline()) {
                        runCatching {
                            cloudBackupService.syncBrandingAndOwnerVault(
                                isCloudAdmin = true,
                                actorName = cleanName,
                                signInAdminFromCloudIfMissing = false
                            )
                        }
                    }
                    onResult(Result.success("Account created & logged in"))
                }.onFailure { err ->
                    onResult(Result.failure(err))
                }
                return@launch
            }

            val ownerMeta = profileStore.getOwnerVaultMetadata()
            if (ownerMeta.ownerLoginId.equals(cleanLoginId, ignoreCase = true)) {
                onResult(Result.failure(IllegalArgumentException("Login ID '$cleanLoginId' is reserved. Choose another.")))
                return@launch
            }

            val uid = currentFirebaseUser()?.uid.orEmpty()
            val existing = if (existingUserFormId.isNotBlank()) {
                database.userFormDao().getById(existingUserFormId)?.toDomain()
            } else {
                null
            }
            val defaultModules = AccessPermissionResolver.serializeModuleIds(
                AccessPermissionResolver.defaultUserModuleIds()
            )
            val recordToSave = (existing ?: UserFormRecord()).copy(
                id = existing?.id.orEmpty(),
                fullName = cleanName,
                emailId = email.trim(),
                designation = existing?.designation?.takeIf { it.isNotBlank() } ?: "Field Officer",
                loginId = cleanLoginId,
                password = cleanPass,
                accountStatus = "ACTIVE",
                isOwnerAdmin = false,
                allowedModuleIds = existing?.allowedModuleIds?.takeIf { it.isNotBlank() } ?: defaultModules,
                ownerUid = existing?.ownerUid?.takeIf { it.isNotBlank() } ?: uid,
                updatedByName = cleanName
            )

            val saveRes = formsRepository.saveUserForm(
                record = recordToSave,
                actorName = cleanName,
                ownerUid = uid
            )
            saveRes.onSuccess { savedId ->
                val savedUser = database.userFormDao().getById(savedId)?.toDomain()
                if (savedUser != null) {
                    repository.switchToUser(savedUser)
                }
                runCatching { formsRepository.ensureSheetsForAllUsers() }
                runCatching { formsRepository.syncVaultBackup(appContext) }
                refreshBackupStats()
                if (currentFirebaseUser() != null && networkMonitor.checkCurrentlyOnline()) {
                    triggerBackgroundSync()
                }
                onResult(Result.success("Account created & logged in as $cleanName"))
            }.onFailure { err ->
                onResult(Result.failure(err))
            }
        }
    }

    // --- Admin Cloud Snapshot, Encrypted Backup & Restore Integrity Self-Test ---

    fun refreshCloudSnapshots() {
        if (!profileState.value.isAdmin || currentFirebaseUser() == null) return
        viewModelScope.launch {
            if (!cloudSyncEngine.isCurrentUserCloudAdmin()) return@launch
            cloudBackupService.listCloudBackupSnapshots().onSuccess { list ->
                _cloudSnapshotsState.value = list
            }
        }
    }

    fun createCloudSnapshotNow(onResult: (Result<CloudBackupSnapshotSummary>) -> Unit) {
        val profile = profileState.value
        if (!profile.isAdmin) {
            onResult(Result.failure(SecurityException("Only Admin can create Cloud Snapshots")))
            return
        }
        if (!networkMonitor.checkCurrentlyOnline()) {
            onResult(Result.failure(IllegalStateException("Internet connection required for Cloud Snapshot")))
            return
        }
        viewModelScope.launch {
            if (!cloudSyncEngine.isCurrentUserCloudAdmin()) {
                onResult(Result.failure(SecurityException("Sign in with Admin Google account first")))
                return@launch
            }
            val res = cloudBackupService.createCloudBackupSnapshot(
                createdByName = profile.fullName.ifBlank { "Owner" },
                onlyIfDueOrChanged = false
            )
            res.onSuccess {
                refreshCloudSnapshots()
                refreshBackupStats()
            }
            onResult(res)
        }
    }

    fun restoreCloudSnapshot(snapshotId: String, onResult: (Result<Int>) -> Unit) {
        val profile = profileState.value
        if (!profile.isAdmin) {
            onResult(Result.failure(SecurityException("Only Admin can restore Cloud Snapshots")))
            return
        }
        viewModelScope.launch {
            if (!cloudSyncEngine.isCurrentUserCloudAdmin()) {
                onResult(Result.failure(SecurityException("Sign in with Admin Google account first")))
                return@launch
            }
            val res = cloudBackupService.restoreCloudBackupSnapshot(snapshotId)
            res.onSuccess {
                runCatching { formsRepository.syncVaultBackup(appContext) }
                refreshBackupStats()
                triggerBackgroundSync()
            }
            onResult(res)
        }
    }

    fun exportEncryptedBackup(
        destinationUri: Uri,
        passphrase: String,
        onResult: (Result<BackupCompressionStats>) -> Unit
    ) {
        if (!profileState.value.isAdmin) {
            onResult(Result.failure(SecurityException("Only Admin can export encrypted backups")))
            return
        }
        viewModelScope.launch {
            val res = DataProtectionBackupManager.exportEncryptedBackup(
                context = appContext,
                destinationUri = destinationUri,
                passphrase = passphrase,
                userFormDao = database.userFormDao(),
                dealerFormDao = database.dealerFormDao(),
                targetSheetDao = database.targetSheetDao(),
                travelingSheetDao = database.travelingSheetDao(),
                priceListDao = database.priceListDao(),
                outstandingDao = database.outstandingDao()
            )
            refreshBackupStats()
            onResult(res)
        }
    }

    fun importEncryptedBackup(
        sourceUri: Uri,
        passphrase: String,
        onResult: (Result<Int>) -> Unit
    ) {
        if (!profileState.value.isAdmin) {
            onResult(Result.failure(SecurityException("Only Admin can restore encrypted backups")))
            return
        }
        viewModelScope.launch {
            val res = DataProtectionBackupManager.importEncryptedBackup(
                context = appContext,
                sourceUri = sourceUri,
                passphrase = passphrase,
                userFormDao = database.userFormDao(),
                dealerFormDao = database.dealerFormDao(),
                targetSheetDao = database.targetSheetDao(),
                travelingSheetDao = database.travelingSheetDao(),
                priceListDao = database.priceListDao(),
                outstandingDao = database.outstandingDao()
            )
            res.onSuccess {
                runCatching { formsRepository.syncVaultBackup(appContext) }
                refreshBackupStats()
                triggerBackgroundSync()
            }
            onResult(res)
        }
    }

    fun runRestoreIntegrityTest(onResult: (RestoreVerificationReport) -> Unit = {}) {
        viewModelScope.launch {
            val report = DataProtectionBackupManager.runRestoreIntegrityTest(
                context = appContext,
                userFormDao = database.userFormDao(),
                dealerFormDao = database.dealerFormDao(),
                targetSheetDao = database.targetSheetDao(),
                travelingSheetDao = database.travelingSheetDao(),
                priceListDao = database.priceListDao(),
                outstandingDao = database.outstandingDao()
            )
            _restoreTestReportState.value = report
            refreshBackupStats()
            onResult(report)
        }
    }

    fun logout(onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            onResult(repository.logout())
        }
    }

    fun updateCompanyLogoPath(path: String, onResult: (Result<Unit>) -> Unit = {}) {
        val profile = profileState.value
        if (!profile.isAdmin) {
            onResult(Result.failure(SecurityException("Only Owner has authority to update logo")))
            return
        }
        viewModelScope.launch {
            val res = repository.updateCompanyLogoPath(path, System.currentTimeMillis())
            if (res.isSuccess && currentFirebaseUser() != null && networkMonitor.checkCurrentlyOnline()) {
                val isCloudAdmin = cloudSyncEngine.isCurrentUserCloudAdmin()
                if (isCloudAdmin) {
                    runCatching {
                        cloudBackupService.syncBrandingAndOwnerVault(
                            isCloudAdmin = true,
                            actorName = profile.fullName.ifBlank { "Owner" },
                            signInAdminFromCloudIfMissing = false
                        )
                    }
                }
            }
            onResult(res)
        }
    }

    override fun onCleared() {
        realtimeHandle?.stop()
        realtimeHandle = null
        networkMonitor.release()
        super.onCleared()
    }

    private companion object {
        const val TAG = "AppUserVM"
    }
}
