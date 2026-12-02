package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Save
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
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import com.example.data.TargetSheet
import com.example.data.UserFormRecord
import com.example.ui.components.BlackwormLogoMark
import com.example.ui.components.LocalCompanyLogoPath
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.BrandCrimsonDark
import com.example.ui.theme.TargetBlue
import com.example.util.TargetSheetPdfGenerator
import kotlinx.coroutines.launch

private val SheetHeaderDark = Color(0xFF0F172A)
private val SheetQuarterBg = Color(0xFFE0EEFF)
private val SheetBorder = Color(0xFF94A3B8)
private val SheetEditableBg = Color(0xFFFAFCFF)
private val SheetActiveBg = Color(0xFFFFF5F5)
private val SheetBlueValue = Color(0xFF1D4ED8)
private val SheetDarkText = Color(0xFF0B0F17)
private val SheetDeskBg = Color(0xFFE2E8F0)

private const val BASE_A4_WIDTH_DP = 595f
private const val BASE_A4_HEIGHT_DP = 842f
private const val MIN_ZOOM = 0.75f
private const val MAX_ZOOM = 2.60f

private sealed interface ActiveSheetCell {
    data object DocRef : ActiveSheetCell
    data object YearTop : ActiveSheetCell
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
        DocRef -> YearTop
        YearTop -> Officer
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
    onOpenAllSheets: (() -> Unit)? = null,
    onBack: () -> Unit,
    onSave: (TargetSheet, (Result<String>) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val companyLogoPath = LocalCompanyLogoPath.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val savedMsg = stringResource(R.string.ts_saved_msg)

    var selectionVersion by remember { mutableIntStateOf(0) }
    var currentSheet by remember(initialSheet.id) { mutableStateOf(initialSheet) }
    var showUserDropdown by remember { mutableStateOf(false) }

    val userOptions = remember(isAdmin, defaultOfficerName, users) {
        if (!isAdmin) {
            emptyList()
        } else {
            val deduped = linkedMapOf<String, TargetUserOption>()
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
                        deduped[key] = TargetUserOption(
                            userId = u.id,
                            fullName = cleanName,
                            designation = cleanDesignation,
                            centerHq = u.centerHq.ifBlank { u.villageCity }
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
                    TargetUserOption(
                        userId = "",
                        fullName = ownerName,
                        designation = DesignationCatalog.OWNER,
                        centerHq = ""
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

    var autoCalcCollection by rememberSaveable { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var activeSheetId by rememberSaveable(selectionVersion, initialSheet.id) {
        mutableStateOf(currentSheet.id)
    }
    var activeCell by remember { mutableStateOf<ActiveSheetCell?>(null) }
    var userZoom by rememberSaveable { mutableFloatStateOf(1.0f) }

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
            val target = row.targetText.toDoubleOrNull() ?: 0.0
            val coll = target * (pct / 100.0)
            monthRows[i] = row.copy(
                collectionText = if (target == 0.0) "" else TargetSheetPdfGenerator.formatDec(coll)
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
                    logoPath = companyLogoPath
                )
            } catch (e: Exception) {
                snackbarHostState.showSnackbar(e.localizedMessage ?: "PDF export failed")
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
                            modifier = Modifier.testTag("ts_form_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                        Text(
                            text = stringResource(R.string.module_target_sheet),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { sharePdf() },
                            modifier = Modifier.testTag("ts_form_share_pdf_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PictureAsPdf,
                                contentDescription = stringResource(R.string.ts_share_pdf),
                                tint = TargetBlue
                            )
                        }
                        if (isAdmin && onOpenAllSheets != null) {
                            IconButton(
                                onClick = onOpenAllSheets,
                                modifier = Modifier.testTag("ts_all_sheets_button")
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

                    // Compact User Selector Dropdown for Owner (no zoom +/- buttons)
                    if (isAdmin && userOptions.isNotEmpty()) {
                        val selectedOption = userOptions.firstOrNull { opt ->
                            (currentSheet.userId.isNotBlank() && opt.userId == currentSheet.userId) ||
                                (currentSheet.userId.isBlank() && opt.userId.isBlank() &&
                                    (currentSheet.officerName.isBlank() || currentSheet.officerName.equals(opt.fullName, ignoreCase = true)))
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
                                        .widthIn(min = 120.dp, max = 300.dp)
                                        .heightIn(min = 38.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showUserDropdown = true }
                                        .testTag("ts_user_dropdown_selector")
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
                                            maxLines = 2,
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
                                                            fontSize = 13.sp
                                                        )
                                                        Text(
                                                            text = option.designation,
                                                            fontSize = 11.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                                val nextSheet = matched ?: TargetSheet(
                                                    userId = option.userId,
                                                    officerName = option.fullName,
                                                    centerHq = option.centerHq
                                                )
                                                activeCell = null
                                                currentSheet = nextSheet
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
                            onClick = { sharePdf() },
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
                                text = stringResource(R.string.ts_share_pdf),
                                color = TargetBlue,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = {
                                activeCell = null
                                val sheetToSave = buildCurrentSheet()
                                if (sheetToSave.officerName.isBlank()) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Officer name is required")
                                    }
                                    return@Button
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
                            },
                            enabled = !isSaving,
                            colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ts_save_button")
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
                                Text(
                                    text = stringResource(R.string.ts_save),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .background(SheetDeskBg)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val zoomChange = event.calculateZoom()
                                if (zoomChange != 1f) {
                                    userZoom = (userZoom * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
        ) {
            val viewportWidth = maxWidth
            val horizontalDeskPadding = if (viewportWidth >= 640.dp) 24.dp else 6.dp
            val availablePaperWidth = (viewportWidth - horizontalDeskPadding * 2).coerceAtLeast(240.dp)
            val fitScale = (availablePaperWidth.value / BASE_A4_WIDTH_DP).coerceIn(0.42f, 1.45f)
            val s = fitScale * userZoom

            fun sdp(base: Float): Dp = (base * s).dp
            fun ssp(base: Float): TextUnit = (base * s).sp

            val paperWidth = sdp(BASE_A4_WIDTH_DP)
            val paperMinHeight = sdp(BASE_A4_HEIGHT_DP)
            val tableRowHeight = sdp(38f)
            val headerRowHeight = sdp(40f)
            val infoRowHeight = sdp(40f)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(horizontalScroll)
                    .verticalScroll(verticalScroll)
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(min = viewportWidth)
                        .padding(horizontal = horizontalDeskPadding, vertical = 10.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(sdp(4f)),
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .width(paperWidth)
                            .heightIn(min = paperMinHeight)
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
                                    maxWidth = 76.dp,
                                    maxHeight = 56.dp
                                )
                                Spacer(modifier = Modifier.width(sdp(14f)))
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "BLACKWORM AGRITECH PVT LTD",
                                        color = BrandCrimsonDark,
                                        fontSize = ssp(17f),
                                        lineHeight = ssp(20f),
                                        fontWeight = FontWeight.ExtraBold,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = "CIN: U01409PN2022PTC217246  •  GST No.: 27AALCB3069J1ZC",
                                        color = SheetDarkText,
                                        fontSize = ssp(10f),
                                        lineHeight = ssp(13f),
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = "Address: Gat No. 17, Vijaynagar (Mhaisal), Tal. Miraj, Dist. Sangli – 416409",
                                        color = SheetDarkText,
                                        fontSize = ssp(10f),
                                        lineHeight = ssp(13f),
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = "+91 7798716201    •    blackwormagritechpvtltd@gmail.com",
                                        color = SheetDarkText,
                                        fontSize = ssp(10f),
                                        lineHeight = ssp(13f),
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(sdp(8f)))
                            HorizontalDivider(
                                thickness = (1.5f * s).dp.coerceAtLeast(1.dp),
                                color = BrandCrimson
                            )
                            Spacer(modifier = Modifier.height(sdp(6f)))

                            // 2. Document Title Banner
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFFF1F5F9))
                                    .border((0.9f * s).dp.coerceAtLeast(0.6.dp), SheetBorder)
                                    .padding(horizontal = sdp(8f), vertical = sdp(5f)),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "DOC REF: ",
                                        fontSize = ssp(10f),
                                        fontWeight = FontWeight.Bold,
                                        color = SheetDarkText
                                    )
                                    TapToEditInlineBox(
                                        isActive = activeCell == ActiveSheetCell.DocRef,
                                        value = docRef,
                                        placeholder = "BW/TS/2026-27",
                                        width = sdp(106f),
                                        scale = s,
                                        textAlign = TextAlign.Start,
                                        onActivate = { activeCell = ActiveSheetCell.DocRef },
                                        onValueChange = { docRef = it },
                                        onNext = { activeCell = ActiveSheetCell.DocRef.nextCell() }
                                    )
                                }

                                Text(
                                    text = "TARGET & COLLECTION SHEET ${liveSheet.yearLabel}",
                                    fontSize = ssp(12f),
                                    lineHeight = ssp(14.5f),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = SheetHeaderDark,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = sdp(6f))
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .background(Color.White, RoundedCornerShape(sdp(4f)))
                                        .border(
                                            (0.8f * s).dp.coerceAtLeast(0.6.dp),
                                            SheetBorder,
                                            RoundedCornerShape(sdp(4f))
                                        )
                                        .padding(horizontal = sdp(6f), vertical = sdp(3f))
                                ) {
                                    Text(
                                        text = "FY ",
                                        fontSize = ssp(10f),
                                        fontWeight = FontWeight.Bold,
                                        color = SheetHeaderDark
                                    )
                                    TapToEditInlineBox(
                                        isActive = activeCell == ActiveSheetCell.YearTop,
                                        value = yearLabel,
                                        placeholder = "2026-27",
                                        width = sdp(54f),
                                        scale = s,
                                        textAlign = TextAlign.Center,
                                        onActivate = { activeCell = ActiveSheetCell.YearTop },
                                        onValueChange = {
                                            yearLabel = it
                                            if (docRef.startsWith("BW/TS/")) {
                                                docRef = "BW/TS/${it.trim()}"
                                            }
                                        },
                                        onNext = { activeCell = ActiveSheetCell.YearTop.nextCell() }
                                    )
                                }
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
                                    isActive = activeCell == ActiveSheetCell.Officer,
                                    value = officerName,
                                    placeholder = "Officer Name",
                                    rowHeight = infoRowHeight,
                                    scale = s,
                                    keyboardType = KeyboardType.Text,
                                    capitalization = KeyboardCapitalization.Words,
                                    onActivate = { activeCell = ActiveSheetCell.Officer },
                                    onValueChange = { officerName = it },
                                    onNext = { activeCell = ActiveSheetCell.Officer.nextCell() },
                                    modifier = Modifier
                                        .weight(1.55f)
                                        .fillMaxHeight()
                                        .testTag("ts_officer_input")
                                )
                                TapToEditInfoCell(
                                    label = "L.Y. Sale -",
                                    isActive = activeCell == ActiveSheetCell.LySale,
                                    value = lySaleText,
                                    placeholder = "0.00",
                                    suffix = "LAKH",
                                    rowHeight = infoRowHeight,
                                    scale = s,
                                    keyboardType = KeyboardType.Decimal,
                                    onActivate = { activeCell = ActiveSheetCell.LySale },
                                    onValueChange = { lySaleText = filterDecimal(it) },
                                    onNext = { activeCell = ActiveSheetCell.LySale.nextCell() },
                                    modifier = Modifier
                                        .weight(0.95f)
                                        .fillMaxHeight()
                                )
                                TapToEditInfoCell(
                                    label = "L.Y. Coll. -",
                                    isActive = activeCell == ActiveSheetCell.LyColl,
                                    value = lyCollText,
                                    placeholder = "0.00",
                                    suffix = "LAKH",
                                    rowHeight = infoRowHeight,
                                    scale = s,
                                    keyboardType = KeyboardType.Decimal,
                                    onActivate = { activeCell = ActiveSheetCell.LyColl },
                                    onValueChange = { lyCollText = filterDecimal(it) },
                                    onNext = { activeCell = ActiveSheetCell.LyColl.nextCell() },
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
                                    isActive = activeCell == ActiveSheetCell.CenterHq,
                                    value = centerHq,
                                    placeholder = "Enter HQ",
                                    rowHeight = infoRowHeight,
                                    scale = s,
                                    keyboardType = KeyboardType.Text,
                                    capitalization = KeyboardCapitalization.Words,
                                    onActivate = { activeCell = ActiveSheetCell.CenterHq },
                                    onValueChange = { centerHq = it },
                                    onNext = { activeCell = ActiveSheetCell.CenterHq.nextCell() },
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
                                    isActive = activeCell == ActiveSheetCell.CurrOutstd,
                                    value = currOutstdText,
                                    placeholder = "0.00",
                                    suffix = "LAKH",
                                    rowHeight = infoRowHeight,
                                    scale = s,
                                    keyboardType = KeyboardType.Decimal,
                                    onActivate = { activeCell = ActiveSheetCell.CurrOutstd },
                                    onValueChange = { currOutstdText = filterDecimal(it) },
                                    onNext = { activeCell = ActiveSheetCell.CurrOutstd.nextCell() },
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
                                    isActive = activeCell == ActiveSheetCell.YearCell,
                                    value = yearLabel,
                                    placeholder = "2026-27",
                                    rowHeight = infoRowHeight,
                                    scale = s,
                                    keyboardType = KeyboardType.Text,
                                    onActivate = { activeCell = ActiveSheetCell.YearCell },
                                    onValueChange = {
                                        yearLabel = it
                                        if (docRef.startsWith("BW/TS/")) {
                                            docRef = "BW/TS/${it.trim()}"
                                        }
                                    },
                                    onNext = { activeCell = ActiveSheetCell.YearCell.nextCell() },
                                    modifier = Modifier
                                        .weight(1.55f)
                                        .fillMaxHeight()
                                )
                                TapToEditInfoCell(
                                    label = "L.Y. Outstd -",
                                    isActive = activeCell == ActiveSheetCell.LyOutstd,
                                    value = lyOutstdText,
                                    placeholder = "0.00",
                                    suffix = "LAKH",
                                    rowHeight = infoRowHeight,
                                    scale = s,
                                    keyboardType = KeyboardType.Decimal,
                                    onActivate = { activeCell = ActiveSheetCell.LyOutstd },
                                    onValueChange = { lyOutstdText = filterDecimal(it) },
                                    onNext = { activeCell = ActiveSheetCell.LyOutstd.nextCell() },
                                    modifier = Modifier
                                        .weight(0.95f)
                                        .fillMaxHeight()
                                )
                                TapToEditInfoCell(
                                    label = "Coll. Target -",
                                    isActive = activeCell == ActiveSheetCell.CollTargetPct,
                                    value = collTargetPctText,
                                    placeholder = "50",
                                    suffix = "%",
                                    rowHeight = infoRowHeight,
                                    scale = s,
                                    keyboardType = KeyboardType.Decimal,
                                    onActivate = { activeCell = ActiveSheetCell.CollTargetPct },
                                    onValueChange = { newText ->
                                        val filtered = filterDecimal(newText)
                                        collTargetPctText = filtered
                                        if (autoCalcCollection) {
                                            val pct = filtered.toDoubleOrNull()?.coerceIn(0.0, 100.0)
                                            if (pct != null) recalcAllCollections(pct)
                                        }
                                    },
                                    onNext = { activeCell = ActiveSheetCell.CollTargetPct.nextCell() },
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
                                "COLLECTION\n(LAKH)",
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
                                        baseFontSize = 10.2f,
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
                                            .background(Color.White)
                                    ) {
                                        StaticTableCell(
                                            text = rowState.sr.toString(),
                                            modifier = Modifier.weight(columnWeights[0]),
                                            rowHeight = tableRowHeight,
                                            scale = s,
                                            fontWeight = FontWeight.Bold,
                                            baseFontSize = 12f
                                        )
                                        StaticTableCell(
                                            text = rowState.monthName,
                                            modifier = Modifier.weight(columnWeights[1]),
                                            rowHeight = tableRowHeight,
                                            scale = s,
                                            fontWeight = FontWeight.Bold,
                                            baseFontSize = 12f
                                        )
                                        TapToEditNumericCell(
                                            isActive = activeCell == ActiveSheetCell.MonthTarget(monthIdx),
                                            value = rowState.targetText,
                                            modifier = Modifier.weight(columnWeights[2]),
                                            rowHeight = tableRowHeight,
                                            scale = s,
                                            textColor = SheetDarkText,
                                            onActivate = { activeCell = ActiveSheetCell.MonthTarget(monthIdx) },
                                            onValueChange = { text ->
                                                val pct = collTargetPctText.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 50.0
                                                val updatedColl = if (autoCalcCollection) {
                                                    val t = text.toDoubleOrNull()
                                                    if (t == null) "" else TargetSheetPdfGenerator.formatDec(t * pct / 100.0)
                                                } else rowState.collectionText
                                                monthRows[monthIdx] = rowState.copy(
                                                    targetText = text,
                                                    collectionText = updatedColl
                                                )
                                            },
                                            onNext = { activeCell = ActiveSheetCell.MonthTarget(monthIdx).nextCell() }
                                        )
                                        TapToEditNumericCell(
                                            isActive = activeCell == ActiveSheetCell.MonthAchieve(monthIdx),
                                            value = rowState.achieveText,
                                            modifier = Modifier.weight(columnWeights[3]),
                                            rowHeight = tableRowHeight,
                                            scale = s,
                                            textColor = SheetBlueValue,
                                            onActivate = { activeCell = ActiveSheetCell.MonthAchieve(monthIdx) },
                                            onValueChange = { text ->
                                                monthRows[monthIdx] = rowState.copy(achieveText = text)
                                            },
                                            onNext = { activeCell = ActiveSheetCell.MonthAchieve(monthIdx).nextCell() }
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
                                            isActive = activeCell == ActiveSheetCell.MonthCollection(monthIdx),
                                            value = rowState.collectionText,
                                            modifier = Modifier.weight(columnWeights[5]),
                                            rowHeight = tableRowHeight,
                                            scale = s,
                                            textColor = SheetDarkText,
                                            onActivate = { activeCell = ActiveSheetCell.MonthCollection(monthIdx) },
                                            onValueChange = { text ->
                                                monthRows[monthIdx] = rowState.copy(collectionText = text)
                                            },
                                            onNext = { activeCell = ActiveSheetCell.MonthCollection(monthIdx).nextCell() }
                                        )
                                        TapToEditNumericCell(
                                            isActive = activeCell == ActiveSheetCell.MonthActualColl(monthIdx),
                                            value = rowState.actualCollText,
                                            modifier = Modifier.weight(columnWeights[6]),
                                            rowHeight = tableRowHeight,
                                            scale = s,
                                            textColor = SheetBlueValue,
                                            onActivate = { activeCell = ActiveSheetCell.MonthActualColl(monthIdx) },
                                            onValueChange = { text ->
                                                monthRows[monthIdx] = rowState.copy(actualCollText = text)
                                            },
                                            onNext = { activeCell = ActiveSheetCell.MonthActualColl(monthIdx).nextCell() }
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
}

private fun filterDecimal(raw: String): String {
    val filtered = raw.filter { it.isDigit() || it == '.' }
    return if (filtered.count { it == '.' } <= 1) filtered else filtered.dropLast(1)
}

@Composable
private fun TapToEditInlineBox(
    isActive: Boolean,
    value: String,
    placeholder: String,
    width: Dp,
    scale: Float,
    textAlign: TextAlign,
    onActivate: () -> Unit,
    onValueChange: (String) -> Unit,
    onNext: () -> Unit
) {
    val corner = (4f * scale).dp
    val boxModifier = Modifier
        .width(width)
        .background(if (isActive) SheetActiveBg else SheetEditableBg, RoundedCornerShape(corner))
        .border(
            width = if (isActive) (1.4f * scale).dp.coerceAtLeast(1.dp) else (0.8f * scale).dp.coerceAtLeast(0.5.dp),
            color = if (isActive) BrandCrimson else SheetBorder,
            shape = RoundedCornerShape(corner)
        )
        .clickable(onClick = onActivate)
        .padding(horizontal = (5f * scale).dp, vertical = (3f * scale).dp)

    if (isActive) {
        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) { focusRequester.requestFocus() }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { onNext() }),
            textStyle = TextStyle(
                color = SheetDarkText,
                fontSize = (11f * scale).sp,
                fontWeight = FontWeight.Bold,
                textAlign = textAlign
            ),
            cursorBrush = SolidColor(BrandCrimson),
            modifier = boxModifier.focusRequester(focusRequester)
        )
    } else {
        Box(modifier = boxModifier) {
            Text(
                text = value.ifEmpty { placeholder },
                color = if (value.isEmpty()) Color(0xFF64748B) else SheetDarkText,
                fontSize = (11f * scale).sp,
                fontWeight = if (value.isEmpty()) FontWeight.SemiBold else FontWeight.Bold,
                textAlign = textAlign,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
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
            fontSize = (9.5f * scale).sp,
            lineHeight = (11.5f * scale).sp,
            fontWeight = FontWeight.Bold,
            color = SheetDarkText,
            maxLines = 2,
            modifier = Modifier.width((58f * scale).dp)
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
                        fontSize = (11.2f * scale).sp,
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
                    color = if (value.isEmpty()) Color(0xFF64748B) else SheetDarkText,
                    fontSize = (11.2f * scale).sp,
                    lineHeight = (13.8f * scale).sp,
                    fontWeight = if (value.isEmpty()) FontWeight.SemiBold else FontWeight.ExtraBold,
                    maxLines = 3
                )
            }
        }
        if (suffix != null) {
            Spacer(modifier = Modifier.width((3f * scale).dp))
            Text(
                text = suffix,
                fontSize = (9.5f * scale).sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF334155),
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
            fontSize = (9.5f * scale).sp,
            lineHeight = (11.5f * scale).sp,
            fontWeight = FontWeight.Bold,
            color = SheetDarkText,
            maxLines = 2,
            modifier = Modifier.width((58f * scale).dp)
        )
        Text(
            text = value,
            fontSize = (11.2f * scale).sp,
            lineHeight = (13.8f * scale).sp,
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
                    fontSize = (12.5f * scale).sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                ),
                cursorBrush = SolidColor(BrandCrimson),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )
        } else {
            Text(
                text = value.ifEmpty { "0.00" },
                color = if (value.isEmpty()) Color(0xFF94A3B8) else textColor,
                fontSize = if (value.isEmpty()) (11.5f * scale).sp else (12.5f * scale).sp,
                fontWeight = if (value.isEmpty()) FontWeight.SemiBold else FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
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
    baseFontSize: Float = 12f,
    showBorder: Boolean = true
) {
    Box(
        modifier = modifier
            .height(rowHeight)
            .then(
                if (showBorder) {
                    Modifier.border((0.6f * scale).dp.coerceAtLeast(0.5.dp), SheetBorder)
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
            fontSize = (baseFontSize * scale).sp,
            lineHeight = ((baseFontSize + 2.5f) * scale).sp,
            fontWeight = fontWeight,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}
