package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.Role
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Add
import com.example.ui.icons.Chat
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Phone
import com.example.ui.icons.DocumentScanner
import com.example.ui.icons.ReceiptLong
import androidx.compose.material.icons.outlined.Search
import com.example.ui.icons.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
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
import com.example.data.OutstandingItemRecord
import com.example.data.SyncOverviewState
import com.example.ui.components.AutoFitSingleLineText
import com.example.ui.components.CompanyLetterheadHeader
import com.example.ui.components.FormSheetBorder
import com.example.ui.components.FormSheetDarkText
import com.example.ui.components.LocalCompanyProfile
import com.example.ui.components.ScaledFormPaperViewport
import com.example.ui.components.rememberUniversalFilePicker
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.BrandCrimsonDark
import com.example.ui.theme.BrandLeafGreen
import com.example.ui.theme.BrandSproutOrange
import com.example.ui.theme.OutstandingTeal
import com.example.ui.theme.OutstandingTealBg
import com.example.ui.viewmodel.UiState
import com.example.util.DocumentImportParser
import com.example.util.ImportedOutstandingRow
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

@Composable
fun OutstandingListScreen(
    outstandingState: UiState<List<OutstandingItemRecord>>,
    syncOverview: SyncOverviewState,
    onBack: () -> Unit,
    onOpenSyncCenter: () -> Unit,
    onSaveItem: (OutstandingItemRecord, (Result<String>) -> Unit) -> Unit,
    onSaveImportedBatch: (List<ImportedOutstandingRow>, (Result<Int>) -> Unit) -> Unit,
    onDeleteItem: (String, (Result<Unit>) -> Unit) -> Unit,
    onSaveImportedBatchWithReconcile: ((List<ImportedOutstandingRow>, Boolean, (Result<Int>) -> Unit) -> Unit)? = null
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val companyProfile = LocalCompanyProfile.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var searchQuery by remember { mutableStateOf("") }
    var isParsingFile by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<OutstandingItemRecord?>(null) }
    var deleteCandidate by remember { mutableStateOf<OutstandingItemRecord?>(null) }
    var pendingWhatsAppItem by remember { mutableStateOf<OutstandingItemRecord?>(null) }
    var actionSheetItem by remember { mutableStateOf<OutstandingItemRecord?>(null) }
    var mobilePreviewItem by remember { mutableStateOf<OutstandingItemRecord?>(null) }
    val previewRows = remember { mutableStateListOf<ImportedOutstandingRow>() }
    var showPreviewDialog by remember { mutableStateOf(false) }
    var removeMissingDealersOnImport by remember { mutableStateOf(false) }
    var sheetZoom by rememberSaveable { mutableFloatStateOf(1f) }
    // 0 = default, 1 = high-to-low (DESC), 2 = low-to-high (ASC)
    var amountSortOrder by rememberSaveable { mutableStateOf(0) }

    val filePicker = rememberUniversalFilePicker(
        title = "Scan Outstanding File",
        subtitle = "Pick PDF, Excel, CSV, or Photo directly."
    ) { uri: Uri ->
        isParsingFile = true
        scope.launch {
            val res = DocumentImportParser.parseOutstandingFile(context, uri)
            isParsingFile = false
            res.onSuccess { rows ->
                if (rows.isEmpty()) {
                    snackbarHostState.showSnackbar("No dealer outstanding rows extracted.")
                } else {
                    previewRows.clear()
                    previewRows.addAll(rows)
                    showPreviewDialog = true
                }
            }.onFailure { err ->
                snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to read file")
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("outstanding_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }

                        Text(
                            text = stringResource(R.string.ol_screen_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                        )

                        IconButton(
                            onClick = { filePicker.openDirectFiles() },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("outstanding_upload_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DocumentScanner,
                                contentDescription = "Scan Outstanding File",
                                tint = OutstandingTeal
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editingItem = OutstandingItemRecord() },
                containerColor = BrandCrimson,
                contentColor = Color.White,
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("outstanding_add_fab"),
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.ol_add_item), fontWeight = FontWeight.Bold) }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            when (outstandingState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = OutstandingTeal)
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
                            text = outstandingState.message,
                            color = BrandCrimson,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                is UiState.Success -> {
                    val allItems = outstandingState.data
                    val filtered = remember(allItems, searchQuery, amountSortOrder) {
                        val q = searchQuery.trim().lowercase(Locale.US)
                        val matched = if (q.isEmpty()) allItems
                        else allItems.filter {
                            it.dealerName.lowercase(Locale.US).contains(q) ||
                                it.mobileNumber.contains(q)
                        }
                        when (amountSortOrder) {
                            1 -> matched.sortedByDescending { it.outstandingAmount }
                            2 -> matched.sortedBy { it.outstandingAmount }
                            else -> matched
                        }
                    }
                    val totalAmount = remember(filtered) {
                        filtered.sumOf { it.outstandingAmount }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 860.dp)
                    ) {
                        Surface(color = MaterialTheme.colorScheme.surface) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("Search dealer / shop name or mobile…") },
                                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("outstanding_search_input")
                                )

                                if (allItems.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = OutstandingTealBg.copy(alpha = 0.72f),
                                        border = BorderStroke(1.dp, OutstandingTeal.copy(alpha = 0.25f))
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${filtered.size} Dealers",
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = OutstandingTeal
                                                )
                                                Text(
                                                    text = stringResource(R.string.ol_tap_whatsapp),
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    text = "TOTAL OUTSTANDING",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = OutstandingTeal.copy(alpha = 0.85f)
                                                )
                                                Text(
                                                    text = formatIndianCurrency(totalAmount),
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = OutstandingTeal
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        if (filtered.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    shadowElevation = 2.dp
                                ) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ReceiptLong,
                                            contentDescription = null,
                                            tint = OutstandingTeal,
                                            modifier = Modifier.size(44.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.ol_empty_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = stringResource(R.string.ol_empty_subtitle),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            ScaledFormPaperViewport(
                                baseWidthDp = 595f,
                                fitWidthDp = 595f,
                                userZoom = sheetZoom,
                                minZoom = 0.70f,
                                maxZoom = 2.50f,
                                onZoomChange = { sheetZoom = it },
                                deskBackgroundColor = Color.White,
                                fillViewportHeight = true,
                                showOuterFormBorder = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .testTag("outstanding_a4_sheet")
                            ) { s, sdp, ssp ->
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    CompanyLetterheadHeader(
                                        scale = s,
                                        companyNameColor = BrandCrimsonDark,
                                        dividerColor = FormSheetBorder
                                    )
                                    Text(
                                        text = "DEALER OUTSTANDING STATEMENT",
                                        color = FormSheetDarkText,
                                        fontSize = ssp(12.2f),
                                        fontWeight = FontWeight.ExtraBold,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(top = sdp(6f))
                                    )
                                    Text(
                                        text = "Dealers: ${filtered.size}   •   Total: ${formatIndianCurrency(totalAmount)}",
                                        color = OutstandingTeal,
                                        fontSize = ssp(10.5f),
                                        fontWeight = FontWeight.ExtraBold,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(top = sdp(2f), bottom = sdp(8f))
                                    )
                                }

                                val srW = sdp(40f)
                                val mobileW = sdp(142f)
                                val amountW = sdp(136f)
                                val borderThick = (0.95f * s).coerceAtLeast(0.75f).dp

                                val sortGlyph = when (amountSortOrder) {
                                    1 -> " ▼"
                                    2 -> " ▲"
                                    else -> " ⇅"
                                }

                                // Table Header
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min)
                                        .background(Color(0xFF0F766E))
                                ) {
                                    OutstandingSheetHeaderCell("SR.", srW, borderThick, ssp(10.5f), sdp)
                                    OutstandingSheetHeaderCell("DEALER NAME", null, borderThick, ssp(10.5f), sdp, Modifier.weight(1f), TextAlign.Start)
                                    OutstandingSheetHeaderCell("MOBILE NUMBER", mobileW, borderThick, ssp(10.5f), sdp)
                                    OutstandingSheetHeaderCell(
                                        text = "OUTSTANDING$sortGlyph",
                                        width = amountW,
                                        borderThick = borderThick,
                                        fontSize = ssp(10.2f),
                                        sdp = sdp,
                                        modifier = Modifier
                                            .clickable(role = Role.Button) {
                                                amountSortOrder = when (amountSortOrder) {
                                                    0 -> 1
                                                    1 -> 2
                                                    else -> 1
                                                }
                                            }
                                            .testTag("outstanding_sort_header")
                                    )
                                }

                                // Table Rows
                                filtered.forEachIndexed { index, item ->
                                    val digits = DocumentImportParser.sanitizeMobileNumber(item.mobileNumber)
                                    val callAction = {
                                        if (digits.length != 10) {
                                            editingItem = item
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Please enter a valid 10-digit mobile number first.")
                                            }
                                            Unit
                                        } else {
                                            openPhoneDialer(
                                                context = context,
                                                mobile10Digits = digits,
                                                onError = { msg ->
                                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                                }
                                            )
                                        }
                                    }
                                    val whatsAppAction = {
                                        if (digits.length != 10) {
                                            editingItem = item
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Please enter a valid 10-digit mobile number first.")
                                            }
                                            Unit
                                        } else {
                                            pendingWhatsAppItem = item
                                        }
                                    }
                                    OutstandingSheetDataRow(
                                        srNo = index + 1,
                                        item = item,
                                        srW = srW,
                                        mobileW = mobileW,
                                        amountW = amountW,
                                        borderThick = borderThick,
                                        scale = s,
                                        sdp = sdp,
                                        ssp = ssp,
                                        rowBg = if (index % 2 == 0) Color.White else Color(0xFFF8FAFC),
                                        onTapShopActions = { actionSheetItem = item },
                                        onTapMobileReveal = { mobilePreviewItem = item },
                                        onTapMobileCall = callAction,
                                        onTapAmountWhatsApp = whatsAppAction
                                    )
                                }

                                // Total Footer Row
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min)
                                        .background(Color(0xFFE6F4F1))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .border(borderThick, FormSheetBorder)
                                            .padding(horizontal = sdp(8f), vertical = sdp(7f)),
                                        contentAlignment = Alignment.CenterEnd
                                    ) {
                                        Text(
                                            text = "TOTAL (${filtered.size} DEALERS)",
                                            fontSize = ssp(10.5f),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = FormSheetDarkText
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .width(amountW)
                                            .fillMaxHeight()
                                            .border(borderThick, FormSheetBorder)
                                            .padding(horizontal = sdp(6f), vertical = sdp(7f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AutoFitSingleLineText(
                                            text = formatIndianCurrency(totalAmount),
                                            maxFontSize = ssp(11.5f),
                                            minFontSize = ssp(7.5f),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF065F46),
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(sdp(76f)))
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
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(color = OutstandingTeal)
                    Text(
                        text = "Reading Outstanding File…",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Extracting Dealer Name, Mobile Number & Outstanding Amount for your verification.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showPreviewDialog) {
        OutstandingImportPreviewDialog(
            rows = previewRows,
            removeMissingDealers = removeMissingDealersOnImport,
            onToggleRemoveMissing = { removeMissingDealersOnImport = it },
            onDismiss = { showPreviewDialog = false },
            onSaveAll = {
                val callback: (Result<Int>) -> Unit = { res ->
                    res.onSuccess { count ->
                        showPreviewDialog = false
                        previewRows.clear()
                        scope.launch {
                            snackbarHostState.showSnackbar("Verified & synced $count outstanding records")
                        }
                    }.onFailure { err ->
                        scope.launch {
                            snackbarHostState.showSnackbar(err.localizedMessage ?: "Save failed")
                        }
                    }
                }
                if (onSaveImportedBatchWithReconcile != null) {
                    onSaveImportedBatchWithReconcile.invoke(previewRows.toList(), removeMissingDealersOnImport, callback)
                } else {
                    onSaveImportedBatch(previewRows.toList(), callback)
                }
            }
        )
    }

    mobilePreviewItem?.let { target ->
        val digits = DocumentImportParser.sanitizeMobileNumber(target.mobileNumber)
        val hasValid = digits.length == 10
        AlertDialog(
            onDismissRequest = { mobilePreviewItem = null },
            modifier = Modifier.testTag("outstanding_mobile_preview_dialog"),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Phone,
                        contentDescription = null,
                        tint = if (hasValid) OutstandingTeal else BrandSproutOrange
                    )
                    Text(
                        text = target.dealerName,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (hasValid) OutstandingTealBg.copy(alpha = 0.65f) else BrandSproutOrange.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, if (hasValid) OutstandingTeal.copy(alpha = 0.3f) else BrandSproutOrange.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Dealer Mobile Number",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (hasValid) "+91 $digits" else target.mobileNumber.ifBlank { "Not added" },
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (hasValid) OutstandingTeal else BrandSproutOrange,
                                modifier = Modifier.testTag("outstanding_mobile_preview_number")
                            )
                        }
                    }
                    Text(
                        text = "Tip: Double-tap the phone icon on any row to dial directly.",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        mobilePreviewItem = null
                        if (hasValid) {
                            openPhoneDialer(context, digits) { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        } else {
                            editingItem = target
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (hasValid) OutstandingTeal else BrandSproutOrange
                    ),
                    modifier = Modifier.testTag("outstanding_mobile_preview_call_button")
                ) {
                    Icon(Icons.Outlined.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (hasValid) "Call Now" else "Add Mobile", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            mobilePreviewItem = null
                            editingItem = target
                        }
                    ) { Text("Edit") }
                    TextButton(onClick = { mobilePreviewItem = null }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            }
        )
    }

    editingItem?.let { current ->
        OutstandingEditDialog(
            initial = current,
            onDismiss = { editingItem = null },
            onSave = { updated ->
                onSaveItem(updated) { res ->
                    res.onSuccess {
                        editingItem = null
                        scope.launch { snackbarHostState.showSnackbar("Record saved") }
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
            title = { Text("Delete Outstanding Record?", fontWeight = FontWeight.Bold) },
            text = { Text("Remove ${target.dealerName} (${formatIndianCurrency(target.outstandingAmount)})?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteItem(target.id) {
                            deleteCandidate = null
                            scope.launch { snackbarHostState.showSnackbar("Record deleted") }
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
    actionSheetItem?.let { target ->
        val digits = DocumentImportParser.sanitizeMobileNumber(target.mobileNumber)
        AlertDialog(
            onDismissRequest = { actionSheetItem = null },
            modifier = Modifier.testTag("outstanding_action_dialog"),
            title = {
                Text(
                    text = target.dealerName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Mobile: ${digits.ifBlank { target.mobileNumber.ifBlank { "Not added" } }}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Outstanding: ${formatIndianCurrency(target.outstandingAmount)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF15803D)
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                actionSheetItem = null
                                editingItem = target
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Edit", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                actionSheetItem = null
                                deleteCandidate = target
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandCrimson),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Delete", fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                actionSheetItem = null
                                if (digits.length == 10) {
                                    openPhoneDialer(context, digits) { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                } else {
                                    editingItem = target
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Please enter a valid 10-digit mobile number first.")
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = OutstandingTeal),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Outlined.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Call", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                actionSheetItem = null
                                if (digits.length == 10) {
                                    pendingWhatsAppItem = target
                                } else {
                                    editingItem = target
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Please enter a valid 10-digit mobile number first.")
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Outlined.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Remind", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { actionSheetItem = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    pendingWhatsAppItem?.let { target ->
        val digits = DocumentImportParser.sanitizeMobileNumber(target.mobileNumber)
        var messageText by remember(target.id, target.dealerName, target.outstandingAmount) {
            mutableStateOf(
                buildWhatsAppReminderMessage(
                    companyName = companyProfile.displayCompanyName,
                    dealerName = target.dealerName,
                    amount = target.outstandingAmount
                )
            )
        }
        Dialog(
            onDismissRequest = { pendingWhatsAppItem = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 460.dp)
                    .testTag("outstanding_whatsapp_confirm_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Chat,
                            contentDescription = null,
                            tint = Color(0xFF15803D)
                        )
                        Text(
                            text = "Payment Reminder",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF16A34A).copy(alpha = 0.09f),
                        border = BorderStroke(1.dp, Color(0xFF16A34A).copy(alpha = 0.25f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = target.dealerName,
                                fontWeight = FontWeight.ExtraBold,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "+91 $digits",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = formatIndianCurrency(target.outstandingAmount),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF15803D)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = messageText,
                        onValueChange = { messageText = it },
                        label = { Text("WhatsApp Message") },
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 96.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { pendingWhatsAppItem = null }) {
                            Text(stringResource(R.string.action_cancel))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                pendingWhatsAppItem = null
                                openWhatsAppReminderWithText(
                                    context = context,
                                    mobile10Digits = digits,
                                    message = messageText,
                                    onError = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                )
                            },
                            enabled = messageText.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                            modifier = Modifier.testTag("outstanding_whatsapp_send_confirm")
                        ) {
                            Text("Send on WhatsApp", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OutstandingSheetHeaderCell(
    text: String,
    width: Dp?,
    borderThick: Dp,
    fontSize: TextUnit,
    sdp: (Float) -> Dp,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Center
) {
    Box(
        modifier = modifier
            .then(if (width != null) Modifier.width(width) else Modifier)
            .fillMaxHeight()
            .border(borderThick, FormSheetBorder)
            .padding(horizontal = sdp(6f), vertical = sdp(7f)),
        contentAlignment = if (textAlign == TextAlign.Start) Alignment.CenterStart else Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = fontSize,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            textAlign = textAlign,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OutstandingSheetDataRow(
    srNo: Int,
    item: OutstandingItemRecord,
    srW: Dp,
    mobileW: Dp,
    amountW: Dp,
    borderThick: Dp,
    scale: Float,
    sdp: (Float) -> Dp,
    ssp: (Float) -> TextUnit,
    rowBg: Color,
    onTapShopActions: () -> Unit,
    onTapMobileReveal: () -> Unit,
    onTapMobileCall: () -> Unit,
    onTapAmountWhatsApp: () -> Unit
) {
    val digits = DocumentImportParser.sanitizeMobileNumber(item.mobileNumber)
    val hasValidMobile = digits.length == 10
    val displayMobile = if (hasValidMobile) digits else item.mobileNumber.ifBlank { "Add Mobile" }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .heightIn(min = (36f * scale).coerceAtLeast(36f).dp)
            .background(if (item.needsReview) Color(0xFFFFFBEB) else rowBg)
            .testTag("outstanding_item_${item.id}")
    ) {
        // 1. Sr. No.
        Box(
            modifier = Modifier
                .width(srW)
                .fillMaxHeight()
                .border(borderThick, FormSheetBorder)
                .padding(horizontal = sdp(4f), vertical = sdp(6f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = srNo.toString(),
                fontSize = ssp(10.5f),
                fontWeight = FontWeight.Bold,
                color = FormSheetDarkText,
                textAlign = TextAlign.Center
            )
        }

        // 2. Dealer Name (multi-line so full dealer name is clearly visible)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .border(borderThick, FormSheetBorder)
                .combinedClickable(
                    onClick = onTapShopActions,
                    onLongClick = onTapShopActions
                )
                .padding(horizontal = sdp(7f), vertical = sdp(6f))
                .testTag("outstanding_shop_name_${item.id}"),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = item.dealerName,
                fontSize = ssp(11f),
                lineHeight = ssp(14f),
                fontWeight = FontWeight.ExtraBold,
                color = FormSheetDarkText,
                maxLines = 3
            )
        }

        // 3. Full Mobile Number + Phone Icon
        Row(
            modifier = Modifier
                .width(mobileW)
                .fillMaxHeight()
                .border(borderThick, FormSheetBorder)
                .combinedClickable(
                    role = Role.Button,
                    onClick = onTapMobileReveal,
                    onDoubleClick = onTapMobileCall,
                    onLongClick = onTapMobileCall
                )
                .padding(horizontal = sdp(6f), vertical = sdp(6f))
                .testTag("outstanding_call_mobile_${item.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(sdp(4f))
        ) {
            Icon(
                imageVector = Icons.Outlined.Phone,
                contentDescription = if (hasValidMobile) "Tap to view mobile, double tap to call" else "Add mobile number",
                tint = if (hasValidMobile) OutstandingTeal else BrandSproutOrange,
                modifier = Modifier.size(sdp(13f))
            )
            Text(
                text = displayMobile,
                fontSize = ssp(11f),
                fontWeight = FontWeight.ExtraBold,
                color = if (hasValidMobile) FormSheetDarkText else BrandSproutOrange,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        // 4. Outstanding Amount (Tap for WhatsApp Reminder)
        Box(
            modifier = Modifier
                .width(amountW)
                .fillMaxHeight()
                .border(borderThick, FormSheetBorder)
                .background(Color(0xFFECFDF5))
                .combinedClickable(
                    role = Role.Button,
                    onClick = onTapAmountWhatsApp
                )
                .padding(horizontal = sdp(10f), vertical = sdp(7f))
                .testTag("outstanding_whatsapp_amount_${item.id}"),
            contentAlignment = Alignment.CenterEnd
        ) {
            Text(
                text = formatIndianCurrency(item.outstandingAmount),
                fontSize = ssp(11.2f),
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF065F46),
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun OutstandingImportPreviewDialog(
    rows: MutableList<ImportedOutstandingRow>,
    removeMissingDealers: Boolean,
    onToggleRemoveMissing: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSaveAll: () -> Unit
) {
    val reviewCount = rows.count { it.needsReview }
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
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.ol_preview_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = stringResource(R.string.ol_preview_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (reviewCount > 0) BrandSproutOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (reviewCount > 0) {
                            Text(
                                text = "$reviewCount of ${rows.size} rows need verification (highlighted in orange).",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = BrandSproutOrange
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = OutstandingTealBg.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, OutstandingTeal.copy(alpha = 0.25f))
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
                                        text = "Full List Sync (Remove Paid-Off Dealers)",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = OutstandingTeal
                                    )
                                    Text(
                                        text = "Existing dealers update in place without duplicates. Turn on to remove dealers absent from this upload.",
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = removeMissingDealers,
                                    onCheckedChange = onToggleRemoveMissing,
                                    modifier = Modifier.testTag("outstanding_reconcile_missing_toggle")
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
                    items(rows.indices.toList(), key = { idx -> rows[idx].tempId }) { index ->
                        val row = rows[index]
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
                                        text = "Row #${index + 1}",
                                        fontWeight = FontWeight.ExtraBold,
                                        color = OutstandingTeal,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (row.needsReview) {
                                        Icon(
                                            Icons.Outlined.WarningAmber,
                                            contentDescription = null,
                                            tint = BrandSproutOrange,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = row.reviewNote.ifBlank { "Check values" },
                                            fontSize = 11.sp,
                                            color = BrandSproutOrange,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            modifier = Modifier.weight(1.8f)
                                        )
                                    }
                                    IconButton(
                                        onClick = { if (index < rows.size) rows.removeAt(index) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Outlined.Delete, contentDescription = "Remove row", tint = BrandCrimson)
                                    }
                                }

                                OutlinedTextField(
                                    value = row.dealerName,
                                    onValueChange = { v -> rows[index] = row.copy(dealerName = v) },
                                    label = { Text("1. Dealer / Shop Name") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = row.mobileNumber,
                                        onValueChange = { v ->
                                            val digits = v.filter { it.isDigit() }.take(10)
                                            val amt = row.outstandingAmount.toDoubleOrNull() ?: 0.0
                                            rows[index] = row.copy(
                                                mobileNumber = digits,
                                                needsReview = digits.length != 10 || amt <= 0.0,
                                                reviewNote = if (digits.length != 10) "Enter 10-digit mobile" else ""
                                            )
                                        },
                                        label = { Text("2. Mobile No") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = row.outstandingAmount,
                                        onValueChange = { v ->
                                            val clean = v.filter { it.isDigit() || it == '.' }
                                            val amt = clean.toDoubleOrNull() ?: 0.0
                                            rows[index] = row.copy(
                                                outstandingAmount = clean,
                                                needsReview = row.mobileNumber.length != 10 || amt <= 0.0,
                                                reviewNote = if (amt <= 0.0) "Amount > 0 needed" else ""
                                            )
                                        },
                                        label = { Text("3. Outstanding ₹") },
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
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) { Text(stringResource(R.string.action_cancel)) }

                        Button(
                            onClick = onSaveAll,
                            enabled = rows.any { it.dealerName.isNotBlank() },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandLeafGreen),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("outstanding_confirm_import")
                        ) {
                            Text(
                                text = "${stringResource(R.string.ol_save_all)} (${rows.size})",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OutstandingEditDialog(
    initial: OutstandingItemRecord,
    onDismiss: () -> Unit,
    onSave: (OutstandingItemRecord) -> Unit
) {
    var dealerName by remember { mutableStateOf(initial.dealerName) }
    var mobileNumber by remember { mutableStateOf(initial.mobileNumber) }
    var amountText by remember {
        mutableStateOf(
            if (initial.outstandingAmount > 0.0) {
                if (initial.outstandingAmount % 1.0 == 0.0) initial.outstandingAmount.toLong().toString()
                else String.format(Locale.US, "%.2f", initial.outstandingAmount)
            } else ""
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initial.id.isBlank()) stringResource(R.string.ol_add_item) else "Edit Outstanding",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = dealerName,
                    onValueChange = { dealerName = it },
                    label = { Text("Dealer / Shop Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = mobileNumber,
                    onValueChange = { mobileNumber = it.filter { c -> c.isDigit() }.take(12) },
                    label = { Text("Mobile Number (10 digits)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Outstanding Amount (₹) *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            dealerName = dealerName.trim(),
                            mobileNumber = DocumentImportParser.sanitizeMobileNumber(mobileNumber),
                            outstandingAmount = amountText.toDoubleOrNull() ?: 0.0
                        )
                    )
                },
                enabled = dealerName.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson)
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

private fun openPhoneDialer(
    context: Context,
    mobile10Digits: String,
    onError: (String) -> Unit
) {
    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$mobile10Digits")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(intent)
    }.onFailure {
        onError("Phone dialer could not be opened on this device.")
    }
}

private fun buildWhatsAppReminderMessage(
    companyName: String,
    dealerName: String,
    amount: Double
): String {
    val formattedAmount = formatIndianCurrency(amount)
    return buildString {
        append("नमस्कार $dealerName,\n")
        append("$companyName तर्फे कळविण्यात येते की आपली थकीत रक्कम (Outstanding Amount) $formattedAmount आहे.\n")
        append("कृपया पेमेंटबाबत सहकार्य करावे. धन्यवाद!")
    }
}

private fun openWhatsAppReminderWithText(
    context: Context,
    mobile10Digits: String,
    message: String,
    onError: (String) -> Unit
) {
    val url = "https://wa.me/91$mobile10Digits?text=${Uri.encode(message.trim())}"
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(intent)
    }.onFailure {
        onError("WhatsApp could not be opened on this device.")
    }
}

private fun formatIndianCurrency(amount: Double): String {
    return runCatching {
        val formatter = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
        formatter.maximumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
        formatter.format(amount)
    }.getOrElse {
        "₹${amount.toLong()}"
    }
}
