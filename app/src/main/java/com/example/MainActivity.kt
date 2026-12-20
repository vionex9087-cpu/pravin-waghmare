package com.example

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.BlackwormDatabase
import com.example.data.DealerCodeGenerator
import com.example.data.DealerFormRecord
import com.example.data.DesignationCatalog
import com.example.data.EmployeeCodeGenerator
import com.example.data.FormsRepository
import com.example.data.OperationsAccessHelper
import com.example.data.OutstandingItemRecord
import com.example.data.RoleAccessGuard
import com.example.data.TargetSheet
import com.example.data.TargetSheetRepository
import com.example.data.TravelingSheetRecord
import com.example.data.UserFormRecord
import com.example.data.UserProfile
import com.example.data.UserProfileStore
import com.example.ui.components.LocalCompanyLogoPath
import com.example.ui.components.LocalCompanyProfile
import com.example.ui.model.BottomNavTab
import com.example.ui.model.DashboardModule
import com.example.ui.screens.CollectionsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DealerFormSheetScreen
import com.example.ui.screens.DealerListScreen
import com.example.ui.screens.LocationMappingScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.ModuleScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.OrdersScreen
import com.example.ui.screens.OutstandingListScreen
import com.example.ui.screens.OwnerLiveLocationScreen
import com.example.ui.screens.PriceListScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SchemesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SyncCenterScreen
import com.example.ui.screens.TargetSheetFormScreen
import com.example.ui.screens.TargetSheetListScreen
import com.example.ui.screens.TravelingListScreen
import com.example.ui.screens.TravelingSheetFormScreen
import com.example.ui.screens.UserFormSheetScreen
import com.example.ui.screens.UserManagementScreen
import com.example.ui.theme.BlackwormAgritechTheme
import com.example.ui.theme.BrandCrimson
import com.example.ui.viewmodel.AppUserViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.LocationCaptureHelper
import com.example.util.NetworkMonitor
import com.example.util.configureAppCheck
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking

object NavRoutes {
    const val DASHBOARD = "dashboard"
    const val SETTINGS = "settings"
    const val TARGET_SHEET_LIST = "target_sheets"
    const val TARGET_SHEET_FORM = "target_sheet_form?sheetId={sheetId}"
    const val USER_FORM_LIST = "user_forms"
    const val USER_FORM_SHEET = "user_form_sheet?formId={formId}"
    const val DEALER_LIST = "dealer_forms"
    const val DEALER_FORM_SHEET = "dealer_form_sheet?dealerId={dealerId}"
    const val TRAVELING_LIST = "traveling_sheets"
    const val TRAVELING_FORM = "traveling_form?travelId={travelId}"
    const val PRICE_LIST = "price_list"
    const val SCHEMES = "schemes"
    const val OUTSTANDING = "outstanding"
    const val COLLECTIONS = "collections"
    const val ORDERS = "orders"
    const val LOCATION_MAPPING = "location_mapping"
    const val REPORTS = "reports"
    const val OWNER_LIVE_LOCATION = "owner_live_location"
    const val SYNC_CENTER = "sync_center"
    const val NOTIFICATIONS = "notifications"
    const val TODO_LIST = "todo_list"
    const val MY_PROFILE_FORM = "my_profile_form"
    const val MODULE = "module/{moduleId}"

    fun targetSheetFormRoute(sheetId: String? = null): String {
        return if (sheetId.isNullOrBlank()) "target_sheet_form"
        else "target_sheet_form?sheetId=$sheetId"
    }

    fun userFormSheetRoute(formId: String? = null): String {
        return if (formId.isNullOrBlank()) "user_form_sheet"
        else "user_form_sheet?formId=$formId"
    }

    fun dealerFormSheetRoute(dealerId: String? = null): String {
        return if (dealerId.isNullOrBlank()) "dealer_form_sheet"
        else "dealer_form_sheet?dealerId=$dealerId"
    }

    fun travelingFormRoute(travelId: String? = null): String {
        return if (travelId.isNullOrBlank()) "traveling_form"
        else "traveling_form?travelId=$travelId"
    }

    fun moduleRoute(module: DashboardModule): String = "module/${module.id}"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { configureAppCheck(this, intent) }
        runCatching { enableEdgeToEdge() }
        setContent {
            StartupRecoveryGate()
        }
    }
}

@Composable
private fun StartupRecoveryGate() {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences(BlackwormApplication.PREFS_NAME, Context.MODE_PRIVATE)
    }
    var needsRecovery by remember {
        mutableStateOf(prefs.getInt(BlackwormApplication.KEY_STARTUP_CRASH_COUNT, 0) >= 2)
    }
    val lastCrashMsg = remember {
        prefs.getString(BlackwormApplication.KEY_LAST_CRASH_MSG, "").orEmpty()
    }

    if (needsRecovery) {
        BlackwormAgritechTheme(darkTheme = false) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 440.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Safe Recovery Mode",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "The app closed unexpectedly on the previous launch. Your saved data is safe.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (lastCrashMsg.isNotBlank()) {
                            Text(
                                text = lastCrashMsg,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                        Button(
                            onClick = {
                                runCatching {
                                    context.cacheDir?.deleteRecursively()
                                    context.codeCacheDir?.deleteRecursively()
                                }
                                BlackwormApplication.markCleanBoot(context.applicationContext)
                                needsRecovery = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("startup_recovery_continue_button")
                        ) {
                            Text("Clear Temp Cache & Open App", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.cacheDir?.deleteRecursively()
                                    context.codeCacheDir?.deleteRecursively()
                                    runBlocking {
                                        UserProfileStore(context.applicationContext).logout()
                                    }
                                }
                                BlackwormApplication.markCleanBoot(context.applicationContext)
                                needsRecovery = false
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("startup_recovery_reset_session_button")
                        ) {
                            Text("Reset Login Session & Open App", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    } else {
        AppRoot()
    }
}

@Composable
private fun AppRoot() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        delay(6_000L)
        BlackwormApplication.markCleanBoot(context.applicationContext)
    }

    val viewModel: AppUserViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val database = BlackwormDatabase.getInstance(app)
                val profileStore = UserProfileStore(app)
                val repository = TargetSheetRepository(
                    dao = database.targetSheetDao(),
                    profileStore = profileStore
                )
                val formsRepository = FormsRepository(
                    userFormDao = database.userFormDao(),
                    dealerFormDao = database.dealerFormDao(),
                    travelingSheetDao = database.travelingSheetDao(),
                    targetSheetDao = database.targetSheetDao(),
                    appNotificationDao = database.appNotificationDao(),
                    priceListDao = database.priceListDao(),
                    outstandingDao = database.outstandingDao(),
                    syncConflictDao = database.syncConflictDao(),
                    collectionReceiptDao = database.collectionReceiptDao(),
                    dailyPunchLogDao = database.dailyPunchLogDao(),
                    approvalHistoryDao = database.approvalHistoryDao(),
                    independentLocationPinDao = database.independentLocationPinDao(),
                    userLiveLocationDao = database.userLiveLocationDao(),
                    expenseEntryDao = database.expenseEntryDao(),
                    orderDao = database.orderDao(),
                    context = app.applicationContext
                )
                AppUserViewModel(
                    appContext = app.applicationContext,
                    repository = repository,
                    formsRepository = formsRepository,
                    database = database,
                    profileStore = profileStore,
                    networkMonitor = NetworkMonitor(app.applicationContext)
                )
            }
        }
    )

    val userProfile by viewModel.profileState.collectAsStateWithLifecycle()
    val sheetsState by viewModel.targetSheetsState.collectAsStateWithLifecycle()
    val userFormsState by viewModel.userFormsState.collectAsStateWithLifecycle()
    val dealerFormsState by viewModel.dealerFormsState.collectAsStateWithLifecycle()
    val travelingSheetsState by viewModel.travelingSheetsState.collectAsStateWithLifecycle()
    val priceListState by viewModel.priceListState.collectAsStateWithLifecycle()
    val outstandingItemsState by viewModel.outstandingItemsState.collectAsStateWithLifecycle()
    val syncOverview by viewModel.syncOverviewState.collectAsStateWithLifecycle()
    val syncItems by viewModel.syncItemsSummaryState.collectAsStateWithLifecycle()
    val syncConflicts by viewModel.syncConflictsState.collectAsStateWithLifecycle()
    val backupStats by viewModel.backupStatsState.collectAsStateWithLifecycle()
    val cloudSnapshots by viewModel.cloudSnapshotsState.collectAsStateWithLifecycle()
    val restoreTestReport by viewModel.restoreTestReportState.collectAsStateWithLifecycle()
    val visibleNotifications by viewModel.visibleNotificationsState.collectAsStateWithLifecycle()
    val collectionReceipts by viewModel.collectionReceiptsState.collectAsStateWithLifecycle()
    val dailyPunchLogs by viewModel.dailyPunchLogsState.collectAsStateWithLifecycle()
    val approvalHistory by viewModel.approvalHistoryState.collectAsStateWithLifecycle()
    val independentLocationPins by viewModel.independentLocationPinsState.collectAsStateWithLifecycle()
    val userLiveLocations by viewModel.userLiveLocationsState.collectAsStateWithLifecycle()
    val expenseEntries by viewModel.expenseEntriesState.collectAsStateWithLifecycle()
    val orders by viewModel.ordersState.collectAsStateWithLifecycle()
    val profileUpdateRequests by viewModel.profileUpdateRequestsState.collectAsStateWithLifecycle()
    val unreadNotificationCount = visibleNotifications.count { !it.isRead }

    LaunchedEffect(userProfile.isAuthenticated, userProfile.loggedInUserId) {
        if (userProfile.isAuthenticated && LocationCaptureHelper.hasLocationPermission(context)) {
            viewModel.captureAndBroadcastLiveLocation()
        }
    }

    val scopedDealerFormsState: UiState<List<DealerFormRecord>> = if (userProfile.isAdmin) {
        dealerFormsState
    } else {
        when (val s = dealerFormsState) {
            is UiState.Success -> UiState.Success(
                s.data.filter { dealer ->
                    (userProfile.loggedInUserId.isNotBlank() && dealer.userId == userProfile.loggedInUserId) ||
                        (userProfile.fullName.isNotBlank() && dealer.officerName.equals(userProfile.fullName, ignoreCase = true))
                }
            )
            else -> s
        }
    }

    val managedDealersForUser = (scopedDealerFormsState as? UiState.Success)?.data.orEmpty()
    val scopedOutstandingState: UiState<List<OutstandingItemRecord>> = if (userProfile.isAdmin) {
        outstandingItemsState
    } else {
        when (val s = outstandingItemsState) {
            is UiState.Success -> UiState.Success(
                com.example.data.OutstandingDealerMatcher.filterForUser(
                    allItems = s.data,
                    managedDealers = managedDealersForUser,
                    userProfile = userProfile
                )
            )
            else -> s
        }
    }

    val adminOrOwnerIds = remember(userFormsState) {
        ((userFormsState as? UiState.Success)?.data.orEmpty())
            .filter { com.example.data.OperationsAccessHelper.isExcludedFromReports(it) }
            .map { it.id.trim() }
            .filter { it.isNotBlank() }
            .toSet()
    }
    val adminOrOwnerNames = remember(userFormsState) {
        ((userFormsState as? UiState.Success)?.data.orEmpty())
            .filter { com.example.data.OperationsAccessHelper.isExcludedFromReports(it) }
            .map { com.example.data.OperationsAccessHelper.normalizeNameForMatch(it.fullName) }
            .filter { it.isNotBlank() }
            .toSet()
    }

    val scopedTargetSheetsState: UiState<List<TargetSheet>> = when (val s = sheetsState) {
        is UiState.Success -> UiState.Success(
            s.data.filter { sheet ->
                val isExcludedAdmin = (sheet.userId.isNotBlank() && sheet.userId.trim() in adminOrOwnerIds) ||
                    com.example.data.OperationsAccessHelper.normalizeNameForMatch(sheet.officerName) in adminOrOwnerNames ||
                    com.example.data.OperationsAccessHelper.isAdminOrOwnerDesignation(sheet.officerName)
                if (userProfile.isAdmin) {
                    !isExcludedAdmin
                } else {
                    !isExcludedAdmin && (
                        (userProfile.loggedInUserId.isNotBlank() && sheet.userId == userProfile.loggedInUserId) ||
                            sheet.officerName.equals(userProfile.fullName, ignoreCase = true)
                        )
                }
            }
        )
        else -> s
    }

    val scopedTravelingSheetsState: UiState<List<TravelingSheetRecord>> = when (val s = travelingSheetsState) {
        is UiState.Success -> UiState.Success(
            s.data.filter { sheet ->
                val isExcludedAdmin = (sheet.userId.isNotBlank() && sheet.userId.trim() in adminOrOwnerIds) ||
                    com.example.data.OperationsAccessHelper.isAdminOrOwnerDesignation(sheet.designation) ||
                    com.example.data.OperationsAccessHelper.normalizeNameForMatch(sheet.officerName) in adminOrOwnerNames ||
                    com.example.data.OperationsAccessHelper.isAdminOrOwnerDesignation(sheet.officerName)
                if (userProfile.isAdmin) {
                    !isExcludedAdmin
                } else {
                    !isExcludedAdmin && (
                        (userProfile.loggedInUserId.isNotBlank() && sheet.userId == userProfile.loggedInUserId) ||
                            sheet.officerName.equals(userProfile.fullName, ignoreCase = true)
                        )
                }
            }
        )
        else -> s
    }

    val scopedUserFormsState: UiState<List<UserFormRecord>> = if (userProfile.isAdmin) {
        userFormsState
    } else {
        when (val s = userFormsState) {
            is UiState.Success -> UiState.Success(
                s.data.filter { user ->
                    val isAdminRecord = user.isOwnerAdmin || DesignationCatalog.isOwnerDesignation(user.designation)
                    val matchesSelf = if (userProfile.loggedInUserId.isNotBlank()) {
                        user.id == userProfile.loggedInUserId
                    } else {
                        userProfile.fullName.isNotBlank() && user.fullName.equals(userProfile.fullName, ignoreCase = true)
                    }
                    !isAdminRecord && matchesSelf
                }
            )
            else -> s
        }
    }

    CompositionLocalProvider(
        LocalCompanyLogoPath provides userProfile.companyLogoPath,
        LocalCompanyProfile provides userProfile.companyProfile
    ) {
        BlackwormAgritechTheme(darkTheme = userProfile.darkMode) {
            val allUsers = (userFormsState as? UiState.Success)?.data.orEmpty()

            if (!userProfile.isAuthenticated) {
                LoginScreen(
                    userProfile = userProfile,
                    onRegister = { ctx, fullName, mobile, email, dob, loginId, pass, confirmPass, companyName, linkCloud, onResult ->
                        viewModel.registerNewCompanyAndAdmin(
                            activityContext = ctx,
                            fullName = fullName,
                            mobileNumber = mobile,
                            emailId = email,
                            dateOfBirth = dob,
                            loginId = loginId,
                            password = pass,
                            confirmPassword = confirmPass,
                            companyName = companyName,
                            linkGoogleCloud = linkCloud,
                            onResult = onResult
                        )
                    },
                    onLogin = { ctx, id, pass, onResult ->
                        viewModel.loginWithCredentialsUnified(ctx, id, pass, onResult)
                    },
                    onForgotPassword = { ctx, loginOrEmail, mobile, dob, newPass, confirmPass, verifyGoogle, onResult ->
                        viewModel.resetPasswordWithVerification(
                            activityContext = ctx,
                            loginIdOrEmail = loginOrEmail,
                            mobileNumber = mobile,
                            dateOfBirth = dob,
                            newPassword = newPass,
                            confirmPassword = confirmPass,
                            verifyWithGoogle = verifyGoogle,
                            onResult = onResult
                        )
                    },
                    onSignInWithPhoneEmail = { ctx, onResult ->
                        viewModel.signInWithPhoneEmail(ctx, onResult)
                    }
                )
                return@BlackwormAgritechTheme
            }

            val navController = rememberNavController()
            val goToDashboard = {
                if (!navController.popBackStack(NavRoutes.DASHBOARD, inclusive = false)) {
                    navController.navigate(NavRoutes.DASHBOARD) {
                        popUpTo(0) { inclusive = true }
                        launchSingleTop = true
                    }
                }
                Unit
            }
            val popBackSafely: (String) -> Unit = { expectedRoute ->
                val current = navController.currentDestination?.route
                if (current == expectedRoute && current != NavRoutes.DASHBOARD) {
                    if (!navController.popBackStack()) {
                        goToDashboard()
                    }
                }
            }

            val handleBottomTab: (BottomNavTab) -> Unit = { tab ->
                val linked = tab.linkedModule
                if (linked != null && !userProfile.canAccessModule(linked)) {
                    navController.navigate(NavRoutes.moduleRoute(linked)) {
                        popUpTo(NavRoutes.DASHBOARD) { inclusive = false }
                        launchSingleTop = true
                    }
                } else {
                    when (tab) {
                        BottomNavTab.DASHBOARD -> {
                            navController.popBackStack(NavRoutes.DASHBOARD, inclusive = false)
                        }
                        BottomNavTab.TARGET_SHEET -> {
                            navController.navigate(NavRoutes.targetSheetFormRoute()) {
                                popUpTo(NavRoutes.DASHBOARD) { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                        BottomNavTab.DEALER_MANAGEMENT -> {
                            navController.navigate(NavRoutes.DEALER_LIST) {
                                popUpTo(NavRoutes.DASHBOARD) { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                        BottomNavTab.TRAVELING -> {
                            navController.navigate(NavRoutes.travelingFormRoute()) {
                                popUpTo(NavRoutes.DASHBOARD) { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                        BottomNavTab.COLLECTIONS -> {
                            navController.navigate(NavRoutes.COLLECTIONS) {
                                popUpTo(NavRoutes.DASHBOARD) { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                        else -> {
                            val module = linked ?: DashboardModule.REPORTS
                            val targetRoute = when (module) {
                                DashboardModule.ORDERS -> NavRoutes.ORDERS
                                DashboardModule.SCHEMES -> NavRoutes.SCHEMES
                                DashboardModule.REPORTS -> NavRoutes.REPORTS
                                DashboardModule.LOCATION_MAPPING -> NavRoutes.LOCATION_MAPPING
                                else -> NavRoutes.moduleRoute(module)
                            }
                            navController.navigate(targetRoute) {
                                popUpTo(NavRoutes.DASHBOARD) { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                    }
                }
            }

            NavHost(
                navController = navController,
                startDestination = NavRoutes.DASHBOARD,
                enterTransition = { EnterTransition.None },
                exitTransition = { ExitTransition.None },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { ExitTransition.None }
            ) {
                composable(NavRoutes.DASHBOARD) {
                    val scopedPunchLogs = remember(dailyPunchLogs, userProfile) {
                        if (userProfile.isAdmin || RoleAccessGuard.canReviewPunchAndExpense(userProfile)) {
                            dailyPunchLogs
                        } else {
                            dailyPunchLogs.filter { log ->
                                (userProfile.loggedInUserId.isNotBlank() && log.userId == userProfile.loggedInUserId) ||
                                    OperationsAccessHelper.normalizeNameForMatch(log.officerName) ==
                                    OperationsAccessHelper.normalizeNameForMatch(userProfile.fullName)
                            }
                        }
                    }
                    val scopedExpenses = remember(expenseEntries, userProfile) {
                        if (userProfile.isAdmin || RoleAccessGuard.canReviewPunchAndExpense(userProfile)) {
                            expenseEntries
                        } else {
                            expenseEntries.filter { exp ->
                                (userProfile.loggedInUserId.isNotBlank() && exp.userId == userProfile.loggedInUserId) ||
                                    OperationsAccessHelper.normalizeNameForMatch(exp.officerName) ==
                                    OperationsAccessHelper.normalizeNameForMatch(userProfile.fullName)
                            }
                        }
                    }
                    DashboardScreen(
                        userProfile = userProfile,
                        unreadNotificationCount = unreadNotificationCount,
                        syncOverview = syncOverview,
                        dailyPunchLogs = scopedPunchLogs,
                        approvalHistory = approvalHistory,
                        onPunchInOpeningKm = { km, photo, route, lat, lng, cb ->
                            viewModel.punchInOpeningKm(km, photo, route, lat, lng, cb)
                        },
                        onPunchOutClosingKm = { closingKm, photo, route, travelExp, otherExp, billPhoto, lat, lng, openFallback, cb ->
                            viewModel.punchOutClosingKm(closingKm, photo, route, travelExp, otherExp, billPhoto, lat, lng, openFallback, onResult = cb)
                        },
                        onReviewDailyPunchLog = { id, action, remark, cb ->
                            viewModel.reviewDailyPunchLog(id, action, remark, cb)
                        },
                        onVerifyOwnerLocationPassword = { pass, cb ->
                            viewModel.verifyOwnerLocationPassword(pass, cb)
                        },
                        onVerifyOwnerLocationMobile = { entered, cb ->
                            val cleanEntered = entered.filter { it.isDigit() }.takeLast(10)
                            val ownerMobiles = buildSet {
                                val profileDigits = userProfile.ownerMobile.filter { it.isDigit() }.takeLast(10)
                                if (profileDigits.length >= 10) add(profileDigits)
                                val normOwnerName = OperationsAccessHelper.normalizeNameForMatch(userProfile.fullName)
                                allUsers.filter {
                                    (userProfile.loggedInUserId.isNotBlank() && it.id == userProfile.loggedInUserId) ||
                                        OperationsAccessHelper.normalizeNameForMatch(it.fullName) == normOwnerName
                                }.forEach { u ->
                                    val m1 = u.mobileNo.filter { it.isDigit() }.takeLast(10)
                                    val m2 = u.altWhatsapp.filter { it.isDigit() }.takeLast(10)
                                    if (m1.length >= 10) add(m1)
                                    if (m2.length >= 10) add(m2)
                                }
                            }
                            cb(cleanEntered.length >= 10 && cleanEntered in ownerMobiles)
                        },
                        onOpenHiddenLocation = {
                            navController.navigate(NavRoutes.OWNER_LIVE_LOCATION)
                        },
                        currentUserRecord = allUsers.firstOrNull { u ->
                            (userProfile.loggedInUserId.isNotBlank() && u.id == userProfile.loggedInUserId) ||
                                (userProfile.fullName.isNotBlank() && u.fullName.equals(userProfile.fullName, ignoreCase = true))
                        },
                        profileUpdateRequests = profileUpdateRequests,
                        onSubmitProfileUpdateRequest = { req, cb ->
                            viewModel.submitProfileUpdateRequest(req, cb)
                        },
                        onModuleClick = { module ->
                            if (!userProfile.canAccessModule(module)) {
                                navController.navigate(NavRoutes.moduleRoute(module))
                            } else {
                                when (module) {
                                    DashboardModule.SETTINGS -> navController.navigate(NavRoutes.SETTINGS)
                                    DashboardModule.USER_FORM -> navController.navigate(NavRoutes.USER_FORM_LIST)
                                    DashboardModule.DEALER_MANAGEMENT -> navController.navigate(NavRoutes.DEALER_LIST)
                                    DashboardModule.TRAVELING -> navController.navigate(NavRoutes.travelingFormRoute())
                                    DashboardModule.TARGET_SHEET -> navController.navigate(NavRoutes.targetSheetFormRoute())
                                    DashboardModule.PRICE_LIST -> navController.navigate(NavRoutes.PRICE_LIST)
                                    DashboardModule.SCHEMES -> navController.navigate(NavRoutes.SCHEMES)
                                    DashboardModule.OUTSTANDING -> navController.navigate(NavRoutes.OUTSTANDING)
                                    DashboardModule.COLLECTIONS -> navController.navigate(NavRoutes.COLLECTIONS)
                                    DashboardModule.ORDERS -> navController.navigate(NavRoutes.ORDERS)
                                    DashboardModule.LOCATION_MAPPING -> navController.navigate(NavRoutes.LOCATION_MAPPING)
                                    DashboardModule.REPORTS -> navController.navigate(NavRoutes.REPORTS)
                                    else -> navController.navigate(NavRoutes.moduleRoute(module))
                                }
                            }
                        },
                        onSelectBottomTab = handleBottomTab,
                        onUserBannerClick = { navController.navigate(NavRoutes.SETTINGS) },
                        onNotificationsClick = { navController.navigate(NavRoutes.NOTIFICATIONS) },
                        onOpenSyncCenter = { navController.navigate(NavRoutes.SYNC_CENTER) },
                        expenseEntries = scopedExpenses,
                        onPunchOutWithPolicy = { closingKm, photo, route, travelExp, otherExp, billPhoto, lat, lng, openFallback, workDateOverride, expType, cb ->
                            viewModel.punchOutClosingKm(
                                closingKm = closingKm,
                                closingPhotoPath = photo,
                                routePlaces = route,
                                travelExpenseAmount = travelExp,
                                otherExpenseAmount = otherExp,
                                billPhotoPath = billPhoto,
                                lat = lat,
                                lng = lng,
                                openingKmFallback = openFallback,
                                workDateKeyOverride = workDateOverride,
                                expenseType = expType,
                                onResult = cb
                            )
                        },
                        onRequestMissedPunchUnlock = { logId, reason, cb ->
                            viewModel.requestMissedPunchUnlock(logId, reason, cb)
                        },
                        onReviewExpenseEntry = { expId, action, remark, cb ->
                            viewModel.reviewExpenseEntry(expId, action, remark, cb)
                        },
                        onOpenTodoList = { navController.navigate(NavRoutes.TODO_LIST) },
                        onOpenMyProfileForm = { navController.navigate(NavRoutes.MY_PROFILE_FORM) },
                        onLogoutClick = { viewModel.logout() }
                    )
                }

                composable(NavRoutes.TARGET_SHEET_LIST) {
                    RequireModuleAccess(userProfile, DashboardModule.TARGET_SHEET, goToDashboard) {
                        TargetSheetListScreen(
                            userProfile = userProfile,
                            sheetsState = scopedTargetSheetsState,
                            onBack = { popBackSafely(NavRoutes.TARGET_SHEET_LIST) },
                            onCreateSheet = {
                                navController.navigate(NavRoutes.targetSheetFormRoute())
                            },
                            onOpenSheet = { sheet ->
                                navController.navigate(NavRoutes.targetSheetFormRoute(sheet.id))
                            },
                            onDeleteSheet = { sheetId, onResult ->
                                viewModel.deleteTargetSheet(sheetId, onResult)
                            },
                            onSelectBottomTab = handleBottomTab
                        )
                    }
                }

                composable(
                    route = NavRoutes.TARGET_SHEET_FORM,
                    arguments = listOf(
                        navArgument("sheetId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    )
                ) { backStackEntry ->
                    RequireModuleAccess(userProfile, DashboardModule.TARGET_SHEET, goToDashboard) {
                        val sheetId = backStackEntry.arguments?.getString("sheetId")
                        val allSheetsList = (sheetsState as? UiState.Success)?.data.orEmpty()
                        val scopedSheets = (scopedTargetSheetsState as? UiState.Success)?.data.orEmpty()
                        val firstNonOwnerUser = allUsers.firstOrNull { !OperationsAccessHelper.isOwnerRecord(it) && it.fullName.isNotBlank() }
                        val initialSheet = (if (sheetId == com.example.data.CompanyTargetAggregator.COMPANY_SHEET_ID && userProfile.isAdmin) {
                            com.example.data.CompanyTargetAggregator.build(
                                allSheets = allSheetsList,
                                allUsers = allUsers,
                                yearLabel = allSheetsList.firstOrNull()?.yearLabel ?: "2026-27"
                            )
                        } else if (!sheetId.isNullOrBlank()) {
                            val pool = if (userProfile.isAdmin) allSheetsList else scopedSheets
                            pool.firstOrNull { it.id == sheetId }
                        } else if (userProfile.isAdmin && firstNonOwnerUser != null) {
                            allSheetsList.firstOrNull { sheet ->
                                sheet.userId == firstNonOwnerUser.id ||
                                    sheet.officerName.equals(firstNonOwnerUser.fullName, ignoreCase = true)
                            } ?: TargetSheet(
                                userId = firstNonOwnerUser.id,
                                officerName = firstNonOwnerUser.fullName,
                                centerHq = firstNonOwnerUser.centerHq.ifBlank { firstNonOwnerUser.villageCity }
                            )
                        } else {
                            allSheetsList.firstOrNull { sheet ->
                                if (userProfile.loggedInUserId.isNotBlank()) {
                                    sheet.userId == userProfile.loggedInUserId ||
                                        sheet.officerName.equals(userProfile.fullName, ignoreCase = true)
                                } else {
                                    sheet.userId.isBlank() && (
                                        sheet.officerName.equals(userProfile.fullName, ignoreCase = true) ||
                                            userProfile.fullName.isBlank()
                                        )
                                }
                            } ?: if (!userProfile.isAdmin) scopedSheets.firstOrNull() else null
                        }) ?: TargetSheet(
                            userId = if (userProfile.isAdmin) "" else userProfile.loggedInUserId,
                            officerName = if (userProfile.isAdmin) "" else userProfile.fullName
                        )

                        TargetSheetFormScreen(
                            initialSheet = initialSheet,
                            defaultOfficerName = userProfile.fullName,
                            isAdmin = userProfile.isAdmin,
                            users = if (userProfile.isAdmin) allUsers else emptyList(),
                            allSheets = if (userProfile.isAdmin) allSheetsList else scopedSheets,
                            onOpenAllSheets = if (userProfile.isAdmin) {
                                { navController.navigate(NavRoutes.TARGET_SHEET_LIST) }
                            } else null,
                            onBack = { popBackSafely(NavRoutes.TARGET_SHEET_FORM) },
                            onSave = { sheet, onResult ->
                                viewModel.saveTargetSheet(sheet, onResult)
                            }
                        )
                    }
                }

                composable(NavRoutes.USER_FORM_LIST) {
                    RequireModuleAccess(userProfile, DashboardModule.USER_FORM, goToDashboard) {
                        UserManagementScreen(
                            isAdmin = userProfile.isAdmin,
                            allowedModuleIds = userProfile.allowedModuleIds,
                            formsState = scopedUserFormsState,
                            syncOverview = syncOverview,
                            onOpenSyncCenter = { navController.navigate(NavRoutes.SYNC_CENTER) },
                            onBack = { popBackSafely(NavRoutes.USER_FORM_LIST) },
                            onOpenFullProfileForm = { existing ->
                                if (userProfile.isAdmin || existing != null) {
                                    navController.navigate(NavRoutes.userFormSheetRoute(existing?.id))
                                }
                            },
                            onSelectBottomTab = handleBottomTab
                        )
                    }
                }

                composable(
                    route = NavRoutes.USER_FORM_SHEET,
                    arguments = listOf(
                        navArgument("formId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    )
                ) { backStackEntry ->
                    RequireModuleAccess(userProfile, DashboardModule.USER_FORM, goToDashboard) {
                        val formId = backStackEntry.arguments?.getString("formId")
                        val allFormsList = (userFormsState as? UiState.Success)?.data.orEmpty()
                        val scopedFormsList = (scopedUserFormsState as? UiState.Success)?.data.orEmpty()
                        val pool = if (userProfile.isAdmin) allFormsList else scopedFormsList
                        val nextPair = EmployeeCodeGenerator.generateNextCodePair(allFormsList)
                        val initialRecord = pool.firstOrNull { it.id == formId }
                            ?: if (userProfile.isAdmin) {
                                UserFormRecord(
                                    empCode = nextPair.first,
                                    autoCodeLabel = nextPair.second
                                )
                            } else {
                                scopedFormsList.firstOrNull()
                            }

                        if (initialRecord == null) {
                            LaunchedEffect(Unit) { popBackSafely(NavRoutes.USER_FORM_SHEET) }
                        } else {
                            UserFormSheetScreen(
                                initialRecord = initialRecord,
                                existingUsers = allFormsList,
                                isAdmin = userProfile.isAdmin,
                                onBack = { popBackSafely(NavRoutes.USER_FORM_SHEET) },
                                onDelete = if (userProfile.isAdmin && initialRecord.id.isNotBlank()) {
                                    {
                                        viewModel.deleteUserForm(initialRecord.id) { res ->
                                            if (res.isSuccess) {
                                                popBackSafely(NavRoutes.USER_FORM_SHEET)
                                            }
                                        }
                                    }
                                } else null,
                                onSave = { record, onResult ->
                                    viewModel.saveUserForm(record, onResult)
                                }
                            )
                        }
                    }
                }

                composable(NavRoutes.DEALER_LIST) {
                    RequireModuleAccess(userProfile, DashboardModule.DEALER_MANAGEMENT, goToDashboard) {
                        DealerListScreen(
                            userProfile = userProfile,
                            dealersState = scopedDealerFormsState,
                            users = if (userProfile.isAdmin) allUsers else emptyList(),
                            onBack = { popBackSafely(NavRoutes.DEALER_LIST) },
                            onCreateDealer = {
                                navController.navigate(NavRoutes.dealerFormSheetRoute())
                            },
                            onOpenDealer = { dealer ->
                                navController.navigate(NavRoutes.dealerFormSheetRoute(dealer.id))
                            },
                            onSelectBottomTab = handleBottomTab
                        )
                    }
                }

                composable(
                    route = NavRoutes.DEALER_FORM_SHEET,
                    arguments = listOf(
                        navArgument("dealerId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    )
                ) { backStackEntry ->
                    RequireModuleAccess(userProfile, DashboardModule.DEALER_MANAGEMENT, goToDashboard) {
                        val dealerId = backStackEntry.arguments?.getString("dealerId")
                        val allDealersList = (dealerFormsState as? UiState.Success)?.data.orEmpty()
                        val scopedDealersList = (scopedDealerFormsState as? UiState.Success)?.data.orEmpty()
                        val pool = if (userProfile.isAdmin) allDealersList else scopedDealersList
                        val nextSerial = DealerCodeGenerator.generateNextSerialCode(allDealersList)
                        val initialRecord = pool.firstOrNull { it.id == dealerId }
                            ?: DealerFormRecord(
                                userId = userProfile.loggedInUserId,
                                dealerCode = nextSerial,
                                officerName = userProfile.fullName
                            )

                        val allUsersList = (userFormsState as? UiState.Success)?.data.orEmpty()
                        val savedDistricts = allDealersList.map { it.district } + allUsersList.map { it.district }
                        val savedTalukas = allDealersList.map { it.taluka } + allUsersList.map { it.talukaTehsil }
                        val savedVillages = allDealersList.map { it.village.ifBlank { it.place } } + allUsersList.map { it.villageCity }

                        DealerFormSheetScreen(
                            initialRecord = initialRecord,
                            defaultOfficerName = userProfile.fullName,
                            savedDistricts = savedDistricts,
                            savedTalukas = savedTalukas,
                            savedVillages = savedVillages,
                            onBack = { popBackSafely(NavRoutes.DEALER_FORM_SHEET) },
                            onDelete = if (initialRecord.id.isNotBlank()) {
                                {
                                    viewModel.deleteDealerForm(initialRecord.id) { res ->
                                        if (res.isSuccess) {
                                            popBackSafely(NavRoutes.DEALER_FORM_SHEET)
                                        }
                                    }
                                }
                            } else null,
                            onSave = { record, onResult ->
                                viewModel.saveDealerForm(record, onResult)
                            }
                        )
                    }
                }

                composable(NavRoutes.TRAVELING_LIST) {
                    RequireModuleAccess(userProfile, DashboardModule.TRAVELING, goToDashboard) {
                        TravelingListScreen(
                            userProfile = userProfile,
                            sheetsState = scopedTravelingSheetsState,
                            onBack = { popBackSafely(NavRoutes.TRAVELING_LIST) },
                            onCreateSheet = {
                                navController.navigate(NavRoutes.travelingFormRoute())
                            },
                            onOpenSheet = { sheet ->
                                navController.navigate(NavRoutes.travelingFormRoute(sheet.id))
                            },
                            onDeleteSheet = { sheetId, onResult ->
                                viewModel.deleteTravelingSheet(sheetId, onResult)
                            },
                            onSelectBottomTab = handleBottomTab
                        )
                    }
                }

                composable(
                    route = NavRoutes.TRAVELING_FORM,
                    arguments = listOf(
                        navArgument("travelId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    )
                ) { backStackEntry ->
                    RequireModuleAccess(userProfile, DashboardModule.TRAVELING, goToDashboard) {
                        val travelId = backStackEntry.arguments?.getString("travelId")
                        val allSheetsList = (travelingSheetsState as? UiState.Success)?.data.orEmpty()
                        val scopedSheets = (scopedTravelingSheetsState as? UiState.Success)?.data.orEmpty()
                        val firstNonOwnerUser = allUsers.firstOrNull { !OperationsAccessHelper.isOwnerRecord(it) && it.fullName.isNotBlank() }
                        val initialRecord = (if (!travelId.isNullOrBlank()) {
                            val pool = if (userProfile.isAdmin) allSheetsList else scopedSheets
                            pool.firstOrNull { it.id == travelId }
                        } else if (userProfile.isAdmin && firstNonOwnerUser != null) {
                            allSheetsList.firstOrNull { sheet ->
                                sheet.userId == firstNonOwnerUser.id ||
                                    sheet.officerName.equals(firstNonOwnerUser.fullName, ignoreCase = true)
                            } ?: TravelingSheetRecord(
                                userId = firstNonOwnerUser.id,
                                officerName = firstNonOwnerUser.fullName,
                                designation = firstNonOwnerUser.designation.ifBlank { firstNonOwnerUser.systemRole }.uppercase()
                            )
                        } else {
                            allSheetsList.firstOrNull { sheet ->
                                if (userProfile.loggedInUserId.isNotBlank()) {
                                    sheet.userId == userProfile.loggedInUserId ||
                                        sheet.officerName.equals(userProfile.fullName, ignoreCase = true)
                                } else {
                                    sheet.userId.isBlank() && (
                                        sheet.officerName.equals(userProfile.fullName, ignoreCase = true) ||
                                            userProfile.fullName.isBlank()
                                        )
                                }
                            } ?: if (!userProfile.isAdmin) scopedSheets.firstOrNull() else null
                        }) ?: TravelingSheetRecord(
                            userId = if (userProfile.isAdmin) "" else userProfile.loggedInUserId,
                            officerName = if (userProfile.isAdmin) "" else userProfile.fullName,
                            designation = if (userProfile.isAdmin) "" else userProfile.role.uppercase()
                        )

                        TravelingSheetFormScreen(
                            initialRecord = initialRecord,
                            defaultOfficerName = userProfile.fullName,
                            defaultDesignation = userProfile.role,
                            isAdmin = userProfile.isAdmin,
                            users = if (userProfile.isAdmin) allUsers else emptyList(),
                            allSheets = if (userProfile.isAdmin) allSheetsList else scopedSheets,
                            onOpenAllSheets = if (userProfile.isAdmin) {
                                { navController.navigate(NavRoutes.TRAVELING_LIST) }
                            } else null,
                            onBack = { popBackSafely(NavRoutes.TRAVELING_FORM) },
                            onSave = { record, onResult ->
                                viewModel.saveTravelingSheet(record, onResult)
                            }
                        )
                    }
                }

                composable(NavRoutes.PRICE_LIST) {
                    RequireModuleAccess(userProfile, DashboardModule.PRICE_LIST, goToDashboard) {
                        PriceListScreen(
                            priceListState = priceListState,
                            syncOverview = syncOverview,
                            onBack = { popBackSafely(NavRoutes.PRICE_LIST) },
                            onOpenSyncCenter = { navController.navigate(NavRoutes.SYNC_CENTER) },
                            onSaveItem = { item, onResult -> viewModel.savePriceListItem(item, onResult) },
                            onSaveImportedBatch = { rows, onResult -> viewModel.saveImportedPriceList(rows, onResult) },
                            onDeleteItem = { id, onResult -> viewModel.deletePriceListItem(id, onResult) },
                            onSaveImportedBatchWithReplace = { rows, replaceAll, onResult ->
                                viewModel.saveImportedPriceList(
                                    rows = rows,
                                    onResult = onResult,
                                    replaceAllPrevious = replaceAll
                                )
                            }
                        )
                    }
                }

                composable(NavRoutes.SCHEMES) {
                    RequireModuleAccess(userProfile, DashboardModule.SCHEMES, goToDashboard) {
                        SchemesScreen(
                            priceListState = priceListState,
                            onBack = { popBackSafely(NavRoutes.SCHEMES) },
                            onOpenPriceList = {
                                navController.navigate(NavRoutes.PRICE_LIST) {
                                    launchSingleTop = true
                                }
                            }
                        )
                    }
                }

                composable(NavRoutes.OUTSTANDING) {
                    RequireModuleAccess(userProfile, DashboardModule.OUTSTANDING, goToDashboard) {
                        OutstandingListScreen(
                            outstandingState = scopedOutstandingState,
                            syncOverview = syncOverview,
                            onBack = { popBackSafely(NavRoutes.OUTSTANDING) },
                            onOpenSyncCenter = { navController.navigate(NavRoutes.SYNC_CENTER) },
                            onSaveItem = { item, onResult -> viewModel.saveOutstandingItem(item, onResult) },
                            onSaveImportedBatch = { rows, onResult -> viewModel.saveImportedOutstandingList(rows, onResult) },
                            onDeleteItem = { id, onResult -> viewModel.deleteOutstandingItem(id, onResult) },
                            onSaveImportedBatchWithReconcile = { rows, removeMissing, onResult ->
                                viewModel.saveImportedOutstandingList(
                                    rows = rows,
                                    onResult = onResult,
                                    removeMissingDealers = removeMissing
                                )
                            }
                        )
                    }
                }

                composable(NavRoutes.COLLECTIONS) {
                    RequireModuleAccess(userProfile, DashboardModule.COLLECTIONS, goToDashboard) {
                        val scopedReceipts = remember(collectionReceipts, userProfile) {
                            if (userProfile.isAdmin || OperationsAccessHelper.canReviewApprovals(userProfile)) {
                                collectionReceipts
                            } else {
                                collectionReceipts.filter { r ->
                                    (userProfile.loggedInUserId.isNotBlank() && r.userId == userProfile.loggedInUserId) ||
                                        OperationsAccessHelper.normalizeNameForMatch(r.collectedByName) ==
                                        OperationsAccessHelper.normalizeNameForMatch(userProfile.fullName)
                                }
                            }
                        }
                        CollectionsScreen(
                            userProfile = userProfile,
                            receipts = scopedReceipts,
                            outstandingState = scopedOutstandingState,
                            dealersState = scopedDealerFormsState,
                            onBack = { popBackSafely(NavRoutes.COLLECTIONS) },
                            onSaveReceipt = { receipt, onResult -> viewModel.saveCollectionReceipt(receipt, onResult) },
                            onDeleteReceipt = { id, onResult -> viewModel.deleteCollectionReceipt(id, onResult) }
                        )
                    }
                }

                composable(NavRoutes.LOCATION_MAPPING) {
                    RequireModuleAccess(userProfile, DashboardModule.LOCATION_MAPPING, goToDashboard) {
                        val scopedPins = remember(independentLocationPins, userProfile) {
                            if (userProfile.isAdmin || OperationsAccessHelper.canReviewApprovals(userProfile)) {
                                independentLocationPins
                            } else {
                                independentLocationPins.filter { p ->
                                    (userProfile.loggedInUserId.isNotBlank() && p.userId == userProfile.loggedInUserId) ||
                                        OperationsAccessHelper.normalizeNameForMatch(p.capturedByName) ==
                                        OperationsAccessHelper.normalizeNameForMatch(userProfile.fullName)
                                }
                            }
                        }
                        LocationMappingScreen(
                            userProfile = userProfile,
                            pins = scopedPins,
                            dealersState = scopedDealerFormsState,
                            onBack = { popBackSafely(NavRoutes.LOCATION_MAPPING) },
                            onSavePin = { pin, onResult -> viewModel.saveIndependentLocationPin(pin, onResult) },
                            onDeletePin = { id, onResult -> viewModel.deleteIndependentLocationPin(id, onResult) }
                        )
                    }
                }

                composable(NavRoutes.ORDERS) {
                    RequireModuleAccess(userProfile, DashboardModule.ORDERS, goToDashboard) {
                        val allDealers = (scopedDealerFormsState as? UiState.Success)?.data.orEmpty()
                        val allPriceItems = (priceListState as? UiState.Success)?.data.orEmpty()
                        val scopedOrders = remember(orders, userProfile) {
                            if (userProfile.isAdmin ||
                                RoleAccessGuard.canApproveOrders(userProfile) ||
                                RoleAccessGuard.canManageDispatch(userProfile)
                            ) {
                                orders
                            } else {
                                orders.filter { RoleAccessGuard.isOrderCreator(userProfile, it) }
                            }
                        }
                        OrdersScreen(
                            userProfile = userProfile,
                            orders = scopedOrders,
                            dealers = allDealers,
                            priceListItems = allPriceItems,
                            onBack = { popBackSafely(NavRoutes.ORDERS) },
                            onCreateOrder = { dealerId, dealerName, dealerMobile, dealerVillage, items, notes, cb ->
                                viewModel.submitOrder(dealerId, dealerName, dealerMobile, dealerVillage, items, notes, cb)
                            },
                            onUpdateOrder = { orderId, dealerId, dealerName, dealerMobile, dealerVillage, items, notes, cb ->
                                viewModel.updateOrder(orderId, dealerId, dealerName, dealerMobile, dealerVillage, items, notes, cb)
                            },
                            onAdvanceStage = { orderId, nextStatus, boxes, weightKg, packNotes, lrNo, transporter, vehicle, dispNotes, delTo, delNotes, remark, cb ->
                                viewModel.advanceOrderStage(
                                    orderId = orderId,
                                    nextStatus = nextStatus,
                                    packingBoxes = boxes,
                                    packingWeightKg = weightKg,
                                    packingNotes = packNotes,
                                    lrDocketNo = lrNo,
                                    transporterName = transporter,
                                    vehicleNo = vehicle,
                                    dispatchNotes = dispNotes,
                                    deliveredToName = delTo,
                                    deliveryNotes = delNotes,
                                    remark = remark,
                                    onResult = cb
                                )
                            },
                            onDeleteOrder = { orderId, cb ->
                                viewModel.deleteOrder(orderId, cb)
                            }
                        )
                    }
                }

                composable(NavRoutes.REPORTS) {
                    RequireModuleAccess(userProfile, DashboardModule.REPORTS, goToDashboard) {
                        val scopedPunches = remember(dailyPunchLogs, userProfile) {
                            if (userProfile.isAdmin || OperationsAccessHelper.canReviewApprovals(userProfile)) {
                                dailyPunchLogs
                            } else {
                                dailyPunchLogs.filter { l ->
                                    (userProfile.loggedInUserId.isNotBlank() && l.userId == userProfile.loggedInUserId) ||
                                        OperationsAccessHelper.normalizeNameForMatch(l.officerName) ==
                                        OperationsAccessHelper.normalizeNameForMatch(userProfile.fullName)
                                }
                            }
                        }
                        val scopedExpenses = remember(expenseEntries, userProfile) {
                            if (userProfile.isAdmin || RoleAccessGuard.canReviewPunchAndExpense(userProfile)) {
                                expenseEntries
                            } else {
                                expenseEntries.filter { exp ->
                                    (userProfile.loggedInUserId.isNotBlank() && exp.userId == userProfile.loggedInUserId) ||
                                        OperationsAccessHelper.normalizeNameForMatch(exp.officerName) ==
                                        OperationsAccessHelper.normalizeNameForMatch(userProfile.fullName)
                                }
                            }
                        }
                        ReportsScreen(
                            userProfile = userProfile,
                            punchLogs = scopedPunches,
                            travelingSheetsState = scopedTravelingSheetsState,
                            targetSheetsState = scopedTargetSheetsState,
                            users = allUsers,
                            onBack = { popBackSafely(NavRoutes.REPORTS) },
                            expenseEntries = scopedExpenses,
                            orders = orders,
                            collectionReceipts = collectionReceipts,
                            approvalHistory = approvalHistory,
                            onReviewDailyPunchLog = { id, action, remark, cb ->
                                viewModel.reviewDailyPunchLog(id, action, remark, cb)
                            },
                            onReviewExpenseEntry = { expId, action, remark, cb ->
                                viewModel.reviewExpenseEntry(expId, action, remark, cb)
                            },
                            onUpdateExpensePaymentStatus = { ids, markPaid, cb ->
                                viewModel.updateExpensePaymentStatus(ids, markPaid, cb)
                            }
                        )
                    }
                }

                composable(NavRoutes.OWNER_LIVE_LOCATION) {
                    OwnerLiveLocationScreen(
                        userProfile = userProfile,
                        liveLocations = userLiveLocations,
                        onRefreshMyLocation = { viewModel.captureAndBroadcastLiveLocation() },
                        onBack = { popBackSafely(NavRoutes.OWNER_LIVE_LOCATION) },
                        officers = allUsers,
                        punchLogs = dailyPunchLogs,
                        locationPins = independentLocationPins
                    )
                }

                composable(NavRoutes.SYNC_CENTER) {
                    LaunchedEffect(userProfile.isAdmin, syncOverview.isCloudLinked) {
                        viewModel.refreshBackupStats()
                        if (userProfile.isAdmin && syncOverview.isCloudLinked) {
                            viewModel.refreshCloudSnapshots()
                        }
                    }
                    SyncCenterScreen(
                        userProfile = userProfile,
                        syncOverview = syncOverview,
                        syncItems = syncItems,
                        conflicts = syncConflicts,
                        backupStats = backupStats,
                        cloudSnapshots = cloudSnapshots,
                        restoreTestReport = restoreTestReport,
                        onBack = { popBackSafely(NavRoutes.SYNC_CENTER) },
                        onSignInGoogle = { ctx, onResult -> viewModel.signInGoogleForSync(ctx, onResult) },
                        onUnlinkGoogle = { viewModel.unlinkGoogleSync() },
                        onSyncNow = { onResult -> viewModel.syncNow(onResult) },
                        onResolveConflict = { id, keepLocal, onResult ->
                            viewModel.resolveConflict(id, keepLocal, onResult)
                        },
                        onCreateCloudSnapshot = { onResult -> viewModel.createCloudSnapshotNow(onResult) },
                        onRestoreCloudSnapshot = { snapId, onResult ->
                            viewModel.restoreCloudSnapshot(snapId, onResult)
                        },
                        onExportEncryptedBackup = { uri, pass, onResult ->
                            viewModel.exportEncryptedBackup(uri, pass, onResult)
                        },
                        onImportEncryptedBackup = { uri, pass, onResult ->
                            viewModel.importEncryptedBackup(uri, pass, onResult)
                        },
                        onRunRestoreTest = { onResult ->
                            viewModel.runRestoreIntegrityTest(onResult)
                        }
                    )
                }

                composable(NavRoutes.SETTINGS) {
                    SettingsScreen(
                        userProfile = userProfile,
                        syncOverview = syncOverview,
                        onOpenSyncCenter = { navController.navigate(NavRoutes.SYNC_CENTER) },
                        onBack = { popBackSafely(NavRoutes.SETTINGS) },
                        onUpdateCompanyLogo = { path -> viewModel.updateCompanyLogoPath(path) },
                        onRevealAdminPassword = { onLoaded -> viewModel.getDecryptedOwnerPassword(onLoaded) },
                        onUpdateAdminProfile = { fullName, mobile, email, dob, loginId, newPass, onResult ->
                            viewModel.updateAdminPersonalProfile(
                                fullName = fullName,
                                mobileNumber = mobile,
                                emailId = email,
                                dateOfBirth = dob,
                                loginId = loginId,
                                newPassword = newPass,
                                onResult = onResult
                            )
                        },
                        onUpdateCompanyProfile = { info, onResult ->
                            viewModel.updateCompanyProfile(info, onResult)
                        },
                        onDeleteAccount = { currentPassword, onResult ->
                            viewModel.deleteAccountPermanently(currentPassword, onResult)
                        },
                        onLogout = { viewModel.logout() },
                        ownerRegisteredMobile = userProfile.ownerMobile,
                        onVerifyOwnerLocationMobile = { entered, cb ->
                            val cleanEntered = entered.filter { it.isDigit() }.takeLast(10)
                            val ownerMobiles = buildSet {
                                val profileDigits = userProfile.ownerMobile.filter { it.isDigit() }.takeLast(10)
                                if (profileDigits.length >= 10) add(profileDigits)
                                val normOwnerName = OperationsAccessHelper.normalizeNameForMatch(userProfile.fullName)
                                allUsers.filter {
                                    (userProfile.loggedInUserId.isNotBlank() && it.id == userProfile.loggedInUserId) ||
                                        OperationsAccessHelper.normalizeNameForMatch(it.fullName) == normOwnerName
                                }.forEach { u ->
                                    val m1 = u.mobileNo.filter { it.isDigit() }.takeLast(10)
                                    val m2 = u.altWhatsapp.filter { it.isDigit() }.takeLast(10)
                                    if (m1.length >= 10) add(m1)
                                    if (m2.length >= 10) add(m2)
                                }
                            }
                            cb(cleanEntered.length >= 10 && cleanEntered in ownerMobiles)
                        },
                        onOpenHiddenLocation = {
                            navController.navigate(NavRoutes.OWNER_LIVE_LOCATION)
                        },
                        currentUserRecord = allUsers.firstOrNull { u ->
                            (userProfile.loggedInUserId.isNotBlank() && u.id == userProfile.loggedInUserId) ||
                                (userProfile.fullName.isNotBlank() && u.fullName.equals(userProfile.fullName, ignoreCase = true))
                        },
                        profileUpdateRequests = profileUpdateRequests,
                        onSubmitProfileUpdateRequest = { req, cb ->
                            viewModel.submitProfileUpdateRequest(req, cb)
                        },
                        onReviewProfileUpdateRequest = { reqId, approve, remark, cb ->
                            viewModel.reviewProfileUpdateRequest(reqId, approve, remark, cb)
                        }
                    )
                }

                composable(NavRoutes.NOTIFICATIONS) {
                    NotificationsScreen(
                        notifications = visibleNotifications,
                        isAdmin = userProfile.isAdmin,
                        teamUsers = allUsers,
                        onSendNotice = { title, msg, target, onResult ->
                            viewModel.sendTeamNotice(title, msg, target, onResult)
                        },
                        onBack = { popBackSafely(NavRoutes.NOTIFICATIONS) },
                        onMarkRead = { notificationId -> viewModel.markNotificationRead(notificationId) },
                        onMarkAllRead = { viewModel.markAllNotificationsRead() },
                        onClearAll = { viewModel.clearNotifications() },
                        onOpenTask = { item ->
                            when {
                                item.id.startsWith("task_order_") -> navController.navigate(NavRoutes.ORDERS)
                                item.id.startsWith("task_profile_") -> navController.navigate(NavRoutes.SETTINGS)
                                item.id.startsWith("task_punch_") || item.id.startsWith("task_expense_") ->
                                    navController.navigate(NavRoutes.REPORTS)
                                else -> viewModel.markNotificationRead(item.id)
                            }
                        }
                    )
                }

                composable(NavRoutes.TODO_LIST) {
                    val todayKey = remember { com.example.data.OfficerTodoStore.todayKey() }
                    val todayPunches = remember(dailyPunchLogs, userProfile.loggedInUserId, todayKey) {
                        dailyPunchLogs.any {
                            (userProfile.loggedInUserId.isBlank() || it.userId == userProfile.loggedInUserId) &&
                                it.workDateKey == todayKey
                        }
                    }
                    val liveSnap = remember(todayPunches) {
                        com.example.data.LiveVerificationSnapshot(hasPunchToday = todayPunches)
                    }
                    com.example.ui.screens.OfficerTodoScreen(
                        userId = userProfile.loggedInUserId.ifBlank { userProfile.ownerLoginId },
                        userName = userProfile.fullName,
                        liveSnapshot = liveSnap,
                        onBack = { popBackSafely(NavRoutes.TODO_LIST) }
                    )
                }

                composable(NavRoutes.MY_PROFILE_FORM) {
                    val allFormsList = (userFormsState as? UiState.Success)?.data.orEmpty()
                    val selfRecord = allFormsList.firstOrNull { u ->
                        (userProfile.loggedInUserId.isNotBlank() && u.id == userProfile.loggedInUserId) ||
                            (userProfile.fullName.isNotBlank() && u.fullName.equals(userProfile.fullName, ignoreCase = true))
                    } ?: UserFormRecord(
                        id = userProfile.loggedInUserId,
                        fullName = userProfile.fullName,
                        empCode = userProfile.employeeCode,
                        designation = userProfile.role,
                        mobileNo = userProfile.ownerMobile,
                        emailId = userProfile.ownerEmail,
                        dateOfBirth = userProfile.ownerDob
                    )
                    val latestReq = remember(profileUpdateRequests, userProfile.loggedInUserId, userProfile.fullName) {
                        profileUpdateRequests.firstOrNull { req ->
                            (userProfile.loggedInUserId.isNotBlank() && req.userId == userProfile.loggedInUserId) ||
                                (userProfile.fullName.isNotBlank() && req.requesterName.equals(userProfile.fullName, ignoreCase = true))
                        }
                    }
                    UserFormSheetScreen(
                        initialRecord = selfRecord,
                        existingUsers = allFormsList,
                        isAdmin = false,
                        profileRequestMode = true,
                        latestProfileRequest = latestReq,
                        onSubmitProfileRequest = { req, cb ->
                            viewModel.submitProfileUpdateRequest(req, cb)
                        },
                        onBack = { popBackSafely(NavRoutes.MY_PROFILE_FORM) },
                        onSave = { _, cb -> cb(Result.success(selfRecord.id)) }
                    )
                }

                composable(
                    route = NavRoutes.MODULE,
                    arguments = listOf(navArgument("moduleId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val moduleId = backStackEntry.arguments?.getString("moduleId").orEmpty()
                    val module = DashboardModule.fromId(moduleId) ?: DashboardModule.REPORTS
                    RequireModuleAccess(userProfile, module, goToDashboard) {
                        ModuleScreen(
                            module = module,
                            userProfile = userProfile,
                            onBack = { popBackSafely(NavRoutes.MODULE) },
                            onSelectBottomTab = handleBottomTab
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RequireModuleAccess(
    userProfile: UserProfile,
    module: DashboardModule,
    onBackToDashboard: () -> Unit,
    content: @Composable () -> Unit
) {
    if (userProfile.canAccessModule(module)) {
        content()
    } else {
        BackHandler(onBack = onBackToDashboard)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = BrandCrimson,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = stringResource(R.string.access_denied_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.access_denied_subtitle, stringResource(module.titleRes)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = onBackToDashboard,
                        colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.action_back_to_dashboard),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
