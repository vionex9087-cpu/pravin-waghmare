package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ApprovalHistoryRecord
import com.example.data.DailyPunchLogRecord
import com.example.data.DailyWorkPolicy
import com.example.data.ExpenseApprovalStatus
import com.example.data.ExpenseCategory
import com.example.data.ExpenseEntryRecord
import com.example.data.ExpensePolicyEvaluator
import com.example.data.OperationsAccessHelper
import com.example.data.PunchApprovalStatus
import com.example.data.RoleAccessGuard
import com.example.data.UserProfile
import com.example.ui.components.rememberUniversalFilePicker
import com.example.ui.icons.Cancel
import com.example.ui.icons.CheckCircle
import com.example.ui.icons.History
import com.example.ui.icons.LockOpen
import com.example.ui.icons.MyLocation
import com.example.ui.icons.PhotoCamera
import com.example.ui.icons.ReceiptLong
import com.example.ui.icons.Speed
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.BrandCrimsonDark
import com.example.ui.theme.CollectionsEmerald
import com.example.ui.theme.LogoutRed
import com.example.ui.theme.TargetBlue
import com.example.ui.theme.TravelingAmber
import com.example.util.LocationCaptureHelper
import com.example.util.PhotoStorageHelper
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DailyPunchFocusMode {
    BOTH,
    PUNCH_IN,
    PUNCH_OUT
}

@Composable
fun DailyPunchAndApprovalsDialog(
    userProfile: UserProfile,
    punchLogs: List<DailyPunchLogRecord>,
    approvalHistory: List<ApprovalHistoryRecord>,
    onPunchIn: (
        openingKm: Int,
        openingPhotoPath: String,
        routePlaces: String,
        lat: Double,
        lng: Double,
        onResult: (Result<DailyPunchLogRecord>) -> Unit
    ) -> Unit,
    onPunchOut: (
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
    ) -> Unit,
    onReviewLog: (
        logId: String,
        action: String,
        remark: String,
        onResult: (Result<DailyPunchLogRecord>) -> Unit
    ) -> Unit,
    onDismiss: () -> Unit,
    expenseEntries: List<ExpenseEntryRecord> = emptyList(),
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
    onRequestMissedUnlock: (
        logId: String,
        reason: String,
        onResult: (Result<DailyPunchLogRecord>) -> Unit
    ) -> Unit = { _, _, cb -> cb(Result.failure(IllegalStateException("Unlock request unavailable"))) },
    onReviewExpense: (
        expenseId: String,
        action: String,
        remark: String,
        onResult: (Result<ExpenseEntryRecord>) -> Unit
    ) -> Unit = { _, _, _, cb -> cb(Result.failure(IllegalStateException("Expense review unavailable"))) },
    focusMode: DailyPunchFocusMode = DailyPunchFocusMode.BOTH,
    initialOpenApprovals: Boolean = false
) {
    val canReview = RoleAccessGuard.canReviewPunchAndExpense(userProfile)
    val todayKey = remember {
        DailyWorkPolicy.computeDateKey(System.currentTimeMillis())
    }
    val todayLog = remember(punchLogs, userProfile.loggedInUserId, userProfile.fullName, todayKey) {
        val uid = userProfile.loggedInUserId.trim()
        val uname = OperationsAccessHelper.normalizeNameForMatch(userProfile.fullName)
        punchLogs.firstOrNull { log ->
            log.workDateKey == todayKey && (
                (uid.isNotBlank() && log.userId == uid) ||
                    (uname.isNotBlank() && OperationsAccessHelper.normalizeNameForMatch(log.officerName) == uname)
                )
        }
    }
    val priorOpenLog = remember(punchLogs, userProfile.loggedInUserId, userProfile.fullName, todayKey) {
        DailyWorkPolicy.findPriorOpenLog(
            logs = punchLogs,
            userId = userProfile.loggedInUserId,
            officerName = userProfile.fullName
        )
    }

    val tabs = remember(canReview, initialOpenApprovals) {
        if (initialOpenApprovals && canReview) {
            listOf("Approvals", "Today KM")
        } else {
            listOf("Today KM")
        }
    }
    var selectedTabIndex by remember(initialOpenApprovals, tabs) {
        mutableIntStateOf(0)
    }
    var feedbackMessage by remember { mutableStateOf("") }
    var feedbackIsError by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 580.dp)
                .then(
                    if (tabs.size > 1) Modifier.heightIn(max = 760.dp)
                    else Modifier.wrapContentHeight().heightIn(max = 720.dp)
                )
                .imePadding()
                .testTag("daily_punch_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.background,
            shadowElevation = 10.dp,
            tonalElevation = 2.dp
        ) {
            val accentColor = when {
                initialOpenApprovals && canReview -> TargetBlue
                focusMode == DailyPunchFocusMode.PUNCH_IN -> CollectionsEmerald
                focusMode == DailyPunchFocusMode.PUNCH_OUT -> BrandCrimson
                else -> BrandCrimson
            }
            Column(
                modifier = if (tabs.size > 1) Modifier.fillMaxSize() else Modifier.fillMaxWidth().wrapContentHeight()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(accentColor.copy(alpha = 0.08f))
                        .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accentColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Speed,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                initialOpenApprovals && canReview -> "Approvals Queue"
                                focusMode == DailyPunchFocusMode.PUNCH_IN -> "Punch In • Day Start"
                                focusMode == DailyPunchFocusMode.PUNCH_OUT -> "Punch Out • Day End"
                                else -> "Today KM Punch"
                            },
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = userProfile.fullName.ifBlank { "Officer" },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("dp_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (tabs.size > 1) {
                    TabRow(
                        selectedTabIndex = selectedTabIndex.coerceIn(0, tabs.lastIndex),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        tabs.forEachIndexed { index, label ->
                            val pendingBadge = when (label) {
                                "Approvals" -> punchLogs.count {
                                    it.status == PunchApprovalStatus.PENDING ||
                                        it.status == DailyWorkPolicy.STATUS_MISSED ||
                                        it.missedUnlockRequested
                                }
                                else -> 0
                            }
                            Tab(
                                selected = selectedTabIndex == index,
                                onClick = { selectedTabIndex = index },
                                text = {
                                    Text(
                                        text = if (pendingBadge > 0) "$label ($pendingBadge)" else label,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }
                } else {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                if (feedbackMessage.isNotBlank()) {
                    Surface(
                        color = if (feedbackIsError) LogoutRed.copy(alpha = 0.12f) else CollectionsEmerald.copy(alpha = 0.12f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = feedbackMessage,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (feedbackIsError) LogoutRed else CollectionsEmerald,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                when (tabs.getOrElse(selectedTabIndex) { "Today KM" }) {
                    "Today KM" -> TodayKmPunchTab(
                        todayLog = todayLog,
                        priorOpenLog = priorOpenLog,
                        focusMode = focusMode,
                        onPunchIn = { km, photo, route, lat, lng ->
                            onPunchIn(km, photo, route, lat, lng) { res ->
                                res.onSuccess { saved ->
                                    feedbackIsError = false
                                    feedbackMessage = "Opening KM ${saved.openingKm} punched in & synced to Traveling Sheet."
                                }.onFailure { err ->
                                    feedbackIsError = true
                                    feedbackMessage = err.localizedMessage ?: "Failed to save Opening KM"
                                }
                            }
                        },
                        onPunchOut = { closingKm, photo, route, travelExp, otherExp, billPhoto, lat, lng, openingFallback, workDateOverride, expType ->
                            val callback: (Result<DailyPunchLogRecord>) -> Unit = { res ->
                                res.onSuccess { saved ->
                                    feedbackIsError = false
                                    feedbackMessage = "Submitted ${saved.totalKm} KM (${saved.dateLabel}, ${saved.status}). Record locked."
                                }.onFailure { err ->
                                    feedbackIsError = true
                                    feedbackMessage = err.localizedMessage ?: "Failed to submit Closing KM"
                                }
                            }
                            if (onPunchOutWithPolicy != null) {
                                onPunchOutWithPolicy(
                                    closingKm,
                                    photo,
                                    route,
                                    travelExp,
                                    otherExp,
                                    billPhoto,
                                    lat,
                                    lng,
                                    openingFallback,
                                    workDateOverride,
                                    expType,
                                    callback
                                )
                            } else {
                                onPunchOut(
                                    closingKm,
                                    photo,
                                    route,
                                    travelExp,
                                    otherExp,
                                    billPhoto,
                                    lat,
                                    lng,
                                    openingFallback,
                                    callback
                                )
                            }
                        },
                        onRequestUnlock = { logId, reason ->
                            onRequestMissedUnlock(logId, reason) { res ->
                                res.onSuccess {
                                    feedbackIsError = false
                                    feedbackMessage = "Unlock request sent to ASM / Admin."
                                }.onFailure { err ->
                                    feedbackIsError = true
                                    feedbackMessage = err.localizedMessage ?: "Failed to request unlock"
                                }
                            }
                        },
                        onLocalInfo = { msg, err ->
                            feedbackIsError = err
                            feedbackMessage = msg
                        },
                        modifier = Modifier.weight(1f)
                    )

                    "Expenses" -> ExpensesQueueTab(
                        expenses = expenseEntries,
                        canReview = canReview,
                        onReviewExpense = { expId, action, remark ->
                            onReviewExpense(expId, action, remark) { res ->
                                res.onSuccess { updated ->
                                    feedbackIsError = false
                                    feedbackMessage = "${updated.officerName}'s ${updated.expenseCategory} marked ${updated.status}."
                                }.onFailure { err ->
                                    feedbackIsError = true
                                    feedbackMessage = err.localizedMessage ?: "Failed to update expense"
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )

                    "Approvals" -> ApprovalsQueueTab(
                        logs = punchLogs,
                        onReview = { logId, action, remark ->
                            onReviewLog(logId, action, remark) { res ->
                                res.onSuccess { updated ->
                                    feedbackIsError = false
                                    feedbackMessage = "${updated.officerName} marked ${updated.status}."
                                }.onFailure { err ->
                                    feedbackIsError = true
                                    feedbackMessage = err.localizedMessage ?: "Approval update failed"
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )

                    else -> AuditHistoryTab(
                        history = approvalHistory,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodayKmPunchTab(
    todayLog: DailyPunchLogRecord?,
    priorOpenLog: DailyPunchLogRecord?,
    focusMode: DailyPunchFocusMode = DailyPunchFocusMode.BOTH,
    onPunchIn: (Int, String, String, Double, Double) -> Unit,
    onPunchOut: (Int, String, String, Double, Double, String, Double, Double, Int, String, String) -> Unit,
    onRequestUnlock: (logId: String, reason: String) -> Unit,
    onLocalInfo: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val priorEligibility = remember(priorOpenLog) {
        priorOpenLog?.let {
            DailyWorkPolicy.evaluatePunchOutEligibility(it, it.workDateKey)
        }
    }
    var completePriorGrace by remember(priorOpenLog?.id, priorEligibility) {
        mutableStateOf(
            todayLog == null &&
                priorOpenLog != null &&
                priorEligibility is DailyWorkPolicy.PunchOutEligibility.Allowed
        )
    }
    val activeLog = if (completePriorGrace && priorOpenLog != null) priorOpenLog else todayLog
    val activeWorkDateOverride = if (completePriorGrace && priorOpenLog != null) priorOpenLog.workDateKey else ""

    val isLocked = activeLog?.isLocked == true ||
        activeLog?.status == PunchApprovalStatus.PENDING ||
        activeLog?.status == PunchApprovalStatus.APPROVED ||
        activeLog?.status == DailyWorkPolicy.STATUS_MISSED

    var openingKmText by remember(activeLog?.id, activeLog?.openingKm) {
        mutableStateOf(activeLog?.openingKm?.takeIf { it > 0 }?.toString().orEmpty())
    }
    var closingKmText by remember(activeLog?.id, activeLog?.closingKm) {
        mutableStateOf(activeLog?.closingKm?.takeIf { it > 0 }?.toString().orEmpty())
    }
    var routePlaces by remember(activeLog?.id, activeLog?.routePlaces) {
        mutableStateOf(activeLog?.routePlaces.orEmpty())
    }
    var travelExpText by remember(activeLog?.id, activeLog?.travelExpenseAmount) {
        mutableStateOf(
            activeLog?.travelExpenseAmount?.takeIf { it > 0.0 }?.toInt()?.toString().orEmpty()
        )
    }
    var otherExpText by remember(activeLog?.id, activeLog?.otherExpenseAmount) {
        mutableStateOf(
            activeLog?.otherExpenseAmount?.takeIf { it > 0.0 }?.toInt()?.toString().orEmpty()
        )
    }
    var selectedExpenseCategory by remember(activeLog?.id, activeLog?.expenseType) {
        mutableStateOf(activeLog?.expenseType?.ifBlank { ExpenseCategory.FUEL } ?: ExpenseCategory.FUEL)
    }
    var unlockReasonText by remember(priorOpenLog?.id) { mutableStateOf("") }
    var openingPhotoPath by remember(activeLog?.id, activeLog?.openingPhotoPath) {
        mutableStateOf(activeLog?.openingPhotoPath.orEmpty())
    }
    var closingPhotoPath by remember(activeLog?.id, activeLog?.closingPhotoPath) {
        mutableStateOf(activeLog?.closingPhotoPath.orEmpty())
    }
    var billPhotoPath by remember(activeLog?.id, activeLog?.billPhotoPath) {
        mutableStateOf(activeLog?.billPhotoPath.orEmpty())
    }
    var capturedLat by remember(activeLog?.id) {
        mutableStateOf(activeLog?.closingLat?.takeIf { it != 0.0 } ?: activeLog?.openingLat ?: 0.0)
    }
    var capturedLng by remember(activeLog?.id) {
        mutableStateOf(activeLog?.closingLng?.takeIf { it != 0.0 } ?: activeLog?.openingLng ?: 0.0)
    }
    var isCapturingGps by remember { mutableStateOf(false) }
    var showEnableGpsDialog by remember { mutableStateOf(false) }

    val openingPicker = rememberUniversalFilePicker(
        title = "Opening KM Meter Photo",
        subtitle = "Saved locally on your phone first for fast performance.",
        currentPhotoPath = openingPhotoPath,
        onRemovePhoto = if (!isLocked) ({ openingPhotoPath = "" }) else null
    ) { uri ->
        scope.launch {
            runCatching {
                PhotoStorageHelper.savePickedPhoto(context, uri, "km_open")
            }.onSuccess { savedPath ->
                openingPhotoPath = savedPath
                onLocalInfo("Opening meter photo saved locally.", false)
            }.onFailure { err ->
                onLocalInfo(err.localizedMessage ?: "Failed to save meter photo", true)
            }
        }
    }

    val closingPicker = rememberUniversalFilePicker(
        title = "Closing KM Meter Photo",
        subtitle = "Saved locally on your phone first for fast performance.",
        currentPhotoPath = closingPhotoPath,
        onRemovePhoto = if (!isLocked) ({ closingPhotoPath = "" }) else null
    ) { uri ->
        scope.launch {
            runCatching {
                PhotoStorageHelper.savePickedPhoto(context, uri, "km_close")
            }.onSuccess { savedPath ->
                closingPhotoPath = savedPath
                onLocalInfo("Closing meter photo saved locally.", false)
            }.onFailure { err ->
                onLocalInfo(err.localizedMessage ?: "Failed to save meter photo", true)
            }
        }
    }

    val billPicker = rememberUniversalFilePicker(
        title = "Travel / Expense Bill Photo",
        subtitle = "Saved locally on your phone first.",
        currentPhotoPath = billPhotoPath,
        onRemovePhoto = if (!isLocked) ({ billPhotoPath = "" }) else null
    ) { uri ->
        scope.launch {
            runCatching {
                PhotoStorageHelper.savePickedPhoto(context, uri, "km_bill")
            }.onSuccess { savedPath ->
                billPhotoPath = savedPath
                onLocalInfo("Bill photo saved locally.", false)
            }.onFailure { err ->
                onLocalInfo(err.localizedMessage ?: "Failed to save bill photo", true)
            }
        }
    }

    fun captureGpsNow() {
        if (!LocationCaptureHelper.isLocationEnabled(context)) {
            showEnableGpsDialog = true
            return
        }
        isCapturingGps = true
        scope.launch {
            val res = LocationCaptureHelper.captureCurrentLocation(context)
            isCapturingGps = false
            res.onSuccess { gps ->
                capturedLat = gps.latitude
                capturedLng = gps.longitude
                if (routePlaces.isBlank() && gps.addressHint.isNotBlank()) {
                    routePlaces = gps.addressHint
                }
                onLocalInfo("GPS Captured (${String.format(Locale.US, "%.4f, %.4f", gps.latitude, gps.longitude)})", false)
            }.onFailure { err ->
                onLocalInfo(err.localizedMessage ?: "Unable to capture GPS", true)
            }
        }
    }

    val gpsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.any { it }
        if (granted) {
            captureGpsNow()
        } else {
            onLocalInfo("Location permission is needed to attach GPS coordinates.", true)
        }
    }

    if (showEnableGpsDialog) {
        AlertDialog(
            onDismissRequest = { showEnableGpsDialog = false },
            title = { Text("Enable GPS Location", fontWeight = FontWeight.Bold) },
            text = { Text("Device Location / GPS is turned OFF. Turn it on in Phone Settings to attach live coordinates.") },
            confirmButton = {
                Button(
                    onClick = {
                        showEnableGpsDialog = false
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson)
                ) {
                    Text("Open Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEnableGpsDialog = false }) { Text("Cancel") }
            }
        )
    }

    val openVal = openingKmText.toIntOrNull() ?: 0
    val closeVal = closingKmText.toIntOrNull() ?: 0
    val liveTotalKm = OperationsAccessHelper.calculateTotalKm(openVal, closeVal)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Prior Day Grace Window (< 12:00 PM) OR Missed Window (>= 12:00 PM) Banner
        if (priorOpenLog != null && priorEligibility != null) {
            when (priorEligibility) {
                is DailyWorkPolicy.PunchOutEligibility.Allowed -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = TargetBlue.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, TargetBlue.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Grace Window Active (Before 12:00 PM) • ${priorOpenLog.dateLabel}",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = TargetBlue
                            )
                            Text(
                                text = "Opening KM ${priorOpenLog.openingKm} from ${priorOpenLog.dateLabel} is open. Submit Closing KM before 12:00 PM.",
                                fontSize = 11.5.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = completePriorGrace,
                                    onClick = { completePriorGrace = true },
                                    label = { Text("Finish ${priorOpenLog.dateLabel} Out", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                )
                                FilterChip(
                                    selected = !completePriorGrace,
                                    onClick = { completePriorGrace = false },
                                    label = { Text("Today New Punch", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                )
                            }
                        }
                    }
                }
                is DailyWorkPolicy.PunchOutEligibility.MissedWindow -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = LogoutRed.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, LogoutRed.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dp_missed_window_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Missed Punch-Out (${priorOpenLog.dateLabel}) • 12:00 PM Passed",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = LogoutRed
                            )
                            if (priorOpenLog.missedUnlockRequested) {
                                Text(
                                    text = "Unlock Request Sent (${priorOpenLog.reviewRemark}). Awaiting ASM / Owner approval.",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TravelingAmber
                                )
                            } else {
                                Text(
                                    text = "Request ASM/Admin unlock to enter ${priorOpenLog.dateLabel} Closing KM:",
                                    fontSize = 11.5.sp
                                )
                                OutlinedTextField(
                                    value = unlockReasonText,
                                    onValueChange = { unlockReasonText = it },
                                    label = { Text("Reason for missed punch-out") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        onRequestUnlock(priorOpenLog.id, unlockReasonText)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = TravelingAmber),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("dp_request_unlock_button")
                                ) {
                                    Text("Request ASM / Admin Unlock", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                else -> Unit
            }
        }

        // Status Header Card (without "Daily Work (12:00 AM - 12:00 PM)" banner text)
        val status = activeLog?.status ?: PunchApprovalStatus.OPEN
        val (statusBg, statusFg) = statusBadgeColors(status)
        val todayDateLabel = remember {
            DailyWorkPolicy.formatDateLabel(DailyWorkPolicy.computeDateKey(System.currentTimeMillis()))
        }
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = statusBg.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, statusBg.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (activeLog != null) {
                            "${if (completePriorGrace) "Grace Day" else "Today"} (${activeLog.dateLabel})"
                        } else {
                            "Today ($todayDateLabel)"
                        },
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (isLocked) {
                        Text(
                            text = "Locked after submission. Admin or ASM must unlock to edit.",
                            fontSize = 11.5.sp,
                            color = statusFg,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else if (!activeLog?.reviewRemark.isNullOrBlank()) {
                        Text(
                            text = "Reviewer note: ${activeLog?.reviewRemark}",
                            fontSize = 11.5.sp,
                            color = statusFg,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusBg
                ) {
                    Text(
                        text = status,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Route / Places Visited input
        OutlinedTextField(
            value = routePlaces,
            onValueChange = { updated ->
                if (!isLocked) {
                    routePlaces = com.example.util.RouteTextFormatter.onRouteChanged(
                        previous = routePlaces,
                        updated = updated
                    )
                }
            },
            enabled = !isLocked,
            label = { Text("Route / Places Visited") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dp_route_input")
        )

        val hasPunchedIn = activeLog != null && activeLog.openingKm > 0
        val hideOpeningInPunchOutMode = focusMode == DailyPunchFocusMode.PUNCH_OUT && hasPunchedIn
        var editOpeningExpanded by remember(activeLog?.id) { mutableStateOf(false) }
        val showOpeningCard = !hideOpeningInPunchOutMode && (!hasPunchedIn || editOpeningExpanded)
        val showClosingCard = focusMode != DailyPunchFocusMode.PUNCH_IN || hasPunchedIn

        val pulseTransition = rememberInfiniteTransition(label = "punchButtonPulse")
        val pulseScale by pulseTransition.animateFloat(
            initialValue = 1f,
            targetValue = 1.022f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1100),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulseScale"
        )
        val pulseDotAlpha by pulseTransition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 750),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulseDotAlpha"
        )

        @Composable
        fun SmallCaptureGpsChip() {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (capturedLat != 0.0 || capturedLng != 0.0) {
                    CollectionsEmerald.copy(alpha = 0.12f)
                } else {
                    TargetBlue.copy(alpha = 0.10f)
                },
                border = BorderStroke(
                    1.dp,
                    if (capturedLat != 0.0 || capturedLng != 0.0) CollectionsEmerald else TargetBlue
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = !isCapturingGps && !isLocked) {
                        if (LocationCaptureHelper.hasLocationPermission(context)) {
                            captureGpsNow()
                        } else {
                            gpsPermissionLauncher.launch(LocationCaptureHelper.LOCATION_PERMISSIONS)
                        }
                    }
                    .testTag("dp_capture_gps_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isCapturingGps) {
                        CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.MyLocation,
                            contentDescription = "Capture GPS",
                            tint = if (capturedLat != 0.0 || capturedLng != 0.0) CollectionsEmerald else TargetBlue,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = if (capturedLat != 0.0 || capturedLng != 0.0) {
                            String.format(Locale.US, "%.2f, %.2f", capturedLat, capturedLng)
                        } else {
                            "Capture GPS"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (capturedLat != 0.0 || capturedLng != 0.0) CollectionsEmerald else TargetBlue,
                        maxLines = 1
                    )
                }
            }
        }

        // Opening KM Card
        if (showOpeningCard) {
            val punchInInteraction = remember { MutableInteractionSource() }
            val punchInPressed by punchInInteraction.collectIsPressedAsState()
            val punchInPressScale by animateFloatAsState(
                targetValue = if (punchInPressed) 0.96f else 1f,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
                label = "punchInPressScale"
            )
            val punchInEnabled = !isLocked && openVal > 0

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (focusMode == DailyPunchFocusMode.PUNCH_OUT) {
                                "1. Opening KM (Punch In First)"
                            } else {
                                "1. Punch In — Opening KM"
                            },
                            fontWeight = FontWeight.ExtraBold,
                            color = TargetBlue,
                            fontSize = 13.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        SmallCaptureGpsChip()
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = openingKmText,
                            onValueChange = { if (!isLocked) openingKmText = it.filter { ch -> ch.isDigit() } },
                            enabled = !isLocked,
                            label = { Text("Opening KM") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dp_opening_km_input")
                        )
                        OutlinedButton(
                            onClick = { openingPicker.open() },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("dp_opening_photo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoCamera,
                                contentDescription = "Opening Meter Photo",
                                tint = if (openingPhotoPath.isNotBlank()) CollectionsEmerald else TargetBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (openingPhotoPath.isNotBlank()) "Photo OK" else "Meter Photo",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (!hasPunchedIn || editOpeningExpanded) {
                        Button(
                            onClick = {
                                editOpeningExpanded = false
                                onPunchIn(openVal, openingPhotoPath, routePlaces, capturedLat, capturedLng)
                            },
                            enabled = punchInEnabled,
                            interactionSource = punchInInteraction,
                            colors = ButtonDefaults.buttonColors(containerColor = TargetBlue),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .graphicsLayer {
                                    val s = if (punchInEnabled) pulseScale * punchInPressScale else 1f
                                    scaleX = s
                                    scaleY = s
                                }
                                .testTag("dp_punch_in_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.White.copy(alpha = if (punchInEnabled) pulseDotAlpha else 0.5f))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (hasPunchedIn) "Update Opening KM" else "Punch In (Opening KM)",
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        } else if (!hideOpeningInPunchOutMode && activeLog != null && activeLog.openingKm > 0) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = TargetBlue.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, TargetBlue.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dp_opening_punched_summary")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Opening KM Punched In",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TargetBlue
                        )
                        Text(
                            text = "${activeLog.openingKm} KM",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TargetBlue
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SmallCaptureGpsChip()
                        if (!isLocked) {
                            TextButton(
                                onClick = { editOpeningExpanded = true },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("Edit", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TargetBlue)
                            }
                        }
                    }
                }
            }
        }

        // Closing KM & Expenses Card — shown automatically once Opening KM is punched in, even from Punch In mode
        if (showClosingCard) {
            val punchOutInteraction = remember { MutableInteractionSource() }
            val punchOutPressed by punchOutInteraction.collectIsPressedAsState()
            val punchOutPressScale by animateFloatAsState(
                targetValue = if (punchOutPressed) 0.96f else 1f,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
                label = "punchOutPressScale"
            )
            val punchOutEnabled = !isLocked && closeVal > 0

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, BrandCrimson.copy(alpha = 0.22f))
            ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (hideOpeningInPunchOutMode) "Punch Out — Closing KM" else "2. Punch Out — Closing KM",
                        fontWeight = FontWeight.ExtraBold,
                        color = BrandCrimson,
                        fontSize = 13.5.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (hideOpeningInPunchOutMode) {
                        SmallCaptureGpsChip()
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = CollectionsEmerald.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "$liveTotalKm KM",
                            color = CollectionsEmerald,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = closingKmText,
                        onValueChange = { if (!isLocked) closingKmText = it.filter { ch -> ch.isDigit() } },
                        enabled = !isLocked,
                        label = { Text("Closing KM") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dp_closing_km_input")
                    )
                    OutlinedButton(
                        onClick = { closingPicker.open() },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(50.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoCamera,
                            contentDescription = "Closing Meter Photo",
                            tint = if (closingPhotoPath.isNotBlank()) CollectionsEmerald else BrandCrimson,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (closingPhotoPath.isNotBlank()) "Photo OK" else "Meter Photo",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    text = "Expense Category",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    ExpenseCategory.options.forEach { cat ->
                        val isSelected = selectedExpenseCategory == cat
                        val pillTag = "dp_exp_cat_${cat.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")}"
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(enabled = !isLocked) { selectedExpenseCategory = cat }
                                .testTag(pillTag),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) BrandCrimson else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) BrandCrimson else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Text(
                                    text = cat,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
                val isFuelSelected = selectedExpenseCategory == ExpenseCategory.FUEL
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = travelExpText,
                        onValueChange = { if (!isLocked) travelExpText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        enabled = !isLocked,
                        label = { Text(if (isFuelSelected) "Fuel / Travel ₹" else "Fuel ₹ (Optional)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dp_travel_exp_input")
                    )
                    OutlinedTextField(
                        value = otherExpText,
                        onValueChange = { if (!isLocked) otherExpText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        enabled = !isLocked,
                        label = { Text(if (isFuelSelected) "Other Exp ₹" else "$selectedExpenseCategory ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dp_other_exp_input")
                    )
                }
                val travelVal = travelExpText.toDoubleOrNull() ?: 0.0
                val otherVal = otherExpText.toDoubleOrNull() ?: 0.0
                if (travelVal + otherVal > 0.0) {
                    val policyEval = ExpensePolicyEvaluator.evaluate(
                        category = selectedExpenseCategory,
                        totalKm = liveTotalKm,
                        travelAmount = travelVal,
                        otherAmount = otherVal,
                        hasBillAttachment = billPhotoPath.isNotBlank()
                    )
                    val isAuto = policyEval.status == ExpenseApprovalStatus.AUTO_APPROVED
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = (if (isAuto) CollectionsEmerald else TravelingAmber).copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isAuto) {
                                "Policy: Auto-Approved (${policyEval.reason})"
                            } else {
                                "Policy: ASM Review Required • ${policyEval.reason}"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isAuto) CollectionsEmerald else TravelingAmber,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
                OutlinedButton(
                    onClick = { billPicker.open() },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ReceiptLong,
                        contentDescription = null,
                        tint = if (billPhotoPath.isNotBlank()) CollectionsEmerald else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (billPhotoPath.isNotBlank()) "Expense Bill / PDF Attached (Local)" else "Attach Bill Photo or PDF (Max 20 MB)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Button(
                    onClick = {
                        val effectiveTravel = if (isFuelSelected || (travelVal > 0.0 && otherVal > 0.0)) travelVal else 0.0
                        val effectiveOther = if (!isFuelSelected && otherVal == 0.0 && travelVal > 0.0) travelVal else otherVal
                        onPunchOut(
                            closeVal,
                            closingPhotoPath,
                            routePlaces,
                            effectiveTravel,
                            effectiveOther,
                            billPhotoPath,
                            capturedLat,
                            capturedLng,
                            openVal,
                            activeWorkDateOverride,
                            selectedExpenseCategory
                        )
                    },
                    enabled = punchOutEnabled,
                    interactionSource = punchOutInteraction,
                    colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .graphicsLayer {
                            val s = if (punchOutEnabled) pulseScale * punchOutPressScale else 1f
                            scaleX = s
                            scaleY = s
                        }
                        .testTag("dp_punch_out_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White.copy(alpha = if (punchOutEnabled) pulseDotAlpha else 0.5f))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (completePriorGrace && priorOpenLog != null) {
                            "Submit ${priorOpenLog.dateLabel} Closing KM & Lock"
                        } else {
                            "Submit Closing KM & Lock"
                        },
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun ApprovalsQueueTab(
    logs: List<DailyPunchLogRecord>,
    onReview: (logId: String, action: String, remark: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var statusFilter by remember { mutableStateOf(PunchApprovalStatus.PENDING) }
    var rejectTarget by remember { mutableStateOf<DailyPunchLogRecord?>(null) }
    var remarkText by remember { mutableStateOf("") }
    var previewPhotoPath by remember { mutableStateOf("") }

    val filteredLogs = remember(logs, statusFilter) {
        logs.filter { log ->
            statusFilter == "ALL" || log.status == statusFilter
        }.sortedWith(
            compareBy<DailyPunchLogRecord> {
                when (it.status) {
                    PunchApprovalStatus.PENDING -> 0
                    PunchApprovalStatus.OPEN -> 1
                    PunchApprovalStatus.REJECTED -> 2
                    else -> 3
                }
            }.thenByDescending { it.updatedAtMillis }
        )
    }

    if (rejectTarget != null) {
        val target = rejectTarget!!
        AlertDialog(
            onDismissRequest = { rejectTarget = null },
            title = { Text("Reject / Remark", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter reason to unlock & return ${target.officerName}'s ${target.dateLabel} log:")
                    OutlinedTextField(
                        value = remarkText,
                        onValueChange = { remarkText = it },
                        label = { Text("Rejection / Unlock Remark") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReview(target.id, PunchApprovalStatus.REJECTED, remarkText)
                        rejectTarget = null
                        remarkText = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LogoutRed)
                ) { Text("Reject") }
            },
            dismissButton = {
                TextButton(onClick = { rejectTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (previewPhotoPath.isNotBlank()) {
        val bmp = remember(previewPhotoPath) { PhotoStorageHelper.decodeScaledBitmap(previewPhotoPath, 900) }
        AlertDialog(
            onDismissRequest = { previewPhotoPath = "" },
            title = { Text("Proof Photo", fontWeight = FontWeight.Bold) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 340.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Proof Photo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text("Stored locally on officer's device ($previewPhotoPath)", fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { previewPhotoPath = "" }) { Text("Close") }
            }
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(listOf("ALL", PunchApprovalStatus.PENDING, PunchApprovalStatus.APPROVED, PunchApprovalStatus.REJECTED)) { f ->
                FilterChip(
                    selected = statusFilter == f,
                    onClick = { statusFilter = f },
                    label = { Text(f, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                )
            }
        }

        if (filteredLogs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No daily KM logs for this filter.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items = filteredLogs, key = { it.id }) { log ->
                    val (badgeColor, textColor) = statusBadgeColors(log.status)
                    val totalExp = (log.travelExpenseAmount + log.otherExpenseAmount).toInt()
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${log.officerName} (${log.designation.ifBlank { "Officer" }})",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = "${log.dateLabel} • ${log.routePlaces.ifBlank { "Route not entered" }}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(shape = RoundedCornerShape(8.dp), color = badgeColor) {
                                    Text(
                                        text = log.status,
                                        color = Color.White,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Open: ${log.openingKm}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text("Close: ${log.closingKm}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text("Total: ${log.totalKm} KM", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = TargetBlue)
                                Text("Exp: ₹$totalExp", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }

                            val photos = listOfNotNull(
                                log.openingPhotoPath.takeIf { it.isNotBlank() }?.let { "Open Photo" to it },
                                log.closingPhotoPath.takeIf { it.isNotBlank() }?.let { "Close Photo" to it },
                                log.billPhotoPath.takeIf { it.isNotBlank() }?.let { "Bill Photo" to it }
                            )
                            if (photos.isNotEmpty()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    photos.forEach { (label, path) ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier.clickable { previewPhotoPath = path }
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (log.reviewedByName.isNotBlank()) {
                                Text(
                                    text = "Reviewed by ${log.reviewedByName} (${log.reviewedByRole})" +
                                        if (log.reviewRemark.isNotBlank()) ": ${log.reviewRemark}" else "",
                                    fontSize = 11.sp,
                                    color = textColor,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onReview(log.id, PunchApprovalStatus.APPROVED, "Approved") },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = CollectionsEmerald, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Approve", fontSize = 11.5.sp, color = CollectionsEmerald, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        remarkText = ""
                                        rejectTarget = log
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Outlined.Cancel, contentDescription = null, tint = LogoutRed, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reject", fontSize = 11.5.sp, color = LogoutRed, fontWeight = FontWeight.Bold)
                                }
                                if (log.isLocked || log.status == DailyWorkPolicy.STATUS_MISSED || log.missedUnlockRequested) {
                                    OutlinedButton(
                                        onClick = { onReview(log.id, "UNLOCK", "Unlocked for correction") },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Outlined.LockOpen, contentDescription = "Unlock", tint = TargetBlue, modifier = Modifier.size(13.dp))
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
private fun ExpensesQueueTab(
    expenses: List<ExpenseEntryRecord>,
    canReview: Boolean,
    onReviewExpense: (expenseId: String, action: String, remark: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var statusFilter by remember { mutableStateOf(ExpenseApprovalStatus.PENDING) }
    var previewPhotoPath by remember { mutableStateOf("") }

    val filteredExpenses = remember(expenses, statusFilter) {
        expenses.filter { statusFilter == "ALL" || it.status == statusFilter }
    }

    if (previewPhotoPath.isNotBlank()) {
        val bmp = remember(previewPhotoPath) { PhotoStorageHelper.decodeScaledBitmap(previewPhotoPath, 900) }
        AlertDialog(
            onDismissRequest = { previewPhotoPath = "" },
            title = { Text("Expense Bill", fontWeight = FontWeight.Bold) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 320.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Expense Bill",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text("Attachment stored locally ($previewPhotoPath)", fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { previewPhotoPath = "" }) { Text("Close") }
            }
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(
                listOf(
                    "ALL" to "All",
                    ExpenseApprovalStatus.PENDING to "Pending",
                    ExpenseApprovalStatus.AUTO_APPROVED to "Auto-OK",
                    ExpenseApprovalStatus.APPROVED to "Approved",
                    ExpenseApprovalStatus.REJECTED to "Rejected"
                )
            ) { (key, label) ->
                FilterChip(
                    selected = statusFilter == key,
                    onClick = { statusFilter = key },
                    label = { Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                )
            }
        }

        if (filteredExpenses.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No expense claims for this filter.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items = filteredExpenses, key = { it.id }) { exp ->
                    val badgeColor = when (exp.status) {
                        ExpenseApprovalStatus.AUTO_APPROVED, ExpenseApprovalStatus.APPROVED -> CollectionsEmerald
                        ExpenseApprovalStatus.PENDING -> TravelingAmber
                        ExpenseApprovalStatus.REJECTED -> LogoutRed
                        else -> TargetBlue
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${exp.officerName} • ${exp.expenseCategory}",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.5.sp
                                    )
                                    Text(
                                        text = "${exp.dateLabel} • ${exp.totalKm} KM",
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(shape = RoundedCornerShape(8.dp), color = badgeColor) {
                                    Text(
                                        text = exp.status,
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Travel ₹${exp.travelAmount.toInt()}", fontSize = 12.sp)
                                Text("Other ₹${exp.otherAmount.toInt()}", fontSize = 12.sp)
                                Text("Total ₹${exp.totalAmount.toInt()}", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = BrandCrimson)
                            }
                            if (exp.policyNote.isNotBlank()) {
                                Text(
                                    text = exp.policyNote,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (exp.billPhotoPath.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.clickable { previewPhotoPath = exp.billPhotoPath }
                                ) {
                                    Text(
                                        text = "View Bill Attachment",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            if (canReview && exp.status == ExpenseApprovalStatus.PENDING) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onReviewExpense(exp.id, ExpenseApprovalStatus.APPROVED, "Approved") },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = CollectionsEmerald, modifier = Modifier.size(13.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Approve", fontSize = 11.5.sp, color = CollectionsEmerald, fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = { onReviewExpense(exp.id, ExpenseApprovalStatus.REJECTED, "Rejected by Reviewer") },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Icon(Icons.Outlined.Cancel, contentDescription = null, tint = LogoutRed, modifier = Modifier.size(13.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Reject", fontSize = 11.5.sp, color = LogoutRed, fontWeight = FontWeight.Bold)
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
private fun AuditHistoryTab(
    history: List<ApprovalHistoryRecord>,
    modifier: Modifier = Modifier
) {
    val timeFormat = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.US) }
    if (history.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Outlined.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(36.dp))
                Spacer(modifier = Modifier.height(6.dp))
                Text("No audit trail entries yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(items = history, key = { it.id }) { entry ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${entry.action} • ${entry.officerName}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = BrandCrimsonDark
                            )
                            Text(
                                text = timeFormat.format(Date(entry.createdAtMillis)),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "By ${entry.actorName} (${entry.actorRole}) • Date ${entry.workDateKey}",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (entry.remarks.isNotBlank()) {
                            Text(
                                text = entry.remarks,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun statusBadgeColors(status: String): Pair<Color, Color> = when (status) {
    PunchApprovalStatus.APPROVED -> CollectionsEmerald to CollectionsEmerald
    PunchApprovalStatus.PENDING -> TravelingAmber to TravelingAmber
    PunchApprovalStatus.REJECTED -> LogoutRed to LogoutRed
    else -> TargetBlue to TargetBlue
}
