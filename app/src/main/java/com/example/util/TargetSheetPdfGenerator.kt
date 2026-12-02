package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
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

    suspend fun generateAndSharePdf(context: Context, sheet: TargetSheet, logoPath: String = "") {
        val file = withContext(Dispatchers.IO) {
            val pdfDir = File(context.cacheDir, "target_sheets").apply { mkdirs() }
            val safeOfficer = sheet.officerName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifEmpty { "Officer" }
            val safeYear = sheet.yearLabel.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val targetFile = File(pdfDir, "Target_Sheet_${safeOfficer}_$safeYear.pdf")

            val document = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas

            val margin = 28f
            val contentWidth = PAGE_WIDTH - margin * 2

            val redPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#C62828")
            }
            val greenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#16A34A")
            }
            val orangePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F59E0B")
            }
            val darkTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 9f
            }
            val boldDarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 9f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val blueValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1D4ED8")
                textSize = 8.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val centerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 8.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val boldCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 8.5f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }
            val headerBgPaint = Paint().apply { color = Color.parseColor("#0F172A") }
            val quarterBgPaint = Paint().apply { color = Color.parseColor("#EFF6FF") }
            val bannerBgPaint = Paint().apply { color = Color.parseColor("#F8FAFC") }

            var y = 30f

            // 1. Company Header & Logo
            PdfLogoHelper.drawCompanyLogo(canvas, logoPath, 88f, y - 4f, 66f, 48f)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#C62828")
                textSize = 15.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val infoCenterX = 360f
            canvas.drawText("BLACKWORM AGRITECH PVT LTD", infoCenterX, y + 14f, titlePaint)
            val subInfoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 7.5f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("CIN: U01409PN2022PTC217246   •   GST No.: 27AALCB3069J1ZC", infoCenterX, y + 26f, subInfoPaint)
            canvas.drawText("Address: Gat No. 17, Vijaynagar (Mhaisal), Tal. Miraj, Dist. Sangli – 416409", infoCenterX, y + 36f, subInfoPaint)
            canvas.drawText("+91 7798716201      •      blackwormagritechpvtltd@gmail.com", infoCenterX, y + 46f, subInfoPaint)

            y += 58f
            canvas.drawLine(margin, y, PAGE_WIDTH - margin, y, redPaint.apply { strokeWidth = 1.4f })
            y += 8f

            // 2. Document Title Banner
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 24f, bannerBgPaint)
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 24f, borderPaint)
            val docRefPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 7.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText("DOC REF: ${sheet.docRef}", margin + 8f, y + 15f, docRefPaint)
            val bannerTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 10.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("TARGET & COLLECTION SHEET ${sheet.yearLabel}", PAGE_WIDTH / 2f, y + 15.5f, bannerTitlePaint)

            val fyBoxLeft = PAGE_WIDTH - margin - 68f
            canvas.drawRect(fyBoxLeft, y + 4f, PAGE_WIDTH - margin - 6f, y + 20f, borderPaint)
            val fyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 7.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("FY ${sheet.yearLabel}", fyBoxLeft + 31f, y + 14.5f, fyPaint)

            y += 30f

            // 3. Officer / Center / Year & Metrics 3x3 grid
            val col1W = contentWidth * 0.38f
            val col2W = contentWidth * 0.31f
            val col3W = contentWidth * 0.31f
            val infoRowH = 24f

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
                canvas.drawRect(margin, y, margin + col1W, y + infoRowH, borderPaint)
                canvas.drawRect(margin + col1W, y, margin + col1W + col2W, y + infoRowH, borderPaint)
                canvas.drawRect(margin + col1W + col2W, y, PAGE_WIDTH - margin, y + infoRowH, borderPaint)

                canvas.drawText(c1.first, margin + 6f, y + 15f, darkTextPaint)
                canvas.drawText(c1.second.take(28), margin + 72f, y + 15f, boldDarkPaint)

                canvas.drawText(c2.first, margin + col1W + 6f, y + 15f, darkTextPaint)
                canvas.drawText(c2.second, margin + col1W + 64f, y + 15f, boldDarkPaint)

                canvas.drawText(c3.first, margin + col1W + col2W + 6f, y + 15f, darkTextPaint)
                canvas.drawText(c3.second, margin + col1W + col2W + 66f, y + 15f, boldDarkPaint)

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
                "% ACH.", "COLLECTION (LAKH)", "ACTUAL COLL.", "% COLL."
            )

            val tableHeaderH = 26f
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + tableHeaderH, headerBgPaint)
            val whiteHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 7.2f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            var xCursor = margin
            headers.forEachIndexed { idx, title ->
                canvas.drawText(title, xCursor + colWidths[idx] / 2f, y + 16f, whiteHeaderPaint)
                xCursor += colWidths[idx]
            }
            y += tableHeaderH

            val rowH = 21f
            val months = sheet.months
            for (q in 0..3) {
                val slice = months.drop(q * 3).take(3)
                slice.forEach { entry ->
                    drawTableRow(
                        canvas = canvas,
                        margin = margin,
                        y = y,
                        rowH = rowH,
                        colWidths = colWidths,
                        borderPaint = borderPaint,
                        bgPaint = null,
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
                textSize = 8f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            xCursor = margin
            grandValues.forEachIndexed { idx, value ->
                val textY = y + 16f
                whiteRowPaint.textSize = if (idx == 1) 7.3f else 8.2f
                canvas.drawText(value, xCursor + colWidths[idx] / 2f, textY, whiteRowPaint)
                xCursor += colWidths[idx]
            }

            y += grandH + 34f

            // 5. Signatures & Timestamp
            val sigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 8.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                strokeWidth = 0.8f
                pathEffect = DashPathEffect(floatArrayOf(3f, 3f), 0f)
            }
            val leftSigCenter = margin + contentWidth * 0.25f
            val rightSigCenter = margin + contentWidth * 0.75f

            canvas.drawText("OFFICER SIGNATURE", leftSigCenter, y, sigPaint)
            canvas.drawText("MANAGING DIRECTOR / OWNER", rightSigCenter, y, sigPaint)

            y += 28f
            canvas.drawLine(leftSigCenter - 68f, y, leftSigCenter + 68f, y, dashPaint)
            canvas.drawLine(rightSigCenter - 68f, y, rightSigCenter + 68f, y, dashPaint)

            y += 26f
            val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#334155")
                textSize = 7.5f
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

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Target & Collection Sheet ${sheet.yearLabel} - ${sheet.officerName}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Target Sheet PDF"))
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
            canvas.drawText(text, x + colWidths[idx] / 2f, y + 14f, paintToUse)
            x += colWidths[idx]
        }
    }

    fun formatDec(value: Double): String = String.format(Locale.US, "%.2f", value)
    fun formatOneDec(value: Double): String = String.format(Locale.US, "%.1f", value)
    fun formatPctNumber(value: Double): String {
        return if (value % 1.0 == 0.0) value.toInt().toString() else formatOneDec(value)
    }
}
