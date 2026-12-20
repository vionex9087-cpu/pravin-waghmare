package com.example.util

import android.content.Context
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.example.data.CompanyProfileInfo
import com.example.data.QuarterSummary
import com.example.data.TargetSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TargetSheetPdfGenerator {

    private const val PAGE_WIDTH = 595 // A4 width in PostScript points (72 dpi)
    private const val PAGE_HEIGHT = 842 // A4 height in PostScript points

    suspend fun generatePdfFile(
        context: Context,
        sheet: TargetSheet,
        logoPath: String = "",
        companyProfile: CompanyProfileInfo = CompanyProfileInfo()
    ): File = withContext(Dispatchers.IO) {
        val pdfDir = File(context.cacheDir, "target_sheets").apply { mkdirs() }
        val safeOfficer = sheet.officerName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifEmpty { "Officer" }
        val safeYear = sheet.yearLabel.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val targetFile = File(pdfDir, "Target_Sheet_${safeOfficer}_$safeYear.pdf")

        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        val margin = 24f
        val contentWidth = PAGE_WIDTH - margin * 2

        val redPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C62828")
        }
        val darkTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9.0f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boldDarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#090D16")
            textSize = 9.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val blueValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D4ED8")
            textSize = 8.8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val centerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#090D16")
            textSize = 8.8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val boldCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#090D16")
            textSize = 8.8f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
        }
        val headerBgPaint = Paint().apply { color = Color.parseColor("#0F172A") }
        val quarterBgPaint = Paint().apply { color = Color.parseColor("#DCEBFF") }
        val altRowBgPaint = Paint().apply { color = Color.parseColor("#F8FAFC") }
        val bannerBgPaint = Paint().apply { color = Color.parseColor("#F1F5F9") }

        var y = 26f

        // 1. Company Header & Logo
        PdfLogoHelper.drawCompanyLogo(context, canvas, logoPath, 50f, y - 6f, 104f, 60f)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C62828")
            textSize = 15.8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val infoCenterX = 362f
        val infoLeft = 160f
        val infoWidth = PAGE_WIDTH - margin - infoLeft
        PdfExportHelper.drawFittedTextInBox(
            canvas = canvas,
            text = companyProfile.displayCompanyName,
            left = infoLeft,
            top = y,
            width = infoWidth,
            height = 18f,
            basePaint = titlePaint,
            horizontalPadding = 4f,
            minTextSize = 9.5f,
            centered = true
        )
        val subInfoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 7.6f
            textAlign = Paint.Align.CENTER
        }
        val infoLines = listOfNotNull(
            companyProfile.cinGstDisplayLine.takeIf { it.isNotBlank() },
            companyProfile.displayAddress.takeIf { it.isNotBlank() }?.let { "Address: $it" },
            companyProfile.contactDisplayLine.takeIf { it.isNotBlank() }
        )
        var subY = y + 26f
        infoLines.forEach { line ->
            canvas.drawText(line, infoCenterX, subY, subInfoPaint)
            subY += 10f
        }

        y += 58f
        canvas.drawLine(margin, y, PAGE_WIDTH - margin, y, redPaint.apply { strokeWidth = 1.4f })
        y += 8f

        // 2. Clean Centered Document Title Banner (no extra DOC REF / FY boxes)
        canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 24f, bannerBgPaint)
        canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 24f, borderPaint)
        val bannerTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 11.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        PdfExportHelper.drawFittedTextInBox(
            canvas = canvas,
            text = "TARGET & COLLECTION SHEET ${sheet.yearLabel}",
            left = margin,
            top = y,
            width = contentWidth,
            height = 24f,
            basePaint = bannerTitlePaint,
            minTextSize = 8.5f,
            centered = true
        )

        y += 30f

        // 3. Officer / Center / Year & Metrics 3x3 grid
        val col1W = contentWidth * 0.38f
        val col2W = contentWidth * 0.31f
        val col3W = contentWidth * 0.31f
        val infoRowH = 25f

        val infoRows = listOf(
            Triple(
                "Officer -" to sheet.officerName,
                "L.Y. Sale -" to "${formatDec(sheet.lySaleLakh)} LAKH",
                "L.Y. Coll. -" to "${formatDec(sheet.lyCollLakh)} LAKH"
            ),
            Triple(
                "Center (HQ) -" to sheet.centerHq,
                "Target -" to "${formatDec(sheet.computedTotalTargetLakh)} LAKH",
                "Curr. Outstd -" to "${formatDec(sheet.currOutstdLakh)} LAKH"
            ),
            Triple(
                "Year -" to sheet.yearLabel,
                "L.Y. Outstd -" to "${formatDec(sheet.lyOutstdLakh)} LAKH",
                "Coll. Target -" to "${formatPctNumber(sheet.collTargetPercent)} %"
            )
        )

        infoRows.forEach { (c1, c2, c3) ->
            val x1 = margin + col1W
            val x2 = x1 + col2W
            val x3 = PAGE_WIDTH - margin
            canvas.drawRect(margin, y, x1, y + infoRowH, borderPaint)
            canvas.drawRect(x1, y, x2, y + infoRowH, borderPaint)
            canvas.drawRect(x2, y, x3, y + infoRowH, borderPaint)

            val lblW1 = 68f
            val lblW2 = 64f
            val lblW3 = 68f
            PdfExportHelper.drawFittedTextInBox(canvas, c1.first, margin, y, lblW1, infoRowH, darkTextPaint, 5f, 7f)
            PdfExportHelper.drawFittedTextInBox(canvas, c1.second, margin + lblW1, y, col1W - lblW1, infoRowH, boldDarkPaint, 4f, 6.8f)

            PdfExportHelper.drawFittedTextInBox(canvas, c2.first, x1, y, lblW2, infoRowH, darkTextPaint, 5f, 7f)
            PdfExportHelper.drawFittedTextInBox(canvas, c2.second, x1 + lblW2, y, col2W - lblW2, infoRowH, boldDarkPaint, 4f, 6.8f)

            PdfExportHelper.drawFittedTextInBox(canvas, c3.first, x2, y, lblW3, infoRowH, darkTextPaint, 5f, 7f)
            PdfExportHelper.drawFittedTextInBox(canvas, c3.second, x2 + lblW3, y, col3W - lblW3, infoRowH, boldDarkPaint, 4f, 6.8f)

            y += infoRowH
        }

        y += 10f

        // 4. Monthly Table
        val colWidths = floatArrayOf(
            contentWidth * 0.06f,
            contentWidth * 0.16f,
            contentWidth * 0.14f,
            contentWidth * 0.14f,
            contentWidth * 0.11f,
            contentWidth * 0.15f,
            contentWidth * 0.13f,
            contentWidth * 0.11f
        )
        val headers = listOf(
            "SR.", "MONTH", "TARGET (LAKH)", "ACHIEVE (LAKH)",
            "% ACH.", "COLL. TARGET", "ACTUAL COLL.", "% COLL."
        )

        val tableHeaderH = 26f
        canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + tableHeaderH, headerBgPaint)
        val whiteHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 7.6f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        var xCursor = margin
        headers.forEachIndexed { idx, title ->
            PdfExportHelper.drawFittedTextInBox(
                canvas = canvas,
                text = title,
                left = xCursor,
                top = y,
                width = colWidths[idx],
                height = tableHeaderH,
                basePaint = whiteHeaderPaint,
                horizontalPadding = 2f,
                minTextSize = 5.8f,
                centered = true
            )
            xCursor += colWidths[idx]
        }
        y += tableHeaderH

        val rowH = 21.5f
        val months = sheet.months
        for (q in 0..3) {
            val slice = months.drop(q * 3).take(3)
            slice.forEachIndexed { idxInQuarter, entry ->
                drawTableRow(
                    canvas = canvas,
                    margin = margin,
                    y = y,
                    rowH = rowH,
                    colWidths = colWidths,
                    borderPaint = borderPaint,
                    bgPaint = if (idxInQuarter % 2 == 1) altRowBgPaint else null,
                    values = listOf(
                        entry.sr.toString(),
                        entry.monthName,
                        formatDec(entry.targetLakh),
                        entry.achieveLakh?.let { formatDec(it) } ?: "",
                        entry.achievementPercent?.let { "${formatOneDec(it)}%" } ?: "",
                        formatDec(entry.collectionLakh),
                        entry.actualCollLakh?.let { formatDec(it) } ?: "",
                        entry.collectionPercent?.let { "${formatOneDec(it)}%" } ?: ""
                    ),
                    textPaint = centerTextPaint,
                    bluePaint = blueValuePaint,
                    highlightIndices = setOf(3, 6)
                )
                y += rowH
            }

            val qs: QuarterSummary = sheet.quarterSummary(q)
            drawTableRow(
                canvas = canvas,
                margin = margin,
                y = y,
                rowH = rowH,
                colWidths = colWidths,
                borderPaint = borderPaint,
                bgPaint = quarterBgPaint,
                values = listOf(
                    "",
                    qs.label,
                    formatDec(qs.targetLakh),
                    if (qs.hasAchieve) formatDec(qs.achieveLakh) else "",
                    qs.achievementPercent?.let { "${formatOneDec(it)}%" } ?: "",
                    formatDec(qs.collectionLakh),
                    if (qs.hasActualColl) formatDec(qs.actualCollLakh) else "",
                    qs.collectionPercent?.let { "${formatOneDec(it)}%" } ?: ""
                ),
                textPaint = boldCenterPaint,
                bluePaint = blueValuePaint,
                highlightIndices = setOf(3, 6)
            )
            y += rowH
        }

        // Grand Total row
        val grandH = 26f
        canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + grandH, headerBgPaint)
        val grandValues = listOf(
            "",
            "GRAND TOTAL ${sheet.yearLabel}",
            formatDec(sheet.computedTotalTargetLakh),
            if (sheet.months.any { it.achieveLakh != null }) formatDec(sheet.computedTotalAchieveLakh) else "",
            sheet.grandAchievementPercent?.let { "${formatOneDec(it)}%" } ?: "",
            formatDec(sheet.computedTotalCollectionLakh),
            if (sheet.months.any { it.actualCollLakh != null }) formatDec(sheet.computedTotalActualCollLakh) else "",
            sheet.grandCollectionPercent?.let { "${formatOneDec(it)}%" } ?: ""
        )
        val whiteRowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8.4f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        xCursor = margin
        grandValues.forEachIndexed { idx, value ->
            PdfExportHelper.drawFittedTextInBox(
                canvas = canvas,
                text = value,
                left = xCursor,
                top = y,
                width = colWidths[idx],
                height = grandH,
                basePaint = whiteRowPaint,
                horizontalPadding = 2f,
                minTextSize = 6.0f,
                centered = true
            )
            xCursor += colWidths[idx]
        }

        y += grandH + 34f

        // 5. Signatures & Timestamp
        val sigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 8.8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            strokeWidth = 0.9f
            pathEffect = DashPathEffect(floatArrayOf(3f, 3f), 0f)
        }
        val leftSigCenter = margin + contentWidth * 0.25f
        val rightSigCenter = margin + contentWidth * 0.75f

        canvas.drawText("OFFICER SIGNATURE", leftSigCenter, y, sigPaint)
        canvas.drawText("MANAGING DIRECTOR / OWNER", rightSigCenter, y, sigPaint)

        y += 28f
        canvas.drawLine(leftSigCenter - 68f, y, leftSigCenter + 68f, y, dashPaint)
        canvas.drawLine(rightSigCenter - 68f, y, rightSigCenter + 68f, y, dashPaint)

        y += 24f
        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 7.6f
            textAlign = Paint.Align.RIGHT
        }
        val timestampText = SimpleDateFormat("dd/MM/yyyy hh:mm:ss a", Locale.getDefault()).format(Date())
        canvas.drawText("Date & Time: $timestampText", PAGE_WIDTH - margin, y, datePaint)

        document.finishPage(page)
        FileOutputStream(targetFile).use { out ->
            document.writeTo(out)
        }
        document.close()
        targetFile
    }

    suspend fun downloadPdf(
        context: Context,
        sheet: TargetSheet,
        logoPath: String = "",
        companyProfile: CompanyProfileInfo = CompanyProfileInfo()
    ): Pair<Uri, String> {
        val file = generatePdfFile(context, sheet, logoPath, companyProfile)
        val safeOfficer = sheet.officerName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifEmpty { "Officer" }
        val safeYear = sheet.yearLabel.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return PdfExportHelper.savePdfToDownloads(context, file, "Target_Sheet_${safeOfficer}_$safeYear.pdf")
    }

    suspend fun generateAndSharePdf(
        context: Context,
        sheet: TargetSheet,
        logoPath: String = "",
        companyProfile: CompanyProfileInfo = CompanyProfileInfo()
    ) {
        val file = generatePdfFile(context, sheet, logoPath, companyProfile)
        PdfExportHelper.sharePdfFile(
            context = context,
            pdfFile = file,
            subject = "Target & Collection Sheet ${sheet.yearLabel} - ${sheet.officerName}",
            chooserTitle = "Share Target Sheet PDF"
        )
    }

    private fun drawTableRow(
        canvas: android.graphics.Canvas,
        margin: Float,
        y: Float,
        rowH: Float,
        colWidths: FloatArray,
        borderPaint: Paint,
        bgPaint: Paint?,
        values: List<String>,
        textPaint: Paint,
        bluePaint: Paint,
        highlightIndices: Set<Int>
    ) {
        if (bgPaint != null) {
            canvas.drawRect(margin, y, margin + colWidths.sum(), y + rowH, bgPaint)
        }
        var x = margin
        values.forEachIndexed { idx, text ->
            canvas.drawRect(x, y, x + colWidths[idx], y + rowH, borderPaint)
            val paintToUse = if (idx in highlightIndices) bluePaint else textPaint
            PdfExportHelper.drawFittedTextInBox(
                canvas = canvas,
                text = text,
                left = x,
                top = y,
                width = colWidths[idx],
                height = rowH,
                basePaint = paintToUse,
                horizontalPadding = 2f,
                minTextSize = 6.0f,
                centered = true
            )
            x += colWidths[idx]
        }
    }

    fun formatDec(value: Double): String = String.format(Locale.US, "%.2f", value)
    fun formatOneDec(value: Double): String = String.format(Locale.US, "%.1f", value)
    fun formatPctNumber(value: Double): String {
        return if (value % 1.0 == 0.0) value.toInt().toString() else formatOneDec(value)
    }
}
