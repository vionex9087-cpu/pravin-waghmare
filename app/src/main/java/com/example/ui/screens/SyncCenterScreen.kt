package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import com.example.ui.icons.CloudDownload
import com.example.ui.icons.CloudDone
import com.example.ui.icons.CloudOff
import com.example.ui.icons.CloudSync
import com.example.ui.icons.CloudUpload
import com.example.ui.icons.ErrorOutline
import com.example.ui.icons.FactCheck
import com.example.ui.icons.FileDownload
import com.example.ui.icons.FileUpload
import androidx.compose.material.icons.outlined.Lock
import com.example.ui.icons.MergeType
import androidx.compose.material.icons.outlined.Refresh
import com.example.ui.icons.Restore
import com.example.ui.icons.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.BackupCompressionStats
import com.example.data.CloudBackupSnapshotSummary
import com.example.data.CloudSyncEngine
import com.example.data.RestoreVerificationReport
import com.example.data.SyncConflictRecord
import com.example.data.SyncOverviewState
import com.example.data.SyncStatusCatalog
import com.example.data.SyncSummaryItem
import com.example.data.UserProfile
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.BrandLeafGreen
import com.example.ui.theme.BrandSproutOrange
import com.example.ui.theme.PriceListSky
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class PassphraseDialogMode {
    EXPORT,
    IMPORT
}

@Composable
fun SyncCenterScreen(
    userProfile: UserProfile,
    syncOverview: SyncOverviewState,
    syncItems: List<SyncSummaryItem>,
    conflicts: List<SyncConflictRecord>,
    backupStats: BackupCompressionStats,
    cloudSnapshots: List<CloudBackupSnapshotSummary>,
    restoreTestReport: RestoreVerificationReport?,
    onBack: () -> Unit,
    onSignInGoogle: (Context, (Result<String>) -> Unit) -> Unit,
    onUnlinkGoogle: () -> Unit,
    onSyncNow: ((Result<CloudSyncEngine.SyncRunResult>) -> Unit) -> Unit,
    onResolveConflict: (String, Boolean, (Result<Unit>) -> Unit) -> Unit,
    onCreateCloudSnapshot: ((Result<CloudBackupSnapshotSummary>) -> Unit) -> Unit,
    onRestoreCloudSnapshot: (String, (Result<Int>) -> Unit) -> Unit,
    onExportEncryptedBackup: (Uri, String, (Result<BackupCompressionStats>) -> Unit) -> Unit,
    onImportEncryptedBackup: (Uri, String, (Result<Int>) -> Unit) -> Unit,
    onRunRestoreTest: ((RestoreVerificationReport) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val openConflicts = remember(conflicts) { conflicts.filter { it.status == "OPEN" } }

    var isBackupBusy by remember { mutableStateOf(false) }
    var pendingRestoreSnapshot by remember { mutableStateOf<CloudBackupSnapshotSummary?>(null) }
    var pendingFileUri by remember { mutableStateOf<Uri?>(null) }
    var passphraseMode by remember { mutableStateOf<PassphraseDialogMode?>(null) }
    var passphraseInput by remember { mutableStateOf("") }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            pendingFileUri = uri
            passphraseInput = ""
            passphraseMode = PassphraseDialogMode.EXPORT
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingFileUri = uri
            passphraseInput = ""
            passphraseMode = PassphraseDialogMode.IMPORT
        }
    }

    if (pendingRestoreSnapshot != null) {
        val snap = pendingRestoreSnapshot!!
        AlertDialog(
            onDismissRequest = { pendingRestoreSnapshot = null },
            title = { Text("Restore Cloud Snapshot?", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    "This merges ${snap.recordCount} cloud records (${formatTimestamp(snap.createdAtMillis)}) safely without deleting newer local edits."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRestoreSnapshot = null
                        isBackupBusy = true
                        onRestoreCloudSnapshot(snap.id) { res ->
                            isBackupBusy = false
                            res.onSuccess { count ->
                                scope.launch {
                                    snackbarHostState.showSnackbar("Restored & merged $count records from cloud snapshot")
                                }
                            }.onFailure { err ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(err.localizedMessage ?: "Restore failed")
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson)
                ) {
                    Text("Restore", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreSnapshot = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (passphraseMode != null && pendingFileUri != null) {
        val mode = passphraseMode!!
        val uri = pendingFileUri!!
        AlertDialog(
            onDismissRequest = {
                passphraseMode = null
                pendingFileUri = null
            },
            title = {
                Text(
                    text = if (mode == PassphraseDialogMode.EXPORT) "Encrypt Backup Archive" else "Decrypt Backup Archive",
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (mode == PassphraseDialogMode.EXPORT) {
                            "Enter a strong passphrase (min 6 chars) to encrypt this .bwbackup file with AES-256-GCM."
                        } else {
                            "Enter the passphrase used when this .bwbackup file was exported."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = passphraseInput,
                        onValueChange = { passphraseInput = it },
                        label = { Text("Backup Passphrase") },
                        leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanPass = passphraseInput.trim()
                        passphraseMode = null
                        pendingFileUri = null
                        isBackupBusy = true
                        if (mode == PassphraseDialogMode.EXPORT) {
                            onExportEncryptedBackup(uri, cleanPass) { res ->
                                isBackupBusy = false
                                res.onSuccess { stats ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            "Exported ${stats.recordCount} records (${formatKb(stats.compressedBytes)}, ${stats.savingsPercent}% saved)"
                                        )
                                    }
                                }.onFailure { err ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar(err.localizedMessage ?: "Export failed")
                                    }
                                }
                            }
                        } else {
                            onImportEncryptedBackup(uri, cleanPass) { res ->
                                isBackupBusy = false
                                res.onSuccess { count ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Imported & merged $count records from encrypted backup")
                                    }
                                }.onFailure { err ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar(err.localizedMessage ?: "Import failed")
                                    }
                                }
                            }
                        }
                    },
                    enabled = passphraseInput.trim().length >= 6,
                    colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson)
                ) {
                    Text(
                        text = if (mode == PassphraseDialogMode.EXPORT) "Encrypt & Save" else "Decrypt & Restore",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    passphraseMode = null
                    pendingFileUri = null
                }) {
                    Text("Cancel")
                }
            }
        )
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
                                .testTag("sync_center_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.sync_center_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = if (userProfile.isAdmin) "Admin Cloud Control, Backups & Conflict Review"
                                else "Your Offline Queue & Cloud Sync",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 860.dp),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Network & Cloud Account Card
                item(key = "cloud_status") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val netColor = if (syncOverview.isOnline) BrandLeafGreen else BrandSproutOrange
                                Icon(
                                    imageVector = if (syncOverview.isOnline) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                                    contentDescription = null,
                                    tint = netColor,
                                    modifier = Modifier.size(28.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (syncOverview.isOnline) "Internet Online" else stringResource(R.string.sync_status_offline),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = netColor
                                    )
                                    Text(
                                        text = if (syncOverview.isOnline) {
                                            "Auto-sync uploads local changes automatically."
                                        } else {
                                            "All edits save safely on device as Pending Sync."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            if (!syncOverview.isCloudLinked) {
                                Text(
                                    text = "Connect a Google account to enable secure multi-device cloud backup & sync.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = {
                                        val act = context.findHostActivity() ?: context
                                        onSignInGoogle(act) { res ->
                                            res.onSuccess { email ->
                                                scope.launch { snackbarHostState.showSnackbar("Cloud sync connected: $email") }
                                            }.onFailure { err ->
                                                scope.launch { snackbarHostState.showSnackbar(err.localizedMessage ?: "Sign-in failed") }
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("sync_connect_google_button")
                                ) {
                                    Icon(Icons.Outlined.CloudSync, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.sync_link_google),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Cloud Linked: ${syncOverview.cloudEmail.ifBlank { "Google Account" }}",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (syncOverview.lastSyncedAtMillis > 0L) {
                                            Text(
                                                text = "Last sync: ${formatTimestamp(syncOverview.lastSyncedAtMillis)}",
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    TextButton(onClick = onUnlinkGoogle) {
                                        Text("Unlink", color = BrandCrimson, fontWeight = FontWeight.Bold)
                                    }
                                }

                                val hasIssues = syncOverview.failedCount > 0 || syncOverview.pendingCount > 0
                                Button(
                                    onClick = {
                                        onSyncNow { res ->
                                            res.onSuccess { r ->
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        "Synced: ↑${r.pushedCount} uploaded, ↓${r.pulledCount} downloaded" +
                                                            if (r.failedCount > 0) ", ${r.failedCount} failed" else ""
                                                    )
                                                }
                                            }.onFailure { err ->
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(err.localizedMessage ?: "Sync error")
                                                }
                                            }
                                        }
                                    },
                                    enabled = !syncOverview.isSyncing && syncOverview.isOnline,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (syncOverview.failedCount > 0) BrandCrimson else PriceListSky
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("sync_now_retry_button")
                                ) {
                                    if (syncOverview.isSyncing) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Syncing…", fontWeight = FontWeight.Bold)
                                    } else {
                                        Icon(Icons.Outlined.Refresh, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (hasIssues) stringResource(R.string.sync_retry_button)
                                            else stringResource(R.string.sync_now_button),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            if (syncOverview.lastError.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = BrandCrimson.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, BrandCrimson.copy(alpha = 0.3f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = BrandCrimson)
                                        Text(
                                            text = syncOverview.lastError,
                                            fontSize = 12.sp,
                                            color = BrandCrimson
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Status Counters
                item(key = "counters") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SyncCounterBox(
                            label = stringResource(R.string.sync_status_synced),
                            count = syncOverview.syncedCount,
                            color = BrandLeafGreen,
                            modifier = Modifier.weight(1f)
                        )
                        SyncCounterBox(
                            label = stringResource(R.string.sync_status_pending),
                            count = syncOverview.pendingCount,
                            color = BrandSproutOrange,
                            modifier = Modifier.weight(1f)
                        )
                        SyncCounterBox(
                            label = stringResource(R.string.sync_status_failed),
                            count = syncOverview.failedCount,
                            color = BrandCrimson,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Admin Compression Vault & Restore Integrity Test Card
                if (userProfile.isAdmin) {
                    item(key = "admin_compression_vault") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.VerifiedUser,
                                        contentDescription = null,
                                        tint = BrandLeafGreen
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Compressed Backup Vault & Integrity",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = "GZIP compressed local + cloud recovery mirror",
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = BrandLeafGreen.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = "Auto ON",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = BrandLeafGreen,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MetricPill(
                                        label = "Compressed",
                                        value = "${formatKb(backupStats.compressedBytes)} (-${backupStats.savingsPercent}%)",
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricPill(
                                        label = "Original",
                                        value = formatKb(backupStats.rawBytes),
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricPill(
                                        label = "Records",
                                        value = backupStats.recordCount.toString(),
                                        modifier = Modifier.weight(0.75f)
                                    )
                                }

                                Text(
                                    text = "SHA-256: ${backupStats.sha256Short.ifBlank { "Pending" }} • Saved: ${formatTimestamp(backupStats.lastBackupAtMillis)}",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                OutlinedButton(
                                    onClick = {
                                        isBackupBusy = true
                                        onRunRestoreTest { report ->
                                            isBackupBusy = false
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    if (report.passed) report.summary else report.errorMessage
                                                )
                                            }
                                        }
                                    },
                                    enabled = !isBackupBusy,
                                    border = BorderStroke(1.2.dp, PriceListSky),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp)
                                        .testTag("sync_run_restore_test_button")
                                ) {
                                    Icon(Icons.Outlined.FactCheck, contentDescription = null, tint = PriceListSky)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Run Restore Integrity Test",
                                        color = PriceListSky,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                if (restoreTestReport != null) {
                                    val reportColor = if (restoreTestReport.passed) BrandLeafGreen else BrandCrimson
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = reportColor.copy(alpha = 0.08f),
                                        border = BorderStroke(1.dp, reportColor.copy(alpha = 0.35f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = if (restoreTestReport.passed) "RESTORE TEST PASSED" else "RESTORE TEST FAILED",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = reportColor
                                            )
                                            Text(
                                                text = if (restoreTestReport.passed) restoreTestReport.summary
                                                else restoreTestReport.errorMessage,
                                                fontSize = 12.sp
                                            )
                                            Text(
                                                text = "Verified: ${formatTimestamp(restoreTestReport.verifiedAtMillis)} • Hash: ${restoreTestReport.checksumShort}",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Admin Cloud Snapshots Archive Card
                    item(key = "admin_cloud_snapshots") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Outlined.CloudUpload, contentDescription = null, tint = BrandCrimson)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Cloud Disaster-Recovery Snapshots",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = "Restore full compressed company data on any Admin device",
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Button(
                                    onClick = {
                                        isBackupBusy = true
                                        onCreateCloudSnapshot { res ->
                                            isBackupBusy = false
                                            res.onSuccess { snap ->
                                                scope.launch {
                                                    snackbarHostState.showSnackbar("Cloud snapshot saved: ${snap.summaryLabel}")
                                                }
                                            }.onFailure { err ->
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(err.localizedMessage ?: "Snapshot failed")
                                                }
                                            }
                                        }
                                    },
                                    enabled = !isBackupBusy && syncOverview.isCloudLinked && syncOverview.isOnline,
                                    colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("sync_create_snapshot_button")
                                ) {
                                    Icon(Icons.Outlined.CloudUpload, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Create Cloud Snapshot Now", fontWeight = FontWeight.Bold)
                                }

                                if (cloudSnapshots.isEmpty()) {
                                    Text(
                                        text = if (syncOverview.isCloudLinked) {
                                            "No cloud snapshots archived yet. Auto-backup creates snapshots when online."
                                        } else {
                                            "Connect Admin Google account above to view & restore cloud snapshots."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    cloudSnapshots.take(5).forEach { snap ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = snap.summaryLabel.ifBlank { "${snap.recordCount} records" },
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 13.sp
                                                    )
                                                    Text(
                                                        text = "${formatTimestamp(snap.createdAtMillis)} • ${formatKb(snap.compressedBytes)} • ${snap.sha256Checksum.take(8)}",
                                                        fontSize = 11.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                OutlinedButton(
                                                    onClick = { pendingRestoreSnapshot = snap },
                                                    enabled = !isBackupBusy,
                                                    modifier = Modifier.height(38.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Outlined.Restore,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Restore", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Portable Encrypted Archive Export / Import Card
                    item(key = "admin_encrypted_archive") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Outlined.CloudDownload, contentDescription = null, tint = PriceListSky)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Portable Encrypted Backup (.bwbackup)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = "AES-256-GCM + GZIP file for offline transfer or secondary storage",
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                            exportBackupLauncher.launch("blackworm_backup_$stamp.bwbackup")
                                        },
                                        enabled = !isBackupBusy,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(46.dp)
                                            .testTag("sync_export_encrypted_button")
                                    ) {
                                        Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Export File", fontWeight = FontWeight.Bold)
                                    }
                                    Button(
                                        onClick = {
                                            importBackupLauncher.launch(arrayOf("*/*"))
                                        },
                                        enabled = !isBackupBusy,
                                        colors = ButtonDefaults.buttonColors(containerColor = PriceListSky),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(46.dp)
                                            .testTag("sync_import_encrypted_button")
                                    ) {
                                        Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Import File", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                // Admin Conflict Review
                if (userProfile.isAdmin && openConflicts.isNotEmpty()) {
                    item(key = "conflict_header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Icon(Icons.Outlined.MergeType, contentDescription = null, tint = BrandCrimson)
                            Text(
                                text = "${stringResource(R.string.sync_conflicts_tab)} (${openConflicts.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = BrandCrimson
                            )
                        }
                    }

                    items(openConflicts, key = { "conf_${it.id}" }) { conflict ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.5.dp, BrandSproutOrange)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${conflict.entityType}: ${conflict.recordTitle}",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = "Local (${conflict.localUserName}): ${conflict.localSummary}",
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = "Server: ${conflict.remoteSummary}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            onResolveConflict(conflict.id, true) { res ->
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        if (res.isSuccess) "Kept Local version" else "Failed to resolve"
                                                    )
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                    ) { Text("Keep Local", fontWeight = FontWeight.Bold) }

                                    Button(
                                        onClick = {
                                            onResolveConflict(conflict.id, false) { res ->
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        if (res.isSuccess) "Kept Server version" else "Failed to resolve"
                                                    )
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = PriceListSky),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                    ) { Text("Keep Server", fontWeight = FontWeight.Bold) }
                                }
                            }
                        }
                    }
                }

                item(key = "records_header") {
                    Text(
                        text = if (userProfile.isAdmin) "All Records Sync Status (${syncItems.size})"
                        else "Your Sync Queue (${syncItems.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                if (syncItems.isEmpty()) {
                    item(key = "empty_sync") {
                        Text(
                            text = "No local records yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(syncItems, key = { it.id }) { item ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title.ifBlank { item.entityType },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.entityType} • ${item.updatedByName.ifBlank { "User" }} • ${formatTimestamp(item.updatedAtMillis)}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.syncStatus == SyncStatusCatalog.SYNC_FAILED && item.syncError.isNotBlank()) {
                                        Text(
                                            text = item.syncError,
                                            fontSize = 11.sp,
                                            color = BrandCrimson
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                RecordSyncDotLabel(syncStatus = item.syncStatus)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SyncCounterBox(
    label: String,
    count: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = color
            )
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1
            )
        }
    }
}

private fun formatKb(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes.toDouble() / 1024.0
    return if (kb < 1024.0) String.format(Locale.US, "%.1f KB", kb)
    else String.format(Locale.US, "%.2f MB", kb / 1024.0)
}

private fun formatTimestamp(millis: Long): String {
    if (millis <= 0L) return "—"
    return SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(millis))
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
