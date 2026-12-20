package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import com.example.ui.icons.Storefront
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DealerFormRecord
import com.example.data.UserFormRecord
import com.example.data.UserProfile
import com.example.ui.components.AutoFitSingleLineText
import com.example.ui.components.BlackwormBottomBar
import com.example.ui.model.BottomNavTab
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.BrandCrimsonDark
import com.example.ui.theme.DealerRose
import com.example.ui.theme.DealerRoseBg
import com.example.ui.theme.LogoutRed
import com.example.ui.viewmodel.UiState

private const val FILTER_ALL_USERS = "__ALL_USERS__"
private const val FILTER_UNASSIGNED = "__UNASSIGNED__"

private data class DealerOfficerFilterOption(
    val key: String,
    val displayName: String,
    val count: Int
)

@Composable
fun DealerListScreen(
    userProfile: UserProfile,
    dealersState: UiState<List<DealerFormRecord>>,
    users: List<UserFormRecord>,
    onBack: () -> Unit,
    onCreateDealer: () -> Unit,
    onOpenDealer: (DealerFormRecord) -> Unit,
    onSelectBottomTab: (BottomNavTab) -> Unit
) {
    val focusManager = LocalFocusManager.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedOfficerKey by rememberSaveable { mutableStateOf(FILTER_ALL_USERS) }
    var showOfficerDropdown by remember { mutableStateOf(false) }

    val effectiveAllowedModules = if (userProfile.isAdmin) null else userProfile.allowedModuleIds

    BackHandler(onBack = onBack)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(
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
                            modifier = Modifier.testTag("df_list_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                        Text(
                            text = stringResource(R.string.df_screen_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = onCreateDealer,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrandCrimson,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("create_dealer_form_fab")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Add Form",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        },
        bottomBar = {
            BlackwormBottomBar(
                selectedTab = BottomNavTab.DEALER_MANAGEMENT,
                onSelectTab = onSelectBottomTab,
                allowedModuleIds = effectiveAllowedModules
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            when (dealersState) {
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
                            text = dealersState.message,
                            color = LogoutRed,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                is UiState.Success -> {
                    val allDealers = dealersState.data
                    if (allDealers.isEmpty()) {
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
                                            .size(58.dp)
                                            .clip(RoundedCornerShape(15.dp))
                                            .background(DealerRoseBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Storefront,
                                            contentDescription = null,
                                            tint = DealerRose,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Text(
                                        text = stringResource(R.string.df_empty_title),
                                        style = MaterialTheme.typography.titleLarge,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(18.dp))
                                    Button(
                                        onClick = onCreateDealer,
                                        colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("empty_create_dealer_form_button")
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.df_new_form),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        val officerFilterOptions = remember(allDealers, users, userProfile.fullName) {
                            val countsByKey = linkedMapOf<String, Int>()
                            val displayByKey = linkedMapOf<String, String>()
                            var unassignedCount = 0

                            users.forEach { u ->
                                val clean = u.fullName.trim()
                                if (clean.isNotEmpty()) {
                                    val key = clean.lowercase()
                                    displayByKey.putIfAbsent(key, clean)
                                    countsByKey.putIfAbsent(key, 0)
                                }
                            }

                            val currentUserName = userProfile.fullName.trim()
                            if (currentUserName.isNotEmpty()) {
                                val key = currentUserName.lowercase()
                                displayByKey.putIfAbsent(key, currentUserName)
                                countsByKey.putIfAbsent(key, 0)
                            }

                            allDealers.forEach { dealer ->
                                val officer = dealer.officerName.trim()
                                if (officer.isEmpty()) {
                                    unassignedCount++
                                } else {
                                    val key = officer.lowercase()
                                    displayByKey.putIfAbsent(key, officer)
                                    countsByKey[key] = (countsByKey[key] ?: 0) + 1
                                }
                            }

                            val officerEntries = countsByKey.keys
                                .map { key ->
                                    DealerOfficerFilterOption(
                                        key = key,
                                        displayName = displayByKey[key] ?: key,
                                        count = countsByKey[key] ?: 0
                                    )
                                }
                                .sortedWith(
                                    compareByDescending<DealerOfficerFilterOption> { it.count }
                                        .thenBy { it.displayName.lowercase() }
                                )

                            buildList {
                                add(
                                    DealerOfficerFilterOption(
                                        key = FILTER_ALL_USERS,
                                        displayName = "All Users",
                                        count = allDealers.size
                                    )
                                )
                                addAll(officerEntries)
                                if (unassignedCount > 0) {
                                    add(
                                        DealerOfficerFilterOption(
                                            key = FILTER_UNASSIGNED,
                                            displayName = "Unassigned",
                                            count = unassignedCount
                                        )
                                    )
                                }
                            }
                        }

                        val activeFilterOption = officerFilterOptions.firstOrNull { it.key == selectedOfficerKey }
                            ?: officerFilterOptions.first()

                        val filteredDealers = remember(allDealers, searchQuery, selectedOfficerKey) {
                            val q = searchQuery.trim()
                            allDealers.filter { dealer ->
                                val officerClean = dealer.officerName.trim()
                                val matchesUser = when (selectedOfficerKey) {
                                    FILTER_ALL_USERS -> true
                                    FILTER_UNASSIGNED -> officerClean.isEmpty()
                                    else -> officerClean.equals(selectedOfficerKey, ignoreCase = true)
                                }
                                val dealerDisplayName = dealer.firmName.ifBlank { dealer.proprietorName }
                                val matchesQuery = q.isEmpty() ||
                                    dealer.dealerCode.contains(q, ignoreCase = true) ||
                                    dealerDisplayName.contains(q, ignoreCase = true) ||
                                    dealer.state.contains(q, ignoreCase = true) ||
                                    dealer.district.contains(q, ignoreCase = true) ||
                                    dealer.taluka.contains(q, ignoreCase = true) ||
                                    dealer.village.contains(q, ignoreCase = true) ||
                                    dealer.pinCode.contains(q, ignoreCase = true) ||
                                    officerClean.contains(q, ignoreCase = true)
                                matchesUser && matchesQuery
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 720.dp)
                        ) {
                            Surface(color = MaterialTheme.colorScheme.surface) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 10.dp, end = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Search,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(17.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier.weight(1f),
                                                contentAlignment = Alignment.CenterStart
                                            ) {
                                                if (searchQuery.isEmpty()) {
                                                    Text(
                                                        text = "Search dealer, village...",
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        fontSize = 12.5.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                BasicTextField(
                                                    value = searchQuery,
                                                    onValueChange = { searchQuery = it },
                                                    singleLine = true,
                                                    textStyle = TextStyle(
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Medium
                                                    ),
                                                    cursorBrush = SolidColor(BrandCrimson),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("df_search_input")
                                                )
                                            }
                                            if (searchQuery.isNotEmpty()) {
                                                IconButton(
                                                    onClick = { searchQuery = "" },
                                                    modifier = Modifier.testTag("df_clear_search_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Close,
                                                        contentDescription = "Clear search",
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            } else {
                                                IconButton(
                                                    onClick = { focusManager.clearFocus() },
                                                    modifier = Modifier.testTag("df_search_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Search,
                                                        contentDescription = "Search",
                                                        tint = BrandCrimson,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (userProfile.isAdmin) {
                                        Box {
                                            Surface(
                                                onClick = { showOfficerDropdown = true },
                                                shape = RoundedCornerShape(12.dp),
                                                color = BrandCrimson.copy(alpha = 0.06f),
                                                border = BorderStroke(1.dp, BrandCrimson.copy(alpha = 0.28f)),
                                                modifier = Modifier
                                                    .widthIn(min = 104.dp, max = 144.dp)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("df_user_filter_dropdown")
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .padding(horizontal = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Person,
                                                        contentDescription = null,
                                                        tint = BrandCrimsonDark,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Text(
                                                        text = if (activeFilterOption.key == FILTER_ALL_USERS) {
                                                            "All Users (${activeFilterOption.count})"
                                                        } else {
                                                            "${activeFilterOption.displayName.substringBefore(" ")} (${activeFilterOption.count})"
                                                        },
                                                        color = BrandCrimsonDark,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Icon(
                                                        imageVector = if (showOfficerDropdown) {
                                                            Icons.Rounded.KeyboardArrowUp
                                                        } else {
                                                            Icons.Rounded.KeyboardArrowDown
                                                        },
                                                        contentDescription = "Select user filter",
                                                        tint = BrandCrimsonDark,
                                                        modifier = Modifier.size(17.dp)
                                                    )
                                                }
                                            }

                                            DropdownMenu(
                                                expanded = showOfficerDropdown,
                                                onDismissRequest = { showOfficerDropdown = false },
                                                modifier = Modifier
                                                    .widthIn(min = 240.dp, max = 360.dp)
                                                    .heightIn(max = 340.dp)
                                            ) {
                                                officerFilterOptions.forEach { option ->
                                                    val isSelected = option.key == activeFilterOption.key
                                                    DropdownMenuItem(
                                                        text = {
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.SpaceBetween
                                                            ) {
                                                                Text(
                                                                    text = option.displayName,
                                                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                                                    color = if (isSelected) BrandCrimsonDark else MaterialTheme.colorScheme.onSurface,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                    modifier = Modifier
                                                                        .weight(1f)
                                                                        .padding(end = 10.dp)
                                                                )
                                                                Surface(
                                                                    color = if (isSelected) {
                                                                        BrandCrimson.copy(alpha = 0.14f)
                                                                    } else {
                                                                        MaterialTheme.colorScheme.surfaceVariant
                                                                    },
                                                                    shape = RoundedCornerShape(6.dp)
                                                                ) {
                                                                    Text(
                                                                        text = "${option.count}",
                                                                        color = if (isSelected) BrandCrimsonDark else MaterialTheme.colorScheme.onSurfaceVariant,
                                                                        fontSize = 12.sp,
                                                                        fontWeight = FontWeight.ExtraBold,
                                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                                    )
                                                                }
                                                            }
                                                        },
                                                        onClick = {
                                                            selectedOfficerKey = option.key
                                                            showOfficerDropdown = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            if (filteredDealers.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "No dealers found",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        TextButton(
                                            onClick = {
                                                searchQuery = ""
                                                selectedOfficerKey = FILTER_ALL_USERS
                                            }
                                        ) {
                                            Text("Reset Filter", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(vertical = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(0.dp)
                                ) {
                                    items(items = filteredDealers, key = { it.id }) { dealer ->
                                        DealerSimpleListItem(
                                            record = dealer,
                                            onClick = { onOpenDealer(dealer) }
                                        )
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant,
                                            thickness = 0.8.dp
                                        )
                                    }
                                    item { Spacer(modifier = Modifier.height(16.dp)) }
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
private fun DealerSimpleListItem(
    record: DealerFormRecord,
    onClick: () -> Unit
) {
    val dealerName = record.firmName.ifBlank {
        record.proprietorName.ifBlank { "Unnamed Dealer" }
    }
    val codeLabel = record.dealerCode.trim().ifBlank { "--" }
    val addressLine = listOfNotNull(
        record.village.trim().takeIf { it.isNotEmpty() },
        record.taluka.trim().takeIf { it.isNotEmpty() },
        record.district.trim().takeIf { it.isNotEmpty() }
    ).joinToString(", ").ifEmpty { "Address not set" }
    val officerName = record.officerName.trim().ifBlank { record.updatedByName.trim() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp)
            .testTag("dealer_form_card_${record.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = codeLabel,
            fontSize = 17.sp,
            fontWeight = FontWeight.ExtraBold,
            color = DealerRose,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .widthIn(min = 42.dp)
                .padding(end = 10.dp)
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            AutoFitSingleLineText(
                text = dealerName,
                maxFontSize = 14.sp,
                minFontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            )
            AutoFitSingleLineText(
                text = if (officerName.isNotEmpty()) "$addressLine • $officerName" else addressLine,
                maxFontSize = 7.5.sp,
                minFontSize = 5.5.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
