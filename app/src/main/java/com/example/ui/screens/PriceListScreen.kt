package com.example.ui.screens

import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Add
import com.example.ui.icons.CloudDone
import com.example.ui.icons.CloudOff
import com.example.ui.icons.CloudSync
import androidx.compose.material.icons.outlined.Delete
import com.example.ui.icons.ErrorOutline
import com.example.ui.icons.Inventory2
import androidx.compose.material.icons.outlined.Search
import com.example.ui.icons.UploadFile
import com.example.ui.icons.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.PriceListItemRecord
import com.example.data.SyncOverviewState
import com.example.data.SyncStatusCatalog
import com.example.ui.components.CompanyLetterheadHeader
import com.example.ui.components.LocalCompanyLogoPath
import com.example.ui.components.LocalCompanyProfile
import com.example.ui.components.ScaledFormPaperViewport
import com.example.ui.components.rememberUniversalFilePicker
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.BrandCrimsonDark
import com.example.ui.theme.BrandLeafGreen
import com.example.ui.theme.BrandSproutOrange
import com.example.ui.theme.PriceListSky
import com.example.ui.viewmodel.UiState
import com.example.util.DocumentImportParser
import com.example.util.ImportedPriceRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale

private val PriceSheetTableBorder = Color(0xFF000000)
private val PriceSheetPackDivider = Color(0xFF9CA3AF)
private val PriceSheetGroupTeal = Color(0xFF0F766E)
private val PriceSheetProductAmber = Color(0xFFB45309)
private val PriceSheetGradeBlue = Color(0xFF1D4ED8)
private val PriceSheetWithGstHeaderBg = Color(0xFFE6F7F5)
private val PriceSheetWithGstText = Color(0xFF0F766E)
private val PriceSheetCompanyRed = Color(0xFFC62828)
private val PriceSheetWarnBg = Color(0xFFFFFBEB)
private val PriceSheetWarnBorder = Color(0xFFF59E0B)

@Composable
fun PriceListScreen(
    priceListState: UiState<List<PriceListItemRecord>>,
    syncOverview: SyncOverviewState,
    onBack: () -> Unit,
    onOpenSyncCenter: () -> Unit,
    onSaveItem: (PriceListItemRecord, (Result<String>) -> Unit) -> Unit,
    onSaveImportedBatch: (List<ImportedPriceRow>, (Result<Int>) -> Unit) -> Unit,
    onDeleteItem: (String, (Result<Unit>) -> Unit) -> Unit,
    onSaveImportedBatchWithReplace: ((List<ImportedPriceRow>, Boolean, (Result<Int>) -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val companyProfile = LocalCompanyProfile.current
    val companyLogoPath = LocalCompanyLogoPath.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(onBack = onBack)

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var isParsingFile by remember { mutableStateOf(false) }
    var parseProgressText by remember { mutableStateOf("Preparing selected file…") }
    var parseJob by remember { mutableStateOf<Job?>(null) }
    var isSavingBatch by remember { mutableStateOf(false) }
    var uploadErrorMessage by remember { mutableStateOf<String?>(null) }
    var editingItem by remember { mutableStateOf<PriceListItemRecord?>(null) }
    var deleteCandidate by remember { mutableStateOf<PriceListItemRecord?>(null) }
    val previewRows = remember { mutableStateListOf<ImportedPriceRow>() }
    var previewSkippedPages by remember { mutableStateOf<List<Int>>(emptyList()) }
    var previewTotalPages by remember { mutableStateOf(0) }
    var showPreviewDialog by remember { mutableStateOf(false) }
    var replaceOldListOnImport by remember { mutableStateOf(true) }
    var sheetZoom by rememberSaveable { mutableFloatStateOf(1f) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val filePicker = rememberUniversalFilePicker(
        title = "Upload Price List File",
        subtitle = "Pick WhatsApp documents, Excel, PDF, CSV, Gallery photos, screenshots, or any file."
    ) { uri: Uri ->
        parseJob?.cancel()
        uploadErrorMessage = null
        parseProgressText = "Preparing selected file…"
        isParsingFile = true
        parseJob = scope.launch {
            try {
                val res = DocumentImportParser.parsePriceListFileDetailed(
                    context = context,
                    uri = uri,
                    onProgress = { msg ->
                        mainHandler.post { parseProgressText = msg }
                    }
                )
                isParsingFile = false
                res.onSuccess { report ->
                    if (report.rows.isEmpty()) {
                        uploadErrorMessage = "No product rows were found in the selected file. Please check that the file is a clear Price List PDF, Excel, CSV, or photo."
                    } else {
                        previewRows.clear()
                        previewRows.addAll(report.rows)
                        previewSkippedPages = report.skippedPages
                        previewTotalPages = report.totalPages
                        replaceOldListOnImport = true
                        showPreviewDialog = true
                    }
                }.onFailure { err ->
                    uploadErrorMessage = err.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "Failed to read the selected file. Please try again."
                }
            } catch (_: CancellationException) {
                isParsingFile = false
            } catch (e: Exception) {
                isParsingFile = false
                uploadErrorMessage = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Unexpected error while reading the file."
            } finally {
                parseJob = null
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.White,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color.White,
                shadowElevation = 0.dp
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("price_list_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }

                        Text(
                            text = stringResource(R.string.pl_screen_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        SyncMiniChip(
                            syncOverview = syncOverview,
                            onClick = onOpenSyncCenter,
                            modifier = Modifier.padding(end = 6.dp)
                        )

                        Button(
                            onClick = { filePicker.openDirectFiles() },
                            enabled = !isParsingFile,
                            colors = ButtonDefaults.buttonColors(containerColor = PriceListSky),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .height(40.dp)
                                .testTag("price_list_upload_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.UploadFile,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.pl_upload_file),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editingItem = PriceListItemRecord() },
                containerColor = BrandCrimson,
                contentColor = Color.White,
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("price_list_add_fab"),
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.pl_add_item), fontWeight = FontWeight.Bold) }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            when (priceListState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = PriceListSky)
                    }
                }
                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = priceListState.message,
                            color = BrandCrimson,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                is UiState.Success -> {
                    val allItems = priceListState.data
                    val categories = remember(allItems) {
                        listOf("All") + allItems.map { it.category.trim() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                    }
                    LaunchedEffect(categories) {
                        if (selectedCategory != "All" && selectedCategory !in categories) {
                            selectedCategory = "All"
                        }
                    }
                    val filtered = remember(allItems, searchQuery, selectedCategory) {
                        val q = searchQuery.trim().lowercase(Locale.US)
                        allItems.filter { item ->
                            val matchesCat = selectedCategory == "All" ||
                                item.category.equals(selectedCategory, ignoreCase = true)
                            val matchesSearch = q.isEmpty() ||
                                item.productName.lowercase(Locale.US).contains(q) ||
                                item.productGrade.lowercase(Locale.US).contains(q) ||
                                item.packSize.lowercase(Locale.US).contains(q) ||
                                item.category.lowercase(Locale.US).contains(q) ||
                                item.srNo.lowercase(Locale.US).contains(q)
                            matchesCat && matchesSearch
                        }
                    }

                    val effectiveLabel = remember(filtered, allItems) {
                        filtered.firstOrNull { it.effectivePeriod.isNotBlank() }?.effectivePeriod?.trim()
                            ?: allItems.firstOrNull { it.effectivePeriod.isNotBlank() }?.effectivePeriod?.trim()
                            ?: ""
                    }

                    val groupedSheet = remember(filtered) {
                        buildPriceListSheetGroups(filtered)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 900.dp)
                    ) {
                        // Compact Search & Category Filter Row on pure white background
                        Surface(color = Color.White) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(36.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.Search,
                                            contentDescription = null,
                                            tint = Color(0xFF64748B),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Box(
                                            modifier = Modifier.weight(1f),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            if (searchQuery.isEmpty()) {
                                                Text(
                                                    text = "Search product, grade, pack size…",
                                                    fontSize = 12.sp,
                                                    color = Color(0xFF94A3B8),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            BasicTextField(
                                                value = searchQuery,
                                                onValueChange = { searchQuery = it },
                                                singleLine = true,
                                                textStyle = LocalTextStyle.current.copy(
                                                    color = Color(0xFF0F172A),
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                cursorBrush = SolidColor(PriceSheetGroupTeal),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("price_list_search_input")
                                            )
                                        }
                                    }
                                }

                                if (categories.size > 1) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        categories.forEach { cat ->
                                            val isSelected = selectedCategory == cat
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = { selectedCategory = cat },
                                                label = {
                                                    Text(
                                                        text = cat,
                                                        fontSize = 11.sp,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                                    )
                                                },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    containerColor = Color.White,
                                                    labelColor = Color(0xFF334155),
                                                    selectedContainerColor = PriceSheetWithGstHeaderBg,
                                                    selectedLabelColor = PriceSheetGroupTeal
                                                ),
                                                border = FilterChipDefaults.filterChipBorder(
                                                    enabled = true,
                                                    selected = isSelected,
                                                    borderColor = Color(0xFFCBD5E1),
                                                    selectedBorderColor = PriceSheetGroupTeal.copy(alpha = 0.45f)
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = Color(0xFFE2E8F0))

                        if (filtered.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                    shadowElevation = 1.dp
                                ) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Inventory2,
                                            contentDescription = null,
                                            tint = PriceListSky,
                                            modifier = Modifier.size(44.dp)
                                        )
                                        Text(
                                            text = if (allItems.isEmpty()) stringResource(R.string.pl_empty_title) else "No Matching Products",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (allItems.isEmpty()) {
                                                stringResource(R.string.pl_empty_subtitle)
                                            } else {
                                                "Your search or category filter hid ${allItems.size} saved products."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                        if (allItems.isNotEmpty()) {
                                            OutlinedButton(
                                                onClick = {
                                                    searchQuery = ""
                                                    selectedCategory = "All"
                                                },
                                                modifier = Modifier.testTag("price_list_clear_filters_button")
                                            ) {
                                                Text("Clear Filters", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            ScaledFormPaperViewport(
                                baseWidthDp = 820f,
                                fitWidthDp = 436f,
                                userZoom = sheetZoom,
                                minZoom = 0.50f,
                                maxZoom = 2.50f,
                                onZoomChange = { sheetZoom = it },
                                deskBackgroundColor = Color.White,
                                fillViewportHeight = true,
                                showOuterFormBorder = false,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .testTag("price_list_sheet_viewport")
                            ) { s, sdp, ssp ->
                                val borderW = (1.5f * s).coerceAtLeast(1.1f).dp
                                val outerBorderW = (1.8f * s).coerceAtLeast(1.25f).dp
                                val colSrW = sdp(56f)
                                val colPackW = sdp(84f)
                                val colBasicW = sdp(108f)
                                val colGstW = sdp(62f)
                                val colWithGstW = sdp(132f)
                                val colMrpW = sdp(104f)
                                val rightColumnsTotalWidth = colPackW + colBasicW + colGstW + colWithGstW + colMrpW

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color.White)
                                        .border(outerBorderW, PriceSheetTableBorder)
                                        .padding(horizontal = sdp(6f), vertical = sdp(6f)),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    // Complete Target-Sheet-style company letterhead inside closed box (Logo + Name + CIN/GST + Full Address + Contact)
                                    CompanyLetterheadHeader(
                                        scale = s,
                                        logoPathOverride = companyLogoPath,
                                        companyNameColor = PriceSheetCompanyRed,
                                        dividerColor = PriceSheetTableBorder
                                    )

                                    if (effectiveLabel.isNotBlank()) {
                                        val pillText = if (effectiveLabel.contains("w.e.f", ignoreCase = true) ||
                                            effectiveLabel.contains("pricelist", ignoreCase = true)
                                        ) effectiveLabel
                                        else "Pricelist w.e.f $effectiveLabel"
                                        Text(
                                            text = pillText,
                                            color = PriceSheetGroupTeal,
                                            fontSize = ssp(15.0f),
                                            fontWeight = FontWeight.ExtraBold,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier
                                                .padding(top = sdp(8f), bottom = sdp(6f))
                                                .testTag("price_list_effective_banner")
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(sdp(6f)))

                                    groupedSheet.forEach { categoryGroup ->
                                        // Clean white group title row matching screenshot: Teal bold name on left, gray count on right
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = sdp(8f), bottom = sdp(6f), start = sdp(4f), end = sdp(4f)),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            val billingDiscPct = resolveGroupBillingDiscountPercent(categoryGroup.categoryName)
                                            Text(
                                                text = categoryGroup.categoryName,
                                                color = PriceSheetGroupTeal,
                                                fontSize = ssp(20.0f),
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (billingDiscPct > 0.0) {
                                                Surface(
                                                    shape = RoundedCornerShape(sdp(6f)),
                                                    color = PriceSheetWithGstHeaderBg,
                                                    border = BorderStroke((0.9f * s).coerceAtLeast(0.8f).dp, PriceSheetGroupTeal.copy(alpha = 0.55f)),
                                                    modifier = Modifier
                                                        .padding(end = sdp(8f))
                                                        .testTag("price_group_discount_badge_${categoryGroup.categoryName}")
                                                ) {
                                                    Text(
                                                        text = "${formatDecimalShort(billingDiscPct)}% Less",
                                                        color = PriceSheetGroupTeal,
                                                        fontSize = ssp(14.0f),
                                                        fontWeight = FontWeight.ExtraBold,
                                                        modifier = Modifier.padding(horizontal = sdp(8f), vertical = sdp(3f))
                                                    )
                                                }
                                            }
                                            val prodCount = categoryGroup.products.size
                                            Text(
                                                text = "$prodCount ${if (prodCount == 1) "Product" else "Products"}",
                                                color = Color(0xFF475569),
                                                fontSize = ssp(16.0f),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        // 7-Column Table Header — drawWithContent draws crisp black box lines ON TOP of #E6F7F5 mint background so NO line is EVER cut!
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(IntrinsicSize.Min)
                                                .background(Color.White)
                                                .drawWithContent {
                                                    drawContent()
                                                    val stroke = borderW.toPx().coerceAtLeast(1.1f)
                                                    val half = stroke / 2f
                                                    val w = size.width
                                                    val h = size.height
                                                    drawLine(PriceSheetTableBorder, Offset(0f, half), Offset(w, half), stroke)
                                                    drawLine(PriceSheetTableBorder, Offset(0f, h - half), Offset(w, h - half), stroke)
                                                    drawLine(PriceSheetTableBorder, Offset(half, 0f), Offset(half, h), stroke)
                                                    drawLine(PriceSheetTableBorder, Offset(w - half, 0f), Offset(w - half, h), stroke)
                                                    val xSr = colSrW.toPx()
                                                    val xRightStart = w - rightColumnsTotalWidth.toPx()
                                                    val xPack = xRightStart + colPackW.toPx()
                                                    val xBasic = xPack + colBasicW.toPx()
                                                    val xGst = xBasic + colGstW.toPx()
                                                    val xWithGst = xGst + colWithGstW.toPx()
                                                    drawLine(PriceSheetTableBorder, Offset(xSr, 0f), Offset(xSr, h), stroke)
                                                    drawLine(PriceSheetTableBorder, Offset(xRightStart, 0f), Offset(xRightStart, h), stroke)
                                                    drawLine(PriceSheetTableBorder, Offset(xPack, 0f), Offset(xPack, h), stroke)
                                                    drawLine(PriceSheetTableBorder, Offset(xBasic, 0f), Offset(xBasic, h), stroke)
                                                    drawLine(PriceSheetTableBorder, Offset(xGst, 0f), Offset(xGst, h), stroke)
                                                    drawLine(PriceSheetTableBorder, Offset(xWithGst, 0f), Offset(xWithGst, h), stroke)
                                                },
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            PriceTableHeaderCell("Sr.\nNo.", colSrW, ssp, sdp, TextAlign.Center)
                                            PriceTableHeaderCell("Product Name & Grade", null, ssp, sdp, TextAlign.Center, Modifier.weight(1f))
                                            PriceTableHeaderCell("Packing Size", colPackW, ssp, sdp, TextAlign.Center)
                                            PriceTableHeaderCell("Basic Rate", colBasicW, ssp, sdp, TextAlign.Center)
                                            PriceTableHeaderCell("GST Rate", colGstW, ssp, sdp, TextAlign.Center)
                                            PriceTableHeaderCell(
                                                "With GST Rate",
                                                colWithGstW,
                                                ssp,
                                                sdp,
                                                TextAlign.Center,
                                                Modifier.background(PriceSheetWithGstHeaderBg)
                                            )
                                            PriceTableHeaderCell("MRP", colMrpW, ssp, sdp, TextAlign.Center)
                                        }

                                        // Product Blocks — single-level IntrinsicSize.Min + drawWithContent bold black borders ON TOP of every cell (zero cut lines, blazing fast!)
                                        categoryGroup.products.forEach { productBlock ->
                                            val firstGst = productBlock.packs.firstOrNull()?.gstPercent ?: 0.0
                                            val mergeGstCell = productBlock.packs.size > 1 &&
                                                productBlock.packs.all { it.gstPercent == firstGst }

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(IntrinsicSize.Min)
                                                    .background(Color.White)
                                                    .drawWithContent {
                                                        drawContent()
                                                        val stroke = borderW.toPx().coerceAtLeast(1.1f)
                                                        val half = stroke / 2f
                                                        val w = size.width
                                                        val h = size.height
                                                        val xSr = colSrW.toPx()
                                                        val xRightStart = w - rightColumnsTotalWidth.toPx()
                                                        val xPack = xRightStart + colPackW.toPx()
                                                        val xBasic = xPack + colBasicW.toPx()
                                                        val xGst = xBasic + colGstW.toPx()
                                                        val xWithGst = xGst + colWithGstW.toPx()
                                                        // Left, right, bottom full-width crisp black borders
                                                        drawLine(PriceSheetTableBorder, Offset(half, 0f), Offset(half, h), stroke)
                                                        drawLine(PriceSheetTableBorder, Offset(w - half, 0f), Offset(w - half, h), stroke)
                                                        drawLine(PriceSheetTableBorder, Offset(0f, h - half), Offset(w, h - half), stroke)
                                                        // ALL 6 vertical black column lines drawn continuously ON TOP so NO cell can ever cut them!
                                                        drawLine(PriceSheetTableBorder, Offset(xSr, 0f), Offset(xSr, h), stroke)
                                                        drawLine(PriceSheetTableBorder, Offset(xRightStart, 0f), Offset(xRightStart, h), stroke)
                                                        drawLine(PriceSheetTableBorder, Offset(xPack, 0f), Offset(xPack, h), stroke)
                                                        drawLine(PriceSheetTableBorder, Offset(xBasic, 0f), Offset(xBasic, h), stroke)
                                                        drawLine(PriceSheetTableBorder, Offset(xGst, 0f), Offset(xGst, h), stroke)
                                                        drawLine(PriceSheetTableBorder, Offset(xWithGst, 0f), Offset(xWithGst, h), stroke)
                                                    },
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                // Clean single-cell Sr. No. (bold, centered, NO double box!)
                                                Box(
                                                    modifier = Modifier
                                                        .width(colSrW)
                                                        .fillMaxHeight()
                                                        .padding(horizontal = sdp(3f), vertical = sdp(6f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = productBlock.srLabel,
                                                        color = PriceSheetTableBorder,
                                                        fontSize = ssp(16.5f),
                                                        fontWeight = FontWeight.ExtraBold,
                                                        textAlign = TextAlign.Center,
                                                        maxLines = 2
                                                    )
                                                }

                                                // Centered Product Name (bold amber) & Grade (bold blue)
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight()
                                                        .clickable { editingItem = productBlock.packs.first() }
                                                        .padding(horizontal = sdp(6f), vertical = sdp(8f)),
                                                    verticalArrangement = Arrangement.spacedBy(sdp(2f), Alignment.CenterVertically),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    Text(
                                                        text = productBlock.productName,
                                                        color = PriceSheetProductAmber,
                                                        fontSize = ssp(17.5f),
                                                        fontWeight = FontWeight.ExtraBold,
                                                        textAlign = TextAlign.Center,
                                                        lineHeight = ssp(20.5f)
                                                    )
                                                    if (productBlock.productGrade.isNotBlank()) {
                                                        Text(
                                                            text = productBlock.productGrade,
                                                            color = PriceSheetGradeBlue,
                                                            fontSize = ssp(16.5f),
                                                            fontWeight = FontWeight.Bold,
                                                            textAlign = TextAlign.Center,
                                                            lineHeight = ssp(19.5f)
                                                        )
                                                    }
                                                }

                                                // Right 5 columns: NO nested IntrinsicSize.Min (5–10x faster!), crisp horizontal pack dividers drawn ON TOP
                                                Box(
                                                    modifier = Modifier
                                                        .width(rightColumnsTotalWidth)
                                                        .fillMaxHeight(),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Column(modifier = Modifier.fillMaxWidth()) {
                                                        productBlock.packs.forEachIndexed { packIdx, packItem ->
                                                            val computedBasic = resolveDisplayBasicRate(packItem)
                                                            val computedWithGst = resolveDisplayWithGstRate(packItem)
                                                            Row(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .drawWithContent {
                                                                        drawContent()
                                                                        if (packIdx > 0) {
                                                                            val innerStroke = (0.8f * s).coerceAtLeast(0.75f).dp.toPx()
                                                                            val yTop = innerStroke / 2f
                                                                            if (mergeGstCell) {
                                                                                val xBasic = (colPackW + colBasicW).toPx()
                                                                                val xGst = xBasic + colGstW.toPx()
                                                                                drawLine(PriceSheetPackDivider, Offset(0f, yTop), Offset(xBasic, yTop), innerStroke)
                                                                                drawLine(PriceSheetPackDivider, Offset(xGst, yTop), Offset(size.width, yTop), innerStroke)
                                                                            } else {
                                                                                drawLine(PriceSheetPackDivider, Offset(0f, yTop), Offset(size.width, yTop), innerStroke)
                                                                            }
                                                                        }
                                                                    }
                                                                    .clickable { editingItem = packItem }
                                                                    .testTag("price_item_${packItem.id}"),
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                PricePackCell(
                                                                    text = packItem.packSize.ifBlank { "—" },
                                                                    width = colPackW,
                                                                    ssp = ssp,
                                                                    sdp = sdp,
                                                                    textColor = PriceSheetTableBorder,
                                                                    fontWeight = FontWeight.Bold
                                                                )
                                                                PricePackCell(
                                                                    text = formatPriceListSheetRupee(computedBasic),
                                                                    width = colBasicW,
                                                                    ssp = ssp,
                                                                    sdp = sdp,
                                                                    textColor = PriceSheetTableBorder,
                                                                    fontWeight = FontWeight.Bold
                                                                )
                                                                if (mergeGstCell) {
                                                                    Spacer(modifier = Modifier.width(colGstW))
                                                                } else {
                                                                    PricePackCell(
                                                                        text = if (packItem.gstPercent > 0.0) "${formatDecimalShort(packItem.gstPercent)} %" else "0 %",
                                                                        width = colGstW,
                                                                        ssp = ssp,
                                                                        sdp = sdp,
                                                                        textColor = PriceSheetTableBorder,
                                                                        fontWeight = FontWeight.Bold
                                                                    )
                                                                }
                                                                PricePackCell(
                                                                    text = formatPriceListSheetRupee(computedWithGst),
                                                                    width = colWithGstW,
                                                                    ssp = ssp,
                                                                    sdp = sdp,
                                                                    textColor = PriceSheetWithGstText,
                                                                    fontWeight = FontWeight.ExtraBold
                                                                )
                                                                PricePackCell(
                                                                    text = formatPriceListSheetRupee(packItem.mrp),
                                                                    width = colMrpW,
                                                                    ssp = ssp,
                                                                    sdp = sdp,
                                                                    textColor = PriceSheetTableBorder,
                                                                    fontWeight = FontWeight.Bold
                                                                )
                                                            }
                                                        }
                                                    }

                                                    if (mergeGstCell) {
                                                        Box(
                                                            modifier = Modifier
                                                                .align(Alignment.CenterStart)
                                                                .padding(start = colPackW + colBasicW)
                                                                .width(colGstW)
                                                                .fillMaxHeight()
                                                                .padding(horizontal = sdp(1.5f), vertical = sdp(4f)),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                text = if (firstGst > 0.0) "${formatDecimalShort(firstGst)} %" else "0 %",
                                                                fontSize = ssp(16.0f),
                                                                fontWeight = FontWeight.Bold,
                                                                color = PriceSheetTableBorder,
                                                                textAlign = TextAlign.Center,
                                                                maxLines = 1,
                                                                softWrap = false
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(sdp(12f)))
                                    }

                                    Spacer(modifier = Modifier.height(sdp(72f)))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (isParsingFile) {
        Dialog(onDismissRequest = {}) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = PriceListSky)
                    Text(
                        text = "Reading Price List File…",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = parseProgressText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = PriceListSky,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("price_list_parse_progress")
                    )
                    Text(
                        text = "Excel / CSV files load instantly. Small PDFs are read directly for faster accuracy.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    TextButton(
                        onClick = {
                            parseJob?.cancel()
                            parseJob = null
                            isParsingFile = false
                            scope.launch {
                                snackbarHostState.showSnackbar("Upload cancelled")
                            }
                        },
                        modifier = Modifier.testTag("price_list_cancel_upload_button")
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            color = BrandCrimson,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    if (showPreviewDialog) {
        PriceListImportPreviewDialog(
            rows = previewRows,
            skippedPages = previewSkippedPages,
            totalPages = previewTotalPages,
            replaceOldList = replaceOldListOnImport,
            isSaving = isSavingBatch,
            onToggleReplaceOldList = { replaceOldListOnImport = it },
            onDismiss = {
                if (!isSavingBatch) showPreviewDialog = false
            },
            onSaveAll = {
                if (isSavingBatch) return@PriceListImportPreviewDialog
                isSavingBatch = true
                val callback: (Result<Int>) -> Unit = { res ->
                    isSavingBatch = false
                    res.onSuccess { count ->
                        if (count <= 0) {
                            uploadErrorMessage = "No valid product rows were saved. Make sure each row has a product name."
                        } else {
                            showPreviewDialog = false
                            previewRows.clear()
                            previewSkippedPages = emptyList()
                            previewTotalPages = 0
                            searchQuery = ""
                            selectedCategory = "All"
                            sheetZoom = 1f
                            scope.launch {
                                snackbarHostState.showSnackbar("Saved $count unique Price List rows cleanly (no duplicates)")
                            }
                        }
                    }.onFailure { err ->
                        uploadErrorMessage = err.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: "Failed to save Price List products."
                    }
                }
                if (onSaveImportedBatchWithReplace != null) {
                    onSaveImportedBatchWithReplace.invoke(previewRows.toList(), replaceOldListOnImport, callback)
                } else {
                    onSaveImportedBatch(previewRows.toList(), callback)
                }
            }
        )
    }

    uploadErrorMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { uploadErrorMessage = null },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = BrandCrimson
                    )
                    Text(
                        text = "Price List Upload Issue",
                        fontWeight = FontWeight.ExtraBold,
                        color = BrandCrimsonDark
                    )
                }
            },
            text = {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag("price_list_upload_error_dialog")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        uploadErrorMessage = null
                        filePicker.openDirectFiles()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PriceListSky)
                ) {
                    Text("Choose Another File", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { uploadErrorMessage = null }) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    editingItem?.let { current ->
        PriceListEditDialog(
            initial = current,
            onDismiss = { editingItem = null },
            onRequestDelete = if (current.id.isNotBlank()) {
                {
                    editingItem = null
                    deleteCandidate = current
                }
            } else null,
            onSave = { updated ->
                onSaveItem(updated) { res ->
                    res.onSuccess {
                        editingItem = null
                        scope.launch { snackbarHostState.showSnackbar("Product saved") }
                    }.onFailure { err ->
                        scope.launch { snackbarHostState.showSnackbar(err.localizedMessage ?: "Save failed") }
                    }
                }
            }
        )
    }

    deleteCandidate?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Delete Product?", fontWeight = FontWeight.Bold) },
            text = { Text("Remove ${target.productName} (${target.packSize}) from Price List?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteItem(target.id) {
                            deleteCandidate = null
                            scope.launch { snackbarHostState.showSnackbar("Product deleted") }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

internal data class PriceListProductBlock(
    val srLabel: String,
    val productName: String,
    val productGrade: String,
    val packs: List<PriceListItemRecord>
)

internal data class PriceListCategoryGroup(
    val categoryName: String,
    val products: List<PriceListProductBlock>
)

internal fun buildPriceListSheetGroups(items: List<PriceListItemRecord>): List<PriceListCategoryGroup> {
    val byCategory = linkedMapOf<String, MutableList<PriceListItemRecord>>()
    items.forEach { item ->
        val cat = item.category.trim().ifBlank { "General Products" }
        byCategory.getOrPut(cat) { mutableListOf() }.add(item)
    }
    var autoSr = 1
    return byCategory.entries.map { (catName, catItems) ->
        val byProduct = linkedMapOf<String, MutableList<PriceListItemRecord>>()
        catItems.forEach { item ->
            val key = "${item.srNo.trim().lowercase(Locale.US)}|${item.productName.trim().lowercase(Locale.US)}|${item.productGrade.trim().lowercase(Locale.US)}"
            byProduct.getOrPut(key) { mutableListOf() }.add(item)
        }
        val productBlocks = byProduct.values.map { packs ->
            val first = packs.first()
            val srText = first.srNo.trim().ifBlank { (autoSr++).toString() }
            PriceListProductBlock(
                srLabel = srText,
                productName = first.productName,
                productGrade = first.productGrade,
                packs = packs
            )
        }
        PriceListCategoryGroup(categoryName = catName, products = productBlocks)
    }
}

internal fun resolveDisplayBasicRate(item: PriceListItemRecord): Double {
    if (item.basicRate > 0.0) return item.basicRate
    if (item.dealerRate > 0.0) {
        return if (item.gstPercent > 0.0) item.dealerRate / (1.0 + item.gstPercent / 100.0) else item.dealerRate
    }
    return 0.0
}

/**
 * Billing discount applied when computing "With GST Rate":
 * - Group A (Water Soluble Fertilizers): 0% (scheme discount only)
 * - Specialty Grades: 0% (scheme discount only)
 * - Group B: 10% billing discount
 * - Group C: 20% billing discount
 */
internal fun resolveGroupBillingDiscountPercent(category: String): Double {
    val norm = category.trim().lowercase(Locale.US)
    if (norm.isEmpty()) return 0.0
    if (norm.startsWith("group a") ||
        norm.contains("water soluble") ||
        norm.contains("specialty") ||
        norm.contains("speciality")
    ) {
        return 0.0
    }
    if (Regex("\\bgroup\\s*b\\b").containsMatchIn(norm)) return 10.0
    if (Regex("\\bgroup\\s*c\\b").containsMatchIn(norm)) return 20.0
    return 0.0
}

internal fun resolveRawWithGstRate(item: PriceListItemRecord): Double {
    if (item.dealerRate > 0.0) return item.dealerRate
    if (item.basicRate > 0.0) {
        return if (item.gstPercent > 0.0) item.basicRate * (1.0 + item.gstPercent / 100.0) else item.basicRate
    }
    return 0.0
}

internal fun resolveDisplayWithGstRate(item: PriceListItemRecord): Double {
    val rawWithGst = resolveRawWithGstRate(item)
    if (rawWithGst <= 0.0) return 0.0
    val billingDiscPct = resolveGroupBillingDiscountPercent(item.category)
    return if (billingDiscPct > 0.0) rawWithGst * (1.0 - billingDiscPct / 100.0) else rawWithGst
}

@Composable
private fun PriceTableHeaderCell(
    text: String,
    width: Dp?,
    ssp: (Float) -> TextUnit,
    sdp: (Float) -> Dp,
    align: TextAlign,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .then(if (width != null) Modifier.width(width) else Modifier)
            .fillMaxHeight()
            .padding(horizontal = sdp(4f), vertical = sdp(9f)),
        contentAlignment = when (align) {
            TextAlign.Start -> Alignment.CenterStart
            TextAlign.End -> Alignment.CenterEnd
            else -> Alignment.Center
        }
    ) {
        Text(
            text = text,
            fontSize = ssp(14.5f),
            lineHeight = ssp(17.0f),
            fontWeight = FontWeight.Bold,
            color = PriceSheetTableBorder,
            textAlign = align,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun PricePackCell(
    text: String,
    width: Dp,
    ssp: (Float) -> TextUnit,
    sdp: (Float) -> Dp,
    textColor: Color,
    fontWeight: FontWeight
) {
    Box(
        modifier = Modifier
            .width(width)
            .padding(horizontal = sdp(2.5f), vertical = sdp(9.5f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = ssp(15.8f),
            fontWeight = fontWeight,
            color = textColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun PriceListImportPreviewDialog(
    rows: MutableList<ImportedPriceRow>,
    skippedPages: List<Int> = emptyList(),
    totalPages: Int = 0,
    replaceOldList: Boolean,
    isSaving: Boolean = false,
    onToggleReplaceOldList: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSaveAll: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.pl_preview_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        val pageLabel = if (totalPages > 0) " across $totalPages page${if (totalPages == 1) "" else "s"}" else ""
                        Text(
                            text = "${rows.size} rows extracted$pageLabel. Re-uploads automatically merge duplicates cleanly.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (skippedPages.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = PriceSheetWarnBg,
                                border = BorderStroke(1.dp, PriceSheetWarnBorder),
                                modifier = Modifier.testTag("price_list_skipped_pages_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.WarningAmber,
                                        contentDescription = null,
                                        tint = Color(0xFFB45309),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Page${if (skippedPages.size == 1) "" else "s"} ${skippedPages.joinToString(", ")} could not be read completely. Please check missing rows or re-upload.",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF92400E)
                                    )
                                }
                            }
                        }
                        val reviewCount = rows.count { it.needsReview }
                        if (reviewCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = PriceSheetWarnBg,
                                border = BorderStroke(1.dp, PriceSheetWarnBorder),
                                modifier = Modifier.testTag("price_list_review_count_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.WarningAmber,
                                        contentDescription = null,
                                        tint = Color(0xFFB45309),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "$reviewCount row${if (reviewCount == 1) "" else "s"} need rate verification (highlighted in orange below). Please check Basic Rate & With GST Rate before saving.",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF92400E)
                                    )
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = PriceListSky.copy(alpha = 0.09f),
                            border = BorderStroke(1.dp, PriceListSky.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Replace Old Price List cleanly",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = PriceListSky
                                    )
                                    Text(
                                        text = "Updates changed rates & names in-place without duplicates and removes discontinued products.",
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = replaceOldList,
                                    onCheckedChange = onToggleReplaceOldList,
                                    modifier = Modifier.testTag("price_list_replace_toggle")
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(rows, key = { _, item -> item.tempId }) { index, row ->
                        fun updateRow(transform: (ImportedPriceRow) -> ImportedPriceRow) {
                            val currentIdx = rows.indexOfFirst { it.tempId == row.tempId }
                            if (currentIdx >= 0) {
                                rows[currentIdx] = transform(rows[currentIdx])
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = if (row.needsReview) 1.5.dp else 1.dp,
                                color = if (row.needsReview) BrandSproutOrange else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "#${index + 1}",
                                        fontWeight = FontWeight.ExtraBold,
                                        color = PriceListSky,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (row.needsReview && row.reviewNote.isNotBlank()) {
                                        Icon(
                                            Icons.Outlined.WarningAmber,
                                            contentDescription = null,
                                            tint = BrandSproutOrange,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = row.reviewNote,
                                            fontSize = 11.sp,
                                            color = BrandSproutOrange,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val removeIdx = rows.indexOfFirst { it.tempId == row.tempId }
                                            if (removeIdx >= 0) rows.removeAt(removeIdx)
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Outlined.Delete, contentDescription = "Remove row", tint = BrandCrimson)
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = row.srNo,
                                        onValueChange = { v -> updateRow { it.copy(srNo = v) } },
                                        label = { Text("Sr.") },
                                        singleLine = true,
                                        modifier = Modifier.weight(0.45f)
                                    )
                                    OutlinedTextField(
                                        value = row.productName,
                                        onValueChange = { v -> updateRow { it.copy(productName = v) } },
                                        label = { Text("Product Name") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1.45f)
                                    )
                                }

                                OutlinedTextField(
                                    value = row.productGrade,
                                    onValueChange = { v -> updateRow { it.copy(productGrade = v) } },
                                    label = { Text("Grade / Technical Content") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = row.packSize,
                                        onValueChange = { v -> updateRow { it.copy(packSize = v) } },
                                        label = { Text("Packing Size") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = row.category,
                                        onValueChange = { v -> updateRow { it.copy(category = v) } },
                                        label = { Text("Group / Category") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = row.basicRate,
                                        onValueChange = { v -> updateRow { it.copy(basicRate = v) } },
                                        label = { Text("Basic ₹") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = row.gstPercent,
                                        onValueChange = { v -> updateRow { it.copy(gstPercent = v) } },
                                        label = { Text("GST %") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(0.7f)
                                    )
                                    OutlinedTextField(
                                        value = row.dealerRate,
                                        onValueChange = { v -> updateRow { it.copy(dealerRate = v, needsReview = false) } },
                                        label = { Text("With GST ₹") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = row.mrp,
                                        onValueChange = { v -> updateRow { it.copy(mrp = v) } },
                                        label = { Text("MRP ₹") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            enabled = !isSaving,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) { Text(stringResource(R.string.action_cancel)) }

                        Button(
                            onClick = onSaveAll,
                            enabled = !isSaving && rows.any { it.productName.isNotBlank() },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandLeafGreen),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("price_list_confirm_import")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Saving…", fontWeight = FontWeight.Bold)
                            } else {
                                Text(
                                    text = "${stringResource(R.string.pl_save_all)} (${rows.size})",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PriceListEditDialog(
    initial: PriceListItemRecord,
    onDismiss: () -> Unit,
    onRequestDelete: (() -> Unit)? = null,
    onSave: (PriceListItemRecord) -> Unit
) {
    var srNo by remember { mutableStateOf(initial.srNo) }
    var name by remember { mutableStateOf(initial.productName) }
    var grade by remember { mutableStateOf(initial.productGrade) }
    var pack by remember { mutableStateOf(initial.packSize) }
    var basicRate by remember { mutableStateOf(if (initial.basicRate > 0.0) formatDecimalShort(initial.basicRate) else "") }
    var gst by remember { mutableStateOf(if (initial.gstPercent > 0.0) formatDecimalShort(initial.gstPercent) else "") }
    var withGst by remember { mutableStateOf(if (initial.dealerRate > 0.0) formatDecimalShort(initial.dealerRate) else "") }
    var mrp by remember { mutableStateOf(if (initial.mrp > 0.0) formatDecimalShort(initial.mrp) else "") }
    var category by remember { mutableStateOf(initial.category) }
    var effectivePeriod by remember { mutableStateOf(initial.effectivePeriod) }
    var notes by remember { mutableStateOf(initial.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (initial.id.isBlank()) stringResource(R.string.pl_add_item) else "Edit Product",
                    fontWeight = FontWeight.Bold
                )
                if (onRequestDelete != null) {
                    IconButton(
                        onClick = onRequestDelete,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Delete product",
                            tint = BrandCrimson
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = srNo,
                        onValueChange = { srNo = it },
                        label = { Text("Sr. No.") },
                        singleLine = true,
                        modifier = Modifier.weight(0.45f)
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Product Name *") },
                        singleLine = true,
                        modifier = Modifier.weight(1.45f)
                    )
                }
                OutlinedTextField(
                    value = grade,
                    onValueChange = { grade = it },
                    label = { Text("Grade / Technical Spec") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pack,
                        onValueChange = { pack = it },
                        label = { Text("Packing Size") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Product Group") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = basicRate,
                        onValueChange = { basicRate = it },
                        label = { Text("Basic Rate ₹") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = gst,
                        onValueChange = { gst = it },
                        label = { Text("GST %") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(0.75f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = withGst,
                        onValueChange = { withGst = it },
                        label = { Text("With GST ₹") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = mrp,
                        onValueChange = { mrp = it },
                        label = { Text("MRP ₹") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = effectivePeriod,
                    onValueChange = { effectivePeriod = it },
                    label = { Text("Pricelist w.e.f (e.g. Oct 2026 to March 2027)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Scheme / Notes") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val bVal = basicRate.toDoubleOrNull() ?: 0.0
                    val gVal = gst.toDoubleOrNull() ?: 0.0
                    val wVal = withGst.toDoubleOrNull() ?: 0.0
                    val resolvedWithGst = if (wVal > 0.0) wVal else if (bVal > 0.0) bVal * (1.0 + gVal / 100.0) else 0.0
                    val resolvedBasic = if (bVal > 0.0) bVal else if (wVal > 0.0 && gVal > 0.0) wVal / (1.0 + gVal / 100.0) else wVal
                    onSave(
                        initial.copy(
                            srNo = srNo.trim(),
                            productName = name.trim(),
                            productGrade = grade.trim(),
                            packSize = pack.trim(),
                            basicRate = resolvedBasic,
                            gstPercent = gVal,
                            dealerRate = resolvedWithGst,
                            mrp = mrp.toDoubleOrNull() ?: 0.0,
                            category = category.trim(),
                            effectivePeriod = effectivePeriod.trim(),
                            notes = notes.trim()
                        )
                    )
                },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson)
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun SyncMiniChip(
    syncOverview: SyncOverviewState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (label, tint, icon) = when {
        syncOverview.isSyncing -> Triple("Syncing", PriceListSky, Icons.Outlined.CloudSync)
        !syncOverview.isOnline -> Triple("Offline", BrandSproutOrange, Icons.Outlined.CloudOff)
        syncOverview.failedCount > 0 -> Triple("Sync Issue (${syncOverview.failedCount})", BrandCrimsonDark, Icons.Outlined.ErrorOutline)
        syncOverview.pendingCount > 0 -> Triple("Pending (${syncOverview.pendingCount})", BrandSproutOrange, Icons.Outlined.CloudSync)
        else -> Triple("Synced", BrandLeafGreen, Icons.Outlined.CloudDone)
    }

    Surface(
        onClick = onClick,
        modifier = modifier.size(34.dp),
        shape = CircleShape,
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
fun RecordSyncDotLabel(syncStatus: String) {
    val (color, label) = when (syncStatus) {
        SyncStatusCatalog.SYNCED -> BrandLeafGreen to stringResource(R.string.sync_status_synced)
        SyncStatusCatalog.SYNC_FAILED -> BrandCrimson to stringResource(R.string.sync_status_failed)
        else -> BrandSproutOrange to stringResource(R.string.sync_status_pending)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

private fun formatIndianIntegerFast(num: Long): String {
    val s = num.toString()
    val len = s.length
    if (len <= 3) return s
    val sb = StringBuilder(len + 4)
    val head = len - 3
    var i = 0
    val firstGroup = head % 2
    if (firstGroup > 0) {
        sb.append(s, 0, firstGroup)
        if (head > firstGroup) sb.append(',')
        i = firstGroup
    }
    while (i < head) {
        sb.append(s, i, i + 2).append(',')
        i += 2
    }
    sb.append(s, head, len)
    return sb.toString()
}

private fun formatPriceListSheetRupee(amount: Double): String {
    if (amount <= 0.0) return "—"
    return if (amount % 1.0 == 0.0) {
        "₹ ${formatIndianIntegerFast(amount.toLong())}/-"
    } else {
        val scaled = kotlin.math.round(amount * 100.0).toLong()
        val intPart = scaled / 100L
        val decPart = kotlin.math.abs(scaled % 100L)
        val decStr = if (decPart < 10L) "0$decPart" else decPart.toString()
        "₹ ${formatIndianIntegerFast(intPart)}.$decStr/-"
    }
}

internal fun formatRupeePrice(amount: Double): String {
    if (amount <= 0.0) return "—"
    return "₹${formatDecimalShort(amount)}"
}

internal fun formatDecimalShort(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toLong().toString()
    } else {
        String.format(Locale.US, "%.2f", value)
    }
}
