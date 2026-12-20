package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.AutoFitSingleLineText
import com.example.ui.components.ScaledFormPaperViewport
import com.example.ui.icons.CalendarMonth
import com.example.ui.theme.ReportsIndigo
import java.text.NumberFormat
import java.util.Locale

data class DailyOfficerTrackRow(
    val sr: Int,
    val officerName: String,
    val todaysRoute: String,
    val openKm: Int,
    val closeKm: Int,
    val totalKm: Int,
    val collectionRs: Double,
    val dailyExpenseRs: Double,
    val targetLakh: Double,
    val achieveLakh: Double,
    val backlogLakh: Double
)

private val TableBorderGray = Color(0xFF334155)
private val HeaderTextGray = Color(0xFF0F172A)
private val CellTextDark = Color(0xFF090D16)
private val MutedEmptyGray = Color(0xFF1E293B)
private val HeaderBgDefault = Color(0xFFF8FAFC)
private val TotalKmBg = Color(0xFFF5F3FF)
private val TotalKmFooterBg = Color(0xFFE0E7FF)
private val TotalKmText = Color(0xFF3730A3)
private val CollectionBg = Color(0xFFECFDF5)
private val CollectionFooterBg = Color(0xFFD1FAE5)
private val CollectionText = Color(0xFF065F46)
private val ExpenseBg = Color(0xFFFFF1F2)
private val ExpenseFooterBg = Color(0xFFFFE4E6)
private val ExpenseText = Color(0xFFBE123C)
private val AchieveBlueText = Color(0xFF1D4ED8)
private val AchieveFooterBg = Color(0xFFEFF6FF)
private val BacklogBg = Color(0xFFFFFBEB)
private val BacklogFooterBg = Color(0xFFFEF3C7)
private val BacklogBrownText = Color(0xFF92400E)

private const val REPORT_A4_MIN_HEIGHT_DP = 580f
private const val REPORT_FIT_WIDTH_DP = 1180f
private const val REPORT_MIN_ZOOM = 0.45f
private const val REPORT_MAX_ZOOM = 3.50f

private const val COL_SR_F = 68f
private const val COL_OFFICER_MIN_F = 360f
private const val COL_ROUTE_MIN_F = 340f
private const val COL_OPEN_KM_F = 136f
private const val COL_CLOSE_KM_F = 140f
private const val COL_TOTAL_KM_F = 136f
private const val COL_COLLECTION_F = 186f
private const val COL_EXPENSE_F = 190f
private const val COL_TARGET_F = 158f
private const val COL_ACHIEVE_F = 158f
private const val COL_BACKLOG_F = 158f
private const val TABLE_HORIZONTAL_CHROME_F = 32f

@Composable
fun AllOfficerDailyTrackReportCard(
    formattedDate: String,
    rows: List<DailyOfficerTrackRow>,
    onDateClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalKmSum = rows.sumOf { it.totalKm }
    val totalCollectionSum = rows.sumOf { it.collectionRs }
    val totalExpenseSum = rows.sumOf { it.dailyExpenseRs }
    val totalTargetSum = rows.sumOf { it.targetLakh }
    val totalAchieveSum = rows.sumOf { it.achieveLakh }
    val totalBacklogSum = rows.sumOf { it.backlogLakh }

    // Dynamically size Officer Name & Today's Route boxes with doubled width so every entry fits clearly on ONE single line
    val dynamicColOfficerF = remember(rows) {
        val maxLen = rows.maxOfOrNull { it.officerName.trim().length } ?: 0
        val needed = 52f + maxLen * 15.5f
        needed.coerceIn(COL_OFFICER_MIN_F, 620f)
    }
    val dynamicColRouteF = remember(rows) {
        val defaultEmptyLen = "माहिती भरलेली नाही".length
        val maxLen = rows.maxOfOrNull {
            val txt = it.todaysRoute.trim()
            if (txt.isEmpty()) defaultEmptyLen else txt.length
        } ?: defaultEmptyLen
        val needed = 56f + maxLen * 15.2f
        needed.coerceIn(COL_ROUTE_MIN_F, 780f)
    }
    val dynamicBaseWidthDp = remember(dynamicColOfficerF, dynamicColRouteF) {
        COL_SR_F + dynamicColOfficerF + dynamicColRouteF +
            COL_OPEN_KM_F + COL_CLOSE_KM_F + COL_TOTAL_KM_F +
            COL_COLLECTION_F + COL_EXPENSE_F +
            COL_TARGET_F + COL_ACHIEVE_F + COL_BACKLOG_F +
            TABLE_HORIZONTAL_CHROME_F
    }

    var userZoom by rememberSaveable { mutableFloatStateOf(1.0f) }
    val horizontalScrollState = rememberScrollState()
    val verticalScrollState = rememberScrollState()

    Column(
        modifier = modifier.fillMaxWidth()
    ) {
        // Responsive A4 Paper Viewport with Direct Pinch-to-Zoom
        ScaledFormPaperViewport(
            baseWidthDp = dynamicBaseWidthDp,
            fitWidthDp = REPORT_FIT_WIDTH_DP,
            userZoom = userZoom,
            minZoom = REPORT_MIN_ZOOM,
            maxZoom = REPORT_MAX_ZOOM,
            onZoomChange = { userZoom = it },
            horizontalScroll = horizontalScrollState,
            verticalScroll = verticalScrollState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("all_officer_daily_track_card")
        ) { s, sdp, ssp ->
            val colSrW = sdp(COL_SR_F)
            val colOfficerW = sdp(dynamicColOfficerF)
            val colRouteW = sdp(dynamicColRouteF)
            val colOpenKmW = sdp(COL_OPEN_KM_F)
            val colCloseKmW = sdp(COL_CLOSE_KM_F)
            val colTotalKmW = sdp(COL_TOTAL_KM_F)
            val colCollectionW = sdp(COL_COLLECTION_F)
            val colExpenseW = sdp(COL_EXPENSE_F)
            val colTargetW = sdp(COL_TARGET_F)
            val colAchieveW = sdp(COL_ACHIEVE_F)
            val colBacklogW = sdp(COL_BACKLOG_F)
            val borderW = (1.1f * s).coerceAtLeast(0.9f).dp
            val dividerW = (0.9f * s).coerceAtLeast(0.75f).dp

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = sdp(REPORT_A4_MIN_HEIGHT_DP))
                    .padding(horizontal = sdp(4f), vertical = sdp(6f)),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "ALL OFFICER DAILY TRACK REPORT",
                        fontSize = ssp(24f),
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF090D16),
                        letterSpacing = 0.5.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reports_daily_track_title")
                    )
                    Spacer(modifier = Modifier.height(sdp(8f)))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable(onClick = onDateClick)
                                .padding(horizontal = sdp(10f), vertical = sdp(5f))
                                .testTag("reports_date_badge")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarMonth,
                                contentDescription = "Select Date",
                                tint = Color(0xFF4338CA),
                                modifier = Modifier.size(sdp(22f))
                            )
                            Spacer(modifier = Modifier.width(sdp(6f)))
                            Text(
                                text = "Date: $formattedDate",
                                fontSize = ssp(17f),
                                fontWeight = FontWeight.Bold,
                                color = HeaderTextGray
                            )
                        }
                        Spacer(modifier = Modifier.width(sdp(20f)))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SheetGridMiniIcon(modifier = Modifier.size(sdp(22f)))
                            Spacer(modifier = Modifier.width(sdp(6f)))
                            Text(
                                text = "Sheet: Daily Summary",
                                fontSize = ssp(17f),
                                fontWeight = FontWeight.Bold,
                                color = HeaderTextGray
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(sdp(12f)))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(borderW, TableBorderGray)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Table Header Row (all 11 columns crisp & bold on clean A4 sheet)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .background(HeaderBgDefault)
                            ) {
                                TrackA4Cell("SR.", colSrW, dividerW, ssp, isHeader = true, align = TextAlign.Center, scale = s)
                                TrackA4Cell("OFFICER NAME", colOfficerW, dividerW, ssp, isHeader = true, align = TextAlign.Start, scale = s)
                                TrackA4Cell("TODAY'S ROUTE", colRouteW, dividerW, ssp, isHeader = true, align = TextAlign.Start, scale = s)
                                TrackA4Cell("OPEN KM", colOpenKmW, dividerW, ssp, isHeader = true, align = TextAlign.Center, scale = s)
                                TrackA4Cell("CLOSE KM", colCloseKmW, dividerW, ssp, isHeader = true, align = TextAlign.Center, scale = s)
                                TrackA4Cell("TOTAL KM", colTotalKmW, dividerW, ssp, isHeader = true, align = TextAlign.Center, bgColor = TotalKmBg, textColor = TotalKmText, scale = s)
                                TrackA4Cell("COLLECTION (₹)", colCollectionW, dividerW, ssp, isHeader = true, align = TextAlign.Center, bgColor = CollectionBg, textColor = CollectionText, scale = s)
                                TrackA4Cell("DAILY EXPENSE (₹)", colExpenseW, dividerW, ssp, isHeader = true, align = TextAlign.Center, bgColor = ExpenseBg, textColor = ExpenseText, scale = s)
                                TrackA4Cell("TARGET (LAKH)", colTargetW, dividerW, ssp, isHeader = true, align = TextAlign.Center, scale = s)
                                TrackA4Cell("ACHIEVE (LAKH)", colAchieveW, dividerW, ssp, isHeader = true, align = TextAlign.Center, textColor = AchieveBlueText, scale = s)
                                TrackA4Cell("BACKLOG (LAKH)", colBacklogW, dividerW, ssp, isHeader = true, align = TextAlign.Center, bgColor = BacklogBg, textColor = BacklogBrownText, showRightDivider = false, scale = s)
                            }
                            HorizontalDivider(thickness = borderW, color = TableBorderGray)

                            if (rows.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = sdp(22f), horizontal = sdp(14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "No officers matched the current filter.",
                                        fontSize = ssp(19f),
                                        color = MutedEmptyGray,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                HorizontalDivider(thickness = dividerW, color = TableBorderGray)
                            } else {
                                rows.forEach { row ->
                                    val hasRoute = row.todaysRoute.isNotBlank()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(IntrinsicSize.Min)
                                            .background(Color.White)
                                    ) {
                                        TrackA4Cell("${row.sr}", colSrW, dividerW, ssp, align = TextAlign.Center, textColor = CellTextDark, fontWeight = FontWeight.Bold, scale = s)
                                        TrackA4Cell(
                                            text = row.officerName,
                                            width = colOfficerW,
                                            dividerW = dividerW,
                                            ssp = ssp,
                                            align = TextAlign.Start,
                                            textColor = CellTextDark,
                                            fontWeight = FontWeight.ExtraBold,
                                            scale = s
                                        )
                                        TrackA4Cell(
                                            text = if (hasRoute) row.todaysRoute else "माहिती भरलेली नाही",
                                            width = colRouteW,
                                            dividerW = dividerW,
                                            ssp = ssp,
                                            align = TextAlign.Start,
                                            textColor = if (hasRoute) CellTextDark else MutedEmptyGray,
                                            fontWeight = if (hasRoute) FontWeight.Bold else FontWeight.SemiBold,
                                            scale = s
                                        )
                                        TrackA4Cell("${row.openKm}", colOpenKmW, dividerW, ssp, align = TextAlign.Center, textColor = CellTextDark, fontWeight = FontWeight.Bold, scale = s)
                                        TrackA4Cell("${row.closeKm}", colCloseKmW, dividerW, ssp, align = TextAlign.Center, textColor = CellTextDark, fontWeight = FontWeight.Bold, scale = s)
                                        TrackA4Cell("${row.totalKm}", colTotalKmW, dividerW, ssp, align = TextAlign.Center, bgColor = TotalKmBg, textColor = TotalKmText, fontWeight = FontWeight.ExtraBold, scale = s)
                                        TrackA4Cell(formatWholeRupees(row.collectionRs), colCollectionW, dividerW, ssp, align = TextAlign.Center, bgColor = CollectionBg, textColor = CollectionText, fontWeight = FontWeight.ExtraBold, scale = s)
                                        TrackA4Cell(formatWholeRupees(row.dailyExpenseRs), colExpenseW, dividerW, ssp, align = TextAlign.Center, bgColor = ExpenseBg, textColor = ExpenseText, fontWeight = FontWeight.ExtraBold, scale = s)
                                        TrackA4Cell(formatLakh(row.targetLakh), colTargetW, dividerW, ssp, align = TextAlign.Center, textColor = CellTextDark, fontWeight = FontWeight.Bold, scale = s)
                                        TrackA4Cell(formatLakh(row.achieveLakh), colAchieveW, dividerW, ssp, align = TextAlign.Center, textColor = AchieveBlueText, fontWeight = FontWeight.ExtraBold, scale = s)
                                        TrackA4Cell(formatLakh(row.backlogLakh), colBacklogW, dividerW, ssp, align = TextAlign.Center, bgColor = BacklogBg, textColor = BacklogBrownText, fontWeight = FontWeight.ExtraBold, showRightDivider = false, scale = s)
                                    }
                                    HorizontalDivider(thickness = dividerW, color = TableBorderGray)
                                }
                            }

                            // Total Summary Footer Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .background(HeaderBgDefault)
                                    .testTag("reports_total_summary_row")
                            ) {
                                TrackA4Cell(
                                    text = "TOTAL SUMMARY",
                                    width = colSrW + colOfficerW + colRouteW,
                                    dividerW = dividerW,
                                    ssp = ssp,
                                    align = TextAlign.Start,
                                    bgColor = HeaderBgDefault,
                                    textColor = CellTextDark,
                                    fontWeight = FontWeight.ExtraBold,
                                    scale = s
                                )
                                TrackA4Cell("-", colOpenKmW, dividerW, ssp, align = TextAlign.Center, bgColor = HeaderBgDefault, textColor = MutedEmptyGray, fontWeight = FontWeight.Bold, scale = s)
                                TrackA4Cell("-", colCloseKmW, dividerW, ssp, align = TextAlign.Center, bgColor = HeaderBgDefault, textColor = MutedEmptyGray, fontWeight = FontWeight.Bold, scale = s)
                                TrackA4Cell("$totalKmSum", colTotalKmW, dividerW, ssp, align = TextAlign.Center, bgColor = TotalKmFooterBg, textColor = TotalKmText, fontWeight = FontWeight.ExtraBold, scale = s)
                                TrackA4Cell(formatWholeRupees(totalCollectionSum), colCollectionW, dividerW, ssp, align = TextAlign.Center, bgColor = CollectionFooterBg, textColor = CollectionText, fontWeight = FontWeight.ExtraBold, scale = s)
                                TrackA4Cell(formatWholeRupees(totalExpenseSum), colExpenseW, dividerW, ssp, align = TextAlign.Center, bgColor = ExpenseFooterBg, textColor = ExpenseText, fontWeight = FontWeight.ExtraBold, scale = s)
                                TrackA4Cell(formatLakh(totalTargetSum), colTargetW, dividerW, ssp, align = TextAlign.Center, bgColor = HeaderBgDefault, textColor = CellTextDark, fontWeight = FontWeight.ExtraBold, scale = s)
                                TrackA4Cell(formatLakh(totalAchieveSum), colAchieveW, dividerW, ssp, align = TextAlign.Center, bgColor = AchieveFooterBg, textColor = AchieveBlueText, fontWeight = FontWeight.ExtraBold, scale = s)
                                TrackA4Cell(formatLakh(totalBacklogSum), colBacklogW, dividerW, ssp, align = TextAlign.Center, bgColor = BacklogFooterBg, textColor = BacklogBrownText, fontWeight = FontWeight.ExtraBold, showRightDivider = false, scale = s)
                            }
                        }
                    }
                }

                // Bottom A4 Signatures Footer
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(sdp(24f)))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = sdp(10f), vertical = sdp(6f)),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        SignatureBlock(label = "ADMIN SIGNATURE", width = sdp(220f), dividerW = dividerW, fontSize = ssp(15.5f), spaceAfterLine = sdp(6f))
                        SignatureBlock(label = "OWNER SIGNATURE", width = sdp(220f), dividerW = dividerW, fontSize = ssp(15.5f), spaceAfterLine = sdp(6f))
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackA4Cell(
    text: String,
    width: Dp,
    dividerW: Dp,
    ssp: (Float) -> TextUnit,
    scale: Float,
    isHeader: Boolean = false,
    align: TextAlign = TextAlign.Center,
    bgColor: Color = Color.Transparent,
    textColor: Color = HeaderTextGray,
    fontWeight: FontWeight = if (isHeader) FontWeight.ExtraBold else FontWeight.Bold,
    showRightDivider: Boolean = true
) {
    Row(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .then(if (bgColor != Color.Transparent) Modifier.background(bgColor) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = (8f * scale).dp, vertical = ((if (isHeader) 12f else 11f) * scale).dp),
            contentAlignment = when (align) {
                TextAlign.Start -> Alignment.CenterStart
                TextAlign.End -> Alignment.CenterEnd
                else -> Alignment.Center
            }
        ) {
            Text(
                text = text,
                fontSize = ssp(if (isHeader) 20.5f else 24.0f),
                lineHeight = ssp(if (isHeader) 24.5f else 28.5f),
                fontWeight = fontWeight,
                color = textColor,
                textAlign = align,
                maxLines = if (isHeader) 2 else 1,
                softWrap = isHeader,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (showRightDivider) {
            Box(
                modifier = Modifier
                    .width(dividerW)
                    .fillMaxHeight()
                    .background(TableBorderGray)
            )
        }
    }
}

@Composable
private fun SignatureBlock(
    label: String,
    width: Dp,
    dividerW: Dp,
    fontSize: TextUnit,
    spaceAfterLine: Dp
) {
    Column(
        modifier = Modifier.width(width),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HorizontalDivider(thickness = dividerW, color = MutedEmptyGray)
        Spacer(modifier = Modifier.height(spaceAfterLine))
        Text(
            text = label,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            color = HeaderTextGray,
            letterSpacing = 0.3.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SheetGridMiniIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val green = Color(0xFF16A34A)
        val stroke = Stroke(width = size.minDimension * 0.1f)
        drawRoundRect(
            color = green,
            topLeft = Offset(size.width * 0.08f, size.height * 0.08f),
            size = Size(size.width * 0.84f, size.height * 0.84f),
            cornerRadius = CornerRadius(size.minDimension * 0.14f),
            style = stroke
        )
        drawLine(
            color = green,
            start = Offset(size.width * 0.08f, size.height * 0.38f),
            end = Offset(size.width * 0.92f, size.height * 0.38f),
            strokeWidth = size.minDimension * 0.09f
        )
        drawLine(
            color = green,
            start = Offset(size.width * 0.08f, size.height * 0.66f),
            end = Offset(size.width * 0.92f, size.height * 0.66f),
            strokeWidth = size.minDimension * 0.09f
        )
        drawLine(
            color = green,
            start = Offset(size.width * 0.42f, size.height * 0.08f),
            end = Offset(size.width * 0.42f, size.height * 0.92f),
            strokeWidth = size.minDimension * 0.09f
        )
    }
}

private fun formatWholeRupees(amount: Double): String {
    val rounded = amount.toLong()
    val formatted = runCatching {
        NumberFormat.getIntegerInstance(Locale("en", "IN")).format(rounded)
    }.getOrElse { rounded.toString() }
    return "₹$formatted"
}

private fun formatLakh(value: Double): String = String.format(Locale.US, "%.2f", value)
