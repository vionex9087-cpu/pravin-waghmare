package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import com.example.ui.icons.CalendarMonth
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.DesignationCatalog
import com.example.data.OperationsAccessHelper
import com.example.data.TravelingDayEntry
import com.example.data.TravelingSheetRecord
import com.example.data.UserFormRecord
import com.example.ui.components.AutoFitSingleLineText
import com.example.ui.components.FormSheetActiveBg
import com.example.ui.components.FormSheetEditableBg
import com.example.ui.components.FormSheetMutedHint
import com.example.ui.components.LocalCompanyLogoPath
import com.example.ui.components.LocalCompanyProfile
import com.example.ui.components.PdfActionChooserDialog
import com.example.ui.components.ScaledFormPaperViewport
import com.example.ui.components.SheetHeaderWithPhoto
import com.example.ui.components.SheetSectionBanner
import com.example.ui.components.TapToEditSheetValueCell
import com.example.ui.components.TopBarFormActions
import com.example.ui.components.rememberUniversalFilePicker
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.CollectionsEmerald
import com.example.ui.theme.TargetBlue
import com.example.util.PhotoStorageHelper
import com.example.util.TravelingSheetPdfGenerator
import kotlinx.coroutines.launch

private val TravelBannerBlue = Color(0xFF1E40AF)
private val TravelTableHeaderBlue = Color(0xFF1D4ED8)
private val TravelTotalBarBlue = Color(0xFF1E3A8A)
private val TravelGridBorder = Color(0xFF94A3B8)
private val TravelSlateText = Color(0xFF1E293B)
private val TravelLabelBg = Color(0xFFEFF6FF)
private val TravelSoftRowBg = Color(0xFFF8FAFC)
private val TravelRedTotal = Color(0xFFDC2626)
private val TravelSundayRed = Color(0xFFDC2626)

private const val TRAVEL_BASE_WIDTH_DP = 750f
private const val TRAVEL_MIN_ZOOM = 0.45f
private const val TRAVEL_MAX_ZOOM = 3.50f

private sealed interface ActiveTravelCell {
    data object OfficerName : ActiveTravelCell
    data object Designation : ActiveTravelCell
    data object MonthLabel : ActiveTravelCell
    data class Route(val index: Int) : ActiveTravelCell
    data class OpeningKm(val index: Int) : ActiveTravelCell
    data class ClosingKm(val index: Int) : ActiveTravelCell
    data class ManualKm(val index: Int) : ActiveTravelCell
    data class Amount(val index: Int) : ActiveTravelCell
    data class OtherExpense(val index: Int) : ActiveTravelCell

    fun nextCell(dayCount: Int): ActiveTravelCell? = when (this) {
        OfficerName -> Designation
        Designation -> MonthLabel
        MonthLabel -> if (dayCount > 0) Route(0) else null
        is Route -> OpeningKm(index)
        is OpeningKm -> ClosingKm(index)
        is ClosingKm -> Amount(index)
        is ManualKm -> Amount(index)
        is Amount -> OtherExpense(index)
        is OtherExpense -> if (index + 1 < dayCount) Route(index + 1) else null
    }
}

private data class TravelDayRowUi(
    val dayOfMonth: Int,
    val date: String,
    val dayName: String,
    val isSunday: Boolean,
    val route: String,
    val openingKmText: String,
    val closingKmText: String,
    val manualKmText: String,
    val amountText: String,
    val otherText: String,
    val otherExpenseNote: String = ""
) {
    val computedKm: Int
        get() {
            val manual = manualKmText.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()?.coerceAtLeast(0)
            if (manual != null) return manual
            val openKm = openingKmText.toIntOrNull()?.coerceAtLeast(0) ?: 0
            val closeKm = closingKmText.toIntOrNull()?.coerceAtLeast(0) ?: 0
            return (closeKm - openKm).coerceAtLeast(0)
        }

    val computedAmount: Double
        get() = amountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    val computedOther: Double
        get() = otherText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    val computedSubtotal: Double
        get() = computedAmount + computedOther

    fun toEntry(): TravelingDayEntry {
        val openKm = openingKmText.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val closeKm = closingKmText.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val manualKm = manualKmText.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()?.coerceAtLeast(0)
        return TravelingDayEntry(
            dayOfMonth = dayOfMonth,
            date = date,
            dayName = dayName,
            isSunday = isSunday,
            route = com.example.util.RouteTextFormatter.finalizeRoute(route),
            openingKm = openKm,
            closingKm = closeKm,
            manualKm = manualKm,
            amount = computedAmount,
            otherExpense = computedOther,
            otherExpenseNote = otherExpenseNote
        )
    }

    companion object {
        fun fromEntry(entry: TravelingDayEntry): TravelDayRowUi = TravelDayRowUi(
            dayOfMonth = entry.dayOfMonth,
            date = entry.date,
            dayName = entry.dayName,
            isSunday = entry.isSunday,
            route = entry.route,
            openingKmText = if (entry.openingKm == 0) "" else entry.openingKm.toString(),
            closingKmText = if (entry.closingKm == 0) "" else entry.closingKm.toString(),
            manualKmText = entry.manualKm?.toString() ?: "",
            amountText = if (entry.amount == 0.0) "" else TravelingSheetPdfGenerator.formatSimpleNumber(entry.amount),
            otherText = if (entry.otherExpense == 0.0) "" else TravelingSheetPdfGenerator.formatSimpleNumber(entry.otherExpense),
            otherExpenseNote = entry.otherExpenseNote
        )
    }
}

private data class TravelTotalsSummary(
    val totalOpeningKm: Int,
    val totalClosingKm: Int,
    val totalKm: Int,
    val totalAmount: Double,
    val totalOther: Double,
    val totalExpenses: Double
)

private data class TravelingUserOption(
    val userId: String,
    val fullName: String,
    val designation: String
)

@Composable
fun TravelingSheetFormScreen(
    initialRecord: TravelingSheetRecord,
    defaultOfficerName: String,
    defaultDesignation: String,
    isAdmin: Boolean = false,
    users: List<UserFormRecord> = emptyList(),
    allSheets: List<TravelingSheetRecord> = emptyList(),
    @Suppress("UNUSED_PARAMETER") onOpenAllSheets: (() -> Unit)? = null,
    onBack: () -> Unit,
    onSave: (TravelingSheetRecord, (Result<String>) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val companyLogoPath = LocalCompanyLogoPath.current
    val companyProfile = LocalCompanyProfile.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val savedMsg = stringResource(R.string.tr_saved_msg)

    var selectionVersion by remember { mutableIntStateOf(0) }
    var currentRecord by remember(initialRecord.id) { mutableStateOf(initialRecord) }
    var showUserDropdown by remember { mutableStateOf(false) }

    val userOptions = remember(isAdmin, users) {
        if (!isAdmin) {
            emptyList()
        } else {
            val deduped = linkedMapOf<String, TravelingUserOption>()
            users.forEach { u ->
                val isExcludedUser = OperationsAccessHelper.isExcludedFromReports(u)
                val cleanName = u.fullName.trim()
                if (!isExcludedUser && cleanName.isNotEmpty()) {
                    val key = cleanName.lowercase()
                    val cleanDesignation = u.designation.ifBlank { u.systemRole }
                    if (!deduped.containsKey(key)) {
                        deduped[key] = TravelingUserOption(
                            userId = u.id,
                            fullName = cleanName,
                            designation = cleanDesignation
                        )
                    }
                }
            }
            deduped.values.toList()
        }
    }

    var activeId by rememberSaveable(selectionVersion, initialRecord.id) { mutableStateOf(currentRecord.id) }
    var activeCell by remember(selectionVersion, initialRecord.id) { mutableStateOf<ActiveTravelCell?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var showMonthMenu by remember { mutableStateOf(false) }
    var showPdfChooser by remember { mutableStateOf(false) }
    var userZoom by rememberSaveable { mutableFloatStateOf(1.0f) }
    var detailOtherExpenseIdx by remember { mutableStateOf<Int?>(null) }
    var detailOtherNoteDraft by remember { mutableStateOf("") }

    BackHandler {
        activeCell = null
        onBack()
    }

    var officerName by rememberSaveable(selectionVersion, initialRecord.id) {
        mutableStateOf(currentRecord.officerName.ifBlank { defaultOfficerName })
    }
    var designation by rememberSaveable(selectionVersion, initialRecord.id) {
        mutableStateOf(currentRecord.designation.ifBlank { defaultDesignation.uppercase() })
    }
    var monthNumber by rememberSaveable(selectionVersion, initialRecord.id) { mutableIntStateOf(currentRecord.monthNumber) }
    var yearNumber by rememberSaveable(selectionVersion, initialRecord.id) { mutableIntStateOf(currentRecord.yearNumber) }
    var monthYearLabel by rememberSaveable(selectionVersion, initialRecord.id) { mutableStateOf(currentRecord.monthYearLabel) }
    var photoPath by rememberSaveable(selectionVersion, initialRecord.id) { mutableStateOf(currentRecord.photoPath) }

    val dayRows = remember(selectionVersion, initialRecord.id) {
        mutableStateListOf<TravelDayRowUi>().apply {
            addAll(currentRecord.days.map { TravelDayRowUi.fromEntry(it) })
        }
    }

    LaunchedEffect(allSheets, currentRecord.id) {
        val id = currentRecord.id
        if (id.isNotBlank() && !isSaving && activeCell == null) {
            val remote = allSheets.firstOrNull { it.id == id }
            if (remote != null && remote.updatedAtMillis > currentRecord.updatedAtMillis) {
                currentRecord = remote
                officerName = remote.officerName.ifBlank { defaultOfficerName }
                designation = remote.designation.ifBlank { defaultDesignation.uppercase() }
                monthNumber = remote.monthNumber
                yearNumber = remote.yearNumber
                monthYearLabel = remote.monthYearLabel
                photoPath = remote.photoPath
                dayRows.clear()
                dayRows.addAll(remote.days.map { TravelDayRowUi.fromEntry(it) })
            }
        }
    }

    val totals by remember {
        derivedStateOf {
            var openingSum = 0
            var closingSum = 0
            var kmSum = 0
            var amtSum = 0.0
            var otherSum = 0.0
            for (row in dayRows) {
                openingSum += row.openingKmText.toIntOrNull()?.coerceAtLeast(0) ?: 0
                closingSum += row.closingKmText.toIntOrNull()?.coerceAtLeast(0) ?: 0
                kmSum += row.computedKm
                amtSum += row.computedAmount
                otherSum += row.computedOther
            }
            TravelTotalsSummary(
                totalOpeningKm = openingSum,
                totalClosingKm = closingSum,
                totalKm = kmSum,
                totalAmount = amtSum,
                totalOther = otherSum,
                totalExpenses = amtSum + otherSum
            )
        }
    }

    val photoPicker = rememberUniversalFilePicker(
        title = "Upload Travel Photo / Bill / File",
        subtitle = "Capture live via Camera or pick from Gallery, WhatsApp files, Downloads, or any format.",
        currentPhotoPath = photoPath,
        onRemovePhoto = { photoPath = "" }
    ) { uri ->
        scope.launch {
            try {
                photoPath = PhotoStorageHelper.savePickedPhoto(context, uri, "travel")
            } catch (_: Exception) {
                snackbarHostState.showSnackbar("Failed to load photo or file")
            }
        }
    }

    fun switchMonth(newMonth: Int, newYear: Int) {
        monthNumber = newMonth
        yearNumber = newYear
        monthYearLabel = TravelingSheetRecord.monthTitle(newYear, newMonth)
        val regenerated = TravelingSheetRecord.generateDaysForMonth(
            year = newYear,
            monthOneBased = newMonth,
            existing = dayRows.map { it.toEntry() }
        )
        dayRows.clear()
        dayRows.addAll(regenerated.map { TravelDayRowUi.fromEntry(it) })
    }

    fun buildRecord(): TravelingSheetRecord = currentRecord.copy(
        id = activeId,
        officerName = officerName.trim(),
        designation = designation.trim().ifEmpty { "ASM" },
        monthNumber = monthNumber,
        yearNumber = yearNumber,
        monthYearLabel = monthYearLabel.trim().ifEmpty {
            TravelingSheetRecord.monthTitle(yearNumber, monthNumber)
        },
        photoPath = photoPath,
        days = dayRows.map { it.toEntry() }
    )

    fun downloadPdf() {
        activeCell = null
        scope.launch {
            try {
                val (_, savedAt) = TravelingSheetPdfGenerator.downloadPdf(
                    context = context,
                    record = buildRecord(),
                    logoPath = companyLogoPath,
                    companyProfile = companyProfile
                )
                snackbarHostState.showSnackbar("PDF saved to $savedAt")
            } catch (e: Exception) {
                snackbarHostState.showSnackbar(e.localizedMessage ?: "PDF download failed")
            }
        }
    }

    fun sharePdf() {
        activeCell = null
        scope.launch {
            try {
                TravelingSheetPdfGenerator.generateAndSharePdf(
                    context = context,
                    record = buildRecord(),
                    logoPath = companyLogoPath,
                    companyProfile = companyProfile
                )
            } catch (e: Exception) {
                snackbarHostState.showSnackbar(e.localizedMessage ?: "PDF export failed")
            }
        }
    }

    val horizontalScroll = rememberScrollState()
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val longestRouteText by remember {
        derivedStateOf {
            dayRows.maxByOrNull { it.route.length }?.route.orEmpty()
        }
    }
    val dynamicRouteWidthDp = remember(longestRouteText, density, textMeasurer) {
        if (longestRouteText.isBlank()) {
            320f
        } else {
            val measuredPx = textMeasurer.measure(
                text = longestRouteText,
                style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold),
                maxLines = 1,
                softWrap = false
            ).size.width
            val measuredDp = with(density) { measuredPx.toDp().value }
            (measuredDp + 36f).coerceIn(320f, 980f)
        }
    }
    // Doubled column widths while keeping fitWidthDp = TRAVEL_BASE_WIDTH_DP (750f) so rendered text truly doubles on mobile with horizontal scroll
    val baseColWidths = remember(dynamicRouteWidthDp) {
        listOf(148f, 88f, dynamicRouteWidthDp, 138f, 138f, 82f, 118f, 160f, 134f)
    }
    val totalPaperWidthDp = remember(baseColWidths) { baseColWidths.sum() }

    val rawShortMonth = TravelingSheetRecord.MONTH_NAMES.getOrNull(monthNumber - 1)?.take(3) ?: "DEC"
    val shortMonthName = rawShortMonth.lowercase(java.util.Locale.US)
        .replaceFirstChar { it.titlecase(java.util.Locale.US) }
    val shortYearTwoDigits = (yearNumber % 100).toString().padStart(2, '0')
    val compactMonthBadge = "$shortMonthName $shortYearTwoDigits"

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("tr_form_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                        AutoFitSingleLineText(
                            text = stringResource(R.string.module_traveling),
                            maxFontSize = 17.sp,
                            minFontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            textModifier = Modifier.testTag("tr_topbar_title")
                        )
                        Box {
                            IconButton(
                                onClick = { showMonthMenu = true },
                                modifier = Modifier.testTag("tr_month_selector_pill")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarMonth,
                                    contentDescription = "Select month",
                                    tint = BrandCrimson,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showMonthMenu,
                                onDismissRequest = { showMonthMenu = false },
                                modifier = Modifier.heightIn(max = 340.dp)
                            ) {
                                TravelingSheetRecord.MONTH_NAMES.forEachIndexed { idx, name ->
                                    val mNum = idx + 1
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "$name $yearNumber",
                                                fontWeight = FontWeight.Bold
                                            )
                                        },
                                        onClick = {
                                            switchMonth(mNum, yearNumber)
                                            showMonthMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        TopBarFormActions(
                            onPdfClick = {
                                activeCell = null
                                showPdfChooser = true
                            },
                            onSaveClick = {
                                if (isSaving) return@TopBarFormActions
                                activeCell = null
                                val rec = buildRecord()
                                if (rec.officerName.isBlank()) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Officer Name is required")
                                    }
                                    return@TopBarFormActions
                                }
                                isSaving = true
                                onSave(rec) { result ->
                                    isSaving = false
                                    result.onSuccess { newId ->
                                        activeId = newId
                                        scope.launch { snackbarHostState.showSnackbar(savedMsg) }
                                    }.onFailure { err ->
                                        scope.launch {
                                            snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to save")
                                        }
                                    }
                                }
                            },
                            isSaving = isSaving,
                            pdfTestTag = "tr_form_share_pdf_button",
                            saveTestTag = "tr_save_button",
                            iconOnlyPdf = true,
                            iconOnlySave = true,
                            animateSaveIcon = true
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isAdmin && userOptions.isNotEmpty()) {
                            val selectedOption = userOptions.firstOrNull { opt ->
                                (currentRecord.userId.isNotBlank() && opt.userId == currentRecord.userId) ||
                                    (currentRecord.userId.isBlank() && opt.userId.isBlank() &&
                                        (currentRecord.officerName.isBlank() || currentRecord.officerName.equals(opt.fullName, ignoreCase = true)))
                            } ?: userOptions.firstOrNull { opt ->
                                opt.fullName.equals(officerName, ignoreCase = true)
                            } ?: userOptions.first()

                            Box(modifier = Modifier.weight(1f)) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = TargetBlue.copy(alpha = 0.08f),
                                    border = BorderStroke(0.8.dp, TargetBlue.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 38.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showUserDropdown = true }
                                        .testTag("tr_user_dropdown_selector")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Person,
                                            contentDescription = null,
                                            tint = TargetBlue,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = selectedOption.fullName,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = TravelSlateText,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowDropDown,
                                            contentDescription = null,
                                            tint = TargetBlue,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = showUserDropdown,
                                    onDismissRequest = { showUserDropdown = false },
                                    modifier = Modifier
                                        .widthIn(min = 240.dp, max = 360.dp)
                                        .heightIn(max = 360.dp)
                                ) {
                                    userOptions.forEach { option ->
                                        val isSelected = option.userId == selectedOption.userId &&
                                            option.fullName.equals(selectedOption.fullName, ignoreCase = true)
                                        DropdownMenuItem(
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            text = {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Text(
                                                        text = "${option.fullName} (${option.designation})",
                                                        fontSize = 13.5.sp,
                                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                                                        color = TravelSlateText,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    if (isSelected) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = TargetBlue,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                }
                                            },
                                            onClick = {
                                                showUserDropdown = false
                                                val matched = allSheets.firstOrNull { s ->
                                                    (option.userId.isNotBlank() && s.userId == option.userId) ||
                                                        (option.userId.isBlank() && s.userId.isBlank() &&
                                                            s.officerName.equals(option.fullName, ignoreCase = true)) ||
                                                        (option.fullName.isNotBlank() &&
                                                            s.officerName.equals(option.fullName, ignoreCase = true))
                                                }
                                                val baseSheet = matched ?: TravelingSheetRecord(
                                                    userId = option.userId,
                                                    officerName = option.fullName,
                                                    designation = option.designation.uppercase()
                                                )
                                                val nextSheet = if (baseSheet.userId.isBlank() && option.userId.isNotBlank()) {
                                                    baseSheet.copy(userId = option.userId)
                                                } else baseSheet
                                                activeCell = null
                                                currentRecord = nextSheet
                                                selectionVersion++
                                            }
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = officerName.ifBlank { defaultOfficerName.ifBlank { "Officer" } },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = TravelSlateText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = compactMonthBadge,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = BrandCrimson,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .padding(start = 6.dp)
                                .clickable { showMonthMenu = true }
                        )
                    }
                    val kmAudit by remember {
                        derivedStateOf {
                            com.example.data.TravelingAnomalyVerifier.verify(dayRows.map { it.toEntry() })
                        }
                    }
                    var showAuditDialog by remember { mutableStateOf(false) }
                    if (showAuditDialog) {
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { showAuditDialog = false },
                            title = {
                                Text(
                                    text = if (kmAudit.needsTargetedApproval) "KM Anomaly Audit (${kmAudit.flaggedDaysCount} Flagged)" else "Monthly KM Verification",
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (kmAudit.needsTargetedApproval) BrandCrimson else Color(0xFF065F46)
                                )
                            },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Active Days: ${kmAudit.totalActiveDays} • Normal (Auto): ${kmAudit.normalDaysCount} • Flagged: ${kmAudit.flaggedDaysCount}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Total KM: ${kmAudit.totalKm} • Total Expense: ₹${kmAudit.totalExpense.toInt()}",
                                        fontSize = 12.sp
                                    )
                                    if (kmAudit.anomalies.isEmpty()) {
                                        Text(
                                            text = "All KM readings are continuous and normal. Ready for monthly review.",
                                            fontSize = 12.sp,
                                            color = Color(0xFF065F46),
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    } else {
                                        HorizontalDivider()
                                        kmAudit.anomalies.take(8).forEach { flag ->
                                            Text(
                                                text = "• [${flag.type.label}] ${flag.message}",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = BrandCrimson
                                            )
                                        }
                                        Text(
                                            text = "Targeted approval required by Admin / SM / ASM for flagged dates only.",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            },
                            confirmButton = {
                                TextButton(onClick = { showAuditDialog = false }) { Text("Close", fontWeight = FontWeight.ExtraBold) }
                            }
                        )
                    }
                    if (kmAudit.totalActiveDays > 0) {
                        val stripBg = if (kmAudit.needsTargetedApproval) Color(0xFFFEF2F2) else Color(0xFFECFDF5)
                        val stripFg = if (kmAudit.needsTargetedApproval) BrandCrimson else Color(0xFF065F46)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(stripBg)
                                .clickable { showAuditDialog = true }
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                                .testTag("traveling_km_audit_banner"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (kmAudit.needsTargetedApproval) {
                                    "⚠ ${kmAudit.flaggedDaysCount} KM Anomaly • Tap to Review"
                                } else {
                                    "✓ ${kmAudit.normalDaysCount} Normal Days Verified (${kmAudit.totalKm} KM)"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = stripFg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Details",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = stripFg
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    ) { innerPadding ->
        ScaledFormPaperViewport(
            baseWidthDp = totalPaperWidthDp,
            fitWidthDp = TRAVEL_BASE_WIDTH_DP,
            userZoom = userZoom,
            minZoom = TRAVEL_MIN_ZOOM,
            maxZoom = TRAVEL_MAX_ZOOM,
            onZoomChange = { userZoom = it },
            horizontalScroll = horizontalScroll,
            modifier = Modifier
                .padding(innerPadding)
                .imePadding()
        ) { s, sdp, ssp ->
            val colWidths = remember(s, baseColWidths) { baseColWidths.map { sdp(it) } }
            val borderW = (0.7f * s).coerceAtLeast(0.5f).dp
            val rowHeight = sdp(52f)

            SheetHeaderWithPhoto(
                showTaglineOrange = false,
                photoPath = photoPath,
                photoHintText = "CAMERA / GALLERY",
                onPickPhoto = {
                    photoPicker.open()
                },
                scale = s
            )

            SheetSectionBanner(
                title = "MONTHLY TRAVEL EXPENSE STATEMENT - ${monthYearLabel.trim().ifEmpty { TravelingSheetRecord.monthTitle(yearNumber, monthNumber) }.uppercase()}",
                backgroundColor = TravelBannerBlue,
                scale = s
            )

            Row(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .width(sdp(158f))
                        .height(sdp(48f))
                        .border(borderW, TravelGridBorder)
                        .background(TravelLabelBg)
                        .padding(horizontal = sdp(8f)),
                    contentAlignment = Alignment.CenterStart
                ) {
                    AutoFitSingleLineText(
                        text = "OFFICER NAME -",
                        maxFontSize = ssp(15.0f),
                        minFontSize = ssp(10.0f),
                        fontWeight = FontWeight.ExtraBold,
                        color = TravelSlateText,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveTravelCell.OfficerName,
                    value = officerName,
                    placeholder = "OFFICER NAME",
                    height = sdp(48f),
                    scale = s,
                    maxLines = 1,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveTravelCell.OfficerName },
                    onValueChange = { officerName = it },
                    onNext = { activeCell = ActiveTravelCell.OfficerName.nextCell(dayRows.size) },
                    modifier = Modifier.weight(1.7f).testTag("tr_officer_input")
                )
                Box(
                    modifier = Modifier
                        .width(sdp(146f))
                        .height(sdp(48f))
                        .border(borderW, TravelGridBorder)
                        .background(TravelLabelBg)
                        .padding(horizontal = sdp(8f)),
                    contentAlignment = Alignment.CenterStart
                ) {
                    AutoFitSingleLineText(
                        text = "DESIGNATION -",
                        maxFontSize = ssp(15.0f),
                        minFontSize = ssp(10.0f),
                        fontWeight = FontWeight.ExtraBold,
                        color = TravelSlateText,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveTravelCell.Designation,
                    value = designation,
                    placeholder = "ASM",
                    height = sdp(48f),
                    scale = s,
                    maxLines = 1,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveTravelCell.Designation },
                    onValueChange = { designation = it },
                    onNext = { activeCell = ActiveTravelCell.Designation.nextCell(dayRows.size) },
                    modifier = Modifier.width(sdp(136f))
                )
                Box(
                    modifier = Modifier
                        .width(sdp(80f))
                        .height(sdp(48f))
                        .border(borderW, TravelGridBorder)
                        .background(TravelLabelBg)
                        .padding(horizontal = sdp(8f)),
                    contentAlignment = Alignment.CenterStart
                ) {
                    AutoFitSingleLineText(
                        text = "DATE -",
                        maxFontSize = ssp(15.0f),
                        minFontSize = ssp(10.0f),
                        fontWeight = FontWeight.ExtraBold,
                        color = TravelSlateText,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveTravelCell.MonthLabel,
                    value = monthYearLabel,
                    placeholder = "DECEMBER 2026",
                    height = sdp(48f),
                    scale = s,
                    maxLines = 1,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveTravelCell.MonthLabel },
                    onValueChange = { monthYearLabel = it },
                    onNext = { activeCell = ActiveTravelCell.MonthLabel.nextCell(dayRows.size) },
                    modifier = Modifier.width(sdp(210f))
                )
            }

            // Table Header — professional cobalt blue & strictly single-line clear labels
            val headers = listOf(
                "DATE", "DAYS", "ROUTE", "OPENING KM",
                "CLOSING KM", "KM", "AMOUNT", "OTHER EXPENSE", "SUBTOTAL"
            )
            Row(modifier = Modifier.background(TravelTableHeaderBlue)) {
                headers.forEachIndexed { idx, title ->
                    Box(
                        modifier = Modifier
                            .width(colWidths[idx])
                            .height(sdp(48f))
                            .border((0.8f * s).coerceAtLeast(0.6f).dp, TravelGridBorder)
                            .padding(horizontal = sdp(5f)),
                        contentAlignment = Alignment.Center
                    ) {
                        AutoFitSingleLineText(
                            text = title,
                            color = Color.White,
                            maxFontSize = ssp(15.5f),
                            minFontSize = ssp(10.5f),
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Day rows
            dayRows.forEachIndexed { idx, row ->
                key(row.dayOfMonth) {
                    val computedKm = row.computedKm
                    val rowBg = if (idx % 2 == 1) TravelSoftRowBg else Color.White
                    Row(
                        modifier = Modifier
                            .background(rowBg)
                            .height(IntrinsicSize.Min)
                    ) {
                        StaticTravelCell(
                            text = row.date,
                            width = colWidths[0],
                            height = rowHeight,
                            fontSize = ssp(17.5f),
                            borderWidth = borderW,
                            textColor = TravelSlateText,
                            fontWeight = FontWeight.Bold,
                            bg = rowBg
                        )
                        StaticTravelCell(
                            text = row.dayName,
                            width = colWidths[1],
                            height = rowHeight,
                            fontSize = ssp(17.5f),
                            borderWidth = borderW,
                            textColor = if (row.isSunday) TravelSundayRed else TravelSlateText,
                            fontWeight = FontWeight.ExtraBold,
                            bg = rowBg
                        )
                        TravelEditableCell(
                            isActive = activeCell == ActiveTravelCell.Route(idx),
                            value = row.route,
                            placeholder = "",
                            width = colWidths[2],
                            height = rowHeight,
                            fontSize = ssp(18.5f),
                            scale = s,
                            textAlign = TextAlign.Start,
                            textColor = TravelSlateText,
                            keyboardType = KeyboardType.Text,
                            capitalization = KeyboardCapitalization.Words,
                            singleLine = false,
                            onActivate = { activeCell = ActiveTravelCell.Route(idx) },
                            onValueChange = { txt ->
                                val formatted = com.example.util.RouteTextFormatter.onRouteChanged(
                                    previous = row.route,
                                    updated = txt
                                )
                                dayRows[idx] = row.copy(route = formatted)
                            },
                            onNext = {
                                val finalized = com.example.util.RouteTextFormatter.finalizeRoute(row.route)
                                dayRows[idx] = row.copy(route = finalized)
                                activeCell = ActiveTravelCell.Route(idx).nextCell(dayRows.size)
                            }
                        )
                        TravelEditableCell(
                            isActive = activeCell == ActiveTravelCell.OpeningKm(idx),
                            value = row.openingKmText,
                            placeholder = "0",
                            width = colWidths[3],
                            height = rowHeight,
                            fontSize = ssp(18.0f),
                            scale = s,
                            textAlign = TextAlign.Center,
                            textColor = TravelSlateText,
                            keyboardType = KeyboardType.Number,
                            capitalization = KeyboardCapitalization.None,
                            onActivate = { activeCell = ActiveTravelCell.OpeningKm(idx) },
                            onValueChange = { txt ->
                                dayRows[idx] = row.copy(openingKmText = txt.filter { it.isDigit() })
                            },
                            onNext = { activeCell = ActiveTravelCell.OpeningKm(idx).nextCell(dayRows.size) }
                        )
                        TravelEditableCell(
                            isActive = activeCell == ActiveTravelCell.ClosingKm(idx),
                            value = row.closingKmText,
                            placeholder = "0",
                            width = colWidths[4],
                            height = rowHeight,
                            fontSize = ssp(18.0f),
                            scale = s,
                            textAlign = TextAlign.Center,
                            textColor = TravelSlateText,
                            keyboardType = KeyboardType.Number,
                            capitalization = KeyboardCapitalization.None,
                            onActivate = { activeCell = ActiveTravelCell.ClosingKm(idx) },
                            onValueChange = { txt ->
                                dayRows[idx] = row.copy(
                                    closingKmText = txt.filter { it.isDigit() },
                                    manualKmText = ""
                                )
                            },
                            onNext = { activeCell = ActiveTravelCell.ClosingKm(idx).nextCell(dayRows.size) }
                        )
                        TravelEditableCell(
                            isActive = activeCell == ActiveTravelCell.ManualKm(idx),
                            value = if (activeCell == ActiveTravelCell.ManualKm(idx)) {
                                row.manualKmText
                            } else {
                                computedKm.toString()
                            },
                            placeholder = "0",
                            width = colWidths[5],
                            height = rowHeight,
                            fontSize = ssp(18.0f),
                            scale = s,
                            textAlign = TextAlign.Center,
                            textColor = TargetBlue,
                            keyboardType = KeyboardType.Number,
                            capitalization = KeyboardCapitalization.None,
                            onActivate = {
                                dayRows[idx] = row.copy(
                                    manualKmText = if (computedKm == 0) "" else computedKm.toString()
                                )
                                activeCell = ActiveTravelCell.ManualKm(idx)
                            },
                            onValueChange = { txt ->
                                dayRows[idx] = row.copy(manualKmText = txt.filter { it.isDigit() })
                            },
                            onNext = { activeCell = ActiveTravelCell.ManualKm(idx).nextCell(dayRows.size) }
                        )
                        TravelEditableCell(
                            isActive = activeCell == ActiveTravelCell.Amount(idx),
                            value = row.amountText,
                            placeholder = "0",
                            width = colWidths[6],
                            height = rowHeight,
                            fontSize = ssp(18.0f),
                            scale = s,
                            textAlign = TextAlign.Center,
                            textColor = TravelSlateText,
                            keyboardType = KeyboardType.Decimal,
                            capitalization = KeyboardCapitalization.None,
                            onActivate = { activeCell = ActiveTravelCell.Amount(idx) },
                            onValueChange = { txt -> dayRows[idx] = row.copy(amountText = filterMoneyInput(txt)) },
                            onNext = { activeCell = ActiveTravelCell.Amount(idx).nextCell(dayRows.size) }
                        )
                        TravelEditableCell(
                            isActive = activeCell == ActiveTravelCell.OtherExpense(idx),
                            value = row.otherText,
                            placeholder = "0",
                            width = colWidths[7],
                            height = rowHeight,
                            fontSize = ssp(18.0f),
                            scale = s,
                            textAlign = TextAlign.Center,
                            textColor = if (row.otherExpenseNote.isNotBlank()) TargetBlue else TravelSlateText,
                            keyboardType = KeyboardType.Decimal,
                            capitalization = KeyboardCapitalization.None,
                            cellModifier = Modifier.testTag("tr_other_expense_cell_$idx"),
                            onActivate = {
                                if (row.computedOther > 0.0 || row.otherExpenseNote.isNotBlank()) {
                                    activeCell = null
                                    detailOtherNoteDraft = row.otherExpenseNote
                                    detailOtherExpenseIdx = idx
                                } else {
                                    activeCell = ActiveTravelCell.OtherExpense(idx)
                                }
                            },
                            onValueChange = { txt -> dayRows[idx] = row.copy(otherText = filterMoneyInput(txt)) },
                            onNext = { activeCell = ActiveTravelCell.OtherExpense(idx).nextCell(dayRows.size) }
                        )
                        StaticTravelCell(
                            text = TravelingSheetPdfGenerator.formatMoney(row.computedSubtotal),
                            width = colWidths[8],
                            height = rowHeight,
                            fontSize = ssp(17.5f),
                            borderWidth = borderW,
                            textColor = CollectionsEmerald,
                            fontWeight = FontWeight.ExtraBold,
                            bg = rowBg
                        )
                    }
                }
            }

            // TOTAL row with corporate blue bar
            Row(modifier = Modifier.background(TravelTotalBarBlue)) {
                Box(
                    modifier = Modifier
                        .width(colWidths[0] + colWidths[1] + colWidths[2])
                        .height(sdp(52f))
                        .border(borderW, TravelGridBorder),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "TOTAL",
                        color = Color.White,
                        fontSize = ssp(18.5f),
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
                StaticTravelCell(
                    totals.totalOpeningKm.toString(),
                    colWidths[3],
                    sdp(52f),
                    ssp(18.0f),
                    borderW,
                    Color.White,
                    FontWeight.ExtraBold,
                    bg = TravelTotalBarBlue
                )
                StaticTravelCell(
                    totals.totalClosingKm.toString(),
                    colWidths[4],
                    sdp(52f),
                    ssp(18.0f),
                    borderW,
                    Color.White,
                    FontWeight.ExtraBold,
                    bg = TravelTotalBarBlue
                )
                StaticTravelCell(totals.totalKm.toString(), colWidths[5], sdp(52f), ssp(18.0f), borderW, Color.White, FontWeight.ExtraBold, bg = TravelTotalBarBlue)
                StaticTravelCell(
                    TravelingSheetPdfGenerator.formatMoney(totals.totalAmount),
                    colWidths[6],
                    sdp(52f),
                    ssp(18.0f),
                    borderW,
                    Color.White,
                    FontWeight.ExtraBold,
                    bg = TravelTotalBarBlue
                )
                StaticTravelCell(
                    TravelingSheetPdfGenerator.formatMoney(totals.totalOther),
                    colWidths[7],
                    sdp(52f),
                    ssp(18.0f),
                    borderW,
                    Color.White,
                    FontWeight.ExtraBold,
                    bg = TravelTotalBarBlue
                )
                StaticTravelCell(
                    TravelingSheetPdfGenerator.formatMoney(totals.totalExpenses),
                    colWidths[8],
                    sdp(52f),
                    ssp(18.0f),
                    borderW,
                    Color.White,
                    FontWeight.ExtraBold,
                    bg = TravelRedTotal
                )
            }

            // Summary bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TravelLabelBg)
                    .border(borderW, TravelGridBorder)
                    .padding(vertical = sdp(14f))
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AutoFitSingleLineText(
                        text = "SUBTOTAL",
                        color = TravelBannerBlue,
                        maxFontSize = ssp(15.0f),
                        minFontSize = ssp(10.5f),
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(sdp(4f)))
                    AutoFitSingleLineText(
                        text = TravelingSheetPdfGenerator.formatMoney(totals.totalAmount),
                        color = TravelSlateText,
                        maxFontSize = ssp(22.0f),
                        minFontSize = ssp(14.0f),
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AutoFitSingleLineText(
                        text = "TOTAL EXPENSES AMOUNT",
                        color = BrandCrimson,
                        maxFontSize = ssp(15.0f),
                        minFontSize = ssp(10.5f),
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(sdp(4f)))
                    AutoFitSingleLineText(
                        text = TravelingSheetPdfGenerator.formatMoney(totals.totalExpenses),
                        color = BrandCrimson,
                        maxFontSize = ssp(22.0f),
                        minFontSize = ssp(14.0f),
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Signatures bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(borderW, TravelGridBorder)
                    .background(Color.White)
                    .padding(horizontal = sdp(28f), vertical = sdp(24f)),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AutoFitSingleLineText(
                        text = officerName.trim().uppercase(),
                        color = TravelSlateText,
                        maxFontSize = ssp(16.0f),
                        minFontSize = ssp(10.5f),
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(sdp(10f)))
                    HorizontalDivider(thickness = (1.4f * s).coerceAtLeast(1.0f).dp, color = TravelSlateText)
                    Spacer(modifier = Modifier.height(sdp(6f)))
                    AutoFitSingleLineText(
                        text = "OFFICER SIGNATURE",
                        color = TravelSlateText,
                        maxFontSize = ssp(15.0f),
                        minFontSize = ssp(10.0f),
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.width(sdp(40f)))
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AutoFitSingleLineText(
                        text = "DIRECTOR / MD",
                        color = TravelSlateText,
                        maxFontSize = ssp(16.0f),
                        minFontSize = ssp(10.5f),
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(sdp(10f)))
                    HorizontalDivider(thickness = (1.4f * s).coerceAtLeast(1.0f).dp, color = TravelSlateText)
                    Spacer(modifier = Modifier.height(sdp(6f)))
                    AutoFitSingleLineText(
                        text = "AUTHORIZED SIGNATORY",
                        color = TravelSlateText,
                        maxFontSize = ssp(15.0f),
                        minFontSize = ssp(10.0f),
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(modifier = Modifier.height(sdp(20f)))
        }
    }

    if (showPdfChooser) {
        PdfActionChooserDialog(
            title = "Traveling Sheet PDF",
            onDownloadPdf = { downloadPdf() },
            onSharePdf = { sharePdf() },
            onDismiss = { showPdfChooser = false }
        )
    }

    val targetOtherIdx = detailOtherExpenseIdx
    if (targetOtherIdx != null && targetOtherIdx in dayRows.indices) {
        val targetRow = dayRows[targetOtherIdx]
        Dialog(
            onDismissRequest = { detailOtherExpenseIdx = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 440.dp)
                    .testTag("tr_other_expense_detail_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Other Expense Details",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${targetRow.date} (${targetRow.dayName}) • Amount: ${TravelingSheetPdfGenerator.formatMoney(targetRow.computedOther)}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = BrandCrimson
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TravelLabelBg,
                        border = BorderStroke(1.dp, TravelGridBorder.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Purpose / Expense Breakdown",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = TravelBannerBlue
                            )
                            Text(
                                text = targetRow.otherExpenseNote.ifBlank {
                                    "General Other Expense (no category note recorded)"
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TravelSlateText,
                                modifier = Modifier.testTag("tr_other_expense_detail_text")
                            )
                        }
                    }
                    OutlinedTextField(
                        value = detailOtherNoteDraft,
                        onValueChange = { detailOtherNoteDraft = it },
                        label = { Text("Update Details (Hidden on Print / PDF)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tr_other_expense_note_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                detailOtherExpenseIdx = null
                                activeCell = ActiveTravelCell.OtherExpense(targetOtherIdx)
                            },
                            modifier = Modifier.testTag("tr_other_expense_edit_amount_button")
                        ) {
                            Text("Edit Amount", fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { detailOtherExpenseIdx = null }) {
                            Text("Close")
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Button(
                            onClick = {
                                dayRows[targetOtherIdx] = targetRow.copy(otherExpenseNote = detailOtherNoteDraft.trim())
                                detailOtherExpenseIdx = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TargetBlue)
                        ) {
                            Text("Save Note", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StaticTravelCell(
    text: String,
    width: Dp,
    height: Dp,
    fontSize: TextUnit,
    borderWidth: Dp,
    textColor: Color,
    fontWeight: FontWeight,
    bg: Color = Color.White
) {
    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .heightIn(min = height)
            .background(bg)
            .border(borderWidth, TravelGridBorder)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = fontSize,
            lineHeight = (fontSize.value * 1.18f).sp,
            fontWeight = fontWeight,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun TravelEditableCell(
    isActive: Boolean,
    value: String,
    placeholder: String,
    width: Dp,
    height: Dp,
    fontSize: TextUnit,
    scale: Float,
    textAlign: TextAlign,
    textColor: Color,
    keyboardType: KeyboardType,
    capitalization: KeyboardCapitalization,
    onActivate: () -> Unit,
    onValueChange: (String) -> Unit,
    onNext: () -> Unit,
    cellModifier: Modifier = Modifier,
    singleLine: Boolean = true
) {
    Box(
        modifier = cellModifier
            .width(width)
            .fillMaxHeight()
            .heightIn(min = height)
            .background(if (isActive) FormSheetActiveBg else FormSheetEditableBg)
            .border(
                width = if (isActive) (1.5f * scale).coerceAtLeast(1.1f).dp else (0.7f * scale).coerceAtLeast(0.4f).dp,
                color = if (isActive) BrandCrimson else TravelGridBorder
            )
            .clickable(onClick = onActivate)
            .padding(horizontal = (6f * scale).dp, vertical = (5f * scale).dp),
        contentAlignment = if (textAlign == TextAlign.Start) Alignment.CenterStart else Alignment.Center
    ) {
        if (isActive) {
            val focusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) { focusRequester.requestFocus() }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                maxLines = if (singleLine) 1 else 4,
                keyboardOptions = KeyboardOptions(
                    keyboardType = keyboardType,
                    capitalization = capitalization,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(onNext = { onNext() }),
                textStyle = TextStyle(
                    color = textColor,
                    fontSize = fontSize,
                    lineHeight = (fontSize.value * 1.18f).sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = textAlign
                ),
                cursorBrush = SolidColor(BrandCrimson),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )
        } else if (!singleLine && value.isNotEmpty()) {
            Text(
                text = value,
                color = textColor,
                fontSize = fontSize,
                lineHeight = (fontSize.value * 1.18f).sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = textAlign,
                maxLines = 4,
                softWrap = true,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Text(
                text = value.ifEmpty { placeholder },
                color = if (value.isEmpty()) FormSheetMutedHint else textColor,
                fontSize = fontSize,
                lineHeight = (fontSize.value * 1.18f).sp,
                fontWeight = if (value.isEmpty()) FontWeight.SemiBold else FontWeight.ExtraBold,
                textAlign = textAlign,
                maxLines = if (singleLine) 1 else 4,
                softWrap = !singleLine,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun filterMoneyInput(input: String): String {
    val sb = StringBuilder()
    var hasDot = false
    for (ch in input) {
        if (ch.isDigit()) {
            sb.append(ch)
        } else if (ch == '.' && !hasDot) {
            hasDot = true
            sb.append(ch)
        }
    }
    return sb.toString().take(9)
}
