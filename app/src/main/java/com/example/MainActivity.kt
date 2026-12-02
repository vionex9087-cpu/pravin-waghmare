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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
import com.example.ui.screens.SettingsScreen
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
        enableEdgeToEdge()
        setContent {
            AppRoot()
        }
    }
}

@Composable
private fun AppRoot() {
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
                    appNotificationDao = database.appNotificationDao()
                )
                AppUserViewModel(
                    appContext = app.applicationContext,
                    repository = repository,
                    formsRepository = formsRepository
                )
            }
        }
    )

    val userProfile by viewModel.profileState.collectAsStateWithLifecycle()
    val sheetsState by viewModel.targetSheetsState.collectAsStateWithLifecycle()
    val userFormsState by viewModel.userFormsState.collectAsStateWithLifecycle()
    val dealerFormsState by viewModel.dealerFormsState.collectAsStateWithLifecycle()
    val travelingSheetsState by viewModel.travelingSheetsState.collectAsStateWithLifecycle()
    val visibleNotifications by viewModel.visibleNotificationsState.collectAsStateWithLifecycle()
    val unreadNotificationCount = visibleNotifications.count { !it.isRead }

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
                    val matchesSelf = (userProfile.loggedInUserId.isNotBlank() && user.id == userProfile.loggedInUserId) ||
                        (userProfile.fullName.isNotBlank() && user.fullName.equals(userProfile.fullName, ignoreCase = true))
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
                    userProfile = userProfile,
                    onSetupOwner = { name, id, pass, onResult ->
                        viewModel.setupOwnerCredentials(name, id, pass, onResult)
                    },
                    onLoginWithCredentials = { id, pass, onResult ->
                        viewModel.loginWithCredentials(id, pass, allUsers, onResult)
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
                            navController.navigate(NavRoutes.TRAVELING_LIST) {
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
                        onModuleClick = { module ->
                            if (!userProfile.canAccessModule(module)) {
                                navController.navigate(NavRoutes.moduleRoute(module))
                            } else {
                                when (module) {
                                    DashboardModule.SETTINGS -> navController.navigate(NavRoutes.SETTINGS)
                                    DashboardModule.USER_FORM -> navController.navigate(NavRoutes.USER_FORM_LIST)
                                    DashboardModule.DEALER_MANAGEMENT -> navController.navigate(NavRoutes.DEALER_LIST)
                                    DashboardModule.TRAVELING -> navController.navigate(NavRoutes.TRAVELING_LIST)
                                    DashboardModule.TARGET_SHEET -> navController.navigate(NavRoutes.targetSheetFormRoute())
                                    else -> navController.navigate(NavRoutes.moduleRoute(module))
                                }
                            }
                        },
                        onSelectBottomTab = handleBottomTab,
                        onUserBannerClick = { navController.navigate(NavRoutes.SETTINGS) },
                        onNotificationsClick = { navController.navigate(NavRoutes.NOTIFICATIONS) }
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

                        DealerFormSheetScreen(
                            initialRecord = initialRecord,
                            defaultOfficerName = userProfile.fullName,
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
                        val sheets = (scopedTravelingSheetsState as? UiState.Success)?.data.orEmpty()
                        val initialRecord = sheets.firstOrNull { it.id == travelId }
                            ?: TravelingSheetRecord(
                                userId = userProfile.loggedInUserId,
                                officerName = userProfile.fullName,
                                designation = userProfile.role.uppercase()
                            )

                        TravelingSheetFormScreen(
                            initialRecord = initialRecord,
                            defaultOfficerName = userProfile.fullName,
                            defaultDesignation = userProfile.role,
                            onBack = { navController.popBackStack() },
                            onSave = { record, onResult ->
                                viewModel.saveTravelingSheet(record, onResult)
                            }
                        )
                    }
                }

                composable(NavRoutes.SETTINGS) {
                    SettingsScreen(
                        userProfile = userProfile,
                        onBack = { navController.popBackStack() },
                        onUpdateCompanyLogo = { path -> viewModel.updateCompanyLogoPath(path) },
                        onLogout = { viewModel.logout() }
                    )
                }

                composable(NavRoutes.NOTIFICATIONS) {
                    NotificationsScreen(
                        notifications = visibleNotifications,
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
