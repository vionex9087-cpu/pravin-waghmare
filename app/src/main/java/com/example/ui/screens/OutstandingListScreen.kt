package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import com.example.ui.icons.ReceiptLong
import androidx.compose.material.icons.outlined.Search
import com.example.ui.icons.UploadFile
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.OutstandingItemRecord
import com.example.data.SyncOverviewState
import com.example.ui.theme.BrandCrimson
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
    onDeleteItem: (String, (Result<Unit>) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var searchQuery by remember { mutableStateOf("") }
    var isParsingFile by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<OutstandingItemRecord?>(null) }
    var deleteCandidate by remember { mutableStateOf<OutstandingItemRecord?>(null) }
    val previewRows = remember { mutableStateListOf<ImportedOutstandingRow>() }
    var showPreviewDialog by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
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
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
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

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ol_screen_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Dealer • Mobile • Amount",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        SyncMiniChip(
                            syncOverview = syncOverview,
                            onClick = onOpenSyncCenter,
                            modifier = Modifier.padding(end = 6.dp)
                        )

                        Button(
                            onClick = {
                                filePicker.launch(
                                    arrayOf(
                                        "application/pdf",
                                        "image/*",
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "text/plain",
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "application/vnd.ms-excel",
                                        "*/*"
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = OutstandingTeal),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .height(40.dp)
                                .testTag("outstanding_upload_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.UploadFile,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.ol_upload_file),
                                fontSize = 12.sp,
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
                    val filtered = remember(allItems, searchQuery) {
                        val q = searchQuery.trim().lowercase(Locale.US)
                        if (q.isEmpty()) allItems
                        else allItems.filter {
                            it.dealerName.lowercase(Locale.US).contains(q) ||
                                it.mobileNumber.contains(q)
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
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search dealer / shop name or mobile…") },
                                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("outstanding_search_input")
                            )

                            if (allItems.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = OutstandingTealBg.copy(alpha = 0.7f),
                                    border = BorderStroke(1.dp, OutstandingTeal.copy(alpha = 0.25f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(
                                                text = "${filtered.size} Dealers • Total ${formatIndianCurrency(totalAmount)}",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = OutstandingTeal
                                            )
                                            Text(
                                                text = stringResource(R.string.ol_tap_whatsapp),
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (filtered.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 14.dp,
                                    end = 14.dp,
                                    top = 4.dp,
                                    bottom = 90.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(filtered, key = { it.id }) { item ->
                                    OutstandingDealerCard(
                                        item = item,
                                        onTapAmountWhatsApp = {
                                            val digits = DocumentImportParser.sanitizeMobileNumber(item.mobileNumber)
                                            if (digits.length != 10) {
                                                editingItem = item
                                                scope.launch {
                                                    snackbarHostState.showSnackbar("Please enter a valid 10-digit mobile number first.")
                                                }
                                            } else {
                                                openWhatsAppReminder(
                                                    context = context,
                                                    dealerName = item.dealerName,
                                                    mobile10Digits = digits,
                                                    amount = item.outstandingAmount,
                                                    onError = { msg ->
                                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                                    }
                                                )
                                            }
                                        },
                                        onEdit = { editingItem = item },
                                        onDelete = { deleteCandidate = item }
                                    )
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
            onDismiss = { showPreviewDialog = false },
            onSaveAll = {
                onSaveImportedBatch(previewRows.toList()) { res ->
                    res.onSuccess { count ->
                        showPreviewDialog = false
                        previewRows.clear()
                        scope.launch {
                            snackbarHostState.showSnackbar("Verified & saved $count outstanding records")
                        }
                    }.onFailure { err ->
                        scope.launch {
                            snackbarHostState.showSnackbar(err.localizedMessage ?: "Save failed")
                        }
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
}

@Composable
private fun OutstandingDealerCard(
    item: OutstandingItemRecord,
    onTapAmountWhatsApp: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val hasValidMobile = DocumentImportParser.sanitizeMobileNumber(item.mobileNumber).length == 10
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("outstanding_item_${item.id}"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (item.needsReview) BrandSproutOrange else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.dealerName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Phone,
                        contentDescription = null,
                        tint = if (hasValidMobile) MaterialTheme.colorScheme.onSurfaceVariant else BrandSproutOrange,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = item.mobileNumber.ifBlank { "No mobile number" },
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (hasValidMobile) MaterialTheme.colorScheme.onSurfaceVariant else BrandSproutOrange
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RecordSyncDotLabel(syncStatus = item.syncStatus)
                    if (item.needsReview) {
                        Text(
                            text = "Verify",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = BrandSproutOrange
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    onClick = onTapAmountWhatsApp,
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF16A34A).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color(0xFF16A34A).copy(alpha = 0.45f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("outstanding_whatsapp_amount_${item.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Chat,
                            contentDescription = "Send WhatsApp reminder",
                            tint = Color(0xFF15803D),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = formatIndianCurrency(item.outstandingAmount),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF15803D)
                        )
                    }
                }

                Row {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit dealer outstanding",
                            tint = OutstandingTeal,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Delete dealer outstanding",
                            tint = BrandCrimson,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OutstandingImportPreviewDialog(
    rows: MutableList<ImportedOutstandingRow>,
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

private fun openWhatsAppReminder(
    context: Context,
    dealerName: String,
    mobile10Digits: String,
    amount: Double,
    onError: (String) -> Unit
) {
    val formattedAmount = formatIndianCurrency(amount)
    val message = buildString {
        append("नमस्कार $dealerName,\n")
        append("BLACKWORM AGRITECH PVT LTD तर्फे कळविण्यात येते की आपली थकीत रक्कम (Outstanding Amount) $formattedAmount आहे.\n")
        append("कृपया पेमेंटबाबत सहकार्य करावे. धन्यवाद!")
    }
    val url = "https://wa.me/91$mobile10Digits?text=${Uri.encode(message)}"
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
