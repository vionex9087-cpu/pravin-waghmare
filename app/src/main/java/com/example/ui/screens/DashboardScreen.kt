package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ApprovalHistoryRecord
import com.example.data.DailyPunchLogRecord
import com.example.data.ExpenseEntryRecord
import com.example.data.OperationsAccessHelper
import com.example.data.SyncOverviewState
import com.example.data.UserProfile
import com.example.ui.components.BlackwormBottomBar
import com.example.ui.components.BlackwormNavigationRail
import com.example.ui.components.BlackwormTopHeader
import com.example.ui.components.DashboardCustomTileCard
import com.example.ui.components.DashboardTileCard
import com.example.ui.components.UserIdentityHeader
import com.example.ui.icons.CheckCircle
import com.example.ui.icons.Logout
import com.example.ui.icons.PersonAdd
import com.example.ui.icons.Speed
import com.example.ui.model.BottomNavTab
import com.example.ui.model.DashboardModule
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.CollectionsEmerald
import com.example.ui.theme.LogoutRed
import com.example.ui.theme.TargetBlue
import com.example.ui.theme.TravelingAmber

private sealed interface DashboardGridEntry {
    val stableKey: String
    data class ModuleEntry(val module: DashboardModule) : DashboardGridEntry {
        override val stableKey: String get() = module.id
    }
    data object PunchInEntry : DashboardGridEntry {
        override val stableKey: String get() = "punch_in"
    }
    data object PunchOutEntry : DashboardGridEntry {
        override val stableKey: String get() = "punch_out"
    }
    data object TodoListEntry : DashboardGridEntry {
        override val stableKey: String get() = "todo_list"
    }
    data object ProfileFormEntry : DashboardGridEntry {
        override val stableKey: String get() = "profile_form"
    }
    data object LogoutEntry : DashboardGridEntry {
        override val stableKey: String get() = "logout"
    }
}

@Composable
fun DashboardScreen(
    userProfile: UserProfile,
    unreadNotificationCount: Int = 0,
    syncOverview: SyncOverviewState = SyncOverviewState(),
    dailyPunchLogs: List<DailyPunchLogRecord> = emptyList(),
    approvalHistory: List<ApprovalHistoryRecord> = emptyList(),
    onPunchInOpeningKm: (
        openingKm: Int,
        openingPhotoPath: String,
        routePlaces: String,
        lat: Double,
        lng: Double,
        onResult: (Result<DailyPunchLogRecord>) -> Unit
    ) -> Unit = { _, _, _, _, _, cb -> cb(Result.failure(IllegalStateException("Unavailable"))) },
    onPunchOutClosingKm: (
        closingKm: Int,
        closingPhotoPath: String,
        routePlaces: String,
        travelExpenseAmount: Double,
        otherExpenseAmount: Double,
        billPhotoPath: String,
        lat: Double,
        lng: Double,
        openingKmFallback: Int,
        onResult: (Result<DailyPunchLogRecord>) -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _, _, cb -> cb(Result.failure(IllegalStateException("Unavailable"))) },
    onReviewDailyPunchLog: (
        logId: String,
        action: String,
        remark: String,
        onResult: (Result<DailyPunchLogRecord>) -> Unit
    ) -> Unit = { _, _, _, cb -> cb(Result.failure(IllegalStateException("Unavailable"))) },
    onVerifyOwnerLocationPassword: (String, (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
    onVerifyOwnerLocationMobile: ((String, (Boolean) -> Unit) -> Unit)? = null,
    onOpenHiddenLocation: () -> Unit = {},
    onModuleClick: (DashboardModule) -> Unit,
    onSelectBottomTab: (BottomNavTab) -> Unit,
    onUserBannerClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onOpenSyncCenter: () -> Unit = {},
    expenseEntries: List<com.example.data.ExpenseEntryRecord> = emptyList(),
    onPunchOutWithPolicy: (
        (
            closingKm: Int,
            closingPhotoPath: String,
            routePlaces: String,
            travelExpenseAmount: Double,
            otherExpenseAmount: Double,
            billPhotoPath: String,
            lat: Double,
            lng: Double,
            openingKmFallback: Int,
            workDateKeyOverride: String,
            expenseType: String,
            onResult: (Result<DailyPunchLogRecord>) -> Unit
        ) -> Unit
    )? = null,
    onRequestMissedPunchUnlock: (
        logId: String,
        reason: String,
        onResult: (Result<DailyPunchLogRecord>) -> Unit
    ) -> Unit = { _, _, cb -> cb(Result.failure(IllegalStateException("Unavailable"))) },
    onReviewExpenseEntry: (
        expenseId: String,
        action: String,
        remark: String,
        onResult: (Result<ExpenseEntryRecord>) -> Unit
    ) -> Unit = { _, _, _, cb -> cb(Result.failure(IllegalStateException("Unavailable"))) },
    currentUserRecord: com.example.data.UserFormRecord? = null,
    profileUpdateRequests: List<com.example.data.ProfileUpdateRequest> = emptyList(),
    onSubmitProfileUpdateRequest: (com.example.data.ProfileUpdateRequest, (Result<Unit>) -> Unit) -> Unit = { _, cb -> cb(Result.success(Unit)) },
    onOpenTodoList: () -> Unit = {},
    onOpenMyProfileForm: () -> Unit = {},
    onLogoutClick: () -> Unit = {}
) {
    val allowedModulesForNav = if (userProfile.isAdmin) null else userProfile.allowedModuleIds
    val visibleModules = remember(userProfile.isAdmin, userProfile.allowedModuleIds, userProfile.role) {
        DashboardModule.entries.filter { userProfile.canAccessModule(it) }
    }
    val showHiddenOwnerTrigger = OperationsAccessHelper.isHiddenLocationOwner(userProfile)
    val includePunchTiles = !userProfile.isAdmin
    val todayDateKey = remember {
        com.example.data.DailyWorkPolicy.computeDateKey(System.currentTimeMillis())
    }
    val todayUserPunchLog = remember(dailyPunchLogs, userProfile.loggedInUserId, userProfile.fullName, todayDateKey) {
        val uid = userProfile.loggedInUserId.trim()
        val uname = OperationsAccessHelper.normalizeNameForMatch(userProfile.fullName)
        dailyPunchLogs.firstOrNull { log ->
            log.workDateKey == todayDateKey && (
                (uid.isNotBlank() && log.userId == uid) ||
                    (uname.isNotBlank() && OperationsAccessHelper.normalizeNameForMatch(log.officerName) == uname)
                )
        }
    }
    val hasPunchedInToday = todayUserPunchLog != null && todayUserPunchLog.openingKm > 0
    val hasPunchedOutToday = todayUserPunchLog != null && todayUserPunchLog.closingKm > 0
    val gridEntries = remember(visibleModules, includePunchTiles, hasPunchedInToday) {
        buildList {
            var insertedPunch = false
            visibleModules.forEach { module ->
                add(DashboardGridEntry.ModuleEntry(module))
                if (includePunchTiles && !insertedPunch && module == DashboardModule.TRAVELING) {
                    add(
                        if (hasPunchedInToday) DashboardGridEntry.PunchOutEntry
                        else DashboardGridEntry.PunchInEntry
                    )
                    insertedPunch = true
                }
            }
            if (includePunchTiles && !insertedPunch) {
                add(
                    if (hasPunchedInToday) DashboardGridEntry.PunchOutEntry
                    else DashboardGridEntry.PunchInEntry
                )
            }
            if (!userProfile.isAdmin) {
                add(DashboardGridEntry.TodoListEntry)
                add(DashboardGridEntry.ProfileFormEntry)
            }
            add(DashboardGridEntry.LogoutEntry)
        }
    }

    var activePunchFocusMode by remember { mutableStateOf<DailyPunchFocusMode?>(null) }
    var showAccountStatusDialog by remember { mutableStateOf(false) }
    var showOwnerPasswordDialog by remember { mutableStateOf(false) }
    var showLogoutConfirmDialog by remember { mutableStateOf(false) }
    var ownerPassInput by remember { mutableStateOf("") }
    var ownerPassError by remember { mutableStateOf("") }

    activePunchFocusMode?.let { mode ->
        DailyPunchAndApprovalsDialog(
            userProfile = userProfile,
            punchLogs = dailyPunchLogs,
            approvalHistory = approvalHistory,
            onPunchIn = onPunchInOpeningKm,
            onPunchOut = onPunchOutClosingKm,
            onReviewLog = onReviewDailyPunchLog,
            onDismiss = { activePunchFocusMode = null },
            expenseEntries = expenseEntries,
            onPunchOutWithPolicy = onPunchOutWithPolicy,
            onRequestMissedUnlock = onRequestMissedPunchUnlock,
            onReviewExpense = onReviewExpenseEntry,
            focusMode = mode
        )
    }

    if (showAccountStatusDialog && showHiddenOwnerTrigger) {
        AlertDialog(
            onDismissRequest = { showAccountStatusDialog = false },
            title = { Text("Account Status", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Company account session is Active & Verified.",
                        fontSize = 13.5.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedButtonCompatLink(
                        label = "Open Location",
                        onClick = {
                            showAccountStatusDialog = false
                            ownerPassInput = ""
                            ownerPassError = ""
                            showOwnerPasswordDialog = true
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAccountStatusDialog = false }) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showOwnerPasswordDialog && showHiddenOwnerTrigger) {
        val useMobileGate = onVerifyOwnerLocationMobile != null
        AlertDialog(
            onDismissRequest = { showOwnerPasswordDialog = false },
            title = {
                Text(
                    text = if (useMobileGate) "Verify Account" else "Verify Owner Password",
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ownerPassInput,
                        onValueChange = {
                            ownerPassInput = if (useMobileGate) it.filter { ch -> ch.isDigit() }.take(12) else it
                            ownerPassError = ""
                        },
                        label = { Text(if (useMobileGate) "Mobile Number" else "Owner Password") },
                        visualTransformation = if (useMobileGate) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (useMobileGate) KeyboardType.Phone else KeyboardType.Password
                        ),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(if (useMobileGate) "hidden_location_mobile_input" else "hidden_location_password_input")
                    )
                    if (ownerPassError.isNotBlank()) {
                        Text(
                            text = ownerPassError,
                            fontSize = 12.sp,
                            color = LogoutRed,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (useMobileGate) {
                            val entered = ownerPassInput.filter { it.isDigit() }.takeLast(10)
                            if (entered.length < 10) {
                                ownerPassError = "Enter valid 10-digit mobile number"
                                return@Button
                            }
                            onVerifyOwnerLocationMobile?.invoke(entered) { verified ->
                                if (verified) {
                                    showOwnerPasswordDialog = false
                                    ownerPassInput = ""
                                    onOpenHiddenLocation()
                                } else {
                                    ownerPassError = "Mobile number does not match your registered form number"
                                }
                            }
                        } else {
                            if (ownerPassInput.isBlank()) {
                                ownerPassError = "Enter Owner password"
                                return@Button
                            }
                            onVerifyOwnerLocationPassword(ownerPassInput) { verified ->
                                if (verified) {
                                    showOwnerPasswordDialog = false
                                    ownerPassInput = ""
                                    onOpenHiddenLocation()
                                } else {
                                    ownerPassError = "Incorrect Owner password"
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson)
                ) {
                    Text(if (useMobileGate) "Verify" else "Verify & Open")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOwnerPasswordDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showLogoutConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirmDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.logout_confirm_title),
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.logout_confirm_message,
                        userProfile.fullName,
                        userProfile.role
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutConfirmDialog = false
                        onLogoutClick()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LogoutRed),
                    modifier = Modifier.testTag("dashboard_logout_confirm_button")
                ) {
                    Text(stringResource(R.string.action_logout), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirmDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 720.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                BlackwormTopHeader(
                    unreadNotificationCount = unreadNotificationCount,
                    onNotificationsClick = onNotificationsClick
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    BlackwormBottomBar(
                        selectedTab = BottomNavTab.DASHBOARD,
                        onSelectTab = onSelectBottomTab,
                        allowedModuleIds = allowedModulesForNav
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    BlackwormNavigationRail(
                        selectedTab = BottomNavTab.DASHBOARD,
                        onSelectTab = onSelectBottomTab,
                        allowedModuleIds = allowedModulesForNav,
                        modifier = Modifier.fillMaxHeight()
                    )
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val columnCount = when {
                        maxWidth >= 960.dp && maxHeight < 580.dp -> 6
                        maxWidth >= 600.dp -> 4
                        else -> 3
                    }
                    val rowCount = ((gridEntries.size + columnCount - 1) / columnCount).coerceAtLeast(1)
                    val isCompactWidth = maxWidth < 360.dp
                    val gridGap = if (isCompactWidth) 8.dp else 11.dp
                    val edgePad = if (isCompactWidth) 10.dp else 14.dp
                    val topPad = 10.dp
                    val bottomPad = 12.dp
                    val headerReservedDp = if (showHiddenOwnerTrigger) 74f else 54f
                    val availableForRowsDp = (
                        maxHeight.value -
                            topPad.value -
                            bottomPad.value -
                            headerReservedDp -
                            (rowCount * gridGap.value)
                        ).coerceAtLeast(0f)
                    val minTileHeightDp = if (isCompactWidth) 90f else 98f
                    val maxTileHeightDp = if (rowCount <= 2) 168f else 160f
                    val targetTileHeight = (availableForRowsDp / rowCount)
                        .coerceIn(minTileHeightDp, maxTileHeightDp)
                        .dp

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 1040.dp)
                    ) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columnCount),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("dashboard_grid"),
                            contentPadding = PaddingValues(
                                start = edgePad,
                                end = edgePad,
                                top = topPad,
                                bottom = bottomPad
                            ),
                            horizontalArrangement = Arrangement.spacedBy(gridGap),
                            verticalArrangement = Arrangement.spacedBy(gridGap)
                        ) {
                            item(span = { GridItemSpan(columnCount) }) {
                                UserIdentityHeader(
                                    fullName = userProfile.fullName,
                                    role = userProfile.role,
                                    employeeCode = "",
                                    onClick = onUserBannerClick,
                                    syncBadge = null,
                                    modifier = Modifier.padding(bottom = 0.dp)
                                )
                            }

                            itemsIndexed(
                                items = gridEntries,
                                key = { _, entry -> entry.stableKey }
                            ) { index, entry ->
                                when (entry) {
                                    is DashboardGridEntry.ModuleEntry -> {
                                        DashboardTileCard(
                                            module = entry.module,
                                            index = index,
                                            tileHeight = targetTileHeight,
                                            onClick = { onModuleClick(entry.module) }
                                        )
                                    }
                                    DashboardGridEntry.PunchInEntry -> {
                                        DashboardCustomTileCard(
                                            tileId = "punch_in",
                                            label = stringResource(R.string.module_punch_in),
                                            iconColor = CollectionsEmerald,
                                            index = index,
                                            tileHeight = targetTileHeight,
                                            onClick = { activePunchFocusMode = DailyPunchFocusMode.PUNCH_IN }
                                        ) { iconSize ->
                                            Icon(
                                                imageVector = Icons.Outlined.Speed,
                                                contentDescription = null,
                                                tint = CollectionsEmerald,
                                                modifier = Modifier.size(iconSize)
                                            )
                                        }
                                    }
                                    DashboardGridEntry.PunchOutEntry -> {
                                        DashboardCustomTileCard(
                                            tileId = "punch_out",
                                            label = if (hasPunchedOutToday) {
                                                "Day Done"
                                            } else {
                                                stringResource(R.string.module_punch_out)
                                            },
                                            iconColor = if (hasPunchedOutToday) CollectionsEmerald else BrandCrimson,
                                            index = index,
                                            tileHeight = targetTileHeight,
                                            onClick = { activePunchFocusMode = DailyPunchFocusMode.PUNCH_OUT }
                                        ) { iconSize ->
                                            Icon(
                                                imageVector = Icons.Outlined.CheckCircle,
                                                contentDescription = null,
                                                tint = if (hasPunchedOutToday) CollectionsEmerald else BrandCrimson,
                                                modifier = Modifier.size(iconSize)
                                            )
                                        }
                                    }
                                    DashboardGridEntry.TodoListEntry -> {
                                        DashboardCustomTileCard(
                                            tileId = "todo_list",
                                            label = "Todo List",
                                            iconColor = TargetBlue,
                                            index = index,
                                            tileHeight = targetTileHeight,
                                            onClick = onOpenTodoList
                                        ) { iconSize ->
                                            Icon(
                                                imageVector = Icons.Outlined.CheckCircle,
                                                contentDescription = "Daily Todo List",
                                                tint = TargetBlue,
                                                modifier = Modifier.size(iconSize)
                                            )
                                        }
                                    }
                                    DashboardGridEntry.ProfileFormEntry -> {
                                        DashboardCustomTileCard(
                                            tileId = "profile_form",
                                            label = "Profile Form",
                                            iconColor = BrandCrimson,
                                            index = index,
                                            tileHeight = targetTileHeight,
                                            onClick = onOpenMyProfileForm
                                        ) { iconSize ->
                                            Icon(
                                                imageVector = Icons.Outlined.PersonAdd,
                                                contentDescription = "Profile Form",
                                                tint = BrandCrimson,
                                                modifier = Modifier.size(iconSize)
                                            )
                                        }
                                    }
                                    DashboardGridEntry.LogoutEntry -> {
                                        DashboardCustomTileCard(
                                            tileId = "logout",
                                            label = stringResource(R.string.module_logout),
                                            iconColor = LogoutRed,
                                            index = index,
                                            tileHeight = targetTileHeight,
                                            onClick = { showLogoutConfirmDialog = true }
                                        ) { iconSize ->
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                                contentDescription = null,
                                                tint = LogoutRed,
                                                modifier = Modifier.size(iconSize)
                                            )
                                        }
                                    }
                                }
                            }

                            if (showHiddenOwnerTrigger) {
                                item(span = { GridItemSpan(columnCount) }) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Account Status",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                            modifier = Modifier
                                                .clickable { showAccountStatusDialog = true }
                                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                                .testTag("owner_account_status_pill")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OutlinedButtonCompatLink(
    label: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = TargetBlue.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, TargetBlue.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("owner_open_location_button")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = TargetBlue
            )
        }
    }
}

