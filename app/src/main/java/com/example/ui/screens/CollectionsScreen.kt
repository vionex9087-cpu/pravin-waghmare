package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CollectionReceiptRecord
import com.example.data.DealerFormRecord
import com.example.data.OutstandingItemRecord
import com.example.data.UserProfile
import com.example.ui.components.rememberUniversalFilePicker
import com.example.ui.icons.Payments
import com.example.ui.icons.PhotoCamera
import com.example.ui.icons.ReceiptLong
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.CollectionsEmerald
import com.example.ui.theme.LogoutRed
import com.example.ui.theme.OutstandingTeal
import com.example.ui.theme.TargetBlue
import com.example.ui.viewmodel.UiState
import com.example.util.PhotoStorageHelper
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

private val PAYMENT_MODES = listOf("Cash", "UPI", "Cheque", "NEFT", "RTGS", "DD")

@Composable
fun CollectionsScreen(
    userProfile: UserProfile,
    receipts: List<CollectionReceiptRecord>,
    outstandingState: UiState<List<OutstandingItemRecord>>,
    dealersState: UiState<List<DealerFormRecord>>,
    onBack: () -> Unit,
    onSaveReceipt: (CollectionReceiptRecord, (Result<CollectionReceiptRecord>) -> Unit) -> Unit,
    onDeleteReceipt: (String, (Result<Unit>) -> Unit) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val rupeeFormatter = remember { NumberFormat.getNumberInstance(Locale("en", "IN")) }

    val outstandingItems = (outstandingState as? UiState.Success)?.data.orEmpty()
    val dealers = (dealersState as? UiState.Success)?.data.orEmpty()

    var searchQuery by remember { mutableStateOf("") }
    var selectedMonthFilter by remember { mutableStateOf("All Months") }
    var showMonthFilterMenu by remember { mutableStateOf(false) }
    var sortAscending by remember { mutableStateOf(false) }
    var showCollectDialog by remember { mutableStateOf(false) }
    var editingReceipt by remember { mutableStateOf<CollectionReceiptRecord?>(null) }
    var selectedOutstandingForDialog by remember { mutableStateOf<OutstandingItemRecord?>(null) }
    var deleteCandidate by remember { mutableStateOf<CollectionReceiptRecord?>(null) }
    var previewPhotoPath by remember { mutableStateOf("") }

    // Form state for Collect / Edit Payment dialog
    var formPartyName by remember { mutableStateOf("") }
    var formMobile by remember { mutableStateOf("") }
    var formAmountText by remember { mutableStateOf("") }
    var formDateText by remember { mutableStateOf("") }
    var formMode by remember { mutableStateOf("Cash") }
    var formRefNo by remember { mutableStateOf("") }
    var formRemarks by remember { mutableStateOf("") }
    var formReceiptPhoto by remember { mutableStateOf("") }
    var formPreviousDue by remember { mutableStateOf(0.0) }
    var formOutstandingId by remember { mutableStateOf("") }
    var showPartySuggestions by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    fun extractMonthKey(rawDateTime: String): String {
        val m = Regex("(\\d{2})/(\\d{2})/(\\d{4})").find(rawDateTime)
        return if (m != null) "${m.groupValues[2]}/${m.groupValues[3]}" else "Other"
    }

    fun openCollectModal(presetOutstanding: OutstandingItemRecord? = null) {
        editingReceipt = null
        selectedOutstandingForDialog = presetOutstanding
        formOutstandingId = presetOutstanding?.id.orEmpty()
        formPartyName = presetOutstanding?.dealerName.orEmpty()
        formMobile = presetOutstanding?.mobileNumber.orEmpty()
        formPreviousDue = presetOutstanding?.outstandingAmount ?: 0.0
        formAmountText = ""
        formDateText = ""
        formMode = "Cash"
        formRefNo = ""
        formRemarks = ""
        formReceiptPhoto = ""
        showCollectDialog = true
    }

    fun openEditModal(rcpt: CollectionReceiptRecord) {
        editingReceipt = rcpt
        selectedOutstandingForDialog = null
        formOutstandingId = rcpt.outstandingItemId
        formPartyName = rcpt.dealerName
        formMobile = rcpt.mobileNumber
        formPreviousDue = rcpt.previousOutstanding
        formAmountText = if (rcpt.collectedAmount % 1.0 == 0.0) rcpt.collectedAmount.toLong().toString() else rcpt.collectedAmount.toString()
        formDateText = rcpt.collectedDateTime
        formMode = rcpt.paymentMode.ifBlank { "Cash" }
        formRefNo = rcpt.referenceNo
        formRemarks = rcpt.remarks
        formReceiptPhoto = rcpt.receiptPhotoPath
        showCollectDialog = true
    }

    val receiptPhotoPicker = rememberUniversalFilePicker(
        title = "Payment Receipt Photo",
        subtitle = "Saved locally first for fast performance.",
        currentPhotoPath = formReceiptPhoto,
        onRemovePhoto = { formReceiptPhoto = "" }
    ) { uri ->
        scope.launch {
            runCatching { PhotoStorageHelper.savePickedPhoto(context, uri, "coll_rcpt") }
                .onSuccess { path -> formReceiptPhoto = path }
                .onFailure { err ->
                    snackbarHostState.showSnackbar(err.localizedMessage ?: "Photo failed")
                }
        }
    }

    val monthOptions = remember(receipts) {
        val months = receipts.map { extractMonthKey(it.collectedDateTime) }
            .filter { it.isNotBlank() && it != "Other" }
            .distinct()
            .sortedDescending()
        listOf("All Months") + months
    }

    val filteredReceipts = remember(receipts, searchQuery, selectedMonthFilter, sortAscending) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        val matched = receipts.filter { rcpt ->
            val matchesMonth = selectedMonthFilter == "All Months" ||
                extractMonthKey(rcpt.collectedDateTime) == selectedMonthFilter
            val matchesQuery = q.isEmpty() ||
                rcpt.dealerName.lowercase(Locale.ROOT).contains(q) ||
                rcpt.mobileNumber.contains(q) ||
                rcpt.paymentMode.lowercase(Locale.ROOT).contains(q) ||
                rcpt.referenceNo.lowercase(Locale.ROOT).contains(q)
            matchesMonth && matchesQuery
        }
        if (sortAscending) matched.sortedBy { it.collectedAmount }
        else matched.sortedByDescending { it.collectedAmount }
    }

    val filteredParties = remember(outstandingItems, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        outstandingItems
            .filter { it.outstandingAmount > 0.0 }
            .filter {
                q.isEmpty() ||
                    it.dealerName.lowercase(Locale.ROOT).contains(q) ||
                    it.mobileNumber.contains(q)
            }
            .take(15)
    }

    val partyOptions = remember(outstandingItems, dealers) {
        val map = linkedMapOf<String, Triple<String, String, Double>>()
        outstandingItems.forEach { o ->
            map[o.dealerName.trim().lowercase(Locale.ROOT)] = Triple(o.id, o.mobileNumber, o.outstandingAmount)
        }
        dealers.forEach { d ->
            val name = d.firmName.ifBlank { d.proprietorName }.trim()
            if (name.isNotEmpty()) {
                val key = name.lowercase(Locale.ROOT)
                if (!map.containsKey(key)) {
                    map[key] = Triple("", d.contact, 0.0)
                }
            }
        }
        map.entries.map { (k, v) ->
            val display = outstandingItems.firstOrNull {
                it.dealerName.trim().lowercase(Locale.ROOT) == k
            }?.dealerName ?: dealers.firstOrNull {
                it.firmName.ifBlank { it.proprietorName }.trim().lowercase(Locale.ROOT) == k
            }?.let { it.firmName.ifBlank { it.proprietorName }.trim() } ?: k
            Pair(display, v)
        }
    }

    val totalCollected = remember(filteredReceipts) { filteredReceipts.sumOf { it.collectedAmount } }
    val totalPendingDue = remember(outstandingItems) { outstandingItems.sumOf { it.outstandingAmount } }

    if (previewPhotoPath.isNotBlank()) {
        val bmp = remember(previewPhotoPath) { PhotoStorageHelper.decodeScaledBitmap(previewPhotoPath, 900) }
        AlertDialog(
            onDismissRequest = { previewPhotoPath = "" },
            title = { Text("Receipt Photo", fontWeight = FontWeight.Bold) },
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
                            contentDescription = "Receipt Photo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text("Stored locally at $previewPhotoPath", fontSize = 12.sp)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { previewPhotoPath = "" }) { Text("Close") } }
        )
    }

    if (deleteCandidate != null) {
        val target = deleteCandidate!!
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Delete Receipt?", fontWeight = FontWeight.Bold) },
            text = { Text("Remove payment receipt of ₹${rupeeFormatter.format(target.collectedAmount.toLong())} from ${target.dealerName}?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteReceipt(target.id) { res ->
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    if (res.isSuccess) "Receipt deleted" else "Delete failed"
                                )
                            }
                        }
                        deleteCandidate = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LogoutRed)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("Cancel") }
            }
        )
    }

    if (showCollectDialog) {
        val enteredAmt = formAmountText.toDoubleOrNull() ?: 0.0
        val remainingPreview = (formPreviousDue - enteredAmt).coerceAtLeast(0.0)
        val isEditMode = editingReceipt != null
        AlertDialog(
            onDismissRequest = { if (!isSaving) showCollectDialog = false },
            title = { Text(if (isEditMode) "Edit Receipt" else "Collect Payment", fontWeight = FontWeight.ExtraBold, color = CollectionsEmerald) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box {
                        OutlinedTextField(
                            value = formPartyName,
                            onValueChange = {
                                formPartyName = it
                                showPartySuggestions = it.isNotBlank()
                            },
                            label = { Text("Dealer / Party Name *") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("col_party_name_input")
                        )
                        DropdownMenu(
                            expanded = showPartySuggestions && partyOptions.any {
                                it.first.contains(formPartyName.trim(), ignoreCase = true)
                            },
                            onDismissRequest = { showPartySuggestions = false },
                            modifier = Modifier.heightIn(max = 220.dp)
                        ) {
                            partyOptions.filter {
                                it.first.contains(formPartyName.trim(), ignoreCase = true)
                            }.take(8).forEach { (name, info) ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            if (info.third > 0.0) {
                                                Text(
                                                    "Due: ₹${rupeeFormatter.format(info.third.toLong())}",
                                                    fontSize = 11.sp,
                                                    color = OutstandingTeal
                                                )
                                            }
                                        }
                                    },
                                    onClick = {
                                        formPartyName = name
                                        formOutstandingId = info.first
                                        if (info.second.isNotBlank()) formMobile = info.second
                                        formPreviousDue = info.third
                                        showPartySuggestions = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = formMobile,
                        onValueChange = { formMobile = it.filter { c -> c.isDigit() }.take(10) },
                        label = { Text("Mobile Number") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (formPreviousDue > 0.0) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = OutstandingTeal.copy(alpha = 0.1f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Previous Due: ₹${rupeeFormatter.format(formPreviousDue.toLong())}", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                Text("After: ₹${rupeeFormatter.format(remainingPreview.toLong())}", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = CollectionsEmerald)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = formAmountText,
                        onValueChange = { formAmountText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Collected Amount (₹) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("col_amount_input")
                    )

                    Text("Payment Mode", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(PAYMENT_MODES) { mode ->
                            FilterChip(
                                selected = formMode == mode,
                                onClick = { formMode = mode },
                                label = { Text(mode, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = formRefNo,
                        onValueChange = { formRefNo = it },
                        label = { Text("UTR / Cheque / Ref No") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (editingReceipt != null) {
                        OutlinedTextField(
                            value = formDateText,
                            onValueChange = { formDateText = it },
                            label = { Text("Date / Time (dd/MM/yyyy hh:mm a)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("col_edit_date_input")
                        )
                    }

                    OutlinedTextField(
                        value = formRemarks,
                        onValueChange = { formRemarks = it },
                        label = { Text("Remarks") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedButton(
                        onClick = { receiptPhotoPicker.open() },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (formReceiptPhoto.isNotBlank()) "Receipt Photo Saved (Local)" else "Attach Receipt Photo",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = formAmountText.toDoubleOrNull() ?: 0.0
                        if (formPartyName.isBlank() || amt <= 0.0) {
                            scope.launch { snackbarHostState.showSnackbar("Enter party name and valid amount") }
                            return@Button
                        }
                        val existing = editingReceipt
                        val auditRemark = if (existing != null && !formRemarks.contains("Edited by")) {
                            listOf(formRemarks.trim(), "Edited by ${userProfile.fullName.ifBlank { "Officer" }}")
                                .filter { it.isNotBlank() }
                                .joinToString(" | ")
                        } else {
                            formRemarks.trim()
                        }
                        isSaving = true
                        onSaveReceipt(
                            (existing ?: CollectionReceiptRecord()).copy(
                                id = existing?.id.orEmpty(),
                                outstandingItemId = formOutstandingId,
                                dealerName = formPartyName.trim(),
                                mobileNumber = formMobile.trim(),
                                previousOutstanding = formPreviousDue,
                                collectedAmount = amt,
                                paymentMode = formMode,
                                referenceNo = formRefNo.trim(),
                                receiptPhotoPath = formReceiptPhoto,
                                remarks = auditRemark,
                                collectedDateTime = if (existing != null && formDateText.isNotBlank()) formDateText.trim() else existing?.collectedDateTime.orEmpty(),
                                collectedByName = existing?.collectedByName?.ifBlank { userProfile.fullName } ?: userProfile.fullName
                            )
                        ) { res ->
                            isSaving = false
                            res.onSuccess { saved ->
                                showCollectDialog = false
                                editingReceipt = null
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (existing != null) "Receipt updated (₹${saved.collectedAmount.toLong()})"
                                        else "Saved ₹${saved.collectedAmount.toLong()} & updated outstanding"
                                    )
                                }
                            }.onFailure { err ->
                                scope.launch { snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to save") }
                            }
                        }
                    },
                    enabled = !isSaving,
                    colors = ButtonDefaults.buttonColors(containerColor = CollectionsEmerald),
                    modifier = Modifier.testTag("col_save_receipt_button")
                ) { Text(if (editingReceipt != null) "Update Receipt" else "Save Receipt") }
            },
            dismissButton = {
                TextButton(onClick = { showCollectDialog = false }, enabled = !isSaving) { Text("Cancel") }
            }
        )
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
                        IconButton(onClick = onBack, modifier = Modifier.testTag("col_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                        }
                        Text(
                            text = stringResource(R.string.col_screen_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { openCollectModal() },
                containerColor = CollectionsEmerald,
                contentColor = Color.White,
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("col_add_fab")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.col_record_payment), fontWeight = FontWeight.Bold)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // KPI Summary Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CollectionSummaryPill(
                    title = "Total Collected",
                    value = "₹${rupeeFormatter.format(totalCollected.toLong())}",
                    accent = CollectionsEmerald,
                    modifier = Modifier.weight(1f)
                )
                CollectionSummaryPill(
                    title = "Pending Due",
                    value = "₹${rupeeFormatter.format(totalPendingDue.toLong())}",
                    accent = OutstandingTeal,
                    modifier = Modifier.weight(1f)
                )
                CollectionSummaryPill(
                    title = "Receipts",
                    value = "${filteredReceipts.size}",
                    accent = TargetBlue,
                    modifier = Modifier.weight(0.7f)
                )
            }

            // Month-wise filter + Ascending/Descending sort bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    OutlinedButton(
                        onClick = { showMonthFilterMenu = true },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("col_month_filter_button")
                    ) {
                        Text(selectedMonthFilter, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(
                        expanded = showMonthFilterMenu,
                        onDismissRequest = { showMonthFilterMenu = false }
                    ) {
                        monthOptions.forEach { month ->
                            DropdownMenuItem(
                                text = { Text(month, fontWeight = if (month == selectedMonthFilter) FontWeight.ExtraBold else FontWeight.Medium) },
                                onClick = {
                                    selectedMonthFilter = month
                                    showMonthFilterMenu = false
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                OutlinedButton(
                    onClick = { sortAscending = !sortAscending },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("col_sort_toggle_button")
                ) {
                    Text(
                        text = if (sortAscending) "Amt ↑ Low-High" else "Amt ↓ High-Low",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = CollectionsEmerald
                    )
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                placeholder = { Text("Search party, mode or ref no") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
            )

            if (filteredParties.isNotEmpty()) {
                Text(
                    text = "Quick Collect from Outstanding Parties",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 4.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items = filteredParties, key = { it.id }) { item ->
                        Surface(
                            onClick = { openCollectModal(item) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, OutstandingTeal.copy(alpha = 0.35f))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = item.dealerName,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Due: ₹${rupeeFormatter.format(item.outstandingAmount.toLong())}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = BrandCrimson
                                )
                            }
                        }
                    }
                }
            }

            if (filteredReceipts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.Payments,
                            contentDescription = null,
                            tint = CollectionsEmerald,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.col_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.col_empty_subtitle),
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(items = filteredReceipts, key = { it.id }) { rcpt ->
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
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { openEditModal(rcpt) }
                                    ) {
                                        Text(
                                            text = rcpt.dealerName,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${rcpt.collectedDateTime} • ${rcpt.collectedByName}",
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "₹${rupeeFormatter.format(rcpt.collectedAmount.toLong())}",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = CollectionsEmerald
                                    )
                                    if (userProfile.isAdmin || rcpt.collectedByName.equals(userProfile.fullName, ignoreCase = true)) {
                                        IconButton(
                                            onClick = { openEditModal(rcpt) },
                                            modifier = Modifier.testTag("col_edit_receipt_${rcpt.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Edit,
                                                contentDescription = "Edit Receipt",
                                                tint = TargetBlue
                                            )
                                        }
                                    }
                                    if (userProfile.isAdmin) {
                                        IconButton(
                                            onClick = { deleteCandidate = rcpt },
                                            modifier = Modifier.testTag("col_delete_receipt_${rcpt.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Delete,
                                                contentDescription = "Delete Receipt",
                                                tint = LogoutRed
                                            )
                                        }
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = TargetBlue.copy(alpha = 0.12f)
                                    ) {
                                        Text(
                                            text = rcpt.paymentMode,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TargetBlue,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                    if (rcpt.referenceNo.isNotBlank()) {
                                        Text(
                                            text = "Ref: ${rcpt.referenceNo}",
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.weight(1f))
                                    Text(
                                        text = "Rem Due: ₹${rupeeFormatter.format(rcpt.remainingOutstanding.toLong())}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = OutstandingTeal
                                    )
                                }
                                if (rcpt.remarks.isNotBlank() || rcpt.receiptPhotoPath.isNotBlank()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        if (rcpt.remarks.isNotBlank()) {
                                            Text(
                                                text = rcpt.remarks,
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        if (rcpt.receiptPhotoPath.isNotBlank()) {
                                            Text(
                                                text = "View Receipt Photo",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = BrandCrimson,
                                                modifier = Modifier
                                                    .clickable { previewPhotoPath = rcpt.receiptPhotoPath }
                                                    .padding(4.dp)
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
private fun CollectionSummaryPill(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(title, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = accent, maxLines = 1)
        }
    }
}
