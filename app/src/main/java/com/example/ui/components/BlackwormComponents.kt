package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.LocalMall
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.DirectionsBike
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.model.BottomNavTab
import com.example.ui.model.DashboardModule
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.BrandCrimsonDark
import com.example.ui.theme.BrandLeafGreen
import com.example.ui.theme.BrandSproutOrange

import androidx.compose.foundation.Image
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.example.util.PhotoStorageHelper

val LocalCompanyLogoPath = staticCompositionLocalOf { "" }

@Composable
fun BlackwormLogoMark(
    modifier: Modifier = Modifier,
    logoPathOverride: String? = null,
    scale: Float = 1f,
    maxWidth: Dp = 56.dp,
    maxHeight: Dp = 44.dp
) {
    val logoDescription = stringResource(R.string.cd_company_logo)
    val resolvedLogoPath = logoPathOverride ?: LocalCompanyLogoPath.current
    val customBitmap = remember(resolvedLogoPath) {
        PhotoStorageHelper.decodeScaledBitmap(resolvedLogoPath, 512)
    }

    if (customBitmap != null) {
        Box(
            modifier = modifier
                .size(width = maxWidth * scale, height = maxHeight * scale),
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = customBitmap.asImageBitmap(),
                contentDescription = logoDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(maxHeight * scale)
            )
        }
        return
    }

    Column(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = logoDescription
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .width((34f * scale).dp)
                .height((16f * scale).dp)
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val leftLeaf = Path().apply {
                        moveTo(w * 0.47f, h * 0.92f)
                        cubicTo(w * 0.44f, h * 0.40f, w * 0.22f, h * 0.12f, w * 0.04f, h * 0.08f)
                        cubicTo(w * 0.05f, h * 0.56f, w * 0.24f, h * 0.86f, w * 0.47f, h * 0.92f)
                        close()
                    }
                    val rightLeaf = Path().apply {
                        moveTo(w * 0.53f, h * 0.92f)
                        cubicTo(w * 0.56f, h * 0.40f, w * 0.78f, h * 0.12f, w * 0.96f, h * 0.08f)
                        cubicTo(w * 0.95f, h * 0.56f, w * 0.76f, h * 0.86f, w * 0.53f, h * 0.92f)
                        close()
                    }
                    onDrawBehind {
                        drawPath(path = leftLeaf, color = BrandLeafGreen)
                        drawPath(path = rightLeaf, color = BrandSproutOrange)
                    }
                }
        )

        Text(
            text = "BA",
            color = BrandCrimson,
            fontSize = (15f * scale).sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (0.8f * scale).sp,
            lineHeight = (16f * scale).sp
        )

        Text(
            text = "BLACKWORM",
            fontSize = (7.5f * scale).sp,
            fontWeight = FontWeight.ExtraBold,
            color = BrandCrimson,
            letterSpacing = (0.5f * scale).sp,
            lineHeight = (9f * scale).sp
        )
    }
}

@Composable
fun BlackwormTopHeader(
    modifier: Modifier = Modifier,
    unreadNotificationCount: Int = 0,
    onNotificationsClick: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BlackwormLogoMark(
                    maxWidth = 62.dp,
                    maxHeight = 46.dp
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.company_name_upper),
                        color = BrandCrimsonDark,
                        fontSize = 14.5.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.2.sp,
                        maxLines = 2
                    )
                    Text(
                        text = stringResource(R.string.company_tagline),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2
                    )
                }

                if (onNotificationsClick != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(
                        onClick = onNotificationsClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_notifications_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadNotificationCount > 0) {
                                    Badge(containerColor = BrandCrimson) {
                                        Text(
                                            text = if (unreadNotificationCount > 99) "99+" else unreadNotificationCount.toString(),
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = stringResource(R.string.cd_notifications),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }
            }
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }
    }
}

@Composable
fun UserIdentityHeader(
    fullName: String,
    role: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .testTag("user_profile_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = fullName,
            fontSize = 18.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            modifier = Modifier.weight(1f, fill = false)
        )

        Surface(
            color = BrandCrimson.copy(alpha = 0.12f),
            shape = RoundedCornerShape(7.dp),
            border = BorderStroke(1.dp, BrandCrimson.copy(alpha = 0.35f))
        ) {
            Text(
                text = role,
                color = BrandCrimsonDark,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
fun DashboardTileCard(
    module: DashboardModule,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = stringResource(module.titleRes)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 12.dp)
            .testTag("tile_${module.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        ModuleIcon(
            module = module,
            tint = module.iconColor,
            size = 38.dp
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = label,
            fontSize = 12.5.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun ModuleIcon(
    module: DashboardModule,
    tint: Color,
    size: Dp = 26.dp
) {
    when (module) {
        DashboardModule.TARGET_SHEET -> BullseyeTargetIcon(
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.USER_FORM -> Icon(
            imageVector = Icons.Outlined.PersonAdd,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.ORDERS -> Icon(
            imageVector = Icons.Outlined.LocalMall,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.COLLECTIONS -> Icon(
            imageVector = Icons.Rounded.CurrencyRupee,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.OUTSTANDING -> Icon(
            imageVector = Icons.Outlined.Description,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.PRICE_LIST -> Icon(
            imageVector = Icons.Outlined.Description,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.DEALER_MANAGEMENT -> Icon(
            imageVector = Icons.Outlined.Group,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.LOCATION_MAPPING -> Icon(
            imageVector = Icons.Outlined.LocationOn,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.TRAVELING -> Icon(
            imageVector = Icons.Rounded.DirectionsBike,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.SCHEMES -> Icon(
            imageVector = Icons.Outlined.CardGiftcard,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.REPORTS -> BarChartGlyphIcon(
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.SETTINGS -> Icon(
            imageVector = Icons.Outlined.Settings,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
    }
}

@Composable
fun BullseyeTargetIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.105f
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerRadius = size.minDimension * 0.43f
        val midRadius = size.minDimension * 0.27f
        val innerRadius = size.minDimension * 0.12f

        drawCircle(
            color = tint,
            radius = outerRadius,
            center = center,
            style = Stroke(width = strokeWidth)
        )
        drawCircle(
            color = tint,
            radius = midRadius,
            center = center,
            style = Stroke(width = strokeWidth)
        )
        drawCircle(
            color = tint,
            radius = innerRadius,
            center = center
        )
    }
}

@Composable
fun BarChartGlyphIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val stroke = size.minDimension * 0.11f
        val leftX = size.width * 0.14f
        val bottomY = size.height * 0.84f
        val rightX = size.width * 0.88f
        val topY = size.height * 0.16f

        drawLine(
            color = tint,
            start = Offset(leftX, topY),
            end = Offset(leftX, bottomY),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(leftX, bottomY),
            end = Offset(rightX, bottomY),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )

        drawLine(
            color = tint,
            start = Offset(size.width * 0.37f, bottomY - stroke * 1.45f),
            end = Offset(size.width * 0.37f, size.height * 0.48f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(size.width * 0.57f, bottomY - stroke * 1.45f),
            end = Offset(size.width * 0.57f, size.height * 0.25f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(size.width * 0.77f, bottomY - stroke * 1.45f),
            end = Offset(size.width * 0.77f, size.height * 0.38f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun BlackwormBottomBar(
    selectedTab: BottomNavTab,
    onSelectTab: (BottomNavTab) -> Unit,
    modifier: Modifier = Modifier,
    allowedModuleIds: Set<String>? = null
) {
    val visibleTabs = if (allowedModuleIds == null) {
        BottomNavTab.entries
    } else {
        BottomNavTab.entries.filter { tab ->
            tab.linkedModule == null || tab.linkedModule.id in allowedModuleIds
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(66.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                visibleTabs.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant
                    val tint = if (isSelected) BrandCrimsonDark else inactiveColor
                    val description = stringResource(tab.contentDescriptionRes)
                    val shortLabel = stringResource(tab.shortLabelRes)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectTab(tab) }
                            .semantics(mergeDescendants = true) {
                                contentDescription = description
                            }
                            .padding(vertical = 4.dp)
                            .testTag("bottom_nav_${tab.id}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) BrandCrimson.copy(alpha = 0.14f)
                                    else Color.Transparent
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            BottomTabIcon(tab = tab, tint = tint, size = 21.dp)
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        Text(
                            text = shortLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BlackwormNavigationRail(
    selectedTab: BottomNavTab,
    onSelectTab: (BottomNavTab) -> Unit,
    allowedModuleIds: Set<String>? = null,
    modifier: Modifier = Modifier
) {
    val visibleTabs = if (allowedModuleIds == null) {
        BottomNavTab.entries
    } else {
        BottomNavTab.entries.filter { tab ->
            tab.linkedModule == null || tab.linkedModule.id in allowedModuleIds
        }
    }

    NavigationRail(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        visibleTabs.forEach { tab ->
            val isSelected = tab == selectedTab
            val shortLabel = stringResource(tab.shortLabelRes)
            NavigationRailItem(
                selected = isSelected,
                onClick = { onSelectTab(tab) },
                icon = {
                    BottomTabIcon(
                        tab = tab,
                        tint = if (isSelected) BrandCrimsonDark else MaterialTheme.colorScheme.onSurfaceVariant,
                        size = 22.dp
                    )
                },
                label = {
                    Text(
                        text = shortLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    indicatorColor = BrandCrimson.copy(alpha = 0.14f),
                    selectedTextColor = BrandCrimsonDark
                )
            )
        }
    }
}

@Composable
private fun BottomTabIcon(tab: BottomNavTab, tint: Color, size: Dp) {
    when (tab) {
        BottomNavTab.DASHBOARD -> BarChartGlyphIcon(
            tint = tint,
            modifier = Modifier.size(size)
        )
        BottomNavTab.TARGET_SHEET -> BullseyeTargetIcon(
            tint = tint,
            modifier = Modifier.size(size)
        )
        BottomNavTab.ORDERS -> Icon(
            imageVector = Icons.Outlined.LocalMall,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        BottomNavTab.COLLECTIONS -> Icon(
            imageVector = Icons.Rounded.CurrencyRupee,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        BottomNavTab.DEALER_MANAGEMENT -> Icon(
            imageVector = Icons.Outlined.Group,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        BottomNavTab.TRAVELING -> Icon(
            imageVector = Icons.Rounded.DirectionsBike,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
    }
}
