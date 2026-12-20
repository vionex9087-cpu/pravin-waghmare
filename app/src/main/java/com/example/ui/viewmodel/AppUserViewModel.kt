package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AccessPermissionResolver
import com.example.data.AdminRegisterRequest
import com.example.data.AppNotificationRecord
import com.example.data.ApprovalHistoryRecord
import com.example.data.BackupCompressionStats
import com.example.data.BlackwormDatabase
import com.example.data.CloudAuthBackendClient
import com.example.data.CloudBackendUnavailableException
import com.example.data.CloudBackupSnapshotSummary
import com.example.data.CloudConfigAndBackupService
import com.example.data.CloudSyncEngine
import com.example.data.CollectionReceiptRecord
import com.example.data.CompanyProfileInfo
import com.example.data.DailyPunchLogRecord
import com.example.data.DailyWorkPolicy
import com.example.data.DataProtectionBackupManager
import com.example.data.DealerFormRecord
import com.example.data.DesignationCatalog
import com.example.data.ExpenseApprovalStatus
import com.example.data.ExpenseCategory
import com.example.data.ExpenseEntryRecord
import com.example.data.FirebaseFunctionsAuthClient
import com.example.data.FormsRepository
import com.example.data.IndependentLocationPinRecord
import com.example.data.LoginRateLimiter
import com.example.data.OperationsAccessHelper
import com.example.data.OrderLineItem
import com.example.data.OrderRecord
import com.example.data.OrderStatus
import com.example.data.OutstandingItemRecord
import com.example.data.PriceListItemRecord
import com.example.data.RestoreVerificationReport
import com.example.data.RoleAccessGuard
import com.example.data.SyncConflictRecord
import com.example.data.SyncOverviewState
import com.example.data.SyncStatusCatalog
import com.example.data.SyncSummaryItem
import com.example.data.TargetSheet
import com.example.data.TargetSheetRepository
import com.example.data.TravelingSheetRecord
import com.example.data.UserFormRecord
import com.example.data.UserLiveLocationRecord
import com.example.data.UserProfile
import com.example.data.UserProfileStore
import com.example.data.UserProvisionRequest
import com.example.data.UserProvisionResult
import com.example.data.toDomain
import com.example.data.toEntity
import com.example.util.DocumentImportParser
import com.example.util.GoogleAuthHelper
import com.example.util.ImportedOutstandingRow
import com.example.util.ImportedPriceRow
import com.example.util.LocationCaptureHelper
import com.example.util.NetworkMonitor
import com.example.util.NotificationHelper
import com.example.util.PasswordSecurity
import com.example.util.PhotoStorageHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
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
import kotlinx.coroutines.withContext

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

private data class SyncSessionKey(
    val isAuth: Boolean = false,
    val isAdmin: Boolean = false,
    val companyId: String = "",
    val loggedInUserId: String = ""
)

class AppUserViewModel(
    private val appContext: Context,
    private val repository: TargetSheetRepository,
    private val formsRepository: FormsRepository,
    private val database: BlackwormDatabase,
    private val profileStore: UserProfileStore,
    private val networkMonitor: NetworkMonitor,
    private val cloudAuthClient: CloudAuthBackendClient = FirebaseFunctionsAuthClient(appContext)
) : ViewModel() {

    private val safeCoroutineHandler = CoroutineExceptionHandler { _, throwable ->
        Log.w(TAG, "Non-fatal background coroutine error", throwable)
    }

    private val cloudSyncEngine = CloudSyncEngine(appContext, database)
    private val cloudBackupService = CloudConfigAndBackupService(appContext, database, profileStore)
    private val syncMetaFlow = MutableStateFlow(SyncMetaState())
    private val pendingRetryUserIds = java.util.concurrent.ConcurrentHashMap<String, String>()
    private var syncJob: Job? = null
    private var realtimeHandle: CloudSyncEngine.RealtimeSyncHandle? = null
    @Volatile
    private var pendingResyncRequested: Boolean = false
    @Volatile
    private var lastVerifiedCloudCompanyId: String = ""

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
            val wasDeletedEmployee = !storedProfile.isAdmin &&
                storedProfile.loggedInUserId.isNotBlank() &&
                users != null
            val ownerRecord = if (storedProfile.isAdmin &&
                storedProfile.loggedInUserId.isBlank() &&
                users != null
            ) {
                users
                    .filter {
                        !it.isDeleted &&
                            it.fullName.isNotBlank() &&
                            (
                                it.isOwnerAdmin ||
                                    DesignationCatalog.isOwnerDesignation(it.designation) ||
                                    (storedProfile.ownerLoginId.isNotBlank() &&
                                        it.loginId.equals(storedProfile.ownerLoginId, ignoreCase = true))
                                )
                    }
                    .maxByOrNull { it.updatedAtMillis }
            } else {
                null
            }
            storedProfile.copy(
                fullName = storedProfile.fullName.ifBlank { ownerRecord?.fullName.orEmpty() },
                role = storedProfile.role.ifBlank { ownerRecord?.designation.orEmpty() }.ifBlank { DesignationCatalog.OWNER },
                isAuthenticated = if (wasDeletedEmployee) false else (storedProfile.isAuthenticated || devBypassActive)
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

    val collectionReceiptsState: StateFlow<List<CollectionReceiptRecord>> = formsRepository.observeCollectionReceipts()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val dailyPunchLogsState: StateFlow<List<DailyPunchLogRecord>> = formsRepository.observeDailyPunchLogs()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val approvalHistoryState: StateFlow<List<ApprovalHistoryRecord>> = formsRepository.observeApprovalHistory()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val independentLocationPinsState: StateFlow<List<IndependentLocationPinRecord>> = formsRepository.observeIndependentLocationPins()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val userLiveLocationsState: StateFlow<List<UserLiveLocationRecord>> = formsRepository.observeUserLiveLocations()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val expenseEntriesState: StateFlow<List<ExpenseEntryRecord>> = formsRepository.observeExpenseEntries()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val ordersState: StateFlow<List<OrderRecord>> = formsRepository.observeOrders()
        .catch { error ->
            if (error is CancellationException) throw error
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

    private val syncStatusCombinedFlow = combine(
        syncMetaFlow,
        cloudSyncEngine.realtimeTelemetry
    ) { meta, rt -> meta to rt }

    val syncOverviewState: StateFlow<SyncOverviewState> = combine(
        networkMonitor.isOnline,
        firebaseUserFlow,
        syncStatusCombinedFlow,
        syncItemsSummaryState,
        syncConflictsState
    ) { isOnline, cloudUser, (meta, rt), items, conflicts ->
        val realtimeActive = rt.isActive && isOnline && cloudUser != null
        val rtLabel = when {
            !isOnline -> "Offline (Local Cache Active)"
            cloudUser == null -> "Not Connected"
            rt.hasPendingWrites -> "Syncing Pending Changes..."
            realtimeActive -> "Real-Time Live (${rt.activeListenerCount} streams)"
            else -> "Connected"
        }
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
            lastSyncedAtMillis = maxOf(meta.lastSyncedAtMillis, rt.lastServerAckMillis),
            lastError = meta.lastError,
            isRealtimeActive = realtimeActive,
            hasPendingCloudWrites = rt.hasPendingWrites,
            isFromCache = rt.isFromCache,
            lastServerAckMillis = rt.lastServerAckMillis,
            realtimeStatusLabel = rtLabel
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

    val profileUpdateRequestsState: StateFlow<List<com.example.data.ProfileUpdateRequest>> =
        com.example.data.ProfileUpdateRequestStore.requestsFlow

    val visibleNotificationsState: StateFlow<List<AppNotificationRecord>> = combine(
        formsRepository.observeNotifications()
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing notifications", error)
                emit(emptyList())
            },
        profileState,
        ordersState,
        dailyPunchLogsState,
        expenseEntriesState,
        profileUpdateRequestsState
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val allNotifications = values[0] as List<AppNotificationRecord>
        val profile = values[1] as UserProfile
        @Suppress("UNCHECKED_CAST")
        val orders = values[2] as List<OrderRecord>
        @Suppress("UNCHECKED_CAST")
        val punchLogs = values[3] as List<DailyPunchLogRecord>
        @Suppress("UNCHECKED_CAST")
        val expenses = values[4] as List<ExpenseEntryRecord>
        @Suppress("UNCHECKED_CAST")
        val profileRequests = values[5] as List<com.example.data.ProfileUpdateRequest>

        val sessionKey = com.example.data.NotificationLocalStateStore.sessionKeyFor(profile)
        val canReviewTasks = profile.isAdmin || com.example.data.OperationsAccessHelper.canReviewApprovals(profile)

        val pendingTaskNotices = buildList {
            if (canReviewTasks) {
                orders.filter { it.status == com.example.data.OrderStatus.SUBMITTED }.forEach { ord ->
                    add(
                        AppNotificationRecord(
                            id = "task_order_${ord.id}",
                            title = "Order Pending • ${ord.orderNo}",
                            message = "${ord.dealerName} • ₹${ord.totalAmount.toInt()} (${ord.officerName})",
                            moduleName = "Order",
                            actorName = ord.officerName,
                            recipientScope = "ADMIN",
                            targetUserId = ord.userId,
                            targetOfficerName = ord.officerName,
                            isRead = false,
                            createdAtMillis = ord.createdAtMillis
                        )
                    )
                }
                punchLogs.filter {
                    it.status == com.example.data.PunchApprovalStatus.PENDING ||
                        it.status == DailyWorkPolicy.STATUS_MISSED ||
                        it.missedUnlockRequested
                }.forEach { log ->
                    val label = if (log.missedUnlockRequested) "Unlock Pending" else if (log.status == DailyWorkPolicy.STATUS_MISSED) "Missed Punch" else "KM Approval Pending"
                    add(
                        AppNotificationRecord(
                            id = "task_punch_${log.id}",
                            title = "$label • ${log.officerName}",
                            message = "${log.dateLabel} • ${log.totalKm} KM",
                            moduleName = "Daily KM",
                            actorName = log.officerName,
                            recipientScope = "ADMIN",
                            targetUserId = log.userId,
                            targetOfficerName = log.officerName,
                            isRead = false,
                            createdAtMillis = log.updatedAtMillis
                        )
                    )
                }
                expenses.filter { it.status == ExpenseApprovalStatus.PENDING }.forEach { exp ->
                    add(
                        AppNotificationRecord(
                            id = "task_expense_${exp.id}",
                            title = "Expense Pending • ${exp.officerName}",
                            message = "${exp.expenseCategory} • ₹${exp.totalAmount.toInt()} (${exp.dateLabel})",
                            moduleName = "Expense",
                            actorName = exp.officerName,
                            recipientScope = "ADMIN",
                            targetUserId = exp.userId,
                            targetOfficerName = exp.officerName,
                            isRead = false,
                            createdAtMillis = exp.updatedAtMillis
                        )
                    )
                }
                profileRequests.filter { it.status == com.example.data.ProfileUpdateStatus.PENDING }.forEach { req ->
                    add(
                        AppNotificationRecord(
                            id = "task_profile_${req.id}",
                            title = "Profile Update • ${req.requesterName}",
                            message = req.summaryLine(),
                            moduleName = "Profile",
                            actorName = req.requesterName,
                            recipientScope = "ADMIN",
                            targetUserId = req.userId,
                            targetOfficerName = req.requesterName,
                            isRead = false,
                            createdAtMillis = req.updatedAtMillis
                        )
                    )
                }
            }
        }

        val infoNotices = allNotifications.filter { n ->
            if (n.isRead) return@filter false
            if (com.example.data.NotificationLocalStateStore.isDismissed(appContext, n.id, sessionKey)) return@filter false
            if (profile.isAdmin) {
                n.recipientScope == "ADMIN" || n.recipientScope == "ALL"
            } else {
                n.recipientScope == "ALL" || (
                    n.recipientScope == "USER" && (
                        (profile.loggedInUserId.isNotBlank() && n.targetUserId == profile.loggedInUserId) ||
                            (profile.fullName.isNotBlank() && n.targetOfficerName.equals(profile.fullName, ignoreCase = true))
                        )
                    )
            }
        }
            .sortedByDescending { it.createdAtMillis }
            .distinctBy { "${it.title.trim().lowercase()}|${it.message.trim().lowercase()}" }

        val dedupedTasks = pendingTaskNotices
            .sortedByDescending { it.createdAtMillis }
            .distinctBy { it.id }

        (dedupedTasks + infoNotices)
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
            runCatching { com.example.data.ProfileUpdateRequestStore.load(appContext) }
            val isRegistered = runCatching { profileStore.getOwnerVaultMetadata().isRegistered }.getOrDefault(false)
            if (isRegistered) {
                val restored = runCatching { formsRepository.restoreVaultIfEmpty(appContext) }.getOrDefault(false)
                val created = runCatching { formsRepository.ensureSheetsForAllUsers() }.getOrDefault(false)
                if (restored || created) {
                    runCatching { formsRepository.syncVaultBackup(appContext) }
                }
            }
            runCatching { refreshBackupStats() }
        }

        // Automatically sync & maintain live Firestore listeners when online + Google session is active
        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            combine(
                networkMonitor.isOnline,
                firebaseUserFlow,
                profileState.map {
                    SyncSessionKey(
                        isAuth = it.isAuthenticated,
                        isAdmin = it.isAdmin,
                        companyId = it.companyId,
                        loggedInUserId = it.loggedInUserId
                    )
                }
            ) { online, user, sessionKey ->
                Triple(online, user?.uid.orEmpty(), sessionKey)
            }
                .distinctUntilChanged()
                .catch { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "Auto-sync/realtime observer error", error)
                }
                .collect { (online, uid, sessionKey) ->
                    realtimeHandle?.stop()
                    realtimeHandle = null
                    if (online && uid.isNotBlank()) {
                        triggerBackgroundSync()
                        if (sessionKey.isAuth) {
                            val adminVaultHash = if (sessionKey.isAdmin) {
                                runCatching { profileStore.getOwnerVaultMetadata().ownerPasswordHash }
                                    .getOrDefault("")
                            } else {
                                ""
                            }
                            realtimeHandle = runCatching {
                                cloudSyncEngine.startRealtimeListeners(
                                    scope = viewModelScope,
                                    isAdmin = sessionKey.isAdmin,
                                    adminVaultHash = adminVaultHash,
                                    companyId = sessionKey.companyId,
                                    linkedAppUserId = sessionKey.loggedInUserId,
                                    onCompanyIdSynced = ::handleSyncedCompanyId,
                                    onCompanyAccountUpdated = { snap ->
                                        runCatching { cloudBackupService.applyRemoteCompanyAccountSnapshot(snap) }
                                    },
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

    private fun handleSyncedCompanyId(remoteCompanyId: String) {
        val clean = remoteCompanyId.trim()
        if (clean.isNotBlank()) {
            viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
                repository.updateCompanyId(clean)
            }
        }
    }

    private suspend fun pruneUnusedLocalPhotos() {
        runCatching {
            val referenced = linkedSetOf<String>()
            database.userFormDao().getAllSnapshotIncludingDeleted().forEach {
                if (it.photoPath.isNotBlank()) referenced.add(it.photoPath)
            }
            database.dealerFormDao().getAllSnapshotIncludingDeleted().forEach {
                if (it.photoPath.isNotBlank()) referenced.add(it.photoPath)
            }
            database.travelingSheetDao().getAllSnapshotIncludingDeleted().forEach {
                if (it.photoPath.isNotBlank()) referenced.add(it.photoPath)
            }
            database.collectionReceiptDao().getAllSnapshotIncludingDeleted().forEach {
                if (it.receiptPhotoPath.isNotBlank()) referenced.add(it.receiptPhotoPath)
            }
            database.dailyPunchLogDao().getAllSnapshotIncludingDeleted().forEach {
                if (it.openingPhotoPath.isNotBlank()) referenced.add(it.openingPhotoPath)
                if (it.closingPhotoPath.isNotBlank()) referenced.add(it.closingPhotoPath)
                if (it.billPhotoPath.isNotBlank()) referenced.add(it.billPhotoPath)
            }
            val logo = runCatching { profileStore.getOwnerVaultMetadata().companyLogoPath }.getOrDefault("")
            if (logo.isNotBlank()) referenced.add(logo)
            if (referenced.isNotEmpty()) {
                PhotoStorageHelper.pruneOrphanedPhotos(appContext, referenced)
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
            val companyRestore = runCatching {
                cloudBackupService.syncAndRestoreCompanyForSignedInUser(
                    isLocalAdminSession = profile.isAdmin && profile.isRegistered,
                    actorName = actorName,
                    signInAdminFromCloudIfMissing = false
                ).getOrNull()
            }.getOrNull()
            val ownerMeta = runCatching { profileStore.getOwnerVaultMetadata() }.getOrNull()
            val effectiveCompanyId = companyRestore?.companyId?.takeIf { it.isNotBlank() }
                ?: ownerMeta?.companyId.orEmpty()
            val isCloudAdmin = profile.isAdmin && (
                companyRestore?.isCompanyOwner == true ||
                    cloudSyncEngine.isCurrentUserCloudAdmin(effectiveCompanyId)
                )
            val adminVaultHash = if (isCloudAdmin) ownerMeta?.ownerPasswordHash.orEmpty() else ""
            val result = cloudSyncEngine.syncAll(
                isAdmin = isCloudAdmin,
                actorName = actorName,
                isOnline = networkMonitor.isOnline.value,
                adminVaultHash = adminVaultHash,
                companyId = effectiveCompanyId,
                linkedAppUserId = profile.loggedInUserId,
                onCompanyIdSynced = ::handleSyncedCompanyId
            )
            result.onSuccess { res ->
                if (res.pulledCount > 0 || res.pushedCount > 0) {
                    runCatching { formsRepository.syncVaultBackup(appContext) }
                    pruneUnusedLocalPhotos()
                    refreshBackupStats()
                }
                if (isCloudAdmin) {
                    runCatching {
                        cloudBackupService.syncCompanyLoginIndex(
                            companyId = effectiveCompanyId,
                            meta = ownerMeta
                        )
                    }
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
            val companyRestore = if (currentFirebaseUser() != null && online) {
                runCatching {
                    cloudBackupService.syncAndRestoreCompanyForSignedInUser(
                        isLocalAdminSession = profile.isAdmin && profile.isRegistered,
                        actorName = actorName,
                        signInAdminFromCloudIfMissing = false
                    ).getOrNull()
                }.getOrNull()
            } else null
            val ownerMeta = runCatching { profileStore.getOwnerVaultMetadata() }.getOrNull()
            val effectiveCompanyId = companyRestore?.companyId?.takeIf { it.isNotBlank() }
                ?: ownerMeta?.companyId.orEmpty()
            val isCloudAdmin = profile.isAdmin && (
                companyRestore?.isCompanyOwner == true ||
                    cloudSyncEngine.isCurrentUserCloudAdmin(effectiveCompanyId)
                )
            val adminVaultHash = if (isCloudAdmin) ownerMeta?.ownerPasswordHash.orEmpty() else ""
            val result = cloudSyncEngine.syncAll(
                isAdmin = isCloudAdmin,
                actorName = actorName,
                isOnline = online,
                adminVaultHash = adminVaultHash,
                companyId = effectiveCompanyId,
                linkedAppUserId = profile.loggedInUserId,
                onCompanyIdSynced = ::handleSyncedCompanyId
            )
            result.onSuccess { res ->
                runCatching { formsRepository.syncVaultBackup(appContext) }
                pruneUnusedLocalPhotos()
                refreshBackupStats()
                if (isCloudAdmin) {
                    runCatching {
                        cloudBackupService.syncCompanyLoginIndex(
                            companyId = effectiveCompanyId,
                            meta = ownerMeta
                        )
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

    private fun buildUserRetryKey(record: UserFormRecord): String {
        val normName = record.fullName.trim().replace(Regex("\\s+"), " ").lowercase(java.util.Locale.US)
        val digits = record.mobileNo.filter { it.isDigit() }
        val mob10 = if (digits.length >= 10) digits.takeLast(10) else digits
        val normLogin = record.loginId.trim().lowercase(java.util.Locale.US)
        return "$normName|$mob10|$normLogin"
    }

    private suspend fun ensureFirebaseCloudSession(activityContext: Context? = null): Result<FirebaseUser> {
        currentFirebaseUser()?.let { return Result.success(it) }
        GoogleAuthHelper.trySilentRestore(appContext)?.let { return Result.success(it) }
        if (activityContext != null) {
            return GoogleAuthHelper.signInWithGoogle(activityContext)
        }
        return Result.failure(
            IllegalStateException("Connect Google Cloud Sync to access your online Company database.")
        )
    }

    private suspend fun ensureAdminCloudSession(
        meta: UserProfileStore.OwnerVaultMetadata,
        activityContext: Context? = null
    ): Result<String> {
        val rawCompanyId = meta.companyId.trim()
        val hasCloudCompanyId = rawCompanyId.isNotBlank() && rawCompanyId != UserProfileStore.DEFAULT_COMPANY_ID
        if (!hasCloudCompanyId && (!meta.isRegistered || cloudAuthClient !is FirebaseFunctionsAuthClient)) {
            return Result.failure(IllegalStateException("Company is not registered in Cloud yet."))
        }
        if (cloudAuthClient !is FirebaseFunctionsAuthClient) {
            return Result.success(rawCompanyId)
        }

        val uid = currentFirebaseUser()?.uid.orEmpty()
        if (uid.isNotBlank()) {
            val companyId = rawCompanyId.takeIf { it != UserProfileStore.DEFAULT_COMPANY_ID }.orEmpty()
            if (companyId.isNotBlank() && lastVerifiedCloudCompanyId == companyId) {
                return Result.success(companyId)
            }
            val syncedRes = cloudBackupService.ensureCompanySyncedBeforeUserWrite(
                requestedCompanyId = rawCompanyId,
                meta = meta,
                actorName = meta.ownerFullName.ifBlank { "Owner" }
            )
            return syncedRes.onSuccess { resolved ->
                lastVerifiedCloudCompanyId = resolved
            }
        }

        // Try Cloud Functions token restore if deployed
        val ownerLogin = meta.ownerLoginId.trim()
        val unsealed = PasswordSecurity.unsealAdminViewPassword(meta.ownerSealedPassword)
        if (ownerLogin.isNotBlank() && unsealed.isNotBlank()) {
            val loginRes = cloudAuthClient.loginWithLoginId(ownerLogin, unsealed)
            val loginData = loginRes.getOrNull()
            if (loginData != null) {
                val signIn = cloudAuthClient.signInWithCustomToken(loginData.customToken)
                if (signIn.isSuccess) {
                    val resolved = loginData.companyId.ifBlank { rawCompanyId }
                    lastVerifiedCloudCompanyId = resolved
                    return Result.success(resolved)
                }
            }
        }

        // Direct Firestore path: restore or prompt Google Sign-In session via CredentialManager
        val fbUserRes = ensureFirebaseCloudSession(activityContext)
        if (fbUserRes.isFailure) {
            return Result.failure(
                fbUserRes.exceptionOrNull()
                    ?: IllegalStateException("Admin cloud session expired. Connect Google Sync or re-login as Admin with internet.")
            )
        }
        val syncedRes = cloudBackupService.ensureCompanySyncedBeforeUserWrite(
            requestedCompanyId = rawCompanyId,
            meta = meta,
            actorName = meta.ownerFullName.ifBlank { "Owner" }
        )
        return syncedRes.onSuccess { resolved ->
            lastVerifiedCloudCompanyId = resolved
        }
    }

    private suspend fun syncExistingUserToCloudBackend(
        userId: String,
        newRawPassword: String = ""
    ): Result<UserProvisionResult> {
        val meta = profileStore.getOwnerVaultMetadata()
        if (!networkMonitor.checkCurrentlyOnline()) {
            return Result.failure(IllegalStateException("Internet connection required to update user in Cloud."))
        }
        val companyId = ensureAdminCloudSession(meta).getOrElse { return Result.failure(it) }
        val entity = database.userFormDao().getById(userId)
            ?: return Result.failure(IllegalArgumentException("User record not found."))
        val cleanNewPass = newRawPassword.trim()
        val effectiveRecord = if (cleanNewPass.isNotBlank()) {
            entity.toDomain().copy(
                password = PasswordSecurity.sealAdminViewPassword(cleanNewPass),
                passwordHash = PasswordSecurity.hashPassword(cleanNewPass),
                updatedAtMillis = System.currentTimeMillis()
            )
        } else {
            entity.toDomain()
        }
        val payloadJson = cloudSyncEngine.buildSanitizedUserPayloadJson(
            record = effectiveRecord,
            createdAtMillis = entity.createdAtMillis,
            updatedAtMillis = System.currentTimeMillis(),
            isCloudAdmin = true,
            adminVaultHash = meta.ownerPasswordHash,
            adminUid = currentOwnerUid().ifBlank { "admin_$companyId" },
            companyId = companyId
        )
        val req = UserProvisionRequest(
            companyId = companyId,
            userId = effectiveRecord.id,
            fullName = effectiveRecord.fullName,
            mobileNumber = effectiveRecord.mobileNo,
            designation = effectiveRecord.designation.ifBlank { effectiveRecord.systemRole.ifBlank { "Field Officer" } },
            loginId = effectiveRecord.loginId,
            password = cleanNewPass,
            empCode = effectiveRecord.empCode,
            autoCodeLabel = effectiveRecord.autoCodeLabel,
            emailId = effectiveRecord.emailId,
            accountStatus = effectiveRecord.accountStatus.ifBlank { "ACTIVE" },
            allowedModuleIds = effectiveRecord.allowedModuleIds,
            isOwnerAdmin = effectiveRecord.isOwnerAdmin,
            payloadJson = payloadJson,
            actorName = profileState.value.fullName.ifBlank { meta.ownerFullName }.ifBlank { "Owner" }
        )
        val fnRes = cloudAuthClient.createCompanyUser(req)
        if (fnRes.isSuccess) return fnRes
        val err = fnRes.exceptionOrNull()
        if (err is CloudBackendUnavailableException && cloudAuthClient is FirebaseFunctionsAuthClient) {
            return cloudBackupService.upsertDirectCompanyUserInCloud(
                req = req,
                passwordHash = effectiveRecord.passwordHash,
                sealedLocalPassword = effectiveRecord.password,
                companyNameOverride = meta.companyProfile.displayCompanyName
            )
        }
        return fnRes
    }

    fun saveUserForm(record: UserFormRecord, onResult: (Result<String>) -> Unit) {
        val actor = profileState.value
        if (!actor.isAdmin) {
            onResult(Result.failure(SecurityException("Only Admin can create or update user accounts")))
            return
        }
        val ownerUid = currentOwnerUid()
        viewModelScope.launch(safeCoroutineHandler) {
            val retryKey = buildUserRetryKey(record)
            val recordWithStableId = if (record.id.isBlank()) {
                val reusedId = pendingRetryUserIds[retryKey] ?: java.util.UUID.randomUUID().toString().also {
                    pendingRetryUserIds[retryKey] = it
                }
                record.copy(id = reusedId)
            } else {
                record
            }

            // 1. Validate all constraints and resolve codes/permissions/hashes without writing locally yet
            val preparedRes = formsRepository.prepareUserFormForCloudProvision(
                record = recordWithStableId,
                actorName = actor.fullName,
                ownerUid = ownerUid
            )
            val prepared = preparedRes.getOrElse { err ->
                onResult(Result.failure(err))
                return@launch
            }

            // 2. Require active internet & Cloud Company registration (never save users only locally)
            if (!networkMonitor.checkCurrentlyOnline()) {
                onResult(
                    Result.failure(
                        IllegalStateException("Internet connection is required to create or update users in Cloud. Connect and tap SAVE to retry.")
                    )
                )
                return@launch
            }

            val meta = runCatching { profileStore.getOwnerVaultMetadata() }.getOrNull()
                ?: UserProfileStore.OwnerVaultMetadata()
            val companyIdRes = ensureAdminCloudSession(meta)
            val companyId = companyIdRes.getOrElse { err ->
                onResult(Result.failure(err))
                return@launch
            }

            // 3. Serialize sanitized payload (without plaintext password) & provision to Cloud
            val sanitizedPayload = cloudSyncEngine.buildSanitizedUserPayloadJson(
                record = prepared.normalizedRecord,
                createdAtMillis = prepared.createdAtMillis,
                updatedAtMillis = prepared.updatedAtMillis,
                isCloudAdmin = true,
                adminVaultHash = meta.ownerPasswordHash,
                adminUid = currentOwnerUid().ifBlank { "admin_$companyId" },
                companyId = companyId
            )
            val provisionReq = UserProvisionRequest(
                companyId = companyId,
                userId = prepared.resolvedId,
                fullName = prepared.normalizedRecord.fullName,
                mobileNumber = prepared.normalizedRecord.mobileNo,
                designation = prepared.normalizedRecord.designation
                    .ifBlank { prepared.normalizedRecord.systemRole }
                    .ifBlank { "Field Officer" },
                loginId = prepared.normalizedRecord.loginId,
                password = record.password.trim(),
                empCode = prepared.normalizedRecord.empCode,
                autoCodeLabel = prepared.normalizedRecord.autoCodeLabel,
                emailId = prepared.normalizedRecord.emailId,
                accountStatus = prepared.normalizedRecord.accountStatus.ifBlank { "ACTIVE" },
                allowedModuleIds = prepared.normalizedRecord.allowedModuleIds,
                isOwnerAdmin = prepared.normalizedRecord.isOwnerAdmin,
                payloadJson = sanitizedPayload,
                actorName = actor.fullName.ifBlank { meta.ownerFullName }.ifBlank { "Owner" }
            )
            val fnProvision = cloudAuthClient.createCompanyUser(provisionReq)
            val cloudProvision = if (fnProvision.isFailure &&
                fnProvision.exceptionOrNull() is CloudBackendUnavailableException &&
                cloudAuthClient is FirebaseFunctionsAuthClient
            ) {
                cloudBackupService.upsertDirectCompanyUserInCloud(
                    req = provisionReq,
                    passwordHash = prepared.normalizedRecord.passwordHash,
                    sealedLocalPassword = prepared.normalizedRecord.password,
                    companyNameOverride = meta.companyProfile.displayCompanyName
                )
            } else {
                fnProvision
            }
            val provisionResult = cloudProvision.getOrElse { err ->
                // Do NOT persist locally when backend fails; retain retryKey -> id for duplicate-safe retry
                onResult(Result.failure(err))
                return@launch
            }

            pendingRetryUserIds.remove(retryKey)

            // 4. Backend confirmed! Now persist synced user profile & default sheets locally
            val result = formsRepository.commitPreparedUserForm(
                prepared = prepared,
                markSyncedAtMillis = provisionResult.serverUpdatedAtMillis.coerceAtLeast(System.currentTimeMillis()),
                ownerUidOverride = currentOwnerUid()
            )
            result.onSuccess { savedId ->
                val savedEntity = runCatching { database.userFormDao().getById(savedId) }.getOrNull()
                val ownerMeta = runCatching { profileStore.getOwnerVaultMetadata() }.getOrNull()
                val matchesOwnerLogin = ownerMeta != null &&
                    savedEntity?.loginId?.trim()?.isNotBlank() == true &&
                    savedEntity.loginId.trim().equals(ownerMeta.ownerLoginId, ignoreCase = true)
                val isOwnerRecord = record.isOwnerAdmin ||
                    DesignationCatalog.isOwnerDesignation(record.designation) ||
                    record.systemRole.equals("Owner (MD)", ignoreCase = true) ||
                    matchesOwnerLogin
                if (actor.isAdmin && isOwnerRecord) {
                    val cleanOwnerName = record.fullName.trim()
                    val cleanOwnerRole = record.designation.trim().ifBlank { DesignationCatalog.OWNER }
                    val cleanEmpCode = prepared.normalizedRecord.empCode
                    if (cleanOwnerName.isNotEmpty()) {
                        runCatching {
                            repository.updateUserProfile(cleanOwnerName, cleanOwnerRole, cleanEmpCode)
                        }
                    }
                    runCatching {
                        val metaNow = ownerMeta ?: profileStore.getOwnerVaultMetadata()
                        val rawPass = record.password.trim().ifBlank {
                            PasswordSecurity.unsealAdminViewPassword(savedEntity?.password.orEmpty())
                        }
                        val ownerLogin = savedEntity?.loginId?.trim().orEmpty()
                        val loginChanged = ownerLogin.isNotBlank() &&
                            !ownerLogin.equals(metaNow.ownerLoginId, ignoreCase = true)
                        val passChanged = rawPass.length >= 4 &&
                            (metaNow.ownerPasswordHash.isBlank() ||
                                !PasswordSecurity.verifyPassword(rawPass, metaNow.ownerPasswordHash))
                        if ((loginChanged || passChanged) && rawPass.length >= 4) {
                            repository.setupOwnerCredentials(
                                fullName = cleanOwnerName.ifBlank { metaNow.ownerFullName },
                                loginId = ownerLogin.ifBlank { metaNow.ownerLoginId },
                                rawPassword = rawPass
                            )
                        }
                    }
                }
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
                val targetName = prepared.normalizedRecord.fullName
                val codeDisplay = prepared.normalizedRecord.empCode.ifBlank { prepared.normalizedRecord.autoCodeLabel }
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
        viewModelScope.launch(safeCoroutineHandler) {
            if (!networkMonitor.checkCurrentlyOnline()) {
                onResult(Result.failure(IllegalStateException("Internet connection required to update user status in Cloud.")))
                return@launch
            }
            val meta = profileStore.getOwnerVaultMetadata()
            val companyId = ensureAdminCloudSession(meta).getOrElse {
                onResult(Result.failure(it))
                return@launch
            }
            val fnRes = cloudAuthClient.setCompanyUserStatus(companyId, userId, active)
            val cloudRes = if (fnRes.isFailure &&
                fnRes.exceptionOrNull() is CloudBackendUnavailableException &&
                cloudAuthClient is FirebaseFunctionsAuthClient
            ) {
                val existingEntity = database.userFormDao().getById(userId)
                val actorName = profileState.value.fullName.ifBlank { meta.ownerFullName }.ifBlank { "Owner" }
                val updatedPayload = if (existingEntity != null) {
                    val updatedRec = existingEntity.toDomain().copy(
                        accountStatus = if (active) "ACTIVE" else "INACTIVE",
                        updatedByName = actorName,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                    cloudSyncEngine.buildSanitizedUserPayloadJson(
                        record = updatedRec,
                        createdAtMillis = existingEntity.createdAtMillis,
                        updatedAtMillis = updatedRec.updatedAtMillis,
                        isCloudAdmin = true,
                        adminVaultHash = meta.ownerPasswordHash,
                        adminUid = currentOwnerUid().ifBlank { "admin_$companyId" },
                        companyId = companyId
                    )
                } else ""
                cloudBackupService.setDirectCompanyUserStatusInCloud(
                    companyId = companyId,
                    userId = userId,
                    active = active,
                    actorName = actorName,
                    updatedPayloadJson = updatedPayload
                )
            } else {
                fnRes
            }
            if (cloudRes.isFailure) {
                onResult(Result.failure(cloudRes.exceptionOrNull() ?: IllegalStateException("Failed to update status")))
                return@launch
            }
            val res = formsRepository.setUserActiveStatus(userId, active)
            res.onSuccess {
                val ack = cloudRes.getOrNull()?.serverUpdatedAtMillis ?: System.currentTimeMillis()
                runCatching {
                    database.userFormDao().updateSyncState(userId, SyncStatusCatalog.SYNCED, "", ack)
                }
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
        val clean = newPassword.trim()
        if (clean.length < 4) {
            onResult(Result.failure(IllegalArgumentException("Password must be at least 4 characters")))
            return
        }
        viewModelScope.launch(safeCoroutineHandler) {
            val cloudRes = syncExistingUserToCloudBackend(userId, newRawPassword = clean)
            if (cloudRes.isFailure) {
                onResult(Result.failure(cloudRes.exceptionOrNull() ?: IllegalStateException("Failed to reset password in Cloud")))
                return@launch
            }
            val res = formsRepository.resetUserPassword(userId, clean)
            res.onSuccess {
                val ack = cloudRes.getOrNull()?.serverUpdatedAtMillis ?: System.currentTimeMillis()
                runCatching {
                    database.userFormDao().updateSyncState(userId, SyncStatusCatalog.SYNCED, "", ack)
                }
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
        val clean = newDesignation.trim()
        if (clean.isEmpty()) {
            onResult(Result.failure(IllegalArgumentException("Designation is required")))
            return
        }
        viewModelScope.launch(safeCoroutineHandler) {
            if (!networkMonitor.checkCurrentlyOnline()) {
                onResult(Result.failure(IllegalStateException("Internet connection required to update designation in Cloud.")))
                return@launch
            }
            val prevEntity = database.userFormDao().getById(userId)
            val res = formsRepository.updateUserDesignation(userId, clean)
            if (res.isFailure) {
                onResult(res)
                return@launch
            }
            val cloudRes = syncExistingUserToCloudBackend(userId)
            if (cloudRes.isFailure) {
                if (prevEntity != null) {
                    runCatching { database.userFormDao().upsert(prevEntity) }
                }
                onResult(Result.failure(cloudRes.exceptionOrNull() ?: IllegalStateException("Failed to update designation in Cloud.")))
                return@launch
            }
            cloudRes.onSuccess { prov ->
                runCatching {
                    database.userFormDao().updateSyncState(
                        userId,
                        SyncStatusCatalog.SYNCED,
                        "",
                        prov.serverUpdatedAtMillis.coerceAtLeast(System.currentTimeMillis())
                    )
                }
            }
            formsRepository.syncVaultBackup(appContext)
            triggerBackgroundSync()
            onResult(Result.success(Unit))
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
        viewModelScope.launch(safeCoroutineHandler) {
            if (!networkMonitor.checkCurrentlyOnline()) {
                onResult(Result.failure(IllegalStateException("Internet connection required to update permissions in Cloud.")))
                return@launch
            }
            val prevEntity = database.userFormDao().getById(userId)
            val res = formsRepository.updateUserPermissions(userId, moduleIds)
            if (res.isFailure) {
                onResult(res)
                return@launch
            }
            val cloudRes = syncExistingUserToCloudBackend(userId)
            if (cloudRes.isFailure) {
                if (prevEntity != null) {
                    runCatching { database.userFormDao().upsert(prevEntity) }
                }
                onResult(Result.failure(cloudRes.exceptionOrNull() ?: IllegalStateException("Failed to update permissions in Cloud.")))
                return@launch
            }
            cloudRes.onSuccess { prov ->
                runCatching {
                    database.userFormDao().updateSyncState(
                        userId,
                        SyncStatusCatalog.SYNCED,
                        "",
                        prov.serverUpdatedAtMillis.coerceAtLeast(System.currentTimeMillis())
                    )
                }
            }
            formsRepository.syncVaultBackup(appContext)
            triggerBackgroundSync()
            onResult(Result.success(Unit))
        }
    }

    fun deleteUserForm(id: String, onResult: (Result<Unit>) -> Unit) {
        val actor = profileState.value
        if (!actor.isAdmin) {
            onResult(Result.failure(SecurityException("Only Owner can delete user forms")))
            return
        }
        viewModelScope.launch(safeCoroutineHandler) {
            if (!networkMonitor.checkCurrentlyOnline()) {
                onResult(Result.failure(IllegalStateException("Internet connection required to delete user from Cloud.")))
                return@launch
            }
            val meta = profileStore.getOwnerVaultMetadata()
            val companyId = ensureAdminCloudSession(meta).getOrElse {
                onResult(Result.failure(it))
                return@launch
            }
            val actorName = actor.fullName.ifBlank { "Owner" }
            val fnRes = cloudAuthClient.deleteCompanyUser(companyId, id, actorName)
            val cloudRes = if (fnRes.isFailure &&
                fnRes.exceptionOrNull() is CloudBackendUnavailableException &&
                cloudAuthClient is FirebaseFunctionsAuthClient
            ) {
                val existingEntity = database.userFormDao().getById(id)
                val deletedPayload = if (existingEntity != null) {
                    val deletedRec = existingEntity.toDomain().copy(
                        isDeleted = true,
                        updatedByName = actorName,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                    cloudSyncEngine.buildSanitizedUserPayloadJson(
                        record = deletedRec,
                        createdAtMillis = existingEntity.createdAtMillis,
                        updatedAtMillis = deletedRec.updatedAtMillis,
                        isCloudAdmin = true,
                        adminVaultHash = meta.ownerPasswordHash,
                        adminUid = currentOwnerUid().ifBlank { "admin_$companyId" },
                        companyId = companyId
                    )
                } else ""
                cloudBackupService.deleteDirectCompanyUserInCloud(
                    companyId = companyId,
                    userId = id,
                    actorName = actorName,
                    deletedPayloadJson = deletedPayload
                )
            } else {
                fnRes
            }
            if (cloudRes.isFailure) {
                onResult(Result.failure(cloudRes.exceptionOrNull() ?: IllegalStateException("Failed to delete user on Cloud")))
                return@launch
            }
            val res = formsRepository.deleteUserForm(id, actorName)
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

    fun saveImportedPriceList(
        rows: List<ImportedPriceRow>,
        onResult: (Result<Int>) -> Unit,
        replaceAllPrevious: Boolean = true
    ) {
        val actor = profileState.value
        val ownerUid = currentOwnerUid()
        val records = rows.filter { it.productName.isNotBlank() }.mapIndexed { index, row ->
            val basicVal = row.basicRate.replace(",", "").toDoubleOrNull() ?: 0.0
            val gstVal = row.gstPercent.replace(",", "").toDoubleOrNull() ?: 0.0
            val rawDealerRate = row.dealerRate.replace(",", "").toDoubleOrNull() ?: 0.0
            val resolvedDealerRate = if (rawDealerRate > 0.0) rawDealerRate else if (basicVal > 0.0) basicVal * (1.0 + gstVal / 100.0) else 0.0
            PriceListItemRecord(
                userId = actor.loggedInUserId,
                ownerUid = ownerUid,
                srNo = row.srNo.trim(),
                productName = row.productName.trim(),
                productGrade = row.productGrade.trim(),
                packSize = row.packSize.trim(),
                basicRate = basicVal,
                mrp = row.mrp.replace(",", "").toDoubleOrNull() ?: 0.0,
                dealerRate = resolvedDealerRate,
                gstPercent = gstVal,
                category = row.category.trim(),
                effectivePeriod = row.effectivePeriod.trim(),
                sortOrder = index + 1,
                notes = row.notes.trim(),
                updatedByName = actor.fullName.ifBlank { "User" }
            )
        }
        viewModelScope.launch {
            val res = formsRepository.savePriceListBatch(
                items = records,
                actorName = actor.fullName.ifBlank { "User" },
                ownerUid = ownerUid,
                replaceAllPrevious = replaceAllPrevious
            )
            onResult(res)
            res.onSuccess {
                viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { formsRepository.syncVaultBackup(appContext) }
                    triggerBackgroundSync()
                }
            }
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

    fun saveImportedOutstandingList(
        rows: List<ImportedOutstandingRow>,
        onResult: (Result<Int>) -> Unit,
        removeMissingDealers: Boolean = false
    ) {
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
                ownerUid = ownerUid,
                removeMissingDealers = removeMissingDealers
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
        if (id.isBlank() || id.startsWith("task_")) return
        val profile = profileState.value
        viewModelScope.launch {
            formsRepository.markNotificationRead(id, profile)
            runCatching {
                cloudSyncEngine.pushTeamNoticeReadStates(
                    noticeIds = listOf(id),
                    isOnline = networkMonitor.checkCurrentlyOnline()
                )
            }
        }
    }

    fun markAllNotificationsRead() {
        val profile = profileState.value
        viewModelScope.launch {
            val readIds = formsRepository.markAllNotificationsRead(profile)
            if (readIds.isNotEmpty()) {
                runCatching {
                    cloudSyncEngine.pushTeamNoticeReadStates(
                        noticeIds = readIds,
                        isOnline = networkMonitor.checkCurrentlyOnline()
                    )
                }
            }
        }
    }

    fun clearNotifications() {
        val profile = profileState.value
        viewModelScope.launch {
            val clearedIds = formsRepository.clearNotifications(profile)
            if (clearedIds.isNotEmpty()) {
                runCatching {
                    cloudSyncEngine.pushTeamNoticeReadStates(
                        noticeIds = clearedIds,
                        isOnline = networkMonitor.checkCurrentlyOnline()
                    )
                }
            }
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
                isOnline = networkMonitor.checkCurrentlyOnline(),
                companyId = actor.companyId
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

    fun submitProfileUpdateRequest(
        request: com.example.data.ProfileUpdateRequest,
        onResult: (Result<Unit>) -> Unit
    ) {
        val actor = profileState.value
        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            val normalized = request.copy(
                userId = request.userId.ifBlank { actor.loggedInUserId },
                requesterName = request.requesterName.ifBlank { actor.fullName },
                status = com.example.data.ProfileUpdateStatus.PENDING,
                updatedAtMillis = System.currentTimeMillis()
            )
            com.example.data.ProfileUpdateRequestStore.upsert(appContext, normalized)
            dispatchUpdateNotifications(
                actor = actor,
                moduleName = "Profile Update",
                adminTitle = "Profile Update Request: ${normalized.requesterName}",
                adminMessage = normalized.summaryLine(),
                userTitle = "Profile Update Submitted",
                userMessage = "Sent to Owner / ASM for approval.",
                targetUserId = normalized.userId,
                targetOfficerName = normalized.requesterName
            )
            withContext(Dispatchers.Main) { onResult(Result.success(Unit)) }
        }
    }

    fun reviewProfileUpdateRequest(
        requestId: String,
        approve: Boolean,
        remark: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        val actor = profileState.value
        if (!com.example.data.ProfileUpdateRequestStore.canApproveProfileUpdates(actor)) {
            onResult(Result.failure(SecurityException("Only Owner or ASM can approve profile updates")))
            return
        }
        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            val status = if (approve) com.example.data.ProfileUpdateStatus.APPROVED else com.example.data.ProfileUpdateStatus.REJECTED
            val updatedReq = com.example.data.ProfileUpdateRequestStore.updateStatus(
                context = appContext,
                requestId = requestId,
                status = status,
                reviewedByName = actor.fullName.ifBlank { actor.role },
                remark = remark.trim()
            )
            if (updatedReq == null) {
                withContext(Dispatchers.Main) {
                    onResult(Result.failure(IllegalArgumentException("Profile update request not found")))
                }
                return@launch
            }
            if (approve) {
                val allUsers = runCatching { database.userFormDao().getAllSnapshot() }.getOrDefault(emptyList())
                val targetEntity = allUsers.firstOrNull { u ->
                    (updatedReq.userId.isNotBlank() && u.id == updatedReq.userId) ||
                        (updatedReq.requesterName.isNotBlank() && u.fullName.equals(updatedReq.requesterName, ignoreCase = true))
                }
                if (targetEntity != null) {
                    val patched = updatedReq.applyTo(targetEntity.toDomain())
                    formsRepository.saveUserForm(patched, actorName = actor.fullName.ifBlank { actor.role })
                }
            }
            dispatchUpdateNotifications(
                actor = actor,
                moduleName = "Profile Update",
                adminTitle = "Profile Update $status: ${updatedReq.requesterName}",
                adminMessage = "Reviewed by ${actor.fullName.ifBlank { actor.role }}.",
                userTitle = "Profile Update $status",
                userMessage = if (approve) "Your profile changes have been approved and applied." else "Your profile update was rejected. ${remark.trim()}".trim(),
                targetUserId = updatedReq.userId,
                targetOfficerName = updatedReq.requesterName
            )
            withContext(Dispatchers.Main) { onResult(Result.success(Unit)) }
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

        // Always publish ADMIN-scoped cloud notice so other devices logged into Admin/Owner (including same login!) receive it in real time.
        val savedAdmin = formsRepository.recordNotification(
            AppNotificationRecord(
                title = adminTitle,
                message = adminMessage,
                moduleName = moduleName,
                actorName = actorClean,
                actorRole = actorRoleClean,
                actorIsAdmin = actor.isAdmin,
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
                isOnline = networkMonitor.isOnline.value,
                companyId = actor.companyId
            )
        }

        // Also publish USER-scoped cloud notice when targeting a specific user (even if same login on another device!)
        if (targetUserId.isNotBlank() || targetClean.isNotEmpty()) {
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
            if (actor.isAdmin || targetUserId != actor.loggedInUserId) {
                NotificationHelper.showLocalNotification(appContext, userTitle, userMessage)
            }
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
            if (actor.isAdmin) {
                runCatching {
                    cloudSyncEngine.queueOrPushTeamNotice(
                        record = savedUser,
                        assignedEmail = assignedEmail,
                        isOnline = networkMonitor.isOnline.value,
                        companyId = actor.companyId
                    )
                }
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

        LoginRateLimiter.checkAllowed(appContext, cleanId).onFailure { lockErr ->
            onResult(Result.failure(lockErr))
            return
        }

        fun finishAuthResult(result: Result<String>, countFailure: Boolean = true) {
            if (result.isSuccess) {
                LoginRateLimiter.recordSuccess(appContext, cleanId)
            } else if (countFailure) {
                LoginRateLimiter.recordFailure(appContext, cleanId)
            }
            onResult(result)
        }

        viewModelScope.launch(safeCoroutineHandler) {
            fun findUserByLogin(list: List<UserFormRecord>): UserFormRecord? = list.firstOrNull { u ->
                (u.loginId.isNotBlank() && u.loginId.equals(cleanId, ignoreCase = true)) ||
                    (u.emailId.isNotBlank() && u.emailId.equals(cleanId, ignoreCase = true)) ||
                    u.empCode.equals(cleanId, ignoreCase = true) ||
                    u.autoCodeLabel.equals(cleanId, ignoreCase = true)
            }

            suspend fun attemptOfflineCachedLogin(): Result<String> {
                if (repository.verifyOwnerLogin(cleanId, cleanPass)) {
                    runCatching { profileStore.cacheLocalOwnerSealedPasswordIfMatches(cleanPass) }
                    return Result.success("Logged in as Admin (Offline)")
                }
                val users = database.userFormDao().getAllSnapshot().map { it.toDomain() }
                val matched = findUserByLogin(users)
                if (matched != null) {
                    if (!matched.accountStatus.equals("ACTIVE", ignoreCase = true)) {
                        return Result.failure(IllegalStateException("Account is deactivated. Contact Admin."))
                    }
                    val storedCred = matched.passwordHash.ifBlank { matched.password }
                    if (storedCred.isNotBlank() && PasswordSecurity.verifyPassword(cleanPass, storedCred)) {
                        val switchRes = repository.switchToUser(matched)
                        return if (switchRes.isSuccess) {
                            runCatching { formsRepository.syncVaultBackup(appContext) }
                            refreshBackupStats()
                            Result.success("Logged in as ${matched.fullName}")
                        } else {
                            Result.failure(switchRes.exceptionOrNull() ?: IllegalStateException("Login failed"))
                        }
                    }
                    return Result.failure(IllegalArgumentException("Invalid Login ID or Password"))
                }
                return Result.failure(
                    IllegalStateException("Account not found on this device. Connect to Internet to sign in.")
                )
            }

            val online = networkMonitor.checkCurrentlyOnline()
            if (online) {
                // 1. Try Cloud Functions endpoint first if deployed
                val cloudLoginRes = cloudAuthClient.loginWithLoginId(cleanId, cleanPass)
                if (cloudLoginRes.isSuccess) {
                    val resp = cloudLoginRes.getOrThrow()
                    val tokenSignIn = cloudAuthClient.signInWithCustomToken(resp.customToken)
                    if (tokenSignIn.isFailure) {
                        finishAuthResult(
                            Result.failure(
                                tokenSignIn.exceptionOrNull() ?: IllegalStateException("Failed to sign in with Firebase Custom Token")
                            ),
                            countFailure = false
                        )
                        return@launch
                    }

                    // Restore Company ID, branding profile, and company logo automatically
                    profileStore.updateCompanyId(resp.companyId)
                    profileStore.updateCompanyProfile(resp.companyProfile)
                    lastVerifiedCloudCompanyId = resp.companyId
                    if (resp.logoBase64.isNotBlank()) {
                        val savedLogo = PhotoStorageHelper.saveLogoFromBase64(appContext, resp.logoBase64)
                        if (savedLogo.isNotBlank()) {
                            profileStore.updateCompanyLogoPath(
                                savedLogo,
                                resp.companyProfile.updatedAtMillis.coerceAtLeast(1L)
                            )
                        }
                    }

                    if (resp.isAdmin) {
                        val resolvedHash = resp.ownerPasswordHash.ifBlank { PasswordSecurity.hashPassword(cleanPass) }
                        profileStore.restoreOwnerVaultFromCloud(
                            fullName = resp.ownerFullName.ifBlank { resp.fullName }.ifBlank { "Owner" },
                            loginId = resp.ownerLoginId.ifBlank { resp.loginId }.ifBlank { cleanId },
                            passwordHash = resolvedHash,
                            role = resp.ownerRole.ifBlank { resp.designation }.ifBlank { DesignationCatalog.OWNER },
                            autoBackupEnabled = resp.autoBackupEnabled,
                            signInImmediately = true,
                            remoteUpdatedAtMillis = resp.companyProfile.updatedAtMillis,
                            companyId = resp.companyId,
                            ownerMobile = resp.ownerMobile,
                            ownerEmail = resp.ownerEmail.ifBlank { resp.emailId },
                            ownerDob = resp.ownerDob,
                            sealedPassword = PasswordSecurity.sealAdminViewPassword(cleanPass),
                            companyProfile = resp.companyProfile
                        )
                        runCatching { formsRepository.syncVaultBackup(appContext) }
                        refreshBackupStats()
                        triggerBackgroundSync()
                        finishAuthResult(Result.success("Logged in as Admin (${resp.companyId})"))
                        return@launch
                    }

                    // Employee session: load only authorized modules & company/user data
                    val parsedPayload = cloudSyncEngine.parseUserFormFromPayloadJson(resp.userPayloadJson)
                    val existingLocal = if (resp.userId.isNotBlank()) {
                        database.userFormDao().getById(resp.userId)?.toDomain()
                    } else null
                    val now = System.currentTimeMillis()
                    val resolvedEmpId = resp.userId.ifBlank { existingLocal?.id.orEmpty() }
                        .ifBlank { "emp_${resp.uid.take(24)}" }
                    val resolvedEmp = (parsedPayload ?: existingLocal ?: UserFormRecord()).copy(
                        id = resolvedEmpId,
                        fullName = resp.fullName.ifBlank { parsedPayload?.fullName.orEmpty() }.ifBlank { cleanId },
                        designation = resp.designation.ifBlank { parsedPayload?.designation.orEmpty() }.ifBlank { "Field Officer" },
                        empCode = resp.empCode.ifBlank { parsedPayload?.empCode.orEmpty() },
                        loginId = resp.loginId.ifBlank { cleanId },
                        emailId = resp.emailId.ifBlank { parsedPayload?.emailId.orEmpty() },
                        password = "",
                        passwordHash = PasswordSecurity.hashPassword(cleanPass),
                        accountStatus = "ACTIVE",
                        isOwnerAdmin = false,
                        allowedModuleIds = resp.allowedModuleIds.ifBlank {
                            parsedPayload?.allowedModuleIds.orEmpty().ifBlank {
                                AccessPermissionResolver.serializeModuleIds(
                                    AccessPermissionResolver.defaultUserModuleIds()
                                )
                            }
                        },
                        ownerUid = resp.uid,
                        photoPath = existingLocal?.photoPath.orEmpty(),
                        syncStatus = SyncStatusCatalog.SYNCED,
                        syncError = "",
                        syncedAtMillis = now,
                        updatedAtMillis = maxOf(parsedPayload?.updatedAtMillis ?: 0L, now)
                    )
                    database.userFormDao().upsert(
                        resolvedEmp.toEntity(
                            resolvedId = resolvedEmp.id,
                            createdAt = existingLocal?.createdAtMillis ?: resolvedEmp.createdAtMillis,
                            updatedAt = resolvedEmp.updatedAtMillis
                        )
                    )
                    val switchRes = repository.switchToUser(resolvedEmp)
                    switchRes.onSuccess {
                        runCatching { formsRepository.syncVaultBackup(appContext) }
                        refreshBackupStats()
                        triggerBackgroundSync()
                        finishAuthResult(Result.success("Logged in as ${resolvedEmp.fullName}"))
                    }.onFailure { err ->
                        finishAuthResult(Result.failure(err), countFailure = false)
                    }
                    return@launch
                } else {
                    val err = cloudLoginRes.exceptionOrNull()
                    if (err !is CloudBackendUnavailableException) {
                        // Server explicitly rejected credentials or deactivated/deleted user -> surface immediately
                        finishAuthResult(Result.failure(err ?: IllegalArgumentException("Invalid Login ID or Password")))
                        return@launch
                    }

                    // 2. Direct Cloud Firestore multi-device login via Login Index + Device Link Proof
                    if (cloudAuthClient is FirebaseFunctionsAuthClient) {
                        val fbUserRes = ensureFirebaseCloudSession(activityContext)
                        val fbUser = fbUserRes.getOrNull()
                        if (fbUser == null) {
                            // If this phone already has a verified local account (e.g. pre-cloud local use), allow local fallback
                            val cachedTry = attemptOfflineCachedLogin()
                            if (cachedTry.isSuccess) {
                                finishAuthResult(cachedTry)
                            } else {
                                finishAuthResult(
                                    Result.failure(
                                        fbUserRes.exceptionOrNull()
                                            ?: IllegalStateException("Select a Google account on this device once to connect to Company Cloud.")
                                    ),
                                    countFailure = false
                                )
                            }
                            return@launch
                        }

                        val linkRes = cloudBackupService.authenticateAndLinkViaLoginIndex(cleanId, cleanPass)
                        if (linkRes.isSuccess) {
                            val match = linkRes.getOrThrow()
                            lastVerifiedCloudCompanyId = match.companyId
                            if (match.recordType.equals("OWNER", ignoreCase = true)) {
                                runCatching { formsRepository.syncVaultBackup(appContext) }
                                refreshBackupStats()
                                refreshCloudSnapshots()
                                triggerBackgroundSync()
                                finishAuthResult(Result.success("Logged in as Admin (${match.companyId})"))
                                return@launch
                            }

                            // Employee: hydrate full UserFormRecord from Cloud immediately
                            val parsedPayload = cloudSyncEngine.parseUserFormFromPayloadJson(match.userPayloadJson)
                            val existingLocal = if (match.appUserId.isNotBlank()) {
                                database.userFormDao().getById(match.appUserId)?.toDomain()
                            } else null
                            val now = System.currentTimeMillis()
                            val syncedStamp = match.userUpdatedAtMillis.takeIf { it > 0L } ?: now
                            val resolvedEmpId = match.appUserId.ifBlank { existingLocal?.id.orEmpty() }
                                .ifBlank { "emp_${fbUser.uid.take(24)}" }
                            val resolvedEmp = (parsedPayload ?: existingLocal ?: UserFormRecord()).copy(
                                id = resolvedEmpId,
                                fullName = parsedPayload?.fullName?.ifBlank { match.fullName }.orEmpty().ifBlank { cleanId },
                                designation = parsedPayload?.designation?.ifBlank { match.designation }.orEmpty().ifBlank { "Field Officer" },
                                empCode = parsedPayload?.empCode.orEmpty(),
                                loginId = parsedPayload?.loginId?.ifBlank { match.loginIdLower }.orEmpty().ifBlank { cleanId },
                                emailId = parsedPayload?.emailId?.ifBlank { match.emailLower }.orEmpty(),
                                password = "",
                                passwordHash = PasswordSecurity.hashPassword(cleanPass),
                                accountStatus = "ACTIVE",
                                isOwnerAdmin = false,
                                allowedModuleIds = parsedPayload?.allowedModuleIds.orEmpty().ifBlank {
                                    existingLocal?.allowedModuleIds.orEmpty().ifBlank {
                                        AccessPermissionResolver.serializeModuleIds(
                                            AccessPermissionResolver.defaultUserModuleIds()
                                        )
                                    }
                                },
                                ownerUid = match.userOwnerUid.ifBlank { existingLocal?.ownerUid.orEmpty() },
                                photoPath = existingLocal?.photoPath.orEmpty(),
                                syncStatus = SyncStatusCatalog.SYNCED,
                                syncError = "",
                                syncedAtMillis = syncedStamp,
                                updatedAtMillis = maxOf(parsedPayload?.updatedAtMillis ?: 0L, syncedStamp)
                            )
                            database.userFormDao().upsert(
                                resolvedEmp.toEntity(
                                    resolvedId = resolvedEmp.id,
                                    createdAt = existingLocal?.createdAtMillis ?: resolvedEmp.createdAtMillis,
                                    updatedAt = resolvedEmp.updatedAtMillis
                                )
                            )
                            val switchRes = repository.switchToUser(resolvedEmp)
                            switchRes.onSuccess {
                                runCatching { formsRepository.syncVaultBackup(appContext) }
                                refreshBackupStats()
                                triggerBackgroundSync()
                                finishAuthResult(Result.success("Logged in as ${resolvedEmp.fullName}"))
                            }.onFailure { switchErr ->
                                finishAuthResult(Result.failure(switchErr), countFailure = false)
                            }
                            return@launch
                        } else {
                            val linkErr = linkRes.exceptionOrNull()
                            if (linkErr !is NoSuchElementException) {
                                // Wrong password or deactivated in Cloud -> reject immediately
                                finishAuthResult(Result.failure(linkErr ?: IllegalArgumentException("Invalid Login ID or Password")))
                                return@launch
                            }
                            // NO_INDEX_MATCH: allow pre-cloud local device fallback only if local matches, and push to cloud
                            val localFallback = attemptOfflineCachedLogin()
                            if (localFallback.isSuccess) {
                                triggerBackgroundSync()
                                finishAuthResult(localFallback)
                            } else {
                                finishAuthResult(
                                    Result.failure(
                                        IllegalArgumentException("Account not found in Cloud. Verify Login ID and Password or ask Admin to save your User Form.")
                                    )
                                )
                            }
                            return@launch
                        }
                    }
                    // Mock backend fallback (unit tests)
                }
            }

            // 3. Offline / test-backend fallback for previously synced device records
            val offlineRes = attemptOfflineCachedLogin()
            val errMsg = offlineRes.exceptionOrNull()?.message.orEmpty()
            val shouldCountFailure = errMsg.contains("Invalid", ignoreCase = true) ||
                errMsg.contains("deactivated", ignoreCase = true) ||
                errMsg.contains("not found", ignoreCase = true)
            finishAuthResult(offlineRes, countFailure = shouldCountFailure)
        }
    }

    /**
     * New Company & Admin Registration flow inside the mobile app:
     * Calls Cloud Function `registerCompanyAdmin` (if deployed) or falls back seamlessly to
     * direct Cloud Firestore registration (`/company_accounts`, `/cloud_login_index`, `/company_device_links`)
     * to generate a permanent unique Company ID and sync across all mobile devices in real time.
     */
    fun registerNewCompanyAndAdmin(
        activityContext: Context,
        fullName: String,
        mobileNumber: String,
        emailId: String,
        dateOfBirth: String,
        loginId: String,
        password: String,
        confirmPassword: String,
        companyName: String = "",
        @Suppress("UNUSED_PARAMETER") linkGoogleCloud: Boolean = true,
        onResult: (Result<String>) -> Unit
    ) {
        val cleanName = fullName.trim()
        val cleanMobile = mobileNumber.filter { it.isDigit() }
        val cleanEmail = emailId.trim().lowercase(java.util.Locale.US)
        val cleanDob = dateOfBirth.trim()
        val cleanLoginId = loginId.trim()
        val cleanPass = password.trim()
        val cleanConfirm = confirmPassword.trim()

        val validationError = when {
            cleanName.isEmpty() -> IllegalArgumentException("Full Name is required")
            cleanMobile.length != 10 -> IllegalArgumentException("Enter valid 10-digit Mobile Number")
            !cleanEmail.contains("@") || !cleanEmail.contains(".") -> IllegalArgumentException("Enter valid Email ID")
            cleanDob.isEmpty() -> IllegalArgumentException("Date of Birth is required")
            cleanLoginId.length < 3 -> IllegalArgumentException("Login ID must be at least 3 characters")
            cleanPass.length < 4 -> IllegalArgumentException("Password must be at least 4 characters")
            cleanPass != cleanConfirm -> IllegalArgumentException("Password and Confirm Password do not match")
            else -> null
        }
        if (validationError != null) {
            onResult(Result.failure(validationError))
            return
        }

        viewModelScope.launch(safeCoroutineHandler) {
            if (!networkMonitor.checkCurrentlyOnline()) {
                onResult(
                    Result.failure(
                        IllegalStateException("Internet connection is required to register Company & Admin on Cloud.")
                    )
                )
                return@launch
            }

            val req = AdminRegisterRequest(
                fullName = cleanName,
                mobileNumber = cleanMobile,
                emailId = cleanEmail,
                dateOfBirth = cleanDob,
                loginId = cleanLoginId,
                password = cleanPass,
                companyName = companyName.trim()
            )
            val cloudRes = cloudAuthClient.registerCompanyAdmin(req)
            if (cloudRes.isSuccess) {
                val regData = cloudRes.getOrThrow()
                val tokenRes = cloudAuthClient.signInWithCustomToken(regData.customToken)
                if (tokenRes.isFailure) {
                    onResult(
                        Result.failure(
                            tokenRes.exceptionOrNull() ?: IllegalStateException("Failed to sign in Admin Cloud session.")
                        )
                    )
                    return@launch
                }

                val regRes = repository.registerCompanyAdmin(
                    fullName = cleanName,
                    mobileNumber = cleanMobile,
                    emailId = cleanEmail,
                    dateOfBirth = cleanDob,
                    loginId = cleanLoginId,
                    rawPassword = cleanPass,
                    companyName = regData.companyName.ifBlank { companyName },
                    companyId = regData.companyId
                )
                regRes.onSuccess { companyId ->
                    lastVerifiedCloudCompanyId = companyId
                    triggerBackgroundSync()
                    runCatching { formsRepository.syncVaultBackup(appContext) }
                    refreshBackupStats()
                    onResult(Result.success("Account registered ($companyId)"))
                }.onFailure { err ->
                    onResult(Result.failure(err))
                }
                return@launch
            }

            val cloudErr = cloudRes.exceptionOrNull()
            if (cloudErr is CloudBackendUnavailableException && cloudAuthClient is FirebaseFunctionsAuthClient) {
                val fbUserRes = ensureFirebaseCloudSession(activityContext)
                if (fbUserRes.isFailure) {
                    onResult(
                        Result.failure(
                            fbUserRes.exceptionOrNull()
                                ?: IllegalStateException("Select a Google account to register your Company in Cloud.")
                        )
                    )
                    return@launch
                }
                val pwHash = PasswordSecurity.hashPassword(cleanPass)
                val pwSealed = PasswordSecurity.sealAdminViewPassword(cleanPass)
                val directRes = cloudBackupService.registerCompanyAdminDirectly(
                    req = req,
                    passwordHash = pwHash,
                    sealedPassword = pwSealed
                )
                val directData = directRes.getOrElse { err ->
                    onResult(Result.failure(err))
                    return@launch
                }
                val regRes = repository.registerCompanyAdmin(
                    fullName = cleanName,
                    mobileNumber = cleanMobile,
                    emailId = cleanEmail,
                    dateOfBirth = cleanDob,
                    loginId = cleanLoginId,
                    rawPassword = cleanPass,
                    companyName = directData.companyName.ifBlank { companyName },
                    companyId = directData.companyId
                )
                regRes.onSuccess { companyId ->
                    lastVerifiedCloudCompanyId = companyId
                    triggerBackgroundSync()
                    runCatching { formsRepository.syncVaultBackup(appContext) }
                    refreshBackupStats()
                    onResult(Result.success("Account registered ($companyId)"))
                }.onFailure { err ->
                    onResult(Result.failure(err))
                }
                return@launch
            }

            onResult(Result.failure(cloudErr ?: IllegalStateException("Admin registration failed")))
        }
    }

    /**
     * Forgot Password flow supporting both Admin Owner Vault and Employee UserFormRecord.
     * Verifies via Google Sign-In OR registered Email/LoginID + Mobile Number + Date of Birth.
     */
    fun resetPasswordWithVerification(
        activityContext: Context,
        loginIdOrEmail: String,
        mobileNumber: String,
        dateOfBirth: String,
        newPassword: String,
        confirmPassword: String,
        verifyWithGoogle: Boolean = false,
        onResult: (Result<String>) -> Unit
    ) {
        val cleanId = loginIdOrEmail.trim()
        val cleanMobile = mobileNumber.filter { it.isDigit() }
        val cleanDob = dateOfBirth.trim()
        val cleanNew = newPassword.trim()
        val cleanConfirm = confirmPassword.trim()

        if (cleanNew.length < 4) {
            onResult(Result.failure(IllegalArgumentException("New password must be at least 4 characters")))
            return
        }
        if (cleanNew != cleanConfirm) {
            onResult(Result.failure(IllegalArgumentException("Password and Confirm Password do not match")))
            return
        }
        if (!verifyWithGoogle && (cleanId.isEmpty() || cleanMobile.length != 10 || cleanDob.isEmpty())) {
            onResult(Result.failure(IllegalArgumentException("Enter Login ID/Email, 10-digit Mobile and Date of Birth")))
            return
        }

        viewModelScope.launch(safeCoroutineHandler) {
            var verifiedGoogleEmail = ""
            if (verifyWithGoogle) {
                if (!networkMonitor.checkCurrentlyOnline()) {
                    onResult(Result.failure(IllegalStateException("Internet required to verify via Google")))
                    return@launch
                }
                GoogleAuthHelper.signOutCloud(appContext)
                val authRes = GoogleAuthHelper.signInWithGoogle(activityContext)
                if (authRes.isFailure) {
                    onResult(Result.failure(authRes.exceptionOrNull() ?: IllegalStateException("Google verification failed")))
                    return@launch
                }
                verifiedGoogleEmail = authRes.getOrNull()?.email?.trim()?.lowercase(java.util.Locale.US).orEmpty()
                val restoreOutcome = runCatching {
                    cloudBackupService.syncAndRestoreCompanyForSignedInUser(
                        isLocalAdminSession = false,
                        actorName = verifiedGoogleEmail.ifBlank { "Recovery" },
                        signInAdminFromCloudIfMissing = false
                    ).getOrNull()
                }.getOrNull()
                val ownerMetaAfterPull = runCatching { profileStore.getOwnerVaultMetadata() }.getOrNull()
                val effCompanyId = restoreOutcome?.companyId?.takeIf { it.isNotBlank() }
                    ?: ownerMetaAfterPull?.companyId.orEmpty()
                val isCloudOwner = restoreOutcome?.isCompanyOwner == true ||
                    cloudSyncEngine.isCurrentUserCloudAdmin(effCompanyId)
                runCatching {
                    cloudSyncEngine.syncAll(
                        isAdmin = isCloudOwner,
                        actorName = verifiedGoogleEmail,
                        isOnline = true,
                        adminVaultHash = if (isCloudOwner) ownerMetaAfterPull?.ownerPasswordHash.orEmpty() else "",
                        companyId = effCompanyId,
                        onCompanyIdSynced = ::handleSyncedCompanyId
                    )
                }
            }

            // 1. Try matching registered Admin Owner Vault
            val meta = profileStore.getOwnerVaultMetadata()
            if (meta.isRegistered) {
                val idMatchesAdmin = if (verifyWithGoogle) {
                    (verifiedGoogleEmail.isNotBlank() && meta.ownerEmail.equals(verifiedGoogleEmail, ignoreCase = true)) &&
                        (cleanId.isBlank() || meta.ownerLoginId.equals(cleanId, true) || meta.ownerEmail.equals(cleanId, true))
                } else {
                    (meta.ownerLoginId.equals(cleanId, ignoreCase = true) ||
                        (meta.ownerEmail.isNotBlank() && meta.ownerEmail.equals(cleanId, ignoreCase = true))) &&
                        meta.ownerMobile.filter { it.isDigit() } == cleanMobile &&
                        meta.ownerDob.equals(cleanDob, ignoreCase = true)
                }
                if (idMatchesAdmin) {
                    val resetRes = repository.resetOwnerPassword(cleanNew)
                    if (resetRes.getOrDefault(false)) {
                        database.userFormDao().getAllSnapshot()
                            .firstOrNull {
                                it.isOwnerAdmin ||
                                    (meta.ownerLoginId.isNotBlank() && it.loginId.equals(meta.ownerLoginId, true))
                            }?.let { ownerRow ->
                                formsRepository.resetUserPassword(ownerRow.id, cleanNew)
                            }
                        if (currentFirebaseUser() != null && networkMonitor.checkCurrentlyOnline()) {
                            val updatedMeta = profileStore.getOwnerVaultMetadata()
                            runCatching {
                                cloudBackupService.syncAndRestoreCompanyForSignedInUser(
                                    isLocalAdminSession = true,
                                    actorName = updatedMeta.ownerFullName.ifBlank { "Owner" },
                                    signInAdminFromCloudIfMissing = false
                                )
                            }
                            runCatching {
                                cloudBackupService.syncCompanyLoginIndex(
                                    companyId = updatedMeta.companyId,
                                    meta = updatedMeta,
                                    explicitOwnerRawPassword = cleanNew
                                )
                            }
                            triggerBackgroundSync()
                        }
                        onResult(Result.success("Admin password updated. Login with your new password."))
                        return@launch
                    }
                }
            }

            // 2. Try matching an Employee UserFormRecord
            val allUsers = database.userFormDao().getAllSnapshot().map { it.toDomain() }
            val matchedEmployee = allUsers.firstOrNull { emp ->
                val empEmail = emp.emailId.trim().lowercase(java.util.Locale.US)
                val empMobile = emp.mobileNo.filter { it.isDigit() }
                val idOk = if (verifyWithGoogle) {
                    verifiedGoogleEmail.isNotBlank() && empEmail == verifiedGoogleEmail &&
                        (cleanId.isBlank() || emp.loginId.equals(cleanId, true) || empEmail == cleanId.lowercase(java.util.Locale.US))
                } else {
                    (emp.loginId.equals(cleanId, true) ||
                        (empEmail.isNotBlank() && empEmail == cleanId.lowercase(java.util.Locale.US)) ||
                        emp.empCode.equals(cleanId, true)) &&
                        empMobile == cleanMobile &&
                        (emp.dateOfBirth.isBlank() || emp.dateOfBirth.equals(cleanDob, ignoreCase = true))
                }
                idOk
            }

            if (matchedEmployee != null) {
                val empReset = formsRepository.resetUserPassword(matchedEmployee.id, cleanNew)
                empReset.onSuccess {
                    runCatching { formsRepository.syncVaultBackup(appContext) }
                    if (currentFirebaseUser() != null && networkMonitor.checkCurrentlyOnline()) {
                        val updatedMeta = runCatching { profileStore.getOwnerVaultMetadata() }.getOrNull()
                        val compId = updatedMeta?.companyId.orEmpty()
                        if (updatedMeta != null && cloudSyncEngine.isCurrentUserCloudAdmin(compId)) {
                            runCatching {
                                cloudBackupService.syncCompanyLoginIndex(
                                    companyId = compId,
                                    meta = updatedMeta,
                                    explicitUserRawPasswords = mapOf(matchedEmployee.id to cleanNew)
                                )
                            }
                        }
                        triggerBackgroundSync()
                    }
                    onResult(Result.success("Password updated for ${matchedEmployee.fullName}."))
                }.onFailure { err ->
                    onResult(Result.failure(err))
                }
                return@launch
            }

            onResult(
                Result.failure(
                    IllegalArgumentException("Verification failed. Details do not match any registered account.")
                )
            )
        }
    }

    /**
     * Triggers Android's saved-email Google account picker directly.
     * Restores Admin or Employee session + company branding for the verified Gmail ID.
     */
    fun signInWithPhoneEmail(
        activityContext: Context,
        onResult: (Result<GoogleSignInOutcome>) -> Unit
    ) {
        viewModelScope.launch {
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
            val online = networkMonitor.checkCurrentlyOnline()
            var restoreOutcome: CloudConfigAndBackupService.CompanyRestoreOutcome? = null

            if (online) {
                restoreOutcome = runCatching {
                    cloudBackupService.syncAndRestoreCompanyForSignedInUser(
                        isLocalAdminSession = false,
                        actorName = displayName.ifBlank { email }.ifBlank { "User" },
                        signInAdminFromCloudIfMissing = true
                    ).getOrNull()
                }.getOrNull()
            }

            val metaAfterRestore = profileStore.getOwnerVaultMetadata()
            val companyId = restoreOutcome?.companyId?.takeIf { it.isNotBlank() }
                ?: metaAfterRestore.companyId
            val isCloudAdmin = restoreOutcome?.isCompanyOwner == true ||
                cloudSyncEngine.isCurrentUserCloudAdmin(companyId)

            if (online) {
                runCatching {
                    cloudSyncEngine.syncAll(
                        isAdmin = isCloudAdmin,
                        actorName = displayName.ifBlank { email }.ifBlank { "User" },
                        isOnline = true,
                        adminVaultHash = if (isCloudAdmin) metaAfterRestore.ownerPasswordHash else "",
                        companyId = companyId,
                        onCompanyIdSynced = ::handleSyncedCompanyId
                    )
                }
                runCatching { formsRepository.syncVaultBackup(appContext) }
                refreshBackupStats()
                if (isCloudAdmin) {
                    refreshCloudSnapshots()
                }
            }

            if (isCloudAdmin && metaAfterRestore.isRegistered) {
                val resolvedName = metaAfterRestore.ownerFullName.takeIf { it.isNotBlank() }
                    ?: displayName.ifBlank { email.substringBefore('@') }
                val resolvedRole = metaAfterRestore.ownerRole.ifBlank { DesignationCatalog.OWNER }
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

            GoogleAuthHelper.signOutCloud(appContext)
            onResult(
                Result.failure(
                    IllegalStateException(
                        if (!online) {
                            "Internet connection required to verify your company profile for '$email'."
                        } else {
                            "No registered company or employee profile found for '$email'. Complete New Registration or ask Admin to add your email."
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
                outstandingDao = database.outstandingDao(),
                collectionReceiptDao = database.collectionReceiptDao(),
                dailyPunchLogDao = database.dailyPunchLogDao(),
                approvalHistoryDao = database.approvalHistoryDao(),
                independentLocationPinDao = database.independentLocationPinDao(),
                expenseEntryDao = database.expenseEntryDao(),
                orderDao = database.orderDao()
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
                outstandingDao = database.outstandingDao(),
                collectionReceiptDao = database.collectionReceiptDao(),
                dailyPunchLogDao = database.dailyPunchLogDao(),
                approvalHistoryDao = database.approvalHistoryDao(),
                independentLocationPinDao = database.independentLocationPinDao(),
                expenseEntryDao = database.expenseEntryDao(),
                orderDao = database.orderDao()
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
                outstandingDao = database.outstandingDao(),
                collectionReceiptDao = database.collectionReceiptDao(),
                dailyPunchLogDao = database.dailyPunchLogDao(),
                approvalHistoryDao = database.approvalHistoryDao(),
                independentLocationPinDao = database.independentLocationPinDao(),
                expenseEntryDao = database.expenseEntryDao(),
                orderDao = database.orderDao()
            )
            _restoreTestReportState.value = report
            refreshBackupStats()
            onResult(report)
        }
    }

    fun getDecryptedOwnerPassword(onLoaded: (String) -> Unit) {
        viewModelScope.launch {
            val decrypted = withContext(Dispatchers.IO) {
                repository.getDecryptedOwnerPassword()
            }
            onLoaded(decrypted)
        }
    }

    fun updateAdminPersonalProfile(
        fullName: String,
        mobileNumber: String,
        emailId: String,
        dateOfBirth: String,
        loginId: String,
        newPassword: String = "",
        onResult: (Result<Unit>) -> Unit
    ) {
        val actor = profileState.value
        if (!actor.isAdmin) {
            onResult(Result.failure(SecurityException("Only Admin can update Admin personal details")))
            return
        }
        viewModelScope.launch(safeCoroutineHandler) {
            val prevMeta = profileStore.getOwnerVaultMetadata()
            val res = repository.updateAdminPersonalProfile(
                fullName = fullName,
                mobileNumber = mobileNumber,
                emailId = emailId,
                dateOfBirth = dateOfBirth,
                loginId = loginId,
                newRawPassword = newPassword
            )
            res.onSuccess {
                // Keep any matching Owner UserFormRecord in sync too
                val existingOwnerForm = database.userFormDao().getAllSnapshot()
                    .firstOrNull {
                        it.isOwnerAdmin ||
                            (prevMeta.ownerLoginId.isNotBlank() && it.loginId.equals(prevMeta.ownerLoginId, ignoreCase = true))
                    }
                if (existingOwnerForm != null) {
                    val domainRecord = existingOwnerForm.toDomain().copy(
                        fullName = fullName.trim(),
                        mobileNo = mobileNumber.filter { it.isDigit() }.take(10),
                        emailId = emailId.trim().lowercase(java.util.Locale.US),
                        dateOfBirth = dateOfBirth.trim(),
                        loginId = loginId.trim(),
                        password = newPassword.trim()
                    )
                    formsRepository.saveUserForm(domainRecord, actorName = fullName.trim(), ownerUid = currentOwnerUid())
                }
                if (currentFirebaseUser() != null && networkMonitor.checkCurrentlyOnline()) {
                    val updatedMeta = profileStore.getOwnerVaultMetadata()
                    runCatching {
                        cloudBackupService.syncAndRestoreCompanyForSignedInUser(
                            isLocalAdminSession = true,
                            actorName = fullName.trim().ifBlank { "Owner" },
                            signInAdminFromCloudIfMissing = false
                        )
                    }
                    runCatching {
                        cloudBackupService.syncCompanyLoginIndex(
                            companyId = updatedMeta.companyId,
                            meta = updatedMeta,
                            explicitOwnerRawPassword = newPassword.trim()
                        )
                    }
                    triggerBackgroundSync()
                }
            }
            onResult(res)
        }
    }

    fun updateCompanyProfile(
        info: CompanyProfileInfo,
        onResult: (Result<Unit>) -> Unit
    ) {
        val actor = profileState.value
        if (!actor.isAdmin) {
            onResult(Result.failure(SecurityException("Only Admin can update Company information")))
            return
        }
        viewModelScope.launch(safeCoroutineHandler) {
            val res = repository.updateCompanyProfile(info)
            if (res.isSuccess && currentFirebaseUser() != null && networkMonitor.checkCurrentlyOnline()) {
                runCatching {
                    cloudBackupService.syncAndRestoreCompanyForSignedInUser(
                        isLocalAdminSession = true,
                        actorName = actor.fullName.ifBlank { "Owner" },
                        signInAdminFromCloudIfMissing = false
                    )
                }
            }
            onResult(res)
        }
    }

    fun logout(onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            onResult(repository.logout())
        }
    }

    /**
     * Permanently deletes the Admin's company account, all employees, forms, sheets,
     * encrypted backups, photos, preferences, and Cloud Firestore company data after verifying password.
     */
    fun deleteAccountPermanently(
        currentPassword: String,
        onResult: (Result<Unit>) -> Unit
    ) {
        val actor = profileState.value
        if (!actor.isAdmin) {
            onResult(Result.failure(SecurityException("Only Admin can delete company account")))
            return
        }
        viewModelScope.launch(safeCoroutineHandler) {
            val verified = withContext(Dispatchers.IO) {
                repository.verifyCurrentOwnerPassword(currentPassword)
            }
            if (!verified) {
                onResult(Result.failure(IllegalArgumentException("Incorrect current password. Verification failed.")))
                return@launch
            }

            val meta = withContext(Dispatchers.IO) { profileStore.getOwnerVaultMetadata() }
            val companyIdToDelete = meta.companyId

            withContext(Dispatchers.IO + NonCancellable) {
                realtimeHandle?.stop()
                realtimeHandle = null
                syncJob?.cancel()
                pendingResyncRequested = false

                if (currentFirebaseUser() != null && networkMonitor.checkCurrentlyOnline()) {
                    runCatching { cloudBackupService.deleteCompanyCloudData(companyIdToDelete) }
                }
                runCatching { GoogleAuthHelper.signOutCloud(appContext) }
                runCatching { formsRepository.purgeAllLocalData(appContext, database) }
                runCatching { repository.wipeAllRegistrationAndPrefs() }
                _cloudSnapshotsState.value = emptyList()
                _backupStatsState.value = BackupCompressionStats()
                _restoreTestReportState.value = null
                syncMetaFlow.value = SyncMetaState()
            }
            onResult(Result.success(Unit))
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
                val isCloudAdmin = cloudSyncEngine.isCurrentUserCloudAdmin(profile.companyId)
                if (isCloudAdmin) {
                    runCatching {
                        cloudBackupService.syncAndRestoreCompanyForSignedInUser(
                            isLocalAdminSession = true,
                            actorName = profile.fullName.ifBlank { "Owner" },
                            signInAdminFromCloudIfMissing = false
                        )
                    }
                }
            }
            onResult(res)
        }
    }

    // --- Operational Modules: Collections, Daily KM Punch & Approvals, Location Mapping, Hidden Live Map ---

    fun saveCollectionReceipt(
        receipt: CollectionReceiptRecord,
        onResult: (Result<CollectionReceiptRecord>) -> Unit
    ) {
        val actor = profileState.value
        val ownerUid = currentOwnerUid()
        viewModelScope.launch(safeCoroutineHandler) {
            val enriched = receipt.copy(
                companyId = receipt.companyId.ifBlank { actor.companyId },
                userId = receipt.userId.ifBlank { actor.loggedInUserId },
                collectedByName = receipt.collectedByName.ifBlank { actor.fullName }
            )
            val res = formsRepository.saveCollectionReceiptAndReconcile(
                receipt = enriched,
                actorName = actor.fullName,
                ownerUid = ownerUid
            )
            res.onSuccess { saved ->
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
                dispatchUpdateNotifications(
                    actor = actor,
                    moduleName = "Collections",
                    adminTitle = "Payment Collected: ₹${saved.collectedAmount.toLong()}",
                    adminMessage = "${actor.fullName} collected ₹${saved.collectedAmount.toLong()} from ${saved.dealerName} (${saved.paymentMode}).",
                    userTitle = "Collection Saved",
                    userMessage = "Receipt recorded for ${saved.dealerName}. Remaining Due: ₹${saved.remainingOutstanding.toLong()}",
                    targetUserId = saved.userId,
                    targetOfficerName = saved.collectedByName
                )
            }
            onResult(res)
        }
    }

    fun deleteCollectionReceipt(id: String, onResult: (Result<Unit>) -> Unit = {}) {
        val actor = profileState.value
        viewModelScope.launch(safeCoroutineHandler) {
            val res = formsRepository.deleteCollectionReceipt(id, actor.fullName.ifBlank { "Owner" })
            res.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
            }
            onResult(res)
        }
    }

    fun punchInOpeningKm(
        openingKm: Int,
        openingPhotoPath: String,
        routePlaces: String,
        lat: Double,
        lng: Double,
        onResult: (Result<DailyPunchLogRecord>) -> Unit
    ) {
        val actor = profileState.value
        val ownerUid = currentOwnerUid()
        viewModelScope.launch(safeCoroutineHandler) {
            val res = formsRepository.punchInOpeningKm(
                userId = actor.loggedInUserId.ifBlank { "owner_${actor.companyId}" },
                officerName = actor.fullName.ifBlank { "Officer" },
                designation = actor.role.ifBlank { "Officer" },
                openingKm = openingKm,
                openingPhotoPath = openingPhotoPath,
                routePlaces = routePlaces,
                lat = lat,
                lng = lng,
                ownerUid = ownerUid
            )
            res.onSuccess { log ->
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
                if (lat != 0.0 || lng != 0.0) {
                    formsRepository.upsertUserLiveLocation(
                        UserLiveLocationRecord(
                            userId = log.userId,
                            fullName = log.officerName,
                            designation = log.designation,
                            latitude = lat,
                            longitude = lng,
                            addressHint = routePlaces,
                            updatedAtMillis = System.currentTimeMillis()
                        )
                    )
                }
            }
            onResult(res)
        }
    }

    fun punchOutClosingKm(
        closingKm: Int,
        closingPhotoPath: String,
        routePlaces: String,
        travelExpenseAmount: Double,
        otherExpenseAmount: Double,
        billPhotoPath: String,
        lat: Double,
        lng: Double,
        openingKmFallback: Int = 0,
        workDateKeyOverride: String = "",
        expenseType: String = ExpenseCategory.FUEL,
        onResult: (Result<DailyPunchLogRecord>) -> Unit
    ) {
        val actor = profileState.value
        val ownerUid = currentOwnerUid()
        viewModelScope.launch(safeCoroutineHandler) {
            val res = formsRepository.punchOutClosingKm(
                userId = actor.loggedInUserId.ifBlank { "owner_${actor.companyId}" },
                officerName = actor.fullName.ifBlank { "Officer" },
                designation = actor.role.ifBlank { "Officer" },
                closingKm = closingKm,
                closingPhotoPath = closingPhotoPath,
                routePlaces = routePlaces,
                travelExpenseAmount = travelExpenseAmount,
                otherExpenseAmount = otherExpenseAmount,
                billPhotoPath = billPhotoPath,
                lat = lat,
                lng = lng,
                ownerUid = ownerUid,
                openingKmFallback = openingKmFallback,
                workDateKeyOverride = workDateKeyOverride,
                expenseType = expenseType,
                companyId = actor.companyId
            )
            res.onSuccess { log ->
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
                dispatchUpdateNotifications(
                    actor = actor,
                    moduleName = "Daily KM & Approval",
                    adminTitle = "Daily KM Submitted (${log.totalKm} KM)",
                    adminMessage = "${log.officerName} submitted Closing KM (${log.openingKm} -> ${log.closingKm}, Total ${log.totalKm} KM) for approval.",
                    userTitle = "Daily KM Pending Approval",
                    userMessage = "Submitted ${log.totalKm} KM for ${log.dateLabel}.",
                    targetUserId = log.userId,
                    targetOfficerName = log.officerName
                )
            }
            onResult(res)
        }
    }

    fun requestMissedPunchUnlock(
        logId: String,
        reason: String,
        onResult: (Result<DailyPunchLogRecord>) -> Unit
    ) {
        val actor = profileState.value
        viewModelScope.launch(safeCoroutineHandler) {
            val res = formsRepository.requestMissedPunchUnlock(
                logId = logId,
                userId = actor.loggedInUserId.ifBlank { "owner_${actor.companyId}" },
                officerName = actor.fullName.ifBlank { "Officer" },
                designation = actor.role.ifBlank { "Officer" },
                reason = reason
            )
            res.onSuccess { updated ->
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
                dispatchUpdateNotifications(
                    actor = actor,
                    moduleName = "Missed Punch Unlock",
                    adminTitle = "Unlock Request: ${updated.officerName}",
                    adminMessage = "${updated.officerName} missed the 12:00 PM deadline for ${updated.dateLabel} and requested unlock: ${updated.reviewRemark}",
                    userTitle = "Unlock Request Sent",
                    userMessage = "Requested ASM/Owner unlock for ${updated.dateLabel}.",
                    targetUserId = updated.userId,
                    targetOfficerName = updated.officerName
                )
            }
            onResult(res)
        }
    }

    fun reviewDailyPunchLog(
        logId: String,
        action: String,
        remark: String = "",
        onResult: (Result<DailyPunchLogRecord>) -> Unit
    ) {
        val actor = profileState.value
        if (!RoleAccessGuard.canReviewPunchAndExpense(actor)) {
            onResult(Result.failure(SecurityException("Only Admin or ASM can approve, reject, or unlock logs.")))
            return
        }
        viewModelScope.launch(safeCoroutineHandler) {
            val res = formsRepository.reviewDailyPunchLog(
                logId = logId,
                action = action,
                actorUserId = actor.loggedInUserId.ifBlank { "admin" },
                actorName = actor.fullName.ifBlank { "Reviewer" },
                actorRole = actor.role.ifBlank { if (actor.isAdmin) "Owner" else "ASM" },
                remark = remark,
                actorProfile = actor
            )
            res.onSuccess { updated ->
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
                dispatchUpdateNotifications(
                    actor = actor,
                    moduleName = "Daily KM Approval",
                    adminTitle = "Daily KM ${updated.status}: ${updated.officerName}",
                    adminMessage = "${actor.fullName} marked ${updated.officerName} (${updated.dateLabel}) as ${updated.status}.",
                    userTitle = "Daily KM ${updated.status}",
                    userMessage = "${actor.fullName} (${actor.role}) marked your ${updated.dateLabel} KM log as ${updated.status}" +
                        if (updated.reviewRemark.isNotBlank()) ": ${updated.reviewRemark}" else ".",
                    targetUserId = updated.userId,
                    targetOfficerName = updated.officerName
                )
            }
            onResult(res)
        }
    }

    fun reviewExpenseEntry(
        expenseId: String,
        action: String,
        remark: String = "",
        onResult: (Result<ExpenseEntryRecord>) -> Unit
    ) {
        val actor = profileState.value
        if (!RoleAccessGuard.canReviewPunchAndExpense(actor)) {
            onResult(Result.failure(SecurityException("Only Admin or ASM can approve or reject expenses.")))
            return
        }
        viewModelScope.launch(safeCoroutineHandler) {
            val res = formsRepository.reviewExpenseEntry(
                expenseId = expenseId,
                action = action,
                actorProfile = actor,
                remark = remark
            )
            res.onSuccess { updated ->
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
                dispatchUpdateNotifications(
                    actor = actor,
                    moduleName = "Expense Approval",
                    adminTitle = "Expense ${updated.status}: ${updated.officerName}",
                    adminMessage = "${actor.fullName} marked ${updated.officerName}'s ${updated.expenseCategory} claim (₹${updated.totalAmount.toInt()}) as ${updated.status}.",
                    userTitle = "Expense ${updated.status}",
                    userMessage = "${updated.expenseCategory} ₹${updated.totalAmount.toInt()} (${updated.dateLabel}) was marked ${updated.status}.",
                    targetUserId = updated.userId,
                    targetOfficerName = updated.officerName
                )
            }
            onResult(res)
        }
    }

    fun updateExpensePaymentStatus(
        expenseIds: List<String>,
        markPaid: Boolean,
        onResult: (Result<Int>) -> Unit
    ) {
        val actor = profileState.value
        if (!RoleAccessGuard.canReviewPunchAndExpense(actor)) {
            onResult(Result.failure(SecurityException("Only Admin or ASM can update expense payment status.")))
            return
        }
        viewModelScope.launch(safeCoroutineHandler) {
            val res = formsRepository.updateExpensePaymentStatus(
                expenseIds = expenseIds,
                markPaid = markPaid,
                actorProfile = actor
            )
            res.onSuccess { count ->
                if (count > 0) {
                    formsRepository.syncVaultBackup(appContext)
                    triggerBackgroundSync()
                }
            }
            onResult(res)
        }
    }

    fun submitOrder(
        dealerId: String = "",
        dealerName: String,
        dealerMobile: String = "",
        dealerVillage: String = "",
        items: List<OrderLineItem>,
        orderNotes: String = "",
        onResult: (Result<OrderRecord>) -> Unit
    ) {
        val actor = profileState.value
        val ownerUid = currentOwnerUid()
        viewModelScope.launch(safeCoroutineHandler) {
            val res = formsRepository.createAndSubmitOrder(
                actorProfile = actor,
                companyId = actor.companyId,
                ownerUid = ownerUid,
                dealerId = dealerId,
                dealerName = dealerName,
                dealerMobile = dealerMobile,
                dealerVillage = dealerVillage,
                items = items,
                orderNotes = orderNotes
            )
            res.onSuccess { saved ->
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
                dispatchUpdateNotifications(
                    actor = actor,
                    moduleName = "Orders",
                    adminTitle = "New Order ${saved.orderNo}: ${saved.dealerName}",
                    adminMessage = "${saved.officerName} submitted ${saved.orderNo} (₹${saved.totalAmount.toLong()}) for ASM/Owner approval.",
                    userTitle = "Order Submitted",
                    userMessage = "${saved.orderNo} for ${saved.dealerName} sent for approval.",
                    targetUserId = saved.userId,
                    targetOfficerName = saved.officerName
                )
            }
            onResult(res)
        }
    }

    fun updateOrder(
        orderId: String,
        dealerId: String = "",
        dealerName: String,
        dealerMobile: String = "",
        dealerVillage: String = "",
        items: List<OrderLineItem>,
        orderNotes: String = "",
        onResult: (Result<OrderRecord>) -> Unit
    ) {
        val actor = profileState.value
        viewModelScope.launch(safeCoroutineHandler) {
            val res = formsRepository.updateOrder(
                orderId = orderId,
                actorProfile = actor,
                dealerId = dealerId,
                dealerName = dealerName,
                dealerMobile = dealerMobile,
                dealerVillage = dealerVillage,
                items = items,
                orderNotes = orderNotes
            )
            res.onSuccess { updated ->
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
                dispatchUpdateNotifications(
                    actor = actor,
                    moduleName = "Orders",
                    adminTitle = "Order Updated: ${updated.orderNo}",
                    adminMessage = "${actor.fullName} edited ${updated.orderNo} (${updated.dealerName}, ₹${updated.totalAmount.toLong()}).",
                    userTitle = "Order Updated: ${updated.orderNo}",
                    userMessage = "${updated.orderNo} for ${updated.dealerName} was updated.",
                    targetUserId = updated.userId,
                    targetOfficerName = updated.officerName
                )
            }
            onResult(res)
        }
    }

    fun advanceOrderStage(
        orderId: String,
        nextStatus: String,
        packingBoxes: Int = 0,
        packingWeightKg: Double = 0.0,
        packingNotes: String = "",
        lrDocketNo: String = "",
        transporterName: String = "",
        vehicleNo: String = "",
        dispatchNotes: String = "",
        deliveredToName: String = "",
        deliveryNotes: String = "",
        remark: String = "",
        onResult: (Result<OrderRecord>) -> Unit
    ) {
        val actor = profileState.value
        viewModelScope.launch(safeCoroutineHandler) {
            val res = formsRepository.advanceOrderStage(
                orderId = orderId,
                nextStatus = nextStatus,
                actorProfile = actor,
                packingBoxes = packingBoxes,
                packingWeightKg = packingWeightKg,
                packingNotes = packingNotes,
                lrDocketNo = lrDocketNo,
                transporterName = transporterName,
                vehicleNo = vehicleNo,
                dispatchNotes = dispatchNotes,
                deliveredToName = deliveredToName,
                deliveryNotes = deliveryNotes,
                remark = remark
            )
            res.onSuccess { updated ->
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
                dispatchUpdateNotifications(
                    actor = actor,
                    moduleName = "Orders",
                    adminTitle = "${updated.orderNo} -> ${updated.status}",
                    adminMessage = "${actor.fullName} updated ${updated.orderNo} (${updated.dealerName}) to ${updated.status}.",
                    userTitle = "Order ${updated.orderNo}: ${updated.status}",
                    userMessage = "Your order ${updated.orderNo} for ${updated.dealerName} is now ${updated.status}.",
                    targetUserId = updated.userId,
                    targetOfficerName = updated.officerName
                )
            }
            onResult(res)
        }
    }

    fun deleteOrder(orderId: String, onResult: (Result<Unit>) -> Unit = {}) {
        val actor = profileState.value
        viewModelScope.launch(safeCoroutineHandler) {
            val res = formsRepository.deleteOrder(orderId, actor)
            res.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
            }
            onResult(res)
        }
    }

    fun saveIndependentLocationPin(
        pin: IndependentLocationPinRecord,
        onResult: (Result<IndependentLocationPinRecord>) -> Unit
    ) {
        val actor = profileState.value
        val ownerUid = currentOwnerUid()
        viewModelScope.launch(safeCoroutineHandler) {
            val enriched = pin.copy(
                userId = pin.userId.ifBlank { actor.loggedInUserId.ifBlank { "owner_${actor.companyId}" } },
                capturedByName = pin.capturedByName.ifBlank { actor.fullName },
                capturedByDesignation = pin.capturedByDesignation.ifBlank { actor.role }
            )
            val res = formsRepository.saveIndependentLocationPin(
                pin = enriched,
                actorName = actor.fullName,
                ownerUid = ownerUid
            )
            res.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
            }
            onResult(res)
        }
    }

    fun deleteIndependentLocationPin(id: String, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch(safeCoroutineHandler) {
            val res = formsRepository.deleteIndependentLocationPin(id)
            res.onSuccess {
                formsRepository.syncVaultBackup(appContext)
                triggerBackgroundSync()
            }
            onResult(res)
        }
    }

    fun captureAndBroadcastLiveLocation(onDone: (Result<com.example.util.CapturedGpsLocation>) -> Unit = {}) {
        val actor = profileState.value
        if (!actor.isAuthenticated) return
        viewModelScope.launch(safeCoroutineHandler) {
            val locRes = LocationCaptureHelper.captureCurrentLocation(appContext)
            locRes.onSuccess { captured ->
                val userKey = actor.loggedInUserId.ifBlank {
                    "owner_${actor.companyId.ifBlank { "default" }}"
                }
                formsRepository.upsertUserLiveLocation(
                    UserLiveLocationRecord(
                        userId = userKey,
                        fullName = actor.fullName.ifBlank { "User" },
                        designation = actor.role.ifBlank { if (actor.isAdmin) "Owner" else "Officer" },
                        latitude = captured.latitude,
                        longitude = captured.longitude,
                        accuracyMeters = captured.accuracyMeters,
                        addressHint = captured.addressHint,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
                triggerBackgroundSync()
            }
            onDone(locRes)
        }
    }

    fun verifyOwnerLocationPassword(rawPassword: String, onVerified: (Boolean) -> Unit) {
        val profile = profileState.value
        if (!OperationsAccessHelper.isHiddenLocationOwner(profile)) {
            onVerified(false)
            return
        }
        viewModelScope.launch(safeCoroutineHandler) {
            val ok = withContext(Dispatchers.IO) {
                repository.verifyCurrentOwnerPassword(rawPassword)
            }
            onVerified(ok)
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
