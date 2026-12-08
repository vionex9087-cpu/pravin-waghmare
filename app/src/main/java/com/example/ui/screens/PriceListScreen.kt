package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Add
import com.example.ui.icons.CloudDone
import com.example.ui.icons.CloudOff
import com.example.ui.icons.CloudSync
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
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
import androidx.compose.ui.draw.clip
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
import com.example.data.PriceListItemRecord
import com.example.data.SyncOverviewState
import com.example.data.SyncStatusCatalog
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.BrandCrimsonDark
import com.example.ui.theme.BrandLeafGreen
import com.example.ui.theme.BrandSproutOrange
import com.example.ui.theme.PriceListSky
import com.example.ui.viewmodel.UiState
import com.example.util.DocumentImportParser
import com.example.util.ImportedPriceRow
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun PriceListScreen(
    priceListState: UiState<List<PriceListItemRecord>>,
    syncOverview: SyncOverviewState,
    onBack: () -> Unit,
    onOpenSyncCenter: () -> Unit,
    onSaveItem: (PriceListItemRecord, (Result<String>) -> Unit) -> Unit,
    onSaveImportedBatch: (List<ImportedPriceRow>, (Result<Int>) -> Unit) -> Unit,
    onDeleteItem: (String, (Result<Unit>) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var isParsingFile by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<PriceListItemRecord?>(null) }
    var deleteCandidate by remember { mutableStateOf<PriceListItemRecord?>(null) }
    val previewRows = remember { mutableStateListOf<ImportedPriceRow>() }
    var showPreviewDialog by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isParsingFile = true
        scope.launch {
            val res = DocumentImportParser.parsePriceListFile(context, uri)
            isParsingFile = false
            res.onSuccess { rows ->
                if (rows.isEmpty()) {
                    snackbarHostState.showSnackbar("No product rows found in selected file.")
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
                                .testTag("price_list_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.pl_screen_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "PDF, Excel, CSV, Photo import",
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
                            colors = ButtonDefaults.buttonColors(containerColor = PriceListSky),
                            shape = RoundedCornerShape(10.dp),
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
                .navigationBarsPadding(),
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
                            .sorted()
                    }
                    val filtered = remember(allItems, searchQuery, selectedCategory) {
                        val q = searchQuery.trim().lowercase(Locale.US)
                        allItems.filter { item ->
                            val matchesCat = selectedCategory == "All" ||
                                item.category.equals(selectedCategory, ignoreCase = true)
                            val matchesSearch = q.isEmpty() ||
                                item.productName.lowercase(Locale.US).contains(q) ||
                                item.packSize.lowercase(Locale.US).contains(q) ||
                                item.category.lowercase(Locale.US).contains(q)
                            matchesCat && matchesSearch
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 860.dp)
                    ) {
                        // Search & Categories
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search product, pack size, category…") },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Search, contentDescription = null)
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("price_list_search_input")
                            )

                            if (categories.size > 1) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    categories.forEach { cat ->
                                        FilterChip(
                                            selected = selectedCategory == cat,
                                            onClick = { selectedCategory = cat },
                                            label = { Text(cat, fontWeight = FontWeight.SemiBold) }
                                        )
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
                                            imageVector = Icons.Outlined.Inventory2,
                                            contentDescription = null,
                                            tint = PriceListSky,
                                            modifier = Modifier.size(44.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.pl_empty_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = stringResource(R.string.pl_empty_subtitle),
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
                                    PriceListCard(
                                        item = item,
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
                    CircularProgressIndicator(color = PriceListSky)
                    Text(
                        text = "Reading Price List File…",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Extracting product names, pack sizes, MRP & dealer rates for verification.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showPreviewDialog) {
        PriceListImportPreviewDialog(
            rows = previewRows,
            onDismiss = { showPreviewDialog = false },
            onSaveAll = {
                onSaveImportedBatch(previewRows.toList()) { res ->
                    res.onSuccess { count ->
                        showPreviewDialog = false
                        previewRows.clear()
                        scope.launch {
                            snackbarHostState.showSnackbar("Saved $count Price List products")
                        }
                    }.onFailure { err ->
                        scope.launch {
                            snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to save")
                        }
                    }
                }
            }
        )
    }

    editingItem?.let { current ->
        PriceListEditDialog(
            initial = current,
            onDismiss = { editingItem = null },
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

@Composable
private fun PriceListCard(
    item: PriceListItemRecord,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("price_item_${item.id}"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = item.productName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (item.packSize.isNotBlank()) {
                            Surface(
                                color = PriceListSky.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = item.packSize,
                                    color = PriceListSky,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 3.dp)
                    ) {
                        if (item.category.isNotBlank()) {
                            Text(
                                text = item.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        RecordSyncDotLabel(syncStatus = item.syncStatus)
                    }
                }

                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Edit product",
                        tint = PriceListSky
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "Delete product",
                        tint = BrandCrimson
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                PriceMetricCell(label = "MRP", value = formatRupeePrice(item.mrp), highlight = false)
                PriceMetricCell(label = "Dealer Rate", value = formatRupeePrice(item.dealerRate), highlight = true)
                PriceMetricCell(
                    label = "GST",
                    value = if (item.gstPercent > 0.0) "${formatDecimalShort(item.gstPercent)}%" else "—",
                    highlight = false
                )
            }

            if (item.notes.isNotBlank()) {
                Text(
                    text = item.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PriceMetricCell(label: String, value: String, highlight: Boolean) {
    Column {
        Text(
            text = label,
            fontSize = 10.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (highlight) PriceListSky else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun PriceListImportPreviewDialog(
    rows: MutableList<ImportedPriceRow>,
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
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = stringResource(R.string.pl_preview_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "${rows.size} products extracted. Edit or remove rows before saving.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                                        onClick = { if (index < rows.size) rows.removeAt(index) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Outlined.Delete, contentDescription = "Remove row", tint = BrandCrimson)
                                    }
                                }

                                OutlinedTextField(
                                    value = row.productName,
                                    onValueChange = { v -> rows[index] = row.copy(productName = v) },
                                    label = { Text("Product Name") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = row.packSize,
                                        onValueChange = { v -> rows[index] = row.copy(packSize = v) },
                                        label = { Text("Pack Size") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = row.category,
                                        onValueChange = { v -> rows[index] = row.copy(category = v) },
                                        label = { Text("Category") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = row.mrp,
                                        onValueChange = { v -> rows[index] = row.copy(mrp = v) },
                                        label = { Text("MRP ₹") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = row.dealerRate,
                                        onValueChange = { v -> rows[index] = row.copy(dealerRate = v, needsReview = false) },
                                        label = { Text("Dealer Rate ₹") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = row.gstPercent,
                                        onValueChange = { v -> rows[index] = row.copy(gstPercent = v) },
                                        label = { Text("GST %") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(0.75f)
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
                            enabled = rows.any { it.productName.isNotBlank() },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandLeafGreen),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("price_list_confirm_import")
                        ) {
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

@Composable
private fun PriceListEditDialog(
    initial: PriceListItemRecord,
    onDismiss: () -> Unit,
    onSave: (PriceListItemRecord) -> Unit
) {
    var name by remember { mutableStateOf(initial.productName) }
    var pack by remember { mutableStateOf(initial.packSize) }
    var mrp by remember { mutableStateOf(if (initial.mrp > 0.0) formatDecimalShort(initial.mrp) else "") }
    var dealerRate by remember { mutableStateOf(if (initial.dealerRate > 0.0) formatDecimalShort(initial.dealerRate) else "") }
    var gst by remember { mutableStateOf(if (initial.gstPercent > 0.0) formatDecimalShort(initial.gstPercent) else "") }
    var category by remember { mutableStateOf(initial.category) }
    var notes by remember { mutableStateOf(initial.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initial.id.isBlank()) stringResource(R.string.pl_add_item) else "Edit Product",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Product Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pack,
                        onValueChange = { pack = it },
                        label = { Text("Pack Size") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Category") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = mrp,
                        onValueChange = { mrp = it },
                        label = { Text("MRP ₹") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dealerRate,
                        onValueChange = { dealerRate = it },
                        label = { Text("Dealer Rate ₹") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = gst,
                    onValueChange = { gst = it },
                    label = { Text("GST %") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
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
                    onSave(
                        initial.copy(
                            productName = name.trim(),
                            packSize = pack.trim(),
                            mrp = mrp.toDoubleOrNull() ?: 0.0,
                            dealerRate = dealerRate.toDoubleOrNull() ?: 0.0,
                            gstPercent = gst.toDoubleOrNull() ?: 0.0,
                            category = category.trim(),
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
        syncOverview.failedCount > 0 -> Triple("Failed (${syncOverview.failedCount})", BrandCrimsonDark, Icons.Outlined.ErrorOutline)
        syncOverview.pendingCount > 0 -> Triple("Pending (${syncOverview.pendingCount})", BrandSproutOrange, Icons.Outlined.CloudSync)
        !syncOverview.isCloudLinked -> Triple("Link Cloud", MaterialTheme.colorScheme.onSurfaceVariant, Icons.Outlined.CloudSync)
        else -> Triple("Synced", BrandLeafGreen, Icons.Outlined.CloudDone)
    }

    Surface(
        onClick = onClick,
        modifier = modifier.height(34.dp),
        shape = RoundedCornerShape(999.dp),
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                color = tint,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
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

private fun formatRupeePrice(amount: Double): String {
    if (amount <= 0.0) return "—"
    return "₹${formatDecimalShort(amount)}"
}

private fun formatDecimalShort(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toLong().toString()
    } else {
        String.format(Locale.US, "%.2f", value)
    }
}
