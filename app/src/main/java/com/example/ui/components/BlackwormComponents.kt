package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.outlined.Notifications
import com.example.ui.icons.Badge
import com.example.ui.icons.Payments
import androidx.compose.material.icons.rounded.Person
import com.example.ui.icons.PinDrop
import com.example.ui.icons.ReceiptLong
import com.example.ui.icons.Redeem
import com.example.ui.icons.Sell
import com.example.ui.icons.ShoppingBag
import com.example.ui.icons.Storefront
import com.example.ui.icons.Tune
import com.example.ui.icons.TwoWheeler
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.model.BottomNavTab
import com.example.ui.model.DashboardModule
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.BrandCrimsonDark
import com.example.util.PhotoStorageHelper

val LocalCompanyLogoPath = staticCompositionLocalOf { "" }

/**
 * Guarantees a single line of text on any screen width and any system font scale,
 * automatically stepping down the font size so the full text stays visible without truncation or wrapping.
 */
@Composable
fun AutoFitSingleLineText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    maxFontSize: TextUnit = 16.sp,
    minFontSize: TextUnit = 5.5.sp,
    fontWeight: FontWeight? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textAlign: TextAlign = TextAlign.Start,
    style: TextStyle = LocalTextStyle.current
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val resolvedColor = if (color != Color.Unspecified) color else style.color
    val baseStyle = style.copy(
        color = resolvedColor,
        fontWeight = fontWeight ?: style.fontWeight,
        letterSpacing = if (letterSpacing != TextUnit.Unspecified) letterSpacing else style.letterSpacing
    )

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = if (textAlign == TextAlign.Center) Alignment.Center else Alignment.CenterStart
    ) {
        val availableWidthPx = constraints.maxWidth
        val maxSp = maxFontSize.value
        val minSp = minFontSize.value.coerceAtMost(maxSp)

        val fittedFontSizeSp = remember(
            text,
            availableWidthPx,
            density.fontScale,
            density.density,
            maxSp,
            minSp,
            baseStyle
        ) {
            if (text.isEmpty() || availableWidthPx <= 0) {
                maxSp
            } else {
                val maxResult = textMeasurer.measure(
                    text = AnnotatedString(text),
                    style = baseStyle.copy(fontSize = maxSp.sp),
                    maxLines = 1,
                    softWrap = false,
                    constraints = Constraints(maxWidth = Int.MAX_VALUE)
                )
                if (maxResult.size.width <= availableWidthPx) {
                    maxSp
                } else {
                    var low = minSp
                    var high = maxSp
                    var best = minSp
                    repeat(14) {
                        val mid = (low + high) / 2f
                        val res = textMeasurer.measure(
                            text = AnnotatedString(text),
                            style = baseStyle.copy(fontSize = mid.sp),
                            maxLines = 1,
                            softWrap = false,
                            constraints = Constraints(maxWidth = Int.MAX_VALUE)
                        )
                        if (res.size.width <= availableWidthPx) {
                            best = mid
                            low = mid
                        } else {
                            high = mid
                        }
                    }
                    best
                }
            }
        }

        Text(
            text = text,
            style = baseStyle.copy(
                fontSize = fittedFontSizeSp.sp,
                lineHeight = (fittedFontSizeSp * 1.2f).sp
            ),
            textAlign = textAlign,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = if (textAlign == TextAlign.Center) Modifier.fillMaxWidth() else Modifier
        )
    }
}

@Composable
fun BlackwormLogoMark(
    modifier: Modifier = Modifier,
    logoPathOverride: String? = null,
    scale: Float = 1f,
    maxWidth: Dp = 76.dp,
    maxHeight: Dp = 48.dp
) {
    val logoDescription = stringResource(R.string.cd_company_logo)
    val resolvedLogoPath = logoPathOverride ?: LocalCompanyLogoPath.current
    val customBitmap = remember(resolvedLogoPath) {
        PhotoStorageHelper.decodeScaledBitmap(resolvedLogoPath, 512)
    }

    Box(
        modifier = modifier
            .size(width = maxWidth * scale, height = maxHeight * scale)
            .clip(RoundedCornerShape((8f * scale).dp))
            .background(Color.White)
            .semantics(mergeDescendants = true) {
                contentDescription = logoDescription
            },
        contentAlignment = Alignment.Center
    ) {
        if (customBitmap != null) {
            Image(
                bitmap = customBitmap.asImageBitmap(),
                contentDescription = logoDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(maxHeight * scale)
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.company_logo_official),
                contentDescription = logoDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(maxHeight * scale)
                    .padding((2f * scale).dp)
            )
        }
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
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            val isCompact = maxWidth < 400.dp
            val horizontalPad = if (isCompact) 10.dp else 12.dp
            val logoW = if (isCompact) 54.dp else 68.dp
            val logoH = if (isCompact) 36.dp else 44.dp
            val logoGap = if (isCompact) 8.dp else 10.dp

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPad, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BlackwormLogoMark(
                        maxWidth = logoW,
                        maxHeight = logoH
                    )

                    Spacer(modifier = Modifier.width(logoGap))

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        AutoFitSingleLineText(
                            text = stringResource(R.string.company_name_upper),
                            color = BrandCrimsonDark,
                            maxFontSize = 15.5.sp,
                            minFontSize = 5.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = if (isCompact) 0.sp else 0.15.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("header_company_name")
                        )
                        AutoFitSingleLineText(
                            text = stringResource(R.string.company_tagline),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxFontSize = 11.5.sp,
                            minFontSize = 5.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (onNotificationsClick != null) {
                        Spacer(modifier = Modifier.width(2.dp))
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
                                    modifier = Modifier.size(24.dp)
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
}

@Composable
fun UserIdentityHeader(
    fullName: String,
    role: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    employeeCode: String = "",
    syncBadge: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("user_profile_banner"),
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Line 1: Full width dedicated to Owner / User Name so it always stays on 1 clean line
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(BrandCrimson.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = BrandCrimsonDark,
                        modifier = Modifier.size(17.dp)
                    )
                }

                AutoFitSingleLineText(
                    text = fullName.ifBlank { "Owner" },
                    maxFontSize = 18.sp,
                    minFontSize = 7.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("header_owner_name")
                )
            }

            // Line 2: Role badge + Employee Code + Sync status chip neatly aligned below
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Surface(
                        color = BrandCrimson.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, BrandCrimson.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = role.ifBlank { "Owner" },
                            color = BrandCrimsonDark,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }

                    if (employeeCode.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = employeeCode,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                if (syncBadge != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    syncBadge()
                }
            }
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
    val isDark = isSystemInDarkTheme()
    val badgeBrush = if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                module.iconColor.copy(alpha = 0.28f),
                module.iconColor.copy(alpha = 0.14f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                module.badgeBgColor,
                module.iconColor.copy(alpha = 0.16f)
            )
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("tile_${module.id}"),
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = RoundedCornerShape(15.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, module.iconColor.copy(alpha = 0.24f)),
                modifier = Modifier.size(52.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(badgeBrush),
                    contentAlignment = Alignment.Center
                ) {
                    ModuleIcon(
                        module = module,
                        tint = module.iconColor,
                        size = 28.dp
                    )
                }
            }

            Spacer(modifier = Modifier.height(9.dp))

            Text(
                text = label,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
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
            imageVector = Icons.Rounded.Badge,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.ORDERS -> Icon(
            imageVector = Icons.Rounded.ShoppingBag,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.COLLECTIONS -> Icon(
            imageVector = Icons.Rounded.Payments,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.OUTSTANDING -> Icon(
            imageVector = Icons.Rounded.ReceiptLong,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.PRICE_LIST -> Icon(
            imageVector = Icons.Rounded.Sell,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.DEALER_MANAGEMENT -> Icon(
            imageVector = Icons.Rounded.Storefront,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.LOCATION_MAPPING -> Icon(
            imageVector = Icons.Rounded.PinDrop,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.TRAVELING -> Icon(
            imageVector = Icons.Rounded.TwoWheeler,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.SCHEMES -> Icon(
            imageVector = Icons.Rounded.Redeem,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.REPORTS -> BarChartGlyphIcon(
            tint = tint,
            modifier = Modifier.size(size)
        )
        DashboardModule.SETTINGS -> Icon(
            imageVector = Icons.Rounded.Tune,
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
            imageVector = Icons.Rounded.ShoppingBag,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        BottomNavTab.COLLECTIONS -> Icon(
            imageVector = Icons.Rounded.Payments,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        BottomNavTab.DEALER_MANAGEMENT -> Icon(
            imageVector = Icons.Rounded.Storefront,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
        BottomNavTab.TRAVELING -> Icon(
            imageVector = Icons.Rounded.TwoWheeler,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
    }
}
