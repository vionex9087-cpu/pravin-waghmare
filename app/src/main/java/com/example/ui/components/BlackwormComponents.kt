package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import com.example.ui.icons.Badge
import com.example.ui.icons.Payments
import com.example.ui.icons.PinDrop
import com.example.ui.icons.ReceiptLong
import com.example.ui.icons.Redeem
import com.example.ui.icons.Sell
import com.example.ui.icons.ShoppingBag
import com.example.ui.icons.Storefront
import com.example.ui.icons.Tune
import com.example.ui.icons.TwoWheeler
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
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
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
import com.example.data.CompanyProfileInfo
import com.example.ui.model.BottomNavTab
import com.example.ui.model.DashboardModule
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.BrandCrimsonDark
import com.example.util.PhotoStorageHelper
import kotlinx.coroutines.launch

val LocalCompanyLogoPath = staticCompositionLocalOf { "" }
val LocalCompanyProfile = staticCompositionLocalOf { CompanyProfileInfo() }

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
    style: TextStyle = LocalTextStyle.current,
    textModifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val resolvedColor = if (color != Color.Unspecified) color else style.color
    val baseStyle = style.copy(
        color = resolvedColor,
        fontWeight = fontWeight ?: style.fontWeight,
        letterSpacing = if (letterSpacing != TextUnit.Unspecified) letterSpacing else style.letterSpacing
    )

    var availableWidthPx by remember { mutableIntStateOf(0) }

    Box(
        modifier = modifier.onSizeChanged { availableWidthPx = it.width },
        contentAlignment = if (textAlign == TextAlign.Center) Alignment.Center else Alignment.CenterStart
    ) {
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
            modifier = (if (textAlign == TextAlign.Center) Modifier.fillMaxWidth() else Modifier).then(textModifier)
        )
    }
}

@Composable
fun AutoFitSingleLineAnnotatedText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    maxFontSize: TextUnit = 16.sp,
    minFontSize: TextUnit = 6.5.sp,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign = TextAlign.Start,
    style: TextStyle = LocalTextStyle.current
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val resolvedColor = if (color != Color.Unspecified) color else style.color
    val baseStyle = style.copy(
        color = resolvedColor,
        fontWeight = fontWeight ?: style.fontWeight
    )

    var availableWidthPx by remember { mutableIntStateOf(0) }

    Box(
        modifier = modifier.onSizeChanged { availableWidthPx = it.width },
        contentAlignment = if (textAlign == TextAlign.Center) Alignment.Center else Alignment.CenterStart
    ) {
        val maxSp = maxFontSize.value
        val minSp = minFontSize.value.coerceAtMost(maxSp)

        val fittedScale = remember(
            text,
            availableWidthPx,
            density.fontScale,
            density.density,
            maxSp,
            minSp,
            baseStyle
        ) {
            if (text.isEmpty() || availableWidthPx <= 0 || maxSp <= 0f) {
                1f
            } else {
                val maxResult = textMeasurer.measure(
                    text = text,
                    style = baseStyle.copy(fontSize = maxSp.sp),
                    maxLines = 1,
                    softWrap = false,
                    constraints = Constraints(maxWidth = Int.MAX_VALUE)
                )
                if (maxResult.size.width <= availableWidthPx) {
                    1f
                } else {
                    (availableWidthPx.toFloat() / maxResult.size.width.toFloat().coerceAtLeast(1f))
                        .coerceIn(minSp / maxSp, 1f)
                }
            }
        }

        val scaledAnnotated = remember(text, fittedScale) {
            if (fittedScale >= 0.999f) {
                text
            } else {
                buildAnnotatedString {
                    append(text.text)
                    text.spanStyles.forEach { span ->
                        val nextSize = if (span.item.fontSize != TextUnit.Unspecified) {
                            (span.item.fontSize.value * fittedScale).sp
                        } else {
                            TextUnit.Unspecified
                        }
                        addStyle(span.item.copy(fontSize = nextSize), span.start, span.end)
                    }
                }
            }
        }

        val targetFontSp = (maxSp * fittedScale).coerceAtLeast(minSp)
        Text(
            text = scaledAnnotated,
            style = baseStyle.copy(
                fontSize = targetFontSp.sp,
                lineHeight = (targetFontSp * 1.2f).sp
            ),
            textAlign = textAlign,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip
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
    val context = LocalContext.current
    val logoDescription = stringResource(R.string.cd_company_logo)
    val resolvedLogoPath = logoPathOverride ?: LocalCompanyLogoPath.current
    val customBitmap = remember(resolvedLogoPath) {
        PhotoStorageHelper.decodeScaledBitmap(resolvedLogoPath, 1200)
    }
    val officialBitmap = remember(customBitmap) {
        if (customBitmap == null) {
            runCatching {
                BitmapFactory.decodeResource(
                    context.resources,
                    R.drawable.company_logo_official,
                    BitmapFactory.Options().apply { inScaled = false }
                )
            }.getOrNull()
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .size(width = maxWidth * scale, height = maxHeight * scale)
            .semantics(mergeDescendants = true) {
                contentDescription = logoDescription
            },
        contentAlignment = Alignment.Center
    ) {
        val displayBitmap = customBitmap ?: officialBitmap
        if (displayBitmap != null) {
            Image(
                bitmap = displayBitmap.asImageBitmap(),
                contentDescription = logoDescription,
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.company_logo_official),
                contentDescription = logoDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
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
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            val isCompact = maxWidth < 400.dp
            val horizontalPad = if (isCompact) 12.dp else 16.dp
            val logoW = if (isCompact) 58.dp else 72.dp
            val logoH = if (isCompact) 38.dp else 48.dp
            val logoGap = if (isCompact) 10.dp else 12.dp

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPad, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BlackwormLogoMark(
                        maxWidth = logoW,
                        maxHeight = logoH
                    )

                    Spacer(modifier = Modifier.width(logoGap))

                    val companyProfile = LocalCompanyProfile.current
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        AutoFitSingleLineText(
                            text = companyProfile.displayCompanyName,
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
                            text = companyProfile.displayTagline,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxFontSize = 11.5.sp,
                            minFontSize = 7.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (onNotificationsClick != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        val badgeLabel = if (unreadNotificationCount > 99) "99+" else unreadNotificationCount.toString()
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(bounded = false, radius = 24.dp),
                                    onClick = onNotificationsClick
                                )
                                .testTag("dashboard_notifications_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Notifications,
                                        contentDescription = stringResource(R.string.cd_notifications),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            if (unreadNotificationCount > 0) {
                                Surface(
                                    shape = CircleShape,
                                    color = BrandCrimson,
                                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surface),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 1.dp, end = 1.dp)
                                        .height(18.dp)
                                        .widthIn(min = 18.dp)
                                        .testTag("dashboard_notifications_badge")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = badgeLabel,
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            lineHeight = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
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
    @Suppress("UNUSED_PARAMETER") employeeCode: String = "",
    syncBadge: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("user_profile_banner"),
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = Color.Transparent,
        border = null,
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (syncBadge == null) {
                Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            } else {
                Arrangement.spacedBy(8.dp)
            }
        ) {
            Row(
                modifier = if (syncBadge == null) Modifier.fillMaxWidth() else Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (syncBadge == null) {
                    Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                } else {
                    Arrangement.spacedBy(8.dp)
                }
            ) {
                AutoFitSingleLineText(
                    text = fullName.ifBlank { "Owner" },
                    maxFontSize = 16.sp,
                    minFontSize = 6.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f, fill = false),
                    textModifier = Modifier.testTag("header_owner_name")
                )

                Surface(
                    color = BrandCrimson.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, BrandCrimson.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .widthIn(max = 135.dp)
                        .testTag("header_owner_role")
                ) {
                    Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                        AutoFitSingleLineText(
                            text = role.ifBlank { "Owner" },
                            color = BrandCrimsonDark,
                            maxFontSize = 11.5.sp,
                            minFontSize = 7.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (syncBadge != null) {
                syncBadge()
            }
        }
    }
}

@Composable
fun DashboardTileCard(
    module: DashboardModule,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
    tileHeight: Dp = 108.dp
) {
    val label = stringResource(module.titleRes)
    DashboardCustomTileCard(
        tileId = module.id,
        label = label,
        iconColor = module.iconColor,
        onClick = onClick,
        modifier = modifier,
        index = index,
        tileHeight = tileHeight
    ) { iconSize ->
        ModuleIcon(
            module = module,
            tint = module.iconColor,
            size = iconSize
        )
    }
}

@Composable
fun DashboardCustomTileCard(
    tileId: String,
    label: String,
    iconColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
    tileHeight: Dp = 108.dp,
    iconContent: @Composable (iconSize: Dp) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = 0.6f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "tilePressScale"
    )
    val entranceProgress = remember(tileId) { Animatable(0.9f) }
    val entranceAlpha = remember(tileId) { Animatable(0f) }
    LaunchedEffect(tileId) {
        val delayMs = (index.coerceIn(0, 14) * 14L)
        if (delayMs > 0L) {
            kotlinx.coroutines.delay(delayMs)
        }
        kotlinx.coroutines.coroutineScope {
            launch {
                entranceAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium)
                )
            }
            launch {
                entranceProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.7f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
        }
    }

    val extraProgress = ((tileHeight.value - 104f) / 56f).coerceIn(0f, 1f)
    val iconSize = (32f + 6f * extraProgress).dp
    val iconLabelGap = (8f + 3f * extraProgress).dp
    val verticalPad = (10f + 4f * extraProgress).dp

    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    var textWidthPx by remember { mutableIntStateOf(0) }
    val maxLabelSp = 12.2f + 1.3f * extraProgress
    val minLabelSp = 8.2f
    val labelBaseStyle = MaterialTheme.typography.labelLarge.copy(
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface
    )
    val fittedLabelSp = remember(
        label,
        textWidthPx,
        density.fontScale,
        density.density,
        maxLabelSp,
        labelBaseStyle
    ) {
        if (textWidthPx <= 0 || label.isBlank()) {
            maxLabelSp
        } else {
            val words = label.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            var best = minLabelSp
            var low = minLabelSp
            var high = maxLabelSp
            repeat(12) {
                val mid = (low + high) / 2f
                val candidateStyle = labelBaseStyle.copy(
                    fontSize = mid.sp,
                    lineHeight = (mid * 1.2f).sp
                )
                val allWordsFitSingleLine = words.all { word ->
                    textMeasurer.measure(
                        text = AnnotatedString(word),
                        style = candidateStyle,
                        maxLines = 1,
                        softWrap = false,
                        constraints = Constraints(maxWidth = Int.MAX_VALUE)
                    ).size.width <= textWidthPx
                }
                val layoutResult = textMeasurer.measure(
                    text = AnnotatedString(label),
                    style = candidateStyle,
                    maxLines = 2,
                    constraints = Constraints(maxWidth = textWidthPx)
                )
                val fitsCleanly = allWordsFitSingleLine &&
                    !layoutResult.hasVisualOverflow &&
                    layoutResult.lineCount <= 2
                if (fitsCleanly) {
                    best = mid
                    low = mid
                } else {
                    high = mid
                }
            }
            best
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                val combinedScale = pressScale * entranceProgress.value
                scaleX = combinedScale
                scaleY = combinedScale
                alpha = entranceAlpha.value
            }
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = iconColor),
                onClick = onClick
            )
            .testTag("tile_${tileId}"),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        border = null,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = tileHeight)
                .padding(horizontal = 6.dp, vertical = verticalPad),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            iconContent(iconSize)

            Spacer(modifier = Modifier.height(iconLabelGap))

            Text(
                text = label,
                style = labelBaseStyle.copy(
                    fontSize = fittedLabelSp.sp,
                    lineHeight = (fittedLabelSp * 1.2f).sp
                ),
                maxLines = 2,
                overflow = TextOverflow.Clip,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { textWidthPx = it.width }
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
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 4.dp
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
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
                                    if (isSelected) BrandCrimson.copy(alpha = 0.12f)
                                    else Color.Transparent
                                )
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            BottomTabIcon(tab = tab, tint = tint, size = 21.dp)
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        AutoFitSingleLineText(
                            text = shortLabel,
                            maxFontSize = 11.sp,
                            minFontSize = 7.5.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = tint,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp)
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
