package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import com.example.ui.icons.CloudDone
import com.example.ui.icons.CloudOff
import com.example.ui.icons.PersonAdd
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.SyncOverviewState
import com.example.data.UserFormRecord
import com.example.ui.components.BlackwormBottomBar
import com.example.ui.model.BottomNavTab
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.BrandCrimsonDark
import com.example.ui.theme.LogoutRed
import com.example.ui.theme.UserFormGreen
import com.example.ui.theme.UserFormGreenBg
import com.example.ui.viewmodel.UiState

@Composable
fun UserManagementScreen(
    isAdmin: Boolean,
    allowedModuleIds: Set<String>?,
    formsState: UiState<List<UserFormRecord>>,
    syncOverview: SyncOverviewState = SyncOverviewState(),
    onOpenSyncCenter: () -> Unit = {},
    onBack: () -> Unit,
    onOpenFullProfileForm: (UserFormRecord?) -> Unit,
    onSelectBottomTab: (BottomNavTab) -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val effectiveAllowedModules = if (isAdmin) null else allowedModuleIds

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("uf_list_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                        Text(
                            text = stringResource(R.string.module_user_form),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        },
        floatingActionButton = {
            if (isAdmin) {
                FloatingActionButton(
                    onClick = { onOpenFullProfileForm(null) },
                    containerColor = BrandCrimson,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("create_user_form_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.um_add_user))
                }
            }
        },
        bottomBar = {
            BlackwormBottomBar(
                selectedTab = BottomNavTab.DASHBOARD,
                onSelectTab = onSelectBottomTab,
                allowedModuleIds = effectiveAllowedModules
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (formsState) {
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
                            text = formsState.message,
                            color = LogoutRed,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                is UiState.Success -> {
                    val allUsers = formsState.data
                    if (allUsers.isEmpty()) {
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
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(58.dp)
                                            .clip(RoundedCornerShape(15.dp))
                                            .background(UserFormGreenBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.PersonAdd,
                                            contentDescription = null,
                                            tint = UserFormGreen,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Text(
                                        text = stringResource(R.string.uf_empty_title),
                                        style = MaterialTheme.typography.titleLarge,
                                        textAlign = TextAlign.Center
                                    )
                                    if (isAdmin) {
                                        Spacer(modifier = Modifier.height(18.dp))
                                        Button(
                                            onClick = { onOpenFullProfileForm(null) },
                                            colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("empty_create_user_form_button")
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = stringResource(R.string.um_add_user),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val filteredUsers = remember(allUsers, searchQuery) {
                            val q = searchQuery.trim()
                            if (q.isEmpty()) {
                                allUsers
                            } else {
                                allUsers.filter { u ->
                                    u.fullName.contains(q, ignoreCase = true) ||
                                        u.empCode.contains(q, ignoreCase = true) ||
                                        u.autoCodeLabel.contains(q, ignoreCase = true)
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 720.dp)
                        ) {
                            if (isAdmin) {
                                Surface(
                                    onClick = onOpenSyncCenter,
                                    color = if (syncOverview.isCloudLinked) UserFormGreenBg else BrandCrimson.copy(alpha = 0.08f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("user_management_cloud_banner")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (syncOverview.isCloudLinked) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                                            contentDescription = null,
                                            tint = if (syncOverview.isCloudLinked) UserFormGreen else BrandCrimson,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (syncOverview.isCloudLinked) {
                                                "Company Team Cloud Active (${allUsers.size} staff) • Add Gmail ID in User Form for instant phone sign-in."
                                            } else {
                                                "Tap here to connect Company Cloud Sync before employees sign in on new phones."
                                            },
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (syncOverview.isCloudLinked) UserFormGreen else BrandCrimsonDark,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            if (isAdmin || allUsers.size > 1) {
                                Surface(color = MaterialTheme.colorScheme.surface) {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        placeholder = { Text("Search officer name or code...") },
                                        leadingIcon = {
                                            Icon(Icons.Outlined.Search, contentDescription = null)
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 10.dp)
                                            .testTag("user_search_input")
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(items = filteredUsers, key = { it.id }) { form ->
                                    UserSimpleListItem(
                                        record = form,
                                        onClick = { onOpenFullProfileForm(form) }
                                    )
                                }
                                item { Spacer(modifier = Modifier.height(76.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UserSimpleListItem(
    record: UserFormRecord,
    onClick: () -> Unit
) {
    val officerName = record.fullName.ifBlank { "Unnamed Officer" }
    val employeeCode = record.empCode.ifBlank { record.autoCodeLabel }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("user_form_card_${record.id}"),
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = BrandCrimson.copy(alpha = 0.08f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, BrandCrimson.copy(alpha = 0.22f))
            ) {
                Text(
                    text = employeeCode,
                    color = BrandCrimsonDark,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Text(
                text = officerName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
