package com.example.ui.screens

import android.app.DatePickerDialog
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ApprovalHistoryRecord
import com.example.data.CollectionReceiptRecord
import com.example.data.DailyPunchLogRecord
import com.example.data.DesignationCatalog
import com.example.data.ExpenseApprovalStatus
import com.example.data.ExpenseEntryRecord
import com.example.data.ExpensePaymentStatus
import com.example.data.OfficerRankingEngine
import com.example.data.OperationsAccessHelper
import com.example.data.OrderRecord
import com.example.data.PunchApprovalStatus
import com.example.data.RoleAccessGuard
import com.example.data.TargetSheet
import com.example.data.TravelingSheetRecord
import com.example.data.UserFormRecord
import com.example.data.UserProfile
import com.example.ui.icons.CalendarMonth
import com.example.ui.icons.CheckCircle
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.CollectionsEmerald
import com.example.ui.theme.LogoutRed
import com.example.ui.theme.OrdersPurple
import com.example.ui.theme.ReportsIndigo
import com.example.ui.theme.TargetBlue
import com.example.ui.theme.TravelingAmber
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DailyOfficerReportRow(
    val id: String,
    val officerName: String,
    val designation: String,
    val workDateKey: String,
    val dateLabel: String,
    val openingKm: Int,
    val closingKm: Int,
    val totalKm: Int,
    val expensesRs: Double,
    val status: String,
    val targetTillDateLakh: Double,
    val achievedLakh: Double,
    val achievementPercent: Double?
)

@Composable
fun ReportsScreen(
    userProfile: UserProfile,
    punchLogs: List<DailyPunchLogRecord>,
    travelingSheetsState: UiState<List<TravelingSheetRecord>>,
    targetSheetsState: UiState<List<TargetSheet>>,
    users: List<UserFormRecord>,
    onBack: () -> Unit,
    expenseEntries: List<ExpenseEntryRecord> = emptyList(),
    orders: List<OrderRecord> = emptyList(),
    collectionReceipts: List<CollectionReceiptRecord> = emptyList(),
    approvalHistory: List<ApprovalHistoryRecord> = emptyList(),
    onReviewDailyPunchLog: ((String, String, String, (Result<DailyPunchLogRecord>) -> Unit) -> Unit)? = null,
    onReviewExpenseEntry: ((String, String, String, (Result<ExpenseEntryRecord>) -> Unit) -> Unit)? = null,
    onUpdateExpensePaymentStatus: ((List<String>, Boolean, (Result<Int>) -> Unit) -> Unit)? = null
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedMainTab by remember { mutableIntStateOf(0) }
    val travelingSheets = (travelingSheetsState as? UiState.Success)?.data.orEmpty()
    val targetSheets = (targetSheetsState as? UiState.Success)?.data.orEmpty()

    val canOpenApprovals = RoleAccessGuard.canReviewPunchAndExpense(userProfile) &&
        onReviewDailyPunchLog != null
    var showApprovalsDialog by remember { mutableStateOf(false) }

    val pendingApprovalsCount = remember(punchLogs, expenseEntries) {
        val pendingPunches = punchLogs.count {
            it.status == PunchApprovalStatus.PENDING || it.missedUnlockRequested
        }
        val pendingExps = expenseEntries.count { it.status == ExpenseApprovalStatus.PENDING }
        pendingPunches + pendingExps
    }

    // Strictly exclude Admin & Owner records from all officer reports & filters
    val adminOrOwnerNamesNormalized = remember(users) {
        users.filter { OperationsAccessHelper.isExcludedFromReports(it) }
            .map { OperationsAccessHelper.normalizeNameForMatch(it.fullName) }
            .filter { it.isNotBlank() }
            .toSet()
    }
    val adminOrOwnerUserIds = remember(users) {
        users.filter { OperationsAccessHelper.isExcludedFromReports(it) }
            .map { it.id.trim() }
            .filter { it.isNotBlank() }
            .toSet()
    }
    val nonOwnerUsers = remember(users) {
        users.filter { !OperationsAccessHelper.isExcludedFromReports(it) && it.fullName.isNotBlank() }
    }

    fun isExcludedOwnerRow(name: String, designation: String, userId: String = ""): Boolean {
        if (userId.isNotBlank() && userId.trim() in adminOrOwnerUserIds) return true
        if (OperationsAccessHelper.isAdminOrOwnerDesignation(designation)) return true
        val norm = OperationsAccessHelper.normalizeNameForMatch(name)
        return norm.isNotBlank() && norm in adminOrOwnerNamesNormalized
    }

    val currentCal = remember { Calendar.getInstance() }
    val todayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var selectedDateKey by remember { mutableStateOf(todayKey) }

    val fiscalMonthsElapsed = remember(currentCal) {
        val m = currentCal.get(Calendar.MONTH) + 1 // 1..12
        if (m >= 4) (m - 3) else (m + 9)
    }

    fun resolveTargetAndAchieve(userId: String, officerName: String): Pair<Double, Double> {
        val normOfficer = OperationsAccessHelper.normalizeNameForMatch(officerName)
        val sheet = targetSheets.firstOrNull { ts ->
            (userId.isNotBlank() && ts.userId == userId) ||
                OperationsAccessHelper.normalizeNameForMatch(ts.officerName) == normOfficer
        } ?: return 0.0 to 0.0

        val tillDateSlice = sheet.months.take(fiscalMonthsElapsed.coerceIn(1, 12))
        val targetTill = tillDateSlice.sumOf { it.targetLakh }
        val achievedTill = tillDateSlice.sumOf { it.achieveLakh ?: 0.0 }
        return if (targetTill > 0.0 || achievedTill > 0.0) {
            targetTill to achievedTill
        } else {
            val totalTarget = sheet.computedTotalTargetLakh.takeIf { it > 0.0 } ?: sheet.targetLakh
            val totalAchieved = sheet.months.sumOf { it.achieveLakh ?: 0.0 }
            totalTarget to totalAchieved
        }
    }

    val formattedSelectedDate = remember(selectedDateKey) {
        runCatching {
            val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(selectedDateKey)
            if (parsed != null) SimpleDateFormat("dd MMM yyyy", Locale.US).format(parsed) else selectedDateKey
        }.getOrElse { selectedDateKey }
    }

    fun openDatePicker() {
        val parts = selectedDateKey.split("-")
        val initYear = parts.getOrNull(0)?.toIntOrNull() ?: currentCal.get(Calendar.YEAR)
        val initMonth = (parts.getOrNull(1)?.toIntOrNull() ?: (currentCal.get(Calendar.MONTH) + 1)) - 1
        val initDay = parts.getOrNull(2)?.toIntOrNull() ?: currentCal.get(Calendar.DAY_OF_MONTH)
        runCatching {
            DatePickerDialog(
                context,
                { _, y, m, d ->
                    selectedDateKey = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                },
                initYear,
                initMonth.coerceIn(0, 11),
                initDay.coerceIn(1, 31)
            ).show()
        }
    }

    var selectedOfficerFilter by remember { mutableStateOf("ALL") }
    var showOfficerMenu by remember { mutableStateOf(false) }

    // Ordered roster of all non-Admin/non-Owner officers across User Management + Punch/Traveling records
    val officerRoster = remember(nonOwnerUsers, punchLogs, travelingSheets, adminOrOwnerNamesNormalized, adminOrOwnerUserIds, userProfile) {
        val roster = linkedMapOf<String, Pair<String, String>>() // normName -> (userId, displayName)
        nonOwnerUsers.forEach { u ->
            val cleanName = u.fullName.trim()
            if (cleanName.isNotEmpty()) {
                val norm = OperationsAccessHelper.normalizeNameForMatch(cleanName)
                roster[norm] = u.id.trim() to cleanName
            }
        }
        punchLogs.forEach { log ->
            if (!isExcludedOwnerRow(log.officerName, log.designation, log.userId) && log.officerName.isNotBlank()) {
                val norm = OperationsAccessHelper.normalizeNameForMatch(log.officerName)
                val existing = roster[norm]
                roster[norm] = (existing?.first?.ifBlank { log.userId.trim() } ?: log.userId.trim()) to
                    (existing?.second ?: log.officerName.trim())
            }
        }
        travelingSheets.forEach { ts ->
            if (!isExcludedOwnerRow(ts.officerName, ts.designation, ts.userId) && ts.officerName.isNotBlank()) {
                val norm = OperationsAccessHelper.normalizeNameForMatch(ts.officerName)
                val existing = roster[norm]
                roster[norm] = (existing?.first?.ifBlank { ts.userId.trim() } ?: ts.userId.trim()) to
                    (existing?.second ?: ts.officerName.trim())
            }
        }
        // If field officer views their own report and roster has no entries yet, ensure themselves appear
        if (roster.isEmpty() && !userProfile.isAdmin && !isExcludedOwnerRow(userProfile.fullName, userProfile.role, userProfile.loggedInUserId) && userProfile.fullName.isNotBlank()) {
            val norm = OperationsAccessHelper.normalizeNameForMatch(userProfile.fullName)
            roster[norm] = userProfile.loggedInUserId.trim() to userProfile.fullName.trim()
        }
        roster
    }

    val officerDropdownList = remember(officerRoster) {
        officerRoster.values.map { it.second }
    }

    val trackRows = remember(
        officerRoster,
        selectedDateKey,
        selectedOfficerFilter,
        punchLogs,
        travelingSheets,
        targetSheets,
        collectionReceipts,
        expenseEntries,
        userProfile
    ) {
        val parts = selectedDateKey.split("-")
        val selYear = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val selMonth = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val selDay = parts.getOrNull(2)?.toIntOrNull() ?: 0
        val slashPrefix = String.format(Locale.US, "%02d/%02d/%04d", selDay, selMonth, selYear)
        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        val scopedRoster = officerRoster.entries.filter { (_, pair) ->
            val (uid, name) = pair
            val roleAccessOk = if (userProfile.isAdmin || OperationsAccessHelper.canReviewApprovals(userProfile)) {
                true
            } else {
                (userProfile.loggedInUserId.isNotBlank() && uid == userProfile.loggedInUserId.trim()) ||
                    OperationsAccessHelper.normalizeNameForMatch(name) == OperationsAccessHelper.normalizeNameForMatch(userProfile.fullName)
            }
            val filterOk = selectedOfficerFilter == "ALL" || name.equals(selectedOfficerFilter, ignoreCase = true)
            roleAccessOk && filterOk
        }

        scopedRoster.mapIndexed { idx, (normName, pair) ->
            val (uid, officerName) = pair

            val dayPunch = punchLogs.firstOrNull { log ->
                log.workDateKey == selectedDateKey && (
                    (uid.isNotBlank() && log.userId.trim() == uid) ||
                        OperationsAccessHelper.normalizeNameForMatch(log.officerName) == normName
                    )
            }

            val trSheet = travelingSheets.firstOrNull { ts ->
                ts.yearNumber == selYear && ts.monthNumber == selMonth && (
                    (uid.isNotBlank() && ts.userId.trim() == uid) ||
                        OperationsAccessHelper.normalizeNameForMatch(ts.officerName) == normName
                    )
            }
            val trDay = trSheet?.days?.firstOrNull { it.dayOfMonth == selDay }

            val routeText = dayPunch?.routePlaces?.trim()?.takeIf { it.isNotEmpty() }
                ?: trDay?.route?.trim().orEmpty()
            val openKm = dayPunch?.openingKm ?: trDay?.openingKm ?: 0
            val closeKm = dayPunch?.closingKm ?: trDay?.closingKm ?: 0
            val totalKm = when {
                dayPunch != null && dayPunch.totalKm > 0 -> dayPunch.totalKm
                else -> OperationsAccessHelper.calculateTotalKm(openKm, closeKm)
            }

            val expEntriesForDay = expenseEntries.filter { exp ->
                exp.workDateKey == selectedDateKey &&
                    exp.status != ExpenseApprovalStatus.REJECTED && (
                    (uid.isNotBlank() && exp.userId.trim() == uid) ||
                        OperationsAccessHelper.normalizeNameForMatch(exp.officerName) == normName
                    )
            }.sumOf { it.totalAmount }

            val expenseRs = when {
                dayPunch != null && (dayPunch.travelExpenseAmount + dayPunch.otherExpenseAmount) > 0.0 ->
                    dayPunch.travelExpenseAmount + dayPunch.otherExpenseAmount
                trDay != null && (trDay.amount + trDay.otherExpense) > 0.0 ->
                    trDay.amount + trDay.otherExpense
                else -> expEntriesForDay
            }

            val collectionRs = collectionReceipts.filter { receipt ->
                val matchesOfficer = (uid.isNotBlank() && receipt.userId.trim() == uid) ||
                    OperationsAccessHelper.normalizeNameForMatch(receipt.collectedByName) == normName
                val matchesDate = receipt.collectedDateTime.trim().startsWith(slashPrefix) ||
                    (receipt.createdAtMillis > 0L && keyFmt.format(Date(receipt.createdAtMillis)) == selectedDateKey)
                matchesOfficer && matchesDate
            }.sumOf { it.collectedAmount }

            val (targetLakh, achieveLakh) = resolveTargetAndAchieve(uid, officerName)
            val backlogLakh = (targetLakh - achieveLakh).coerceAtLeast(0.0)

            DailyOfficerTrackRow(
                sr = idx + 1,
                officerName = officerName,
                todaysRoute = routeText,
                openKm = openKm,
                closeKm = closeKm,
                totalKm = totalKm,
                collectionRs = collectionRs,
                dailyExpenseRs = expenseRs,
                targetLakh = targetLakh,
                achieveLakh = achieveLakh,
                backlogLakh = backlogLakh
            )
        }
    }

    fun shareCsvSummary() {
        val sb = StringBuilder()
        sb.appendLine("ALL OFFICER DAILY TRACK REPORT - $formattedSelectedDate")
        sb.appendLine("SR,OFFICER NAME,TODAY'S ROUTE,OPEN KM,CLOSE KM,TOTAL KM,COLLECTION (RS),DAILY EXPENSE (RS),TARGET (LAKH),ACHIEVE (LAKH),BACKLOG (LAKH)")
        trackRows.forEach { r ->
            val routeCsv = if (r.todaysRoute.isBlank()) "माहिती भरलेली नाही" else r.todaysRoute.replace(",", " ")
            sb.appendLine(
                "${r.sr},${r.officerName},$routeCsv,${r.openKm},${r.closeKm},${r.totalKm},${r.collectionRs.toLong()},${r.dailyExpenseRs.toLong()},${String.format(Locale.US, "%.2f", r.targetLakh)},${String.format(Locale.US, "%.2f", r.achieveLakh)},${String.format(Locale.US, "%.2f", r.backlogLakh)}"
            )
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "All Officer Daily Track Report ($formattedSelectedDate)")
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        runCatching { context.startActivity(Intent.createChooser(intent, "Share Report")) }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("rep_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                        }
                        Text(
                            text = stringResource(R.string.rep_screen_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 4.dp)
                        )
                        if (canOpenApprovals) {
                            OutlinedButton(
                                onClick = { showApprovalsDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (pendingApprovalsCount > 0) BrandCrimson else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .heightIn(min = 38.dp)
                                    .padding(end = 4.dp)
                                    .testTag("reports_approvals_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = if (pendingApprovalsCount > 0) BrandCrimson else CollectionsEmerald,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (pendingApprovalsCount > 0) "Approvals ($pendingApprovalsCount)" else "Approvals",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    color = if (pendingApprovalsCount > 0) BrandCrimson else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        IconButton(
                            onClick = { shareCsvSummary() },
                            enabled = trackRows.isNotEmpty(),
                            modifier = Modifier.testTag("rep_share_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share Report", tint = ReportsIndigo)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    TabRow(
                        selectedTabIndex = selectedMainTab,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        Tab(
                            selected = selectedMainTab == 0,
                            onClick = { selectedMainTab = 0 },
                            text = { Text("Daily KM", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1) },
                            modifier = Modifier.testTag("reports_daily_tab")
                        )
                        Tab(
                            selected = selectedMainTab == 1,
                            onClick = { selectedMainTab = 1 },
                            text = { Text("Expenses", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1) },
                            modifier = Modifier.testTag("reports_expenses_tab")
                        )
                        Tab(
                            selected = selectedMainTab == 2,
                            onClick = { selectedMainTab = 2 },
                            text = { Text("Ranking ★", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1) },
                            modifier = Modifier.testTag("reports_ranking_tab")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            if (selectedMainTab == 1) {
                val nonAdminExpenses = remember(expenseEntries, adminOrOwnerNamesNormalized, adminOrOwnerUserIds) {
                    expenseEntries.filterNot { isExcludedOwnerRow(it.officerName, it.designation, it.userId) }
                }
                ReportsExpensesSection(
                    expenseEntries = nonAdminExpenses,
                    canManagePayments = RoleAccessGuard.canReviewPunchAndExpense(userProfile),
                    onUpdatePaymentStatus = { ids, markPaid ->
                        onUpdateExpensePaymentStatus?.invoke(ids, markPaid) { res ->
                            scope.launch {
                                res.onSuccess { count ->
                                    snackbarHostState.showSnackbar(
                                        if (markPaid) "Marked $count expense(s) Paid" else "Marked $count expense(s) Unpaid"
                                    )
                                }.onFailure { err ->
                                    snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to update payment status")
                                }
                            }
                        }
                    },
                    canTogglePayment = onUpdateExpensePaymentStatus != null
                )
                return@Column
            }
            if (selectedMainTab == 2) {
                val rankingGroups = remember(users, targetSheets, collectionReceipts, orders, punchLogs) {
                    OfficerRankingEngine.computeRankings(
                        users = users,
                        targetSheets = targetSheets,
                        collections = collectionReceipts,
                        orders = orders,
                        punchLogs = punchLogs
                    )
                }
                ReportsRankingSection(groups = rankingGroups)
                return@Column
            }

            // Compact Calendar Date Picker + Officer Filter Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, ReportsIndigo.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { openDatePicker() }
                        .testTag("rep_pick_date_chip")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = "Select Date",
                            tint = ReportsIndigo,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = formattedSelectedDate,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (userProfile.isAdmin || OperationsAccessHelper.canReviewApprovals(userProfile)) {
                    Box {
                        OutlinedButton(
                            onClick = { showOfficerMenu = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("rep_officer_filter_button")
                        ) {
                            Text(
                                text = if (selectedOfficerFilter == "ALL") "All Officers" else selectedOfficerFilter,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        DropdownMenu(
                            expanded = showOfficerMenu,
                            onDismissRequest = { showOfficerMenu = false },
                            modifier = Modifier.heightIn(max = 300.dp)
                        ) {
                            DropdownMenuItem(
                                text = { Text("All Officers", fontWeight = FontWeight.Bold) },
                                onClick = {
                                    selectedOfficerFilter = "ALL"
                                    showOfficerMenu = false
                                }
                            )
                            officerDropdownList.forEach { name ->
                                DropdownMenuItem(
                                    text = { Text(name) },
                                    onClick = {
                                        selectedOfficerFilter = name
                                        showOfficerMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            AllOfficerDailyTrackReportCard(
                formattedDate = formattedSelectedDate,
                rows = trackRows,
                onDateClick = { openDatePicker() },
                modifier = Modifier.weight(1f)
            )
        }
    }

    if (showApprovalsDialog && onReviewDailyPunchLog != null) {
        DailyPunchAndApprovalsDialog(
            userProfile = userProfile,
            punchLogs = punchLogs,
            approvalHistory = approvalHistory,
            onPunchIn = { _, _, _, _, _, cb ->
                cb(Result.failure(IllegalStateException("Punch In is not available from Approvals")))
            },
            onPunchOut = { _, _, _, _, _, _, _, _, _, cb ->
                cb(Result.failure(IllegalStateException("Punch Out is not available from Approvals")))
            },
            onReviewLog = onReviewDailyPunchLog,
            onDismiss = { showApprovalsDialog = false },
            expenseEntries = expenseEntries,
            onReviewExpense = onReviewExpenseEntry ?: { _, _, _, cb ->
                cb(Result.failure(IllegalStateException("Expense review unavailable")))
            },
            focusMode = DailyPunchFocusMode.BOTH,
            initialOpenApprovals = true
        )
    }
}

@Composable
private fun ReportStatCard(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, color.copy(alpha = 0.28f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = color, maxLines = 1)
        }
    }
}

private data class OfficerMonthlyExpenseSummary(
    val officerKey: String,
    val officerName: String,
    val expenseIds: List<String>,
    val claimCount: Int,
    val totalKm: Int,
    val travelAmount: Double,
    val otherAmount: Double,
    val totalAmount: Double,
    val paidAmount: Double,
    val unpaidAmount: Double,
    val paymentState: String,
    val previousUnpaidCarryForward: Double = 0.0,
    val totalDueWithCarryForward: Double = unpaidAmount
)

internal fun computePreviousUnpaidCarryForward(
    allExpenses: List<ExpenseEntryRecord>,
    selectedMonth: String,
    officerNormKey: String
): Double {
    if (selectedMonth == "ALL" || selectedMonth.isBlank()) return 0.0
    return allExpenses.filter { exp ->
        if (exp.status == ExpenseApprovalStatus.REJECTED) return@filter false
        if (exp.paymentStatus == ExpensePaymentStatus.PAID) return@filter false
        val expMonth = extractMonthKey(exp.workDateKey)
        if (expMonth.isBlank() || expMonth >= selectedMonth) return@filter false
        val cleanName = exp.officerName.trim().ifBlank { "Officer" }
        val key = OperationsAccessHelper.normalizeNameForMatch(cleanName).ifBlank { cleanName.lowercase(Locale.US) }
        key == officerNormKey
    }.sumOf { it.totalAmount }
}

private fun extractMonthKey(workDateKey: String): String {
    val clean = workDateKey.trim()
    return if (clean.length >= 7 && clean[4] == '-') clean.substring(0, 7) else ""
}

private fun formatMonthChipLabel(monthKey: String): String {
    if (monthKey == "ALL") return "All Months"
    return runCatching {
        val parsed = SimpleDateFormat("yyyy-MM", Locale.US).parse(monthKey)
        if (parsed != null) SimpleDateFormat("MMM yyyy", Locale.US).format(parsed) else monthKey
    }.getOrElse { monthKey }
}

@Composable
private fun ReportsExpensesSection(
    expenseEntries: List<ExpenseEntryRecord>,
    canManagePayments: Boolean = false,
    canTogglePayment: Boolean = false,
    onUpdatePaymentStatus: (List<String>, Boolean) -> Unit = { _, _ -> }
) {
    val availableMonths = remember(expenseEntries) {
        val present = expenseEntries
            .map { extractMonthKey(it.workDateKey) }
            .filter { it.isNotBlank() }
            .distinct()
            .sortedDescending()
        val currentMonth = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
        (listOf(currentMonth) + present).distinct().sortedDescending()
    }
    val initialMonth = remember(expenseEntries, availableMonths) {
        expenseEntries.firstNotNullOfOrNull { extractMonthKey(it.workDateKey).takeIf { k -> k.isNotBlank() } }
            ?: availableMonths.firstOrNull()
            ?: "ALL"
    }
    var selectedMonth by remember(expenseEntries.isEmpty()) { mutableStateOf(initialMonth) }
    var statusFilter by remember { mutableStateOf("ALL") }

    val monthScoped = remember(expenseEntries, selectedMonth) {
        if (selectedMonth == "ALL") expenseEntries
        else expenseEntries.filter { extractMonthKey(it.workDateKey) == selectedMonth }
    }

    val filteredClaims = remember(monthScoped, statusFilter) {
        monthScoped.filter { exp ->
            when (statusFilter) {
                "PAID" -> exp.paymentStatus == ExpensePaymentStatus.PAID && exp.status != ExpenseApprovalStatus.REJECTED
                "UNPAID" -> exp.paymentStatus != ExpensePaymentStatus.PAID && exp.status != ExpenseApprovalStatus.REJECTED
                "ALL" -> true
                else -> exp.status == statusFilter
            }
        }
    }

    val activeMonthClaims = remember(monthScoped) {
        monthScoped.filter { it.status != ExpenseApprovalStatus.REJECTED }
    }
    val totalMonthRs = activeMonthClaims.sumOf { it.totalAmount }
    val paidMonthRs = activeMonthClaims
        .filter { it.paymentStatus == ExpensePaymentStatus.PAID }
        .sumOf { it.totalAmount }
    val unpaidMonthRs = (totalMonthRs - paidMonthRs).coerceAtLeast(0.0)

    val officerMonthlySummaries = remember(activeMonthClaims, expenseEntries, selectedMonth) {
        val grouped = linkedMapOf<String, MutableList<ExpenseEntryRecord>>()
        activeMonthClaims.forEach { exp ->
            val cleanName = exp.officerName.trim().ifBlank { "Officer" }
            val normKey = OperationsAccessHelper.normalizeNameForMatch(cleanName).ifBlank { cleanName.lowercase(Locale.US) }
            grouped.getOrPut(normKey) { mutableListOf() }.add(exp)
        }
        grouped.entries.map { (key, list) ->
            val displayName = list.first().officerName.trim().ifBlank { "Officer" }
            val totalAmt = list.sumOf { it.totalAmount }
            val paidAmt = list.filter { it.paymentStatus == ExpensePaymentStatus.PAID }.sumOf { it.totalAmount }
            val unpaidAmt = (totalAmt - paidAmt).coerceAtLeast(0.0)
            val allPaid = list.isNotEmpty() && list.all { it.paymentStatus == ExpensePaymentStatus.PAID }
            val nonePaid = list.none { it.paymentStatus == ExpensePaymentStatus.PAID }
            val pState = when {
                allPaid -> ExpensePaymentStatus.PAID
                nonePaid -> ExpensePaymentStatus.UNPAID
                else -> "PARTIAL"
            }
            val prevUnpaid = if (allPaid) {
                0.0
            } else {
                computePreviousUnpaidCarryForward(
                    allExpenses = expenseEntries,
                    selectedMonth = selectedMonth,
                    officerNormKey = key
                )
            }
            val totalDue = if (allPaid) 0.0 else unpaidAmt + prevUnpaid
            OfficerMonthlyExpenseSummary(
                officerKey = key,
                officerName = displayName,
                expenseIds = list.map { it.id },
                claimCount = list.size,
                totalKm = list.sumOf { it.totalKm },
                travelAmount = list.sumOf { it.travelAmount },
                otherAmount = list.sumOf { it.otherAmount },
                totalAmount = totalAmt,
                paidAmount = paidAmt,
                unpaidAmount = unpaidAmt,
                paymentState = pState,
                previousUnpaidCarryForward = prevUnpaid,
                totalDueWithCarryForward = totalDue
            )
        }.sortedByDescending { it.totalAmount }
    }
    val totalCarryForwardUnpaid = remember(officerMonthlySummaries) {
        officerMonthlySummaries.sumOf { it.previousUnpaidCarryForward }
    }
    val totalDueIncludingCarryForward = (unpaidMonthRs + totalCarryForwardUnpaid).coerceAtLeast(0.0)

    Column(modifier = Modifier.fillMaxSize()) {
        // Month Selector Row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(availableMonths) { monthKey ->
                FilterChip(
                    selected = selectedMonth == monthKey,
                    onClick = { selectedMonth = monthKey },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    label = { Text(formatMonthChipLabel(monthKey), fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                    modifier = Modifier.testTag("expense_month_chip_$monthKey")
                )
            }
            item {
                FilterChip(
                    selected = selectedMonth == "ALL",
                    onClick = { selectedMonth = "ALL" },
                    label = { Text("All Months", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                    modifier = Modifier.testTag("expense_month_chip_ALL")
                )
            }
        }

        // Status / Payment Filter Row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(
                listOf(
                    "ALL" to "All",
                    "PAID" to "Paid",
                    "UNPAID" to "Unpaid",
                    ExpenseApprovalStatus.PENDING to "Pending Approval",
                    ExpenseApprovalStatus.REJECTED to "Rejected"
                )
            ) { (k, label) ->
                FilterChip(
                    selected = statusFilter == k,
                    onClick = { statusFilter = k },
                    label = { Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                )
            }
        }

        // Monthly Totals Overview Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReportStatCard("Month Total", "₹${totalMonthRs.toInt()}", ReportsIndigo, Modifier.weight(1f))
            ReportStatCard("Paid ₹", "₹${paidMonthRs.toInt()}", CollectionsEmerald, Modifier.weight(1f))
            ReportStatCard(
                label = if (totalCarryForwardUnpaid > 0.0) "Total Due ₹" else "Unpaid ₹",
                value = "₹${totalDueIncludingCarryForward.toInt()}",
                color = BrandCrimson,
                modifier = Modifier.weight(1f)
            )
        }

        if (officerMonthlySummaries.isEmpty() && filteredClaims.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No expense records found for ${formatMonthChipLabel(selectedMonth)}.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (officerMonthlySummaries.isNotEmpty()) {
                    item(key = "hdr_officer_monthly_summary") {
                        Text(
                            text = "Officer Monthly Expenses (${formatMonthChipLabel(selectedMonth)})",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = ReportsIndigo
                        )
                    }

                    items(items = officerMonthlySummaries, key = { "summary_${it.officerKey}" }) { summary ->
                        val (payColor, payBg) = when (summary.paymentState) {
                            ExpensePaymentStatus.PAID -> CollectionsEmerald to CollectionsEmerald.copy(alpha = 0.14f)
                            "PARTIAL" -> TravelingAmber to TravelingAmber.copy(alpha = 0.16f)
                            else -> BrandCrimson to BrandCrimson.copy(alpha = 0.12f)
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.2.dp, payColor.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("expense_officer_summary_${summary.officerKey}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = summary.officerName,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${summary.claimCount} days/claims • ${summary.totalKm} KM",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = payBg,
                                        modifier = Modifier.testTag("expense_officer_status_${summary.officerKey}")
                                    ) {
                                        Text(
                                            text = summary.paymentState,
                                            color = payColor,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (summary.paymentState == ExpensePaymentStatus.PAID) {
                                            "This Month Total: ₹${summary.totalAmount.toInt()} (Paid)"
                                        } else {
                                            "Total: ₹${summary.totalAmount.toInt()}"
                                        },
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (summary.paymentState == ExpensePaymentStatus.PAID) CollectionsEmerald else ReportsIndigo
                                    )
                                    Text(
                                        text = "Travel ₹${summary.travelAmount.toInt()} • Other ₹${summary.otherAmount.toInt()}",
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (summary.paymentState != ExpensePaymentStatus.PAID && summary.previousUnpaidCarryForward > 0.0) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = BrandCrimson.copy(alpha = 0.08f),
                                        border = BorderStroke(0.8.dp, BrandCrimson.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("expense_carry_forward_${summary.officerKey}")
                                    ) {
                                        Text(
                                            text = "Prev Unpaid ₹${summary.previousUnpaidCarryForward.toInt()} + This Month ₹${summary.unpaidAmount.toInt()} = Total Due ₹${summary.totalDueWithCarryForward.toInt()}",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = BrandCrimson,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (summary.paymentState == ExpensePaymentStatus.PAID) {
                                            "Paid ₹${summary.paidAmount.toInt()}"
                                        } else {
                                            "Paid ₹${summary.paidAmount.toInt()}  •  Unpaid ₹${summary.unpaidAmount.toInt()}"
                                        },
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (summary.unpaidAmount > 0.0) BrandCrimson else CollectionsEmerald
                                    )
                                    if (canManagePayments && canTogglePayment) {
                                        val isAllPaid = summary.paymentState == ExpensePaymentStatus.PAID
                                        Button(
                                            onClick = { onUpdatePaymentStatus(summary.expenseIds, !isAllPaid) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isAllPaid) MaterialTheme.colorScheme.surfaceVariant else CollectionsEmerald,
                                                contentColor = if (isAllPaid) MaterialTheme.colorScheme.onSurface else Color.White
                                            ),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .heightIn(min = 38.dp)
                                                .testTag("expense_mark_paid_${summary.officerKey}")
                                        ) {
                                            Text(
                                                text = if (isAllPaid) "Mark Unpaid" else "Mark Paid",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (filteredClaims.isNotEmpty()) {
                    item(key = "hdr_daily_expense_claims") {
                        Text(
                            text = "Daily Expense Claims (${filteredClaims.size})",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    items(items = filteredClaims, key = { it.id }) { exp ->
                        val statusColor = when (exp.status) {
                            ExpenseApprovalStatus.AUTO_APPROVED, ExpenseApprovalStatus.APPROVED -> CollectionsEmerald
                            ExpenseApprovalStatus.PENDING -> TravelingAmber
                            ExpenseApprovalStatus.REJECTED -> LogoutRed
                            else -> TargetBlue
                        }
                        val isPaid = exp.paymentStatus == ExpensePaymentStatus.PAID
                        val paymentColor = if (isPaid) CollectionsEmerald else BrandCrimson

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${exp.officerName} • ${exp.expenseCategory}",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.5.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (exp.status != ExpenseApprovalStatus.REJECTED) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = paymentColor.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = if (isPaid) ExpensePaymentStatus.PAID else ExpensePaymentStatus.UNPAID,
                                                    color = paymentColor,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                        Surface(shape = RoundedCornerShape(8.dp), color = statusColor.copy(alpha = 0.14f)) {
                                            Text(
                                                text = exp.status,
                                                color = statusColor,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "${exp.dateLabel} • ${exp.totalKm} KM • Total ₹${exp.totalAmount.toInt()} (Travel ₹${exp.travelAmount.toInt()}, Other ₹${exp.otherAmount.toInt()})",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (exp.policyNote.isNotBlank()) {
                                    Text(exp.policyNote, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                                }
                                if (canManagePayments && canTogglePayment && exp.status != ExpenseApprovalStatus.REJECTED) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        OutlinedButton(
                                            onClick = { onUpdatePaymentStatus(listOf(exp.id), !isPaid) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.heightIn(min = 36.dp)
                                        ) {
                                            Text(
                                                text = if (isPaid) "Mark Unpaid" else "Mark Paid",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isPaid) MaterialTheme.colorScheme.onSurface else CollectionsEmerald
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
}

@Composable
private fun ReportsRankingSection(
    groups: List<com.example.data.DesignationRankingGroup>
) {
    var selectedDesignation by remember(groups) { mutableStateOf("ALL") }
    val visibleGroups = remember(groups, selectedDesignation) {
        if (selectedDesignation == "ALL") groups else groups.filter { it.designation == selectedDesignation }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("officer_ranking_section")
    ) {
        if (groups.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Text("No Officers Ranked Yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Add active employees and record targets, collections, orders, or daily punches to view designation-wise ranking & star ratings.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedDesignation == "ALL",
                        onClick = { selectedDesignation = "ALL" },
                        label = { Text("All Roles (${groups.sumOf { it.officers.size }})", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                    )
                }
                items(groups) { group ->
                    FilterChip(
                        selected = selectedDesignation == group.designation,
                        onClick = { selectedDesignation = group.designation },
                        label = { Text("${group.designation} (${group.officers.size})", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                visibleGroups.forEach { group ->
                    item(key = "hdr_${group.designation}") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${group.designation} Leaderboard",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = ReportsIndigo
                            )
                            Text(
                                text = "${group.officers.size} Officers",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    items(items = group.officers, key = { "${group.designation}_${it.rankInDesignation}_${it.officerName}" }) { officer ->
                        val rankColor = when (officer.rankInDesignation) {
                            1 -> CollectionsEmerald
                            2 -> TargetBlue
                            3 -> OrdersPurple
                            else -> ReportsIndigo
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, rankColor.copy(alpha = 0.35f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = rankColor
                                        ) {
                                            Text(
                                                text = "#${officer.rankInDesignation}",
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = officer.officerName,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${officer.designation} • Score ${officer.score}/100",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = TravelingAmber.copy(alpha = 0.16f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Star,
                                                contentDescription = "Rating",
                                                tint = TravelingAmber,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = String.format(Locale.US, "%.1f", officer.starRating),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = TravelingAmber
                                            )
                                        }
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { (officer.score / 100.0).toFloat().coerceIn(0f, 1f) },
                                    color = rankColor,
                                    trackColor = rankColor.copy(alpha = 0.15f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Target: ${officer.targetAchievementPct.toInt()}%", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text("Coll: ₹${officer.collectionAmountRs.toLong()}", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text("Orders: ₹${officer.approvedOrderValueRs.toLong()}", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text("Punch: ${officer.punchCount}d", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
