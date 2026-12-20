package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import com.example.ui.icons.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import com.example.ui.icons.PictureAsPdf
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.TargetSheet
import com.example.data.UserProfile
import com.example.ui.components.BlackwormBottomBar
import com.example.ui.components.BullseyeTargetIcon
import com.example.ui.components.LocalCompanyLogoPath
import com.example.ui.components.LocalCompanyProfile
import com.example.ui.model.BottomNavTab
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.LogoutRed
import com.example.ui.theme.TargetBlue
import com.example.ui.theme.TargetBlueBg
import com.example.ui.viewmodel.UiState
import com.example.util.TargetSheetPdfGenerator
import kotlinx.coroutines.launch

@Composable
fun TargetSheetListScreen(
    userProfile: UserProfile,
    sheetsState: UiState<List<TargetSheet>>,
    onBack: () -> Unit,
    onCreateSheet: () -> Unit,
    onOpenSheet: (TargetSheet) -> Unit,
    onDeleteSheet: (String, (Result<Unit>) -> Unit) -> Unit,
    onSelectBottomTab: (BottomNavTab) -> Unit
) {
    val context = LocalContext.current
    val companyLogoPath = LocalCompanyLogoPath.current
    val companyProfile = LocalCompanyProfile.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var pendingDeleteSheet by remember { mutableStateOf<TargetSheet?>(null) }

    BackHandler(onBack = onBack)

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
                            .height(58.dp)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("target_list_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.ts_screen_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            color = BrandCrimson.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(7.dp),
                            border = BorderStroke(1.dp, BrandCrimson.copy(alpha = 0.22f))
                        ) {
                            Text(
                                text = userProfile.role,
                                color = BrandCrimson,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCreateSheet,
                containerColor = BrandCrimson,
                contentColor = Color.White,
                modifier = Modifier.testTag("create_target_sheet_fab")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.ts_new_sheet)
                )
            }
        },
        bottomBar = {
            BlackwormBottomBar(
                selectedTab = BottomNavTab.TARGET_SHEET,
                onSelectTab = onSelectBottomTab
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (sheetsState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = BrandCrimson)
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
                            text = sheetsState.message,
                            color = LogoutRed,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                is UiState.Success -> {
                    val sheets = sheetsState.data
                    val displaySheets = remember(sheets, userProfile.isAdmin) {
                        if (userProfile.isAdmin) {
                            val companySheet = com.example.data.CompanyTargetAggregator.build(
                                allSheets = sheets,
                                yearLabel = sheets.firstOrNull()?.yearLabel ?: "2026-27"
                            )
                            listOf(companySheet) + sheets.filterNot {
                                com.example.data.CompanyTargetAggregator.isCompanySummarySheet(it)
                            }
                        } else {
                            sheets
                        }
                    }
                    if (displaySheets.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 460.dp),
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                shadowElevation = 2.dp
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(62.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(TargetBlueBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        BullseyeTargetIcon(
                                            tint = TargetBlue,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Text(
                                        text = stringResource(R.string.ts_empty_title),
                                        style = MaterialTheme.typography.titleLarge,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = stringResource(R.string.ts_empty_subtitle),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(18.dp))
                                    Button(
                                        onClick = onCreateSheet,
                                        colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("empty_create_target_sheet_button")
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(text = stringResource(R.string.ts_new_sheet))
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 680.dp),
                            contentPadding = PaddingValues(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(items = displaySheets, key = { it.id }) { sheet ->
                                TargetSheetSummaryCard(
                                    sheet = sheet,
                                    onOpen = { onOpenSheet(sheet) },
                                    onSharePdf = {
                                        scope.launch {
                                            try {
                                                TargetSheetPdfGenerator.generateAndSharePdf(
                                                    context = context,
                                                    sheet = sheet,
                                                    logoPath = companyLogoPath,
                                                    companyProfile = companyProfile
                                                )
                                            } catch (e: Exception) {
                                                snackbarHostState.showSnackbar(
                                                    e.localizedMessage ?: "PDF generation failed"
                                                )
                                            }
                                        }
                                    },
                                    onDelete = { pendingDeleteSheet = sheet }
                                )
                            }
                            item { Spacer(modifier = Modifier.height(72.dp)) }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteSheet?.let { sheet ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSheet = null },
            title = { Text(stringResource(R.string.ts_delete_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.ts_delete_msg,
                        sheet.yearLabel,
                        sheet.officerName
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteSheet = null
                        onDeleteSheet(sheet.id) { res ->
                            res.onFailure { err ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        err.localizedMessage ?: "Delete failed"
                                    )
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LogoutRed)
                ) {
                    Text(stringResource(R.string.ts_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSheet = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun TargetSheetSummaryCard(
    sheet: TargetSheet,
    onOpen: () -> Unit,
    onSharePdf: () -> Unit,
    onDelete: () -> Unit
) {
    val isCompanySummary = com.example.data.CompanyTargetAggregator.isCompanySummarySheet(sheet)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("target_sheet_card_${sheet.id}"),
        onClick = onOpen,
        shape = RoundedCornerShape(16.dp),
        color = if (isCompanySummary) TargetBlueBg.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            if (isCompanySummary) 1.5.dp else 1.dp,
            if (isCompanySummary) TargetBlue.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
        ),
        shadowElevation = 1.5.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isCompanySummary) "COMPANY TARGET SHEET ${sheet.yearLabel}" else "TARGET & COLLECTION SHEET ${sheet.yearLabel}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isCompanySummary) TargetBlue else BrandCrimson
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isCompanySummary) {
                            "Auto-Total • ${sheet.centerHq}"
                        } else {
                            "${sheet.officerName} • ${sheet.centerHq.ifBlank { "HQ not set" }}"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    color = TargetBlueBg,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = sheet.docRef,
                        color = TargetBlue,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MetricCol(
                        label = "Target",
                        value = "${TargetSheetPdfGenerator.formatDec(sheet.computedTotalTargetLakh)} L"
                    )
                    MetricCol(
                        label = "Achieve",
                        value = "${TargetSheetPdfGenerator.formatDec(sheet.computedTotalAchieveLakh)} L" +
                            (sheet.grandAchievementPercent?.let { " (${TargetSheetPdfGenerator.formatOneDec(it)}%)" } ?: "")
                    )
                    MetricCol(
                        label = "Collection",
                        value = "${TargetSheetPdfGenerator.formatDec(sheet.computedTotalActualCollLakh)} / ${TargetSheetPdfGenerator.formatDec(sheet.computedTotalCollectionLakh)} L"
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isCompanySummary) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.ts_delete),
                            tint = LogoutRed
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }
                OutlinedButton(
                    onClick = onSharePdf,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, TargetBlue)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PictureAsPdf,
                        contentDescription = null,
                        tint = TargetBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.ts_share_pdf),
                        color = TargetBlue,
                        fontSize = 12.5.sp
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onOpen,
                    colors = ButtonDefaults.buttonColors(containerColor = if (isCompanySummary) TargetBlue else BrandCrimson),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = if (isCompanySummary) "View" else "Edit", fontSize = 12.5.sp)
                }
            }
        }
    }
}

@Composable
private fun MetricCol(label: String, value: String) {
    Column {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
