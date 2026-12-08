package com.example

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import com.example.data.OutstandingItemRecord
import com.example.data.TargetSheet
import com.example.data.TargetSheetRepository
import com.example.data.TravelingSheetRecord
import com.example.data.UserFormRecord
import com.example.data.UserProfile
import com.example.data.UserProfileStore
import com.example.ui.components.LocalCompanyLogoPath
import com.example.ui.model.BottomNavTab
import com.example.ui.model.DashboardModule
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DealerFormSheetScreen
import com.example.ui.screens.DealerListScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.ModuleScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.OutstandingListScreen
import com.example.ui.screens.PriceListScreen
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
    const val OUTSTANDING = "outstanding"
    const val SYNC_CENTER = "sync_center"
    const val NOTIFICATIONS = "notifications"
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
                    syncConflictDao = database.syncConflictDao()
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
    val unreadNotificationCount = visibleNotifications.count { !it.isRead }

    val scopedOutstandingState: UiState<List<OutstandingItemRecord>> = if (userProfile.isAdmin) {
        outstandingItemsState
    } else {
        when (val s = outstandingItemsState) {
            is UiState.Success -> UiState.Success(
                s.data.filter { item ->
                    (userProfile.loggedInUserId.isNotBlank() && item.userId == userProfile.loggedInUserId) ||
                        (userProfile.fullName.isNotBlank() && item.updatedByName.equals(userProfile.fullName, ignoreCase = true))
                }
            )
            else -> s
        }
    }

    val scopedTargetSheetsState: UiState<List<TargetSheet>> = if (userProfile.isAdmin) {
        sheetsState
    } else {
        when (val s = sheetsState) {
            is UiState.Success -> UiState.Success(
                s.data.filter { sheet ->
                    (userProfile.loggedInUserId.isNotBlank() && sheet.userId == userProfile.loggedInUserId) ||
                        sheet.officerName.equals(userProfile.fullName, ignoreCase = true)
                }
            )
            else -> s
        }
    }

    val scopedTravelingSheetsState: UiState<List<TravelingSheetRecord>> = if (userProfile.isAdmin) {
        travelingSheetsState
    } else {
        when (val s = travelingSheetsState) {
            is UiState.Success -> UiState.Success(
                s.data.filter { sheet ->
                    (userProfile.loggedInUserId.isNotBlank() && sheet.userId == userProfile.loggedInUserId) ||
                        sheet.officerName.equals(userProfile.fullName, ignoreCase = true)
                }
            )
            else -> s
        }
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

    CompositionLocalProvider(LocalCompanyLogoPath provides userProfile.companyLogoPath) {
        BlackwormAgritechTheme(darkTheme = userProfile.darkMode) {
            val allUsers = (userFormsState as? UiState.Success)?.data.orEmpty()

            if (!userProfile.isAuthenticated) {
                LoginScreen(
                    onLogin = { ctx, id, pass, onResult ->
                        viewModel.loginWithCredentialsUnified(ctx, id, pass, onResult)
                    },
                    onSignInWithPhoneEmail = { ctx, onResult ->
                        viewModel.signInWithPhoneEmail(ctx, onResult)
                    }
                )
                return@BlackwormAgritechTheme
            }

            val navController = rememberNavController()
            val goToDashboard = {
                navController.popBackStack(NavRoutes.DASHBOARD, inclusive = false)
                Unit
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
                        else -> {
                            val module = linked ?: DashboardModule.REPORTS
                            navController.navigate(NavRoutes.moduleRoute(module)) {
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
                    DashboardScreen(
                        userProfile = userProfile,
                        unreadNotificationCount = unreadNotificationCount,
                        syncOverview = syncOverview,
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
                                    DashboardModule.OUTSTANDING -> navController.navigate(NavRoutes.OUTSTANDING)
                                    else -> navController.navigate(NavRoutes.moduleRoute(module))
                                }
                            }
                        },
                        onSelectBottomTab = handleBottomTab,
                        onUserBannerClick = { navController.navigate(NavRoutes.SETTINGS) },
                        onNotificationsClick = { navController.navigate(NavRoutes.NOTIFICATIONS) },
                        onOpenSyncCenter = { navController.navigate(NavRoutes.SYNC_CENTER) }
                    )
                }

                composable(NavRoutes.TARGET_SHEET_LIST) {
                    RequireModuleAccess(userProfile, DashboardModule.TARGET_SHEET, goToDashboard) {
                        TargetSheetListScreen(
                            userProfile = userProfile,
                            sheetsState = scopedTargetSheetsState,
                            onBack = { navController.popBackStack() },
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
                        val initialSheet = if (!sheetId.isNullOrBlank()) {
                            val pool = if (userProfile.isAdmin) allSheetsList else scopedSheets
                            pool.firstOrNull { it.id == sheetId }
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
                        } ?: TargetSheet(
                            userId = userProfile.loggedInUserId,
                            officerName = userProfile.fullName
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
                            onBack = { navController.popBackStack() },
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
                            onBack = { navController.popBackStack() },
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
                            LaunchedEffect(Unit) { navController.popBackStack() }
                        } else {
                            UserFormSheetScreen(
                                initialRecord = initialRecord,
                                existingUsers = allFormsList,
                                isAdmin = userProfile.isAdmin,
                                onBack = { navController.popBackStack() },
                                onDelete = if (userProfile.isAdmin && initialRecord.id.isNotBlank()) {
                                    {
                                        viewModel.deleteUserForm(initialRecord.id) { res ->
                                            if (res.isSuccess) {
                                                navController.popBackStack()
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
                            onBack = { navController.popBackStack() },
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
                            onBack = { navController.popBackStack() },
                            onDelete = if (initialRecord.id.isNotBlank()) {
                                {
                                    viewModel.deleteDealerForm(initialRecord.id) { res ->
                                        if (res.isSuccess) {
                                            navController.popBackStack()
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
                            onBack = { navController.popBackStack() },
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
                        val initialRecord = if (!travelId.isNullOrBlank()) {
                            val pool = if (userProfile.isAdmin) allSheetsList else scopedSheets
                            pool.firstOrNull { it.id == travelId }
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
                        } ?: TravelingSheetRecord(
                            userId = userProfile.loggedInUserId,
                            officerName = userProfile.fullName,
                            designation = userProfile.role.uppercase()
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
                            onBack = { navController.popBackStack() },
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
                            onBack = { navController.popBackStack() },
                            onOpenSyncCenter = { navController.navigate(NavRoutes.SYNC_CENTER) },
                            onSaveItem = { item, onResult -> viewModel.savePriceListItem(item, onResult) },
                            onSaveImportedBatch = { rows, onResult -> viewModel.saveImportedPriceList(rows, onResult) },
                            onDeleteItem = { id, onResult -> viewModel.deletePriceListItem(id, onResult) }
                        )
                    }
                }

                composable(NavRoutes.OUTSTANDING) {
                    RequireModuleAccess(userProfile, DashboardModule.OUTSTANDING, goToDashboard) {
                        OutstandingListScreen(
                            outstandingState = scopedOutstandingState,
                            syncOverview = syncOverview,
                            onBack = { navController.popBackStack() },
                            onOpenSyncCenter = { navController.navigate(NavRoutes.SYNC_CENTER) },
                            onSaveItem = { item, onResult -> viewModel.saveOutstandingItem(item, onResult) },
                            onSaveImportedBatch = { rows, onResult -> viewModel.saveImportedOutstandingList(rows, onResult) },
                            onDeleteItem = { id, onResult -> viewModel.deleteOutstandingItem(id, onResult) }
                        )
                    }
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
                        onBack = { navController.popBackStack() },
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
                        onBack = { navController.popBackStack() },
                        onUpdateCompanyLogo = { path -> viewModel.updateCompanyLogoPath(path) },
                        onLogout = { viewModel.logout() }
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
                        onBack = { navController.popBackStack() },
                        onMarkRead = { notificationId -> viewModel.markNotificationRead(notificationId) },
                        onMarkAllRead = { viewModel.markAllNotificationsRead() },
                        onClearAll = { viewModel.clearNotifications() }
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
                            onBack = { navController.popBackStack() },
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
