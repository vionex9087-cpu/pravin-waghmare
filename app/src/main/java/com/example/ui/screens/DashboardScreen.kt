package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.SyncOverviewState
import com.example.data.UserProfile
import com.example.ui.components.BlackwormBottomBar
import com.example.ui.components.BlackwormNavigationRail
import com.example.ui.components.BlackwormTopHeader
import com.example.ui.components.DashboardTileCard
import com.example.ui.components.UserIdentityHeader
import com.example.ui.model.BottomNavTab
import com.example.ui.model.DashboardModule

@Composable
fun DashboardScreen(
    userProfile: UserProfile,
    unreadNotificationCount: Int = 0,
    syncOverview: SyncOverviewState = SyncOverviewState(),
    onModuleClick: (DashboardModule) -> Unit,
    onSelectBottomTab: (BottomNavTab) -> Unit,
    onUserBannerClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onOpenSyncCenter: () -> Unit = {}
) {
    val allowedModulesForNav = if (userProfile.isAdmin) null else userProfile.allowedModuleIds
    val visibleModules = DashboardModule.entries.filter { userProfile.canAccessModule(it) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 720.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                BlackwormTopHeader(
                    unreadNotificationCount = unreadNotificationCount,
                    onNotificationsClick = onNotificationsClick
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    BlackwormBottomBar(
                        selectedTab = BottomNavTab.DASHBOARD,
                        onSelectTab = onSelectBottomTab,
                        allowedModuleIds = allowedModulesForNav
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    BlackwormNavigationRail(
                        selectedTab = BottomNavTab.DASHBOARD,
                        onSelectTab = onSelectBottomTab,
                        allowedModuleIds = allowedModulesForNav,
                        modifier = Modifier.fillMaxHeight()
                    )
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val columnCount = when {
                        maxWidth >= 1040.dp -> 5
                        maxWidth >= 600.dp -> 4
                        else -> 3
                    }
                    val isCompactWidth = maxWidth < 360.dp
                    val gridGap = if (isCompactWidth) 9.dp else 12.dp
                    val edgePad = if (isCompactWidth) 10.dp else 14.dp
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 960.dp)
                    ) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columnCount),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("dashboard_grid"),
                            contentPadding = PaddingValues(
                                start = edgePad,
                                end = edgePad,
                                top = 10.dp,
                                bottom = 18.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(gridGap),
                            verticalArrangement = Arrangement.spacedBy(gridGap)
                        ) {
                            item(span = { GridItemSpan(columnCount) }) {
                                UserIdentityHeader(
                                    fullName = userProfile.fullName,
                                    role = userProfile.role,
                                    employeeCode = if (userProfile.isAdmin) "" else userProfile.employeeCode,
                                    onClick = onUserBannerClick,
                                    syncBadge = null,
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                            }

                            items(
                                items = visibleModules,
                                key = { it.id }
                            ) { module ->
                                DashboardTileCard(
                                    module = module,
                                    onClick = { onModuleClick(module) }
                                )
                            }

                            item(span = { GridItemSpan(columnCount) }) {
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
