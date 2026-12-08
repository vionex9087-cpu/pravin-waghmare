package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import com.example.ui.icons.CalendarMonth
import androidx.compose.material.icons.outlined.Person
import com.example.ui.icons.PictureAsPdf
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import com.example.ui.icons.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DesignationCatalog
import com.example.data.TravelingDayEntry
import com.example.data.TravelingSheetRecord
import com.example.data.UserFormRecord
import com.example.ui.components.FormSheetActiveBg
import com.example.ui.components.FormSheetBorder
import com.example.ui.components.FormSheetDarkText
import com.example.ui.components.FormSheetEditableBg
import com.example.ui.components.FormSheetMutedHint
import com.example.ui.components.FormSheetNavy
import com.example.ui.components.LocalCompanyLogoPath
import com.example.ui.components.PdfActionChooserDialog
import com.example.ui.components.ScaledFormPaperViewport
import com.example.ui.components.SheetHeaderWithPhoto
import com.example.ui.components.SheetSectionBanner
import com.example.ui.components.TapToEditSheetValueCell
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.CollectionsEmerald
import com.example.ui.theme.TargetBlue
import com.example.util.PhotoStorageHelper
import com.example.util.TravelingSheetPdfGenerator
import kotlinx.coroutines.launch

private val TravelRedTotal = Color(0xFFEF4444)
private val TravelSundayRed = Color(0xFFDC2626)

private const val TRAVEL_BASE_WIDTH_DP = 700f
private const val TRAVEL_MIN_ZOOM = 0.75f
private const val TRAVEL_MAX_ZOOM = 2.60f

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
    val otherText: String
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
            route = route,
            openingKm = openKm,
            closingKm = closeKm,
            manualKm = manualKm,
            amount = computedAmount,
            otherExpense = computedOther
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
            otherText = if (entry.otherExpense == 0.0) "" else TravelingSheetPdfGenerator.formatSimpleNumber(entry.otherExpense)
        )
    }
}

private data class TravelTotalsSummary(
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
    onOpenAllSheets: (() -> Unit)? = null,
    onBack: () -> Unit,
    onSave: (TravelingSheetRecord, (Result<String>) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val companyLogoPath = LocalCompanyLogoPath.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val savedMsg = stringResource(R.string.tr_saved_msg)

    var selectionVersion by remember { mutableIntStateOf(0) }
    var currentRecord by remember(initialRecord.id) { mutableStateOf(initialRecord) }
    var showUserDropdown by remember { mutableStateOf(false) }

    val userOptions = remember(isAdmin, defaultOfficerName, users) {
        if (!isAdmin) {
            emptyList()
        } else {
            val deduped = linkedMapOf<String, TravelingUserOption>()
            users.forEach { u ->
                val cleanName = u.fullName.trim()
                if (cleanName.isNotEmpty()) {
                    val key = cleanName.lowercase()
                    val isOwnerUser = u.isOwnerAdmin || DesignationCatalog.isOwnerDesignation(u.designation)
                    val cleanDesignation = if (isOwnerUser) {
                        DesignationCatalog.OWNER
                    } else {
                        u.designation.ifBlank { u.systemRole }
                    }
                    if (!deduped.containsKey(key)) {
                        deduped[key] = TravelingUserOption(
                            userId = u.id,
                            fullName = cleanName,
                            designation = cleanDesignation
                        )
                    }
                }
            }
            val ownerName = defaultOfficerName.trim().ifBlank { DesignationCatalog.OWNER }
            val hasOwnerInUsers = deduped.values.any {
                DesignationCatalog.isOwnerDesignation(it.designation)
            }
            if (!hasOwnerInUsers && !deduped.containsKey(ownerName.lowercase())) {
                val combined = mutableListOf(
                    TravelingUserOption(
                        userId = "",
                        fullName = ownerName,
                        designation = DesignationCatalog.OWNER
                    )
                )
                combined.addAll(deduped.values)
                combined
            } else {
                deduped.values.sortedByDescending {
                    DesignationCatalog.isOwnerDesignation(it.designation)
                }
            }
        }
    }

    var activeId by rememberSaveable(selectionVersion, initialRecord.id) { mutableStateOf(currentRecord.id) }
    var activeCell by remember(selectionVersion, initialRecord.id) { mutableStateOf<ActiveTravelCell?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var showMonthMenu by remember { mutableStateOf(false) }
    var showPdfChooser by remember { mutableStateOf(false) }
    var userZoom by rememberSaveable { mutableFloatStateOf(1.0f) }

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
            var kmSum = 0
            var amtSum = 0.0
            var otherSum = 0.0
            for (row in dayRows) {
                kmSum += row.computedKm
                amtSum += row.computedAmount
                otherSum += row.computedOther
            }
            TravelTotalsSummary(
                totalKm = kmSum,
                totalAmount = amtSum,
                totalOther = otherSum,
                totalExpenses = amtSum + otherSum
            )
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    photoPath = PhotoStorageHelper.savePickedPhoto(context, uri, "travel")
                } catch (_: Exception) {
                    snackbarHostState.showSnackbar("Failed to load photo")
                }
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
                    logoPath = companyLogoPath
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
                    logoPath = companyLogoPath
                )
            } catch (e: Exception) {
                snackbarHostState.showSnackbar(e.localizedMessage ?: "PDF export failed")
            }
        }
    }

    val horizontalScroll = rememberScrollState()
    // Proportional base column weights summing to ~676dp inside 700dp paper (minus 24dp horizontal padding)
    val baseColWidths = remember {
        listOf(78f, 44f, 186f, 64f, 64f, 44f, 62f, 66f, 68f)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .padding(horizontal = 6.dp),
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
                        Text(
                            text = stringResource(R.string.module_traveling),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box {
                            Surface(
                                onClick = { showMonthMenu = true },
                                shape = RoundedCornerShape(99.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CalendarMonth,
                                        contentDescription = null,
                                        tint = BrandCrimson,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = monthYearLabel,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showMonthMenu,
                                onDismissRequest = { showMonthMenu = false }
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
                        IconButton(
                            onClick = { showPdfChooser = true },
                            modifier = Modifier.testTag("tr_form_share_pdf_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PictureAsPdf,
                                contentDescription = stringResource(R.string.tr_share_pdf),
                                tint = TargetBlue
                            )
                        }
                        if (isAdmin && onOpenAllSheets != null) {
                            IconButton(
                                onClick = onOpenAllSheets,
                                modifier = Modifier.testTag("tr_all_sheets_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.List,
                                    contentDescription = stringResource(R.string.ts_all_sheets_btn),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    if (isAdmin && userOptions.isNotEmpty()) {
                        val selectedOption = userOptions.firstOrNull { opt ->
                            (currentRecord.userId.isNotBlank() && opt.userId == currentRecord.userId) ||
                                (currentRecord.userId.isBlank() && opt.userId.isBlank() &&
                                    (currentRecord.officerName.isBlank() || currentRecord.officerName.equals(opt.fullName, ignoreCase = true)))
                        } ?: userOptions.firstOrNull { opt ->
                            opt.fullName.equals(officerName, ignoreCase = true)
                        } ?: userOptions.first()

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = TargetBlue.copy(alpha = 0.09f),
                                    border = BorderStroke(1.dp, TargetBlue.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .widthIn(min = 140.dp, max = 340.dp)
                                        .heightIn(min = 38.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showUserDropdown = true }
                                        .testTag("tr_user_dropdown_selector")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Person,
                                            contentDescription = null,
                                            tint = TargetBlue,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = selectedOption.fullName,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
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
                                    onDismissRequest = { showUserDropdown = false }
                                ) {
                                    userOptions.forEach { option ->
                                        val isSelected = option.userId == selectedOption.userId &&
                                            option.fullName.equals(selectedOption.fullName, ignoreCase = true)
                                        DropdownMenuItem(
                                            text = {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = option.fullName,
                                                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                            fontSize = 13.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = option.designation,
                                                            fontSize = 11.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    if (isSelected) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = TargetBlue,
                                                            modifier = Modifier.size(18.dp)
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
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showPdfChooser = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, TargetBlue),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(
                                Icons.Outlined.PictureAsPdf,
                                contentDescription = null,
                                tint = TargetBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.tr_share_pdf),
                                color = TargetBlue,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Button(
                            onClick = {
                                activeCell = null
                                val rec = buildRecord()
                                if (rec.officerName.isBlank()) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Officer Name is required")
                                    }
                                    return@Button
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
                            enabled = !isSaving,
                            colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("tr_save_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Icon(Icons.Rounded.Save, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = stringResource(R.string.tr_save), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        ScaledFormPaperViewport(
            baseWidthDp = TRAVEL_BASE_WIDTH_DP,
            userZoom = userZoom,
            minZoom = TRAVEL_MIN_ZOOM,
            maxZoom = TRAVEL_MAX_ZOOM,
            onZoomChange = { userZoom = it },
            horizontalScroll = horizontalScroll,
            modifier = Modifier
                .padding(innerPadding)
                .imePadding()
        ) { s, sdp, ssp ->
            val colWidths = remember(s) { baseColWidths.map { sdp(it) } }
            val borderW = (0.7f * s).coerceAtLeast(0.5f).dp
            val rowHeight = sdp(32f)

            SheetHeaderWithPhoto(
                showTaglineOrange = false,
                photoPath = photoPath,
                photoHintText = "CLICK TO ADD PHOTO",
                onPickPhoto = {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                scale = s
            )

            SheetSectionBanner(
                title = "MONTHLY TRAVEL EXPENSE STATEMENT - ${monthYearLabel.trim().ifEmpty { TravelingSheetRecord.monthTitle(yearNumber, monthNumber) }.uppercase()}",
                backgroundColor = FormSheetNavy,
                scale = s
            )

            Row(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .width(sdp(88f))
                        .height(sdp(38f))
                        .border(borderW, FormSheetBorder)
                        .background(Color.White)
                        .padding(horizontal = sdp(5f)),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = "OFFICER NAME -",
                        fontSize = ssp(9.4f),
                        fontWeight = FontWeight.ExtraBold,
                        color = FormSheetDarkText,
                        maxLines = 1
                    )
                }
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveTravelCell.OfficerName,
                    value = officerName,
                    placeholder = "OFFICER NAME",
                    height = sdp(38f),
                    scale = s,
                    maxLines = 1,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveTravelCell.OfficerName },
                    onValueChange = { officerName = it },
                    onNext = { activeCell = ActiveTravelCell.OfficerName.nextCell(dayRows.size) },
                    modifier = Modifier.weight(1.9f).testTag("tr_officer_input")
                )
                Box(
                    modifier = Modifier
                        .width(sdp(78f))
                        .height(sdp(38f))
                        .border(borderW, FormSheetBorder)
                        .background(Color.White)
                        .padding(horizontal = sdp(5f)),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = "DESIGNATION -",
                        fontSize = ssp(9.0f),
                        fontWeight = FontWeight.ExtraBold,
                        color = FormSheetDarkText,
                        maxLines = 1
                    )
                }
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveTravelCell.Designation,
                    value = designation,
                    placeholder = "ASM",
                    height = sdp(38f),
                    scale = s,
                    maxLines = 1,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveTravelCell.Designation },
                    onValueChange = { designation = it },
                    onNext = { activeCell = ActiveTravelCell.Designation.nextCell(dayRows.size) },
                    modifier = Modifier.width(sdp(72f))
                )
                Box(
                    modifier = Modifier
                        .width(sdp(46f))
                        .height(sdp(38f))
                        .border(borderW, FormSheetBorder)
                        .background(Color.White)
                        .padding(horizontal = sdp(5f)),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = "DATE -",
                        fontSize = ssp(9.4f),
                        fontWeight = FontWeight.ExtraBold,
                        color = FormSheetDarkText,
                        maxLines = 1
                    )
                }
                TapToEditSheetValueCell(
                    isActive = activeCell == ActiveTravelCell.MonthLabel,
                    value = monthYearLabel,
                    placeholder = "DECEMBER 2026",
                    height = sdp(38f),
                    scale = s,
                    maxLines = 1,
                    capitalization = KeyboardCapitalization.Characters,
                    onActivate = { activeCell = ActiveTravelCell.MonthLabel },
                    onValueChange = { monthYearLabel = it },
                    onNext = { activeCell = ActiveTravelCell.MonthLabel.nextCell(dayRows.size) },
                    modifier = Modifier.width(sdp(108f))
                )
            }

            // Table Header
            val headers = listOf(
                "DATE", "DAYS", "ROUTE", "OPENING KM",
                "CLOSING KM", "KM", "AMOUNT", "OTHER EXPENSE", "SUBTOTAL"
            )
            Row(modifier = Modifier.background(FormSheetNavy)) {
                headers.forEachIndexed { idx, title ->
                    Box(
                        modifier = Modifier
                            .width(colWidths[idx])
                            .height(sdp(32f))
                            .border((0.6f * s).coerceAtLeast(0.4f).dp, FormSheetBorder)
                            .padding(horizontal = sdp(3f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = ssp(8.8f),
                            lineHeight = ssp(10.5f),
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Day rows
            dayRows.forEachIndexed { idx, row ->
                key(row.dayOfMonth) {
                    val computedKm = row.computedKm
                    Row(modifier = Modifier.background(Color.White)) {
                        StaticTravelCell(
                            text = row.date,
                            width = colWidths[0],
                            height = rowHeight,
                            fontSize = ssp(9.5f),
                            borderWidth = borderW,
                            textColor = FormSheetDarkText,
                            fontWeight = FontWeight.Bold
                        )
                        StaticTravelCell(
                            text = row.dayName,
                            width = colWidths[1],
                            height = rowHeight,
                            fontSize = ssp(9.5f),
                            borderWidth = borderW,
                            textColor = if (row.isSunday) TravelSundayRed else FormSheetDarkText,
                            fontWeight = FontWeight.ExtraBold
                        )
                        TravelEditableCell(
                            isActive = activeCell == ActiveTravelCell.Route(idx),
                            value = row.route,
                            placeholder = "",
                            width = colWidths[2],
                            height = rowHeight,
                            fontSize = ssp(9.8f),
                            scale = s,
                            textAlign = TextAlign.Start,
                            textColor = FormSheetDarkText,
                            keyboardType = KeyboardType.Text,
                            capitalization = KeyboardCapitalization.Characters,
                            onActivate = { activeCell = ActiveTravelCell.Route(idx) },
                            onValueChange = { txt -> dayRows[idx] = row.copy(route = txt) },
                            onNext = { activeCell = ActiveTravelCell.Route(idx).nextCell(dayRows.size) }
                        )
                        TravelEditableCell(
                            isActive = activeCell == ActiveTravelCell.OpeningKm(idx),
                            value = row.openingKmText,
                            placeholder = "0",
                            width = colWidths[3],
                            height = rowHeight,
                            fontSize = ssp(9.8f),
                            scale = s,
                            textAlign = TextAlign.Center,
                            textColor = FormSheetDarkText,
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
                            fontSize = ssp(9.8f),
                            scale = s,
                            textAlign = TextAlign.Center,
                            textColor = FormSheetDarkText,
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
                            fontSize = ssp(9.8f),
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
                            fontSize = ssp(9.8f),
                            scale = s,
                            textAlign = TextAlign.Center,
                            textColor = FormSheetDarkText,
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
                            fontSize = ssp(9.8f),
                            scale = s,
                            textAlign = TextAlign.Center,
                            textColor = FormSheetDarkText,
                            keyboardType = KeyboardType.Decimal,
                            capitalization = KeyboardCapitalization.None,
                            onActivate = { activeCell = ActiveTravelCell.OtherExpense(idx) },
                            onValueChange = { txt -> dayRows[idx] = row.copy(otherText = filterMoneyInput(txt)) },
                            onNext = { activeCell = ActiveTravelCell.OtherExpense(idx).nextCell(dayRows.size) }
                        )
                        StaticTravelCell(
                            text = TravelingSheetPdfGenerator.formatMoney(row.computedSubtotal),
                            width = colWidths[8],
                            height = rowHeight,
                            fontSize = ssp(9.5f),
                            borderWidth = borderW,
                            textColor = CollectionsEmerald,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // TOTAL row matching PDF
            Row(modifier = Modifier.background(FormSheetNavy)) {
                Box(
                    modifier = Modifier
                        .width(colWidths[0] + colWidths[1] + colWidths[2])
                        .height(sdp(34f))
                        .border(borderW, FormSheetBorder),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "TOTAL",
                        color = Color.White,
                        fontSize = ssp(10f),
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                StaticTravelCell("-", colWidths[3], sdp(34f), ssp(9.8f), borderW, Color.White, FontWeight.Bold, bg = FormSheetNavy)
                StaticTravelCell("-", colWidths[4], sdp(34f), ssp(9.8f), borderW, Color.White, FontWeight.Bold, bg = FormSheetNavy)
                StaticTravelCell(totals.totalKm.toString(), colWidths[5], sdp(34f), ssp(9.8f), borderW, Color.White, FontWeight.ExtraBold, bg = FormSheetNavy)
                StaticTravelCell(
                    TravelingSheetPdfGenerator.formatMoney(totals.totalAmount),
                    colWidths[6],
                    sdp(34f),
                    ssp(9.8f),
                    borderW,
                    Color.White,
                    FontWeight.ExtraBold,
                    bg = FormSheetNavy
                )
                StaticTravelCell(
                    TravelingSheetPdfGenerator.formatMoney(totals.totalOther),
                    colWidths[7],
                    sdp(34f),
                    ssp(9.8f),
                    borderW,
                    Color.White,
                    FontWeight.ExtraBold,
                    bg = FormSheetNavy
                )
                StaticTravelCell(
                    TravelingSheetPdfGenerator.formatMoney(totals.totalExpenses),
                    colWidths[8],
                    sdp(34f),
                    ssp(9.8f),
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
                    .background(Color(0xFFF8FAFC))
                    .border(borderW, FormSheetBorder)
                    .padding(vertical = sdp(10f))
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "SUBTOTAL",
                        color = Color(0xFF475569),
                        fontSize = ssp(9.5f),
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(sdp(2f)))
                    Text(
                        text = TravelingSheetPdfGenerator.formatMoney(totals.totalAmount),
                        color = FormSheetDarkText,
                        fontSize = ssp(14.5f),
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "TOTAL EXPENSES AMOUNT",
                        color = BrandCrimson,
                        fontSize = ssp(9.5f),
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(sdp(2f)))
                    Text(
                        text = TravelingSheetPdfGenerator.formatMoney(totals.totalExpenses),
                        color = BrandCrimson,
                        fontSize = ssp(14.5f),
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // Signatures bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(borderW, FormSheetBorder)
                    .background(Color.White)
                    .padding(horizontal = sdp(20f), vertical = sdp(18f)),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = officerName.trim().uppercase(),
                        color = FormSheetDarkText,
                        fontSize = ssp(10.5f),
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(sdp(8f)))
                    HorizontalDivider(thickness = (1.2f * s).coerceAtLeast(0.8f).dp, color = FormSheetDarkText)
                    Spacer(modifier = Modifier.height(sdp(5f)))
                    Text(
                        text = "OFFICER SIGNATURE",
                        color = FormSheetDarkText,
                        fontSize = ssp(10f),
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.width(sdp(28f)))
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "DIRECTOR / MD",
                        color = FormSheetDarkText,
                        fontSize = ssp(10.5f),
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(sdp(8f)))
                    HorizontalDivider(thickness = (1.2f * s).coerceAtLeast(0.8f).dp, color = FormSheetDarkText)
                    Spacer(modifier = Modifier.height(sdp(5f)))
                    Text(
                        text = "AUTHORIZED SIGNATORY",
                        color = FormSheetDarkText,
                        fontSize = ssp(10f),
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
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
            .height(height)
            .background(bg)
            .border(borderWidth, FormSheetBorder)
            .padding(horizontal = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = fontSize,
            fontWeight = fontWeight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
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
    onNext: () -> Unit
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .background(if (isActive) FormSheetActiveBg else FormSheetEditableBg)
            .border(
                width = if (isActive) (1.5f * scale).coerceAtLeast(1.1f).dp else (0.7f * scale).coerceAtLeast(0.4f).dp,
                color = if (isActive) BrandCrimson else FormSheetBorder
            )
            .clickable(onClick = onActivate)
            .padding(horizontal = (4f * scale).dp),
        contentAlignment = if (textAlign == TextAlign.Start) Alignment.CenterStart else Alignment.Center
    ) {
        if (isActive) {
            val focusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) { focusRequester.requestFocus() }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = keyboardType,
                    capitalization = capitalization,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(onNext = { onNext() }),
                textStyle = TextStyle(
                    color = textColor,
                    fontSize = fontSize,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = textAlign
                ),
                cursorBrush = SolidColor(BrandCrimson),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )
        } else {
            Text(
                text = value.ifEmpty { placeholder },
                color = if (value.isEmpty()) FormSheetMutedHint else textColor,
                fontSize = fontSize,
                fontWeight = if (value.isEmpty()) FontWeight.SemiBold else FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = textAlign,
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
