package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import com.example.ui.icons.PictureAsPdf
import com.example.ui.icons.Save
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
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
import com.example.data.MonthTargetEntry
import com.example.data.OperationsAccessHelper
import com.example.data.TargetSheet
import com.example.data.UserFormRecord
import com.example.ui.components.AutoFitSingleLineText
import com.example.ui.components.BlackwormLogoMark
import com.example.ui.components.LocalCompanyLogoPath
import com.example.ui.components.LocalCompanyProfile
import com.example.ui.components.PdfActionChooserDialog
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.BrandCrimsonDark
import com.example.ui.theme.TargetBlue
import com.example.util.TargetSheetPdfGenerator
import kotlinx.coroutines.launch

private val SheetHeaderDark = Color(0xFF0F172A)
private val SheetQuarterBg = Color(0xFFEAF2FF)
private val SheetBorder = Color(0xFF475569)
private val SheetEditableBg = Color(0xFFFAFCFF)
private val SheetActiveBg = Color(0xFFFFF5F5)
private val SheetBlueValue = Color(0xFF1D4ED8)
private val SheetDarkText = Color(0xFF090D16)
private val SheetDeskBg = Color(0xFFEDF1F6)

private const val BASE_A4_WIDTH_DP = 595f
private const val BASE_A4_HEIGHT_DP = 842f
private const val MIN_ZOOM = 0.65f
private const val MAX_ZOOM = 3.50f

private sealed interface ActiveSheetCell {
    data object Officer : ActiveSheetCell
    data object LySale : ActiveSheetCell
    data object LyColl : ActiveSheetCell
    data object CenterHq : ActiveSheetCell
    data object CurrOutstd : ActiveSheetCell
    data object YearCell : ActiveSheetCell
    data object LyOutstd : ActiveSheetCell
    data object CollTargetPct : ActiveSheetCell
    data class MonthTarget(val index: Int) : ActiveSheetCell
    data class MonthAchieve(val index: Int) : ActiveSheetCell
    data class MonthCollection(val index: Int) : ActiveSheetCell
    data class MonthActualColl(val index: Int) : ActiveSheetCell

    fun nextCell(): ActiveSheetCell? = when (this) {
        Officer -> CenterHq
        CenterHq -> LySale
        LySale -> LyColl
        LyColl -> CurrOutstd
        CurrOutstd -> LyOutstd
        LyOutstd -> CollTargetPct
        YearCell -> LyOutstd
        CollTargetPct -> MonthTarget(0)
        is MonthTarget -> MonthAchieve(index)
        is MonthAchieve -> MonthCollection(index)
        is MonthCollection -> MonthActualColl(index)
        is MonthActualColl -> if (index < 11) MonthTarget(index + 1) else null
    }
}

private data class MonthSheetRowState(
    val sr: Int,
    val monthName: String,
    val targetText: String,
    val achieveText: String,
    val collectionText: String,
    val actualCollText: String
) {
    fun toEntry(): MonthTargetEntry {
        val target = targetText.toDoubleOrNull()?.coerceIn(0.0, 100000.0) ?: 0.0
        val achieve = achieveText.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()?.coerceIn(0.0, 100000.0)
        val coll = collectionText.toDoubleOrNull()?.coerceIn(0.0, 100000.0) ?: 0.0
        val actual = actualCollText.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()?.coerceIn(0.0, 100000.0)
        return MonthTargetEntry(
            sr = sr,
            monthName = monthName,
            targetLakh = target,
            achieveLakh = achieve,
            collectionLakh = coll,
            actualCollLakh = actual
        )
    }

    companion object {
        fun fromEntry(entry: MonthTargetEntry): MonthSheetRowState = MonthSheetRowState(
            sr = entry.sr,
            monthName = entry.monthName,
            targetText = if (entry.targetLakh == 0.0) "" else formatInput(entry.targetLakh),
            achieveText = entry.achieveLakh?.let { formatInput(it) } ?: "",
            collectionText = if (entry.collectionLakh == 0.0) "" else formatInput(entry.collectionLakh),
            actualCollText = entry.actualCollLakh?.let { formatInput(it) } ?: ""
        )

        private fun formatInput(value: Double): String {
            return if (value % 1.0 == 0.0) value.toInt().toString()
            else TargetSheetPdfGenerator.formatDec(value)
        }
    }
}

private data class TargetUserOption(
    val userId: String,
    val fullName: String,
    val designation: String,
    val centerHq: String
)

@Composable
fun TargetSheetFormScreen(
    initialSheet: TargetSheet,
    defaultOfficerName: String,
    isAdmin: Boolean = false,
    users: List<UserFormRecord> = emptyList(),
    allSheets: List<TargetSheet> = emptyList(),
    @Suppress("UNUSED_PARAMETER") onOpenAllSheets: (() -> Unit)? = null,
    onBack: () -> Unit,
    onSave: (TargetSheet, (Result<String>) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val companyLogoPath = LocalCompanyLogoPath.current
    val companyProfile = LocalCompanyProfile.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val savedMsg = stringResource(R.string.ts_saved_msg)

    var selectionVersion by remember { mutableIntStateOf(0) }
    var currentSheet by remember(initialSheet.id) { mutableStateOf(initialSheet) }
    var showUserDropdown by remember { mutableStateOf(false) }

    val userOptions = remember(isAdmin, users, allSheets) {
        if (!isAdmin) {
            emptyList()
        } else {
            val deduped = linkedMapOf<String, TargetUserOption>()
            deduped[com.example.data.CompanyTargetAggregator.COMPANY_SHEET_ID] = TargetUserOption(
                userId = com.example.data.CompanyTargetAggregator.COMPANY_SHEET_ID,
                fullName = com.example.data.CompanyTargetAggregator.COMPANY_OFFICER_NAME,
                designation = "Auto-Total (All Officers)",
                centerHq = "All Officers"
            )
            users.forEach { u ->
                val isExcludedUser = OperationsAccessHelper.isExcludedFromReports(u)
                val cleanName = u.fullName.trim()
                if (!isExcludedUser && cleanName.isNotEmpty()) {
                    val key = cleanName.lowercase()
                    val cleanDesignation = u.designation.ifBlank { u.systemRole }
                    if (!deduped.containsKey(key)) {
                        deduped[key] = TargetUserOption(
                            userId = u.id,
                            fullName = cleanName,
                            designation = cleanDesignation,
                            centerHq = u.centerHq.ifBlank { u.villageCity }
                        )
                    }
                }
            }
            deduped.values.toList()
        }
    }

    val isCompanySummaryMode = com.example.data.CompanyTargetAggregator.isCompanySummarySheet(currentSheet)

    var autoCalcCollection by rememberSaveable { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var showPdfOptions by remember { mutableStateOf(false) }
    var activeSheetId by rememberSaveable(selectionVersion, initialSheet.id) {
        mutableStateOf(currentSheet.id)
    }
    var activeCell by remember { mutableStateOf<ActiveSheetCell?>(null) }
    var userZoom by rememberSaveable { mutableFloatStateOf(1.0f) }

    BackHandler {
        activeCell = null
        onBack()
    }

    var docRef by rememberSaveable(selectionVersion, initialSheet.id) {
        mutableStateOf(currentSheet.docRef)
    }
    var officerName by rememberSaveable(selectionVersion, initialSheet.id) {
        mutableStateOf(currentSheet.officerName.ifBlank { defaultOfficerName })
    }
    var centerHq by rememberSaveable(selectionVersion, initialSheet.id) {
        mutableStateOf(currentSheet.centerHq)
    }
    var yearLabel by rememberSaveable(selectionVersion, initialSheet.id) {
        mutableStateOf(currentSheet.yearLabel)
    }

    var lySaleText by rememberSaveable(selectionVersion, initialSheet.id) {
        mutableStateOf(if (currentSheet.lySaleLakh == 0.0) "" else TargetSheetPdfGenerator.formatDec(currentSheet.lySaleLakh))
    }
    var lyOutstdText by rememberSaveable(selectionVersion, initialSheet.id) {
        mutableStateOf(if (currentSheet.lyOutstdLakh == 0.0) "" else TargetSheetPdfGenerator.formatDec(currentSheet.lyOutstdLakh))
    }
    var lyCollText by rememberSaveable(selectionVersion, initialSheet.id) {
        mutableStateOf(if (currentSheet.lyCollLakh == 0.0) "" else TargetSheetPdfGenerator.formatDec(currentSheet.lyCollLakh))
    }
    var currOutstdText by rememberSaveable(selectionVersion, initialSheet.id) {
        mutableStateOf(if (currentSheet.currOutstdLakh == 0.0) "" else TargetSheetPdfGenerator.formatDec(currentSheet.currOutstdLakh))
    }
    var collTargetPctText by rememberSaveable(selectionVersion, initialSheet.id) {
        mutableStateOf(TargetSheetPdfGenerator.formatPctNumber(currentSheet.collTargetPercent))
    }

    val monthRows = remember(selectionVersion, initialSheet.id) {
        val base = if (currentSheet.months.size == 12) currentSheet.months
        else TargetSheet.defaultFiscalMonths()
        mutableStateListOf<MonthSheetRowState>().apply {
            addAll(base.map { MonthSheetRowState.fromEntry(it) })
        }
    }

    LaunchedEffect(allSheets, users, currentSheet.id, isCompanySummaryMode) {
        if (isCompanySummaryMode) {
            val aggregated = com.example.data.CompanyTargetAggregator.build(
                allSheets = allSheets,
                allUsers = users,
                yearLabel = yearLabel.ifBlank { "2026-27" }
            )
            currentSheet = aggregated
            docRef = aggregated.docRef
            officerName = aggregated.officerName
            centerHq = aggregated.centerHq
            yearLabel = aggregated.yearLabel
            lySaleText = if (aggregated.lySaleLakh == 0.0) "" else TargetSheetPdfGenerator.formatDec(aggregated.lySaleLakh)
            lyOutstdText = if (aggregated.lyOutstdLakh == 0.0) "" else TargetSheetPdfGenerator.formatDec(aggregated.lyOutstdLakh)
            lyCollText = if (aggregated.lyCollLakh == 0.0) "" else TargetSheetPdfGenerator.formatDec(aggregated.lyCollLakh)
            currOutstdText = if (aggregated.currOutstdLakh == 0.0) "" else TargetSheetPdfGenerator.formatDec(aggregated.currOutstdLakh)
            collTargetPctText = TargetSheetPdfGenerator.formatPctNumber(aggregated.collTargetPercent)
            monthRows.clear()
            monthRows.addAll(aggregated.months.map { MonthSheetRowState.fromEntry(it) })
            return@LaunchedEffect
        }
        val id = currentSheet.id
        if (id.isNotBlank() && !isSaving && activeCell == null) {
            val remote = allSheets.firstOrNull { it.id == id }
            if (remote != null && remote.updatedAtMillis > currentSheet.updatedAtMillis) {
                currentSheet = remote
                docRef = remote.docRef
                officerName = remote.officerName.ifBlank { defaultOfficerName }
                centerHq = remote.centerHq
                yearLabel = remote.yearLabel
                lySaleText = if (remote.lySaleLakh == 0.0) "" else TargetSheetPdfGenerator.formatDec(remote.lySaleLakh)
                lyOutstdText = if (remote.lyOutstdLakh == 0.0) "" else TargetSheetPdfGenerator.formatDec(remote.lyOutstdLakh)
                lyCollText = if (remote.lyCollLakh == 0.0) "" else TargetSheetPdfGenerator.formatDec(remote.lyCollLakh)
                currOutstdText = if (remote.currOutstdLakh == 0.0) "" else TargetSheetPdfGenerator.formatDec(remote.currOutstdLakh)
                collTargetPctText = TargetSheetPdfGenerator.formatPctNumber(remote.collTargetPercent)
                val base = if (remote.months.size == 12) remote.months else TargetSheet.defaultFiscalMonths()
                monthRows.clear()
                monthRows.addAll(base.map { MonthSheetRowState.fromEntry(it) })
            }
        }
    }

    fun buildCurrentSheet(): TargetSheet {
        val pct = collTargetPctText.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 50.0
        val entries = monthRows.map { it.toEntry() }
        return currentSheet.copy(
            id = activeSheetId,
            docRef = docRef.trim().ifEmpty { "BW/TS/${yearLabel.trim().ifEmpty { "2026-27" }}" },
            officerName = officerName.trim(),
            centerHq = centerHq.trim(),
            yearLabel = yearLabel.trim().ifEmpty { "2026-27" },
            lySaleLakh = lySaleText.toDoubleOrNull()?.coerceIn(0.0, 100000.0) ?: 0.0,
            targetLakh = entries.sumOf { it.targetLakh },
            lyOutstdLakh = lyOutstdText.toDoubleOrNull()?.coerceIn(0.0, 100000.0) ?: 0.0,
            lyCollLakh = lyCollText.toDoubleOrNull()?.coerceIn(0.0, 100000.0) ?: 0.0,
            currOutstdLakh = currOutstdText.toDoubleOrNull()?.coerceIn(0.0, 100000.0) ?: 0.0,
            collTargetPercent = pct,
            months = entries
        )
    }

    val liveSheet by remember {
        derivedStateOf { buildCurrentSheet() }
    }

    fun recalcAllCollections(pct: Double) {
        for (i in 0 until monthRows.size) {
            val row = monthRows[i]
            val achieve = row.achieveText.toDoubleOrNull()
            val coll = TargetSheet.computeCollectionTarget(achieve, pct)
            monthRows[i] = row.copy(
                collectionText = if (coll == null) "" else TargetSheetPdfGenerator.formatDec(coll)
            )
        }
    }

    fun sharePdf() {
        activeCell = null
        scope.launch {
            try {
                TargetSheetPdfGenerator.generateAndSharePdf(
                    context = context,
                    sheet = buildCurrentSheet(),
                    logoPath = companyLogoPath,
                    companyProfile = companyProfile
                )
            } catch (e: Exception) {
                snackbarHostState.showSnackbar(e.localizedMessage ?: "PDF export failed")
            }
        }
    }

    fun downloadPdf() {
        activeCell = null
        scope.launch {
            try {
                val (_, location) = TargetSheetPdfGenerator.downloadPdf(
                    context = context,
                    sheet = buildCurrentSheet(),
                    logoPath = companyLogoPath,
                    companyProfile = companyProfile
                )
                snackbarHostState.showSnackbar("PDF saved to $location")
            } catch (e: Exception) {
                snackbarHostState.showSnackbar(e.localizedMessage ?: "PDF download failed")
            }
        }
    }

    fun triggerSave() {
        if (isSaving || isCompanySummaryMode) return
        activeCell = null
        val sheetToSave = buildCurrentSheet()
        if (sheetToSave.officerName.isBlank()) {
            scope.launch {
                snackbarHostState.showSnackbar("Officer name is required")
            }
            return
        }
        isSaving = true
        onSave(sheetToSave) { result ->
            isSaving = false
            result.onSuccess { newId ->
                activeSheetId = newId
                scope.launch { snackbarHostState.showSnackbar(savedMsg) }
            }.onFailure { err ->
                scope.launch {
                    snackbarHostState.showSnackbar(
                        err.localizedMessage ?: "Failed to save"
                    )
                }
            }
        }
    }

    val horizontalScroll = rememberScrollState()
    val verticalScroll = rememberScrollState()
    val columnWeights = remember {
        listOf(28f, 96f, 74f, 74f, 58f, 87f, 88f, 66f)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = SheetDeskBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    // Officer Name row with borderless inline PDF & Save actions (maximum vertical space)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isAdmin && userOptions.isNotEmpty()) {
                            val selectedOption = userOptions.firstOrNull { opt ->
                                (currentSheet.userId.isNotBlank() && opt.userId == currentSheet.userId) ||
                                    (currentSheet.userId.isBlank() && opt.userId.isBlank() &&
                                        (currentSheet.officerName.isBlank() || currentSheet.officerName.equals(opt.fullName, ignoreCase = true)))
                            } ?: userOptions.firstOrNull { opt ->
                                opt.fullName.equals(officerName, ignoreCase = true)
                            } ?: userOptions.first()

                            Box(modifier = Modifier.weight(1f)) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = TargetBlue.copy(alpha = 0.08f),
                                    border = BorderStroke(0.8.dp, TargetBlue.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .widthIn(min = 100.dp)
                                        .height(24.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { showUserDropdown = true }
                                        .testTag("ts_user_dropdown_selector")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Person,
                                            contentDescription = null,
                                            tint = TargetBlue,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = selectedOption.fullName,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = SheetDarkText,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowDropDown,
                                            contentDescription = null,
                                            tint = TargetBlue,
                                            modifier = Modifier.size(16.dp)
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
                                            text = {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = option.fullName,
                                                            fontSize = 13.5.sp,
                                                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                                                            color = SheetDarkText,
                                                            maxLines = 1,
                                                            softWrap = false,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.fillMaxWidth()
                                                        )
                                                        Text(
                                                            text = option.designation,
                                                            fontSize = 11.5.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = Color(0xFF475569),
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
                                                val nextSheet = if (option.userId == com.example.data.CompanyTargetAggregator.COMPANY_SHEET_ID) {
                                                    com.example.data.CompanyTargetAggregator.build(
                                                        allSheets = allSheets,
                                                        allUsers = users,
                                                        yearLabel = yearLabel.ifBlank { "2026-27" }
                                                    )
                                                } else {
                                                    val matched = allSheets.firstOrNull { s ->
                                                        (option.userId.isNotBlank() && s.userId == option.userId) ||
                                                            (option.userId.isBlank() && s.userId.isBlank() &&
                                                                s.officerName.equals(option.fullName, ignoreCase = true)) ||
                                                            (option.fullName.isNotBlank() &&
                                                                s.officerName.equals(option.fullName, ignoreCase = true))
                                                    }
                                                    val baseSheet = matched ?: TargetSheet(
                                                        userId = option.userId,
                                                        officerName = option.fullName,
                                                        centerHq = option.centerHq
                                                    )
                                                    if (baseSheet.userId.isBlank() && option.userId.isNotBlank()) {
                                                        baseSheet.copy(userId = option.userId)
                                                    } else baseSheet
                                                }
                                                activeCell = null
                                                currentSheet = nextSheet
                                                selectionVersion++
                                            }
                                        )
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(24.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Person,
                                    contentDescription = null,
                                    tint = TargetBlue,
                                    modifier = Modifier.size(13.dp)
                                )
                                AutoFitSingleLineText(
                                    text = officerName.ifBlank { defaultOfficerName.ifBlank { "Target Officer" } },
                                    maxFontSize = 11.5.sp,
                                    minFontSize = 7.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = SheetDarkText,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable {
                                        activeCell = null
                                        showPdfOptions = true
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                    .testTag("ts_form_share_pdf_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PictureAsPdf,
                                    contentDescription = "PDF",
                                    tint = TargetBlue,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "PDF",
                                    color = TargetBlue,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            if (isCompanySummaryMode) {
                                Text(
                                    text = "Auto-Total",
                                    color = TargetBlue,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            } else {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable(enabled = !isSaving) { triggerSave() }
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                        .testTag("ts_save_button"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    if (isSaving) {
                                        CircularProgressIndicator(
                                            color = BrandCrimson,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Save,
                                            contentDescription = "Save",
                                            tint = BrandCrimson,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "Save",
                                            color = BrandCrimson,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    ) { innerPadding ->
        val currentZoom by rememberUpdatedState(userZoom)
        var livePinchScale by remember { mutableFloatStateOf(1f) }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .background(SheetDeskBg)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var activePinch = 1f
                        var didPinch = false
                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val zoomChange = event.calculateZoom()
                                if (zoomChange != 1f) {
                                    didPinch = true
                                    val amplified = 1f + (zoomChange - 1f) * 1.35f
                                    val clampedTotal = (currentZoom * activePinch * amplified)
                                        .coerceIn(MIN_ZOOM, MAX_ZOOM)
                                    activePinch = clampedTotal / currentZoom.coerceAtLeast(0.01f)
                                    livePinchScale = activePinch
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        if (didPinch && kotlin.math.abs(activePinch - 1f) > 0.005f) {
                            userZoom = (currentZoom * activePinch).coerceIn(MIN_ZOOM, MAX_ZOOM)
                        }
                        livePinchScale = 1f
                    }
                }
        ) {
            val viewportWidth = maxWidth
            val horizontalDeskPadding = if (viewportWidth >= 640.dp) 24.dp else 6.dp
            val availablePaperWidth = (viewportWidth - horizontalDeskPadding * 2).coerceAtLeast(240.dp)
            val fitScale = (availablePaperWidth.value / BASE_A4_WIDTH_DP).coerceIn(0.45f, 1.45f)
            val s = fitScale * userZoom

            fun sdp(base: Float): Dp = (base * s).dp
            fun ssp(base: Float): TextUnit = (base * s * 1.30f).sp

            val paperWidth = sdp(BASE_A4_WIDTH_DP)
            val paperMinHeight = sdp(BASE_A4_HEIGHT_DP)
            val tableRowHeight = sdp(39f)
            val headerRowHeight = sdp(43f)
            val infoRowHeight = sdp(43f)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(horizontalScroll)
                    .verticalScroll(verticalScroll)
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(min = viewportWidth)
                        .navigationBarsPadding()
                        .padding(horizontal = horizontalDeskPadding, vertical = 10.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(sdp(6f)),
                        shadowElevation = 4.dp,
                        border = BorderStroke(1.dp, Color(0xFFD6DFE9)),
                        modifier = Modifier
                            .width(paperWidth)
                            .heightIn(min = paperMinHeight)
                            .then(
                                if (livePinchScale != 1f) {
                                    Modifier.graphicsLayer {
                                        scaleX = livePinchScale
                                        scaleY = livePinchScale
                                        transformOrigin = TransformOrigin(0f, 0f)
                                    }
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(sdp(12f))
                        ) {
                            // 1. Company Letterhead
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                BlackwormLogoMark(
                                    scale = s * 1.02f,
                                    maxWidth = 110.dp,
                                    maxHeight = 64.dp
                                )
                                Spacer(modifier = Modifier.width(sdp(14f)))
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = companyProfile.displayCompanyName,
                                        color = BrandCrimsonDark,
                                        fontSize = ssp(17f),
                                        lineHeight = ssp(20f),
                                        fontWeight = FontWeight.ExtraBold,
                                        textAlign = TextAlign.Center
                                    )
                                    if (companyProfile.cinGstDisplayLine.isNotBlank()) {
                                        Text(
                                            text = companyProfile.cinGstDisplayLine,
                                            color = SheetDarkText,
                                            fontSize = ssp(10f),
                                            lineHeight = ssp(13f),
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                    if (companyProfile.address.isNotBlank()) {
                                        Text(
                                            text = "Address: ${companyProfile.address}",
                                            color = SheetDarkText,
                                            fontSize = ssp(10f),
                                            lineHeight = ssp(13f),
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                    if (companyProfile.contactDisplayLine.isNotBlank()) {
                                        Text(
                                            text = companyProfile.contactDisplayLine,
                                            color = SheetDarkText,
                                            fontSize = ssp(10f),
                                            lineHeight = ssp(13f),
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(sdp(8f)))
                            HorizontalDivider(
                                thickness = (1.5f * s).dp.coerceAtLeast(1.dp),
                                color = BrandCrimson
                            )
                            Spacer(modifier = Modifier.height(sdp(6f)))

                            // 2. Clean Document Title Banner (no extra DOC REF or FY boxes)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFFF1F5F9))
                                    .border((0.9f * s).dp.coerceAtLeast(0.7.dp), SheetBorder)
                                    .padding(horizontal = sdp(10f), vertical = sdp(8f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "TARGET & COLLECTION SHEET ${liveSheet.yearLabel}",
                                    fontSize = ssp(13f),
                                    lineHeight = ssp(15.5f),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = SheetHeaderDark,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.height(sdp(6f)))

                            // 3. Direct Editable 3x3 Info Grid
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                            ) {
                                TapToEditInfoCell(
                                    label = "Officer -",
                                    isActive = !isCompanySummaryMode && activeCell == ActiveSheetCell.Officer,
                                    value = officerName,
                                    placeholder = "Officer Name",
                                    rowHeight = infoRowHeight,
                                    scale = s,
                                    keyboardType = KeyboardType.Text,
                                    capitalization = KeyboardCapitalization.Words,
                                    onActivate = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.Officer },
                                    onValueChange = { if (!isCompanySummaryMode) officerName = it },
                                    onNext = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.Officer.nextCell() },
                                    modifier = Modifier
                                        .weight(1.55f)
                                        .fillMaxHeight()
                                        .testTag("ts_officer_input")
                                )
                                TapToEditInfoCell(
                                    label = "L.Y. Sale -",
                                    isActive = !isCompanySummaryMode && activeCell == ActiveSheetCell.LySale,
                                    value = lySaleText,
                                    placeholder = "0.00",
                                    suffix = "LAKH",
                                    rowHeight = infoRowHeight,
                                    scale = s,
                                    keyboardType = KeyboardType.Decimal,
                                    onActivate = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.LySale },
                                    onValueChange = { if (!isCompanySummaryMode) lySaleText = filterDecimal(it) },
                                    onNext = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.LySale.nextCell() },
                                    modifier = Modifier
                                        .weight(0.95f)
                                        .fillMaxHeight()
                                )
                                TapToEditInfoCell(
                                    label = "L.Y. Coll. -",
                                    isActive = !isCompanySummaryMode && activeCell == ActiveSheetCell.LyColl,
                                    value = lyCollText,
                                    placeholder = "0.00",
                                    suffix = "LAKH",
                                    rowHeight = infoRowHeight,
                                    scale = s,
                                    keyboardType = KeyboardType.Decimal,
                                    onActivate = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.LyColl },
                                    onValueChange = { if (!isCompanySummaryMode) lyCollText = filterDecimal(it) },
                                    onNext = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.LyColl.nextCell() },
                                    modifier = Modifier
                                        .weight(0.95f)
                                        .fillMaxHeight()
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                            ) {
                                TapToEditInfoCell(
                                    label = "Center (HQ) -",
                                    isActive = !isCompanySummaryMode && activeCell == ActiveSheetCell.CenterHq,
                                    value = centerHq,
                                    placeholder = "Enter HQ",
                                    rowHeight = infoRowHeight,
                                    scale = s,
                                    keyboardType = KeyboardType.Text,
                                    capitalization = KeyboardCapitalization.Words,
                                    onActivate = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.CenterHq },
                                    onValueChange = { if (!isCompanySummaryMode) centerHq = it },
                                    onNext = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.CenterHq.nextCell() },
                                    modifier = Modifier
                                        .weight(1.55f)
                                        .fillMaxHeight()
                                        .testTag("ts_center_input")
                                )
                                ReadOnlyInfoCell(
                                    label = "Target -",
                                    value = "${TargetSheetPdfGenerator.formatDec(liveSheet.computedTotalTargetLakh)} LAKH",
                                    rowHeight = infoRowHeight,
                                    scale = s,
                                    modifier = Modifier
                                        .weight(0.95f)
                                        .fillMaxHeight()
                                )
                                TapToEditInfoCell(
                                    label = "Curr. Outstd -",
                                    isActive = !isCompanySummaryMode && activeCell == ActiveSheetCell.CurrOutstd,
                                    value = currOutstdText,
                                    placeholder = "0.00",
                                    suffix = "LAKH",
                                    rowHeight = infoRowHeight,
                                    scale = s,
                                    keyboardType = KeyboardType.Decimal,
                                    onActivate = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.CurrOutstd },
                                    onValueChange = { if (!isCompanySummaryMode) currOutstdText = filterDecimal(it) },
                                    onNext = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.CurrOutstd.nextCell() },
                                    modifier = Modifier
                                        .weight(0.95f)
                                        .fillMaxHeight()
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                            ) {
                                TapToEditInfoCell(
                                    label = "Year -",
                                    isActive = !isCompanySummaryMode && activeCell == ActiveSheetCell.YearCell,
                                    value = yearLabel,
                                    placeholder = "2026-27",
                                    rowHeight = infoRowHeight,
                                    scale = s,
                                    keyboardType = KeyboardType.Text,
                                    onActivate = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.YearCell },
                                    onValueChange = {
                                        if (!isCompanySummaryMode) {
                                            yearLabel = it
                                            if (docRef.startsWith("BW/TS/")) {
                                                docRef = "BW/TS/${it.trim()}"
                                            }
                                        }
                                    },
                                    onNext = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.YearCell.nextCell() },
                                    modifier = Modifier
                                        .weight(1.55f)
                                        .fillMaxHeight()
                                )
                                TapToEditInfoCell(
                                    label = "L.Y. Outstd -",
                                    isActive = !isCompanySummaryMode && activeCell == ActiveSheetCell.LyOutstd,
                                    value = lyOutstdText,
                                    placeholder = "0.00",
                                    suffix = "LAKH",
                                    rowHeight = infoRowHeight,
                                    scale = s,
                                    keyboardType = KeyboardType.Decimal,
                                    onActivate = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.LyOutstd },
                                    onValueChange = { if (!isCompanySummaryMode) lyOutstdText = filterDecimal(it) },
                                    onNext = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.LyOutstd.nextCell() },
                                    modifier = Modifier
                                        .weight(0.95f)
                                        .fillMaxHeight()
                                )
                                TapToEditInfoCell(
                                    label = "Coll. Target -",
                                    isActive = !isCompanySummaryMode && activeCell == ActiveSheetCell.CollTargetPct,
                                    value = collTargetPctText,
                                    placeholder = "50",
                                    suffix = "%",
                                    rowHeight = infoRowHeight,
                                    scale = s,
                                    keyboardType = KeyboardType.Decimal,
                                    onActivate = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.CollTargetPct },
                                    onValueChange = { newText ->
                                        if (!isCompanySummaryMode) {
                                            val filtered = filterDecimal(newText)
                                            collTargetPctText = filtered
                                            if (autoCalcCollection) {
                                                val pct = filtered.toDoubleOrNull()?.coerceIn(0.0, 100.0)
                                                if (pct != null) recalcAllCollections(pct)
                                            }
                                        }
                                    },
                                    onNext = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.CollTargetPct.nextCell() },
                                    modifier = Modifier
                                        .weight(0.95f)
                                        .fillMaxHeight()
                                )
                            }

                            Spacer(modifier = Modifier.height(sdp(8f)))

                            // 4. Table Column Headers
                            val headers = listOf(
                                "SR.",
                                "MONTH",
                                "TARGET\n(LAKH)",
                                "ACHIEVE\n(LAKH)",
                                "% ACH.",
                                "COLL. TARGET\n(LAKH)",
                                "ACTUAL\nCOLL.",
                                "% COLL."
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(SheetHeaderDark)
                            ) {
                                headers.forEachIndexed { idx, title ->
                                    StaticTableCell(
                                        text = title,
                                        modifier = Modifier.weight(columnWeights[idx]),
                                        rowHeight = headerRowHeight,
                                        scale = s,
                                        textColor = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        baseFontSize = 9.8f,
                                        showBorder = false
                                    )
                                }
                            }

                            // 5. Quarters & Months
                            for (q in 0..3) {
                                val startIdx = q * 3
                                for (offset in 0..2) {
                                    val monthIdx = startIdx + offset
                                    val rowState = monthRows[monthIdx]
                                    val entry = rowState.toEntry()

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(if (offset % 2 == 1) Color(0xFFF8FAFC) else Color.White)
                                    ) {
                                        StaticTableCell(
                                            text = rowState.sr.toString(),
                                            modifier = Modifier.weight(columnWeights[0]),
                                            rowHeight = tableRowHeight,
                                            scale = s,
                                            fontWeight = FontWeight.Bold,
                                            baseFontSize = 11.5f
                                        )
                                        StaticTableCell(
                                            text = rowState.monthName,
                                            modifier = Modifier.weight(columnWeights[1]),
                                            rowHeight = tableRowHeight,
                                            scale = s,
                                            fontWeight = FontWeight.Bold,
                                            baseFontSize = 11.2f
                                        )
                                        TapToEditNumericCell(
                                            isActive = !isCompanySummaryMode && activeCell == ActiveSheetCell.MonthTarget(monthIdx),
                                            value = rowState.targetText,
                                            modifier = Modifier.weight(columnWeights[2]),
                                            rowHeight = tableRowHeight,
                                            scale = s,
                                            textColor = SheetDarkText,
                                            onActivate = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.MonthTarget(monthIdx) },
                                            onValueChange = { text ->
                                                if (!isCompanySummaryMode) monthRows[monthIdx] = rowState.copy(targetText = text)
                                            },
                                            onNext = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.MonthTarget(monthIdx).nextCell() }
                                        )
                                        TapToEditNumericCell(
                                            isActive = !isCompanySummaryMode && activeCell == ActiveSheetCell.MonthAchieve(monthIdx),
                                            value = rowState.achieveText,
                                            modifier = Modifier.weight(columnWeights[3]),
                                            rowHeight = tableRowHeight,
                                            scale = s,
                                            textColor = SheetBlueValue,
                                            onActivate = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.MonthAchieve(monthIdx) },
                                            onValueChange = { text ->
                                                if (!isCompanySummaryMode) {
                                                    val pct = collTargetPctText.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 50.0
                                                    val updatedColl = if (autoCalcCollection) {
                                                        val coll = TargetSheet.computeCollectionTarget(text.toDoubleOrNull(), pct)
                                                        if (coll == null) "" else TargetSheetPdfGenerator.formatDec(coll)
                                                    } else {
                                                        rowState.collectionText
                                                    }
                                                    monthRows[monthIdx] = rowState.copy(
                                                        achieveText = text,
                                                        collectionText = updatedColl
                                                    )
                                                }
                                            },
                                            onNext = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.MonthAchieve(monthIdx).nextCell() }
                                        )
                                        StaticTableCell(
                                            text = entry.achievementPercent?.let { "${TargetSheetPdfGenerator.formatOneDec(it)}%" } ?: "",
                                            modifier = Modifier.weight(columnWeights[4]),
                                            rowHeight = tableRowHeight,
                                            scale = s,
                                            fontWeight = FontWeight.Bold,
                                            baseFontSize = 12f
                                        )
                                        TapToEditNumericCell(
                                            isActive = !isCompanySummaryMode && activeCell == ActiveSheetCell.MonthCollection(monthIdx),
                                            value = rowState.collectionText,
                                            modifier = Modifier.weight(columnWeights[5]),
                                            rowHeight = tableRowHeight,
                                            scale = s,
                                            textColor = SheetDarkText,
                                            onActivate = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.MonthCollection(monthIdx) },
                                            onValueChange = { text ->
                                                if (!isCompanySummaryMode) monthRows[monthIdx] = rowState.copy(collectionText = text)
                                            },
                                            onNext = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.MonthCollection(monthIdx).nextCell() }
                                        )
                                        TapToEditNumericCell(
                                            isActive = !isCompanySummaryMode && activeCell == ActiveSheetCell.MonthActualColl(monthIdx),
                                            value = rowState.actualCollText,
                                            modifier = Modifier.weight(columnWeights[6]),
                                            rowHeight = tableRowHeight,
                                            scale = s,
                                            textColor = SheetBlueValue,
                                            onActivate = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.MonthActualColl(monthIdx) },
                                            onValueChange = { text ->
                                                if (!isCompanySummaryMode) monthRows[monthIdx] = rowState.copy(actualCollText = text)
                                            },
                                            onNext = { if (!isCompanySummaryMode) activeCell = ActiveSheetCell.MonthActualColl(monthIdx).nextCell() }
                                        )
                                        StaticTableCell(
                                            text = entry.collectionPercent?.let { "${TargetSheetPdfGenerator.formatOneDec(it)}%" } ?: "",
                                            modifier = Modifier.weight(columnWeights[7]),
                                            rowHeight = tableRowHeight,
                                            scale = s,
                                            fontWeight = FontWeight.Bold,
                                            baseFontSize = 12f
                                        )
                                    }
                                }

                                // Quarter Total
                                val qs = liveSheet.quarterSummary(q)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(SheetQuarterBg)
                                ) {
                                    StaticTableCell(
                                        text = "",
                                        modifier = Modifier.weight(columnWeights[0]),
                                        rowHeight = tableRowHeight,
                                        scale = s,
                                        fontWeight = FontWeight.ExtraBold,
                                        baseFontSize = 12f
                                    )
                                    StaticTableCell(
                                        text = qs.label,
                                        modifier = Modifier.weight(columnWeights[1]),
                                        rowHeight = tableRowHeight,
                                        scale = s,
                                        fontWeight = FontWeight.ExtraBold,
                                        baseFontSize = 12f
                                    )
                                    StaticTableCell(
                                        text = TargetSheetPdfGenerator.formatDec(qs.targetLakh),
                                        modifier = Modifier.weight(columnWeights[2]),
                                        rowHeight = tableRowHeight,
                                        scale = s,
                                        fontWeight = FontWeight.ExtraBold,
                                        baseFontSize = 12f
                                    )
                                    StaticTableCell(
                                        text = if (qs.hasAchieve) TargetSheetPdfGenerator.formatDec(qs.achieveLakh) else "",
                                        modifier = Modifier.weight(columnWeights[3]),
                                        rowHeight = tableRowHeight,
                                        scale = s,
                                        textColor = SheetBlueValue,
                                        fontWeight = FontWeight.ExtraBold,
                                        baseFontSize = 12f
                                    )
                                    StaticTableCell(
                                        text = qs.achievementPercent?.let { "${TargetSheetPdfGenerator.formatOneDec(it)}%" } ?: "",
                                        modifier = Modifier.weight(columnWeights[4]),
                                        rowHeight = tableRowHeight,
                                        scale = s,
                                        fontWeight = FontWeight.ExtraBold,
                                        baseFontSize = 12f
                                    )
                                    StaticTableCell(
                                        text = TargetSheetPdfGenerator.formatDec(qs.collectionLakh),
                                        modifier = Modifier.weight(columnWeights[5]),
                                        rowHeight = tableRowHeight,
                                        scale = s,
                                        fontWeight = FontWeight.ExtraBold,
                                        baseFontSize = 12f
                                    )
                                    StaticTableCell(
                                        text = if (qs.hasActualColl) TargetSheetPdfGenerator.formatDec(qs.actualCollLakh) else "",
                                        modifier = Modifier.weight(columnWeights[6]),
                                        rowHeight = tableRowHeight,
                                        scale = s,
                                        textColor = SheetBlueValue,
                                        fontWeight = FontWeight.ExtraBold,
                                        baseFontSize = 12f
                                    )
                                    StaticTableCell(
                                        text = qs.collectionPercent?.let { "${TargetSheetPdfGenerator.formatOneDec(it)}%" } ?: "",
                                        modifier = Modifier.weight(columnWeights[7]),
                                        rowHeight = tableRowHeight,
                                        scale = s,
                                        fontWeight = FontWeight.ExtraBold,
                                        baseFontSize = 12f
                                    )
                                }
                            }

                            // 6. Grand Total
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(SheetHeaderDark)
                            ) {
                                StaticTableCell(
                                    text = "",
                                    modifier = Modifier.weight(columnWeights[0]),
                                    rowHeight = tableRowHeight,
                                    scale = s,
                                    textColor = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    baseFontSize = 11.5f,
                                    showBorder = false
                                )
                                StaticTableCell(
                                    text = "GRAND TOTAL ${liveSheet.yearLabel}",
                                    modifier = Modifier.weight(columnWeights[1]),
                                    rowHeight = tableRowHeight,
                                    scale = s,
                                    textColor = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    baseFontSize = 10.5f,
                                    showBorder = false
                                )
                                StaticTableCell(
                                    text = TargetSheetPdfGenerator.formatDec(liveSheet.computedTotalTargetLakh),
                                    modifier = Modifier.weight(columnWeights[2]),
                                    rowHeight = tableRowHeight,
                                    scale = s,
                                    textColor = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    baseFontSize = 12f,
                                    showBorder = false
                                )
                                StaticTableCell(
                                    text = if (liveSheet.months.any { it.achieveLakh != null }) {
                                        TargetSheetPdfGenerator.formatDec(liveSheet.computedTotalAchieveLakh)
                                    } else "",
                                    modifier = Modifier.weight(columnWeights[3]),
                                    rowHeight = tableRowHeight,
                                    scale = s,
                                    textColor = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    baseFontSize = 12f,
                                    showBorder = false
                                )
                                StaticTableCell(
                                    text = liveSheet.grandAchievementPercent?.let { "${TargetSheetPdfGenerator.formatOneDec(it)}%" } ?: "",
                                    modifier = Modifier.weight(columnWeights[4]),
                                    rowHeight = tableRowHeight,
                                    scale = s,
                                    textColor = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    baseFontSize = 12f,
                                    showBorder = false
                                )
                                StaticTableCell(
                                    text = TargetSheetPdfGenerator.formatDec(liveSheet.computedTotalCollectionLakh),
                                    modifier = Modifier.weight(columnWeights[5]),
                                    rowHeight = tableRowHeight,
                                    scale = s,
                                    textColor = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    baseFontSize = 12f,
                                    showBorder = false
                                )
                                StaticTableCell(
                                    text = if (liveSheet.months.any { it.actualCollLakh != null }) {
                                        TargetSheetPdfGenerator.formatDec(liveSheet.computedTotalActualCollLakh)
                                    } else "",
                                    modifier = Modifier.weight(columnWeights[6]),
                                    rowHeight = tableRowHeight,
                                    scale = s,
                                    textColor = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    baseFontSize = 12f,
                                    showBorder = false
                                )
                                StaticTableCell(
                                    text = liveSheet.grandCollectionPercent?.let { "${TargetSheetPdfGenerator.formatOneDec(it)}%" } ?: "",
                                    modifier = Modifier.weight(columnWeights[7]),
                                    rowHeight = tableRowHeight,
                                    scale = s,
                                    textColor = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    baseFontSize = 12f,
                                    showBorder = false
                                )
                            }

                            Spacer(modifier = Modifier.height(sdp(18f)))

                            // 7. Signatures Footer
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceAround
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "OFFICER SIGNATURE",
                                        fontSize = ssp(10.5f),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = SheetDarkText
                                    )
                                    Spacer(modifier = Modifier.height(sdp(18f)))
                                    Text(
                                        text = "------------------------------------",
                                        fontSize = ssp(10.5f),
                                        color = Color(0xFF475569)
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "MANAGING DIRECTOR / OWNER",
                                        fontSize = ssp(10.5f),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = SheetDarkText
                                    )
                                    Spacer(modifier = Modifier.height(sdp(18f)))
                                    Text(
                                        text = "------------------------------------",
                                        fontSize = ssp(10.5f),
                                        color = Color(0xFF475569)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPdfOptions) {
        PdfActionChooserDialog(
            title = "Target Sheet PDF",
            onDownloadPdf = { downloadPdf() },
            onSharePdf = { sharePdf() },
            onDismiss = { showPdfOptions = false }
        )
    }
}

private fun filterDecimal(raw: String): String {
    val filtered = raw.filter { it.isDigit() || it == '.' }
    return if (filtered.count { it == '.' } <= 1) filtered else filtered.dropLast(1)
}

@Composable
private fun TapToEditInfoCell(
    label: String,
    isActive: Boolean,
    value: String,
    placeholder: String,
    rowHeight: Dp,
    scale: Float,
    keyboardType: KeyboardType,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    suffix: String? = null,
    onActivate: () -> Unit,
    onValueChange: (String) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .heightIn(min = rowHeight)
            .border(
                width = if (isActive) (1.5f * scale).dp.coerceAtLeast(1.dp) else (0.8f * scale).dp.coerceAtLeast(0.5.dp),
                color = if (isActive) BrandCrimson else SheetBorder
            )
            .background(if (isActive) SheetActiveBg else SheetEditableBg)
            .clickable(onClick = onActivate)
            .padding(horizontal = (6f * scale).dp, vertical = (4f * scale).dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = (12.4f * scale).sp,
            lineHeight = (15.0f * scale).sp,
            fontWeight = FontWeight.ExtraBold,
            color = SheetDarkText,
            maxLines = 2,
            modifier = Modifier.width((64f * scale).dp)
        )
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (isActive) {
                val focusRequester = remember { FocusRequester() }
                LaunchedEffect(Unit) { focusRequester.requestFocus() }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = false,
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = keyboardType,
                        capitalization = capitalization,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(onNext = { onNext() }),
                    textStyle = TextStyle(
                        color = SheetDarkText,
                        fontSize = (14.6f * scale).sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    cursorBrush = SolidColor(BrandCrimson),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
            } else {
                Text(
                    text = value.ifEmpty { placeholder },
                    color = if (value.isEmpty()) Color(0xFF475569) else SheetDarkText,
                    fontSize = (14.6f * scale).sp,
                    lineHeight = (17.9f * scale).sp,
                    fontWeight = if (value.isEmpty()) FontWeight.SemiBold else FontWeight.ExtraBold,
                    maxLines = 3
                )
            }
        }
        if (suffix != null) {
            Spacer(modifier = Modifier.width((3f * scale).dp))
            Text(
                text = suffix,
                fontSize = (12.4f * scale).sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF1E293B),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ReadOnlyInfoCell(
    label: String,
    value: String,
    rowHeight: Dp,
    scale: Float,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .heightIn(min = rowHeight)
            .border((0.8f * scale).dp.coerceAtLeast(0.5.dp), SheetBorder)
            .background(Color(0xFFF1F5F9))
            .padding(horizontal = (6f * scale).dp, vertical = (4f * scale).dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = (12.4f * scale).sp,
            lineHeight = (15.0f * scale).sp,
            fontWeight = FontWeight.ExtraBold,
            color = SheetDarkText,
            maxLines = 2,
            modifier = Modifier.width((64f * scale).dp)
        )
        Text(
            text = value,
            fontSize = (14.6f * scale).sp,
            lineHeight = (17.9f * scale).sp,
            fontWeight = FontWeight.ExtraBold,
            color = BrandCrimsonDark,
            maxLines = 2
        )
    }
}

@Composable
private fun TapToEditNumericCell(
    isActive: Boolean,
    value: String,
    rowHeight: Dp,
    scale: Float,
    textColor: Color,
    onActivate: () -> Unit,
    onValueChange: (String) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(rowHeight)
            .border(
                width = if (isActive) (1.5f * scale).dp.coerceAtLeast(1.dp) else (0.6f * scale).dp.coerceAtLeast(0.5.dp),
                color = if (isActive) BrandCrimson else SheetBorder
            )
            .background(if (isActive) SheetActiveBg else SheetEditableBg)
            .clickable(onClick = onActivate)
            .padding(horizontal = (3f * scale).dp),
        contentAlignment = Alignment.Center
    ) {
        if (isActive) {
            val focusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) { focusRequester.requestFocus() }
            BasicTextField(
                value = value,
                onValueChange = { raw ->
                    val filtered = raw.filter { it.isDigit() || it == '.' }
                    if (filtered.count { it == '.' } <= 1) {
                        onValueChange(filtered)
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(onNext = { onNext() }),
                textStyle = TextStyle(
                    color = textColor,
                    fontSize = (16.2f * scale).sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                ),
                cursorBrush = SolidColor(BrandCrimson),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )
        } else {
            AutoFitSingleLineText(
                text = value.ifEmpty { "0.00" },
                color = if (value.isEmpty()) Color(0xFF475569) else textColor,
                maxFontSize = if (value.isEmpty()) (13.6f * scale).sp else (15.0f * scale).sp,
                minFontSize = (8.8f * scale).sp,
                fontWeight = if (value.isEmpty()) FontWeight.SemiBold else FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun StaticTableCell(
    text: String,
    rowHeight: Dp,
    scale: Float,
    modifier: Modifier = Modifier,
    textColor: Color = SheetDarkText,
    fontWeight: FontWeight = FontWeight.Bold,
    baseFontSize: Float = 11.2f,
    showBorder: Boolean = true
) {
    Box(
        modifier = modifier
            .height(rowHeight)
            .then(
                if (showBorder) {
                    Modifier.border((0.75f * scale).dp.coerceAtLeast(0.6.dp), SheetBorder)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = (3f * scale).dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = (baseFontSize * 1.30f * scale).sp,
            lineHeight = (((baseFontSize + 2f) * 1.30f) * scale).sp,
            fontWeight = fontWeight,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
