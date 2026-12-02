package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.TravelingSheetRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

object TravelingSheetPdfGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842

    fun formatMoney(value: Double): String = String.format(Locale.US, "₹ %.2f", value)

    fun formatSimpleNumber(value: Double): String {
        return if (value % 1.0 == 0.0) value.toInt().toString()
        else String.format(Locale.US, "%.2f", value)
    }

    suspend fun generateAndSharePdf(context: Context, record: TravelingSheetRecord, logoPath: String = "") {
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "traveling_sheets").apply { mkdirs() }
            val safeOfficer = record.officerName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifEmpty { "Officer" }
            val safeMonth = record.monthYearLabel.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val targetFile = File(dir, "Traveling_Sheet_${safeOfficer}_${safeMonth}.pdf")

            val document = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas

            val margin = 18f
            val contentW = PAGE_WIDTH - margin * 2

            val greenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#16A34A") }
            val orangePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F59E0B") }
            val navyBg = Paint().apply { color = Color.parseColor("#0F172A") }
            val redTotalBg = Paint().apply { color = Color.parseColor("#EF4444") }
            val summaryBoxBg = Paint().apply { color = Color.parseColor("#F8FAFC") }

            val borderPaint = Paint().apply {
                color = Color.parseColor("#1E293B")
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }
            val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0B0F17")
                textSize = 7.4f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val darkCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0B0F17")
                textSize = 7.2f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val routePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0B0F17")
                textSize = 6.9f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val sundayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#DC2626")
                textSize = 7.2f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val blueKmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1D4ED8")
                textSize = 7.2f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val greenSubtotalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#059669")
                textSize = 7.2f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val whiteBannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val whiteCellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 7.2f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }

            var y = 20f

            // Logo
            PdfLogoHelper.drawCompanyLogo(canvas, logoPath, 20f, y - 2f, 62f, 46f)

            // Header center
            val centerX = 290f
            val headerTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#C62828")
                textSize = 15.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("BLACKWORM AGRITECH PVT LTD", centerX, y + 14f, headerTitle)
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 7f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("CIN : U01409PN2022PTC217246, GST No. 27AALCB3069J1ZC", centerX, y + 24f, subPaint)
            canvas.drawText("Address - Gat No 17 Vijaynagar (Mhaisal), Tal - Miraj, Dist - Sangli. 416409.", centerX, y + 33f, subPaint)
            canvas.drawText("+91 7798716201      •      blackwormagritechpvtltd@gmail.com", centerX, y + 43f, subPaint)

            // Photo Box top right
            val photoSize = 62f
            val photoLeft = PAGE_WIDTH - margin - photoSize
            val photoTop = y - 2f
            val photoRect = Rect(photoLeft.toInt(), photoTop.toInt(), (photoLeft + photoSize).toInt(), (photoTop + photoSize).toInt())
            canvas.drawRect(photoRect, borderPaint)
            val bmp = PhotoStorageHelper.decodeScaledBitmap(record.photoPath, 256)
            if (bmp != null) {
                canvas.drawBitmap(bmp, null, photoRect, null)
            } else {
                val pTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#475569")
                    textSize = 6.2f
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("PHOTO", photoLeft + photoSize / 2f, photoTop + photoSize / 2f + 3f, pTxt)
            }

            y += 66f

            // Navy Banner
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 20f, navyBg)
            canvas.drawText(
                "MONTHLY TRAVEL EXPENSE STATEMENT - ${record.monthYearLabel.uppercase()}",
                PAGE_WIDTH / 2f,
                y + 13.5f,
                whiteBannerPaint
            )
            y += 20f

            // Info row
            val infoH = 22f
            val c1 = contentW * 0.14f
            val c2 = contentW * 0.36f
            val c3 = contentW * 0.12f
            val c4 = contentW * 0.12f
            val c5 = contentW * 0.08f
            val infoXs = listOf(
                margin,
                margin + c1,
                margin + c1 + c2,
                margin + c1 + c2 + c3,
                margin + c1 + c2 + c3 + c4,
                margin + c1 + c2 + c3 + c4 + c5,
                PAGE_WIDTH - margin
            )
            for (i in 0 until 6) {
                canvas.drawRect(infoXs[i], y, infoXs[i + 1], y + infoH, borderPaint)
            }
            canvas.drawText("OFFICER NAME -", infoXs[0] + 5f, y + 14f, darkPaint)
            canvas.drawText(record.officerName.uppercase().take(34), infoXs[1] + 6f, y + 14f, darkPaint)
            canvas.drawText("DESIGNATION -", infoXs[2] + 4f, y + 14f, darkPaint)
            canvas.drawText(record.designation.uppercase().take(12), infoXs[3] + 5f, y + 14f, darkPaint)
            canvas.drawText("DATE -", infoXs[4] + 5f, y + 14f, darkPaint)
            canvas.drawText(record.monthYearLabel.uppercase().take(18), infoXs[5] + 5f, y + 14f, darkPaint)
            y += infoH

            // Table columns: DATE, DAYS, ROUTE, OPENING KM, CLOSING KM, KM, AMOUNT, OTHER EXPENSE, SUBTOTAL
            val colFractions = listOf(0.11f, 0.06f, 0.30f, 0.10f, 0.10f, 0.06f, 0.08f, 0.10f, 0.09f)
            val colHeaders = listOf("DATE", "DAYS", "ROUTE", "OPENING KM", "CLOSING KM", "KM", "AMOUNT", "OTHER EXPENSE", "SUBTOTAL")
            val colLefts = mutableListOf(margin)
            var acc = margin
            colFractions.forEach { frac ->
                acc += contentW * frac
                colLefts.add(acc)
            }

            // Table Header
            val thH = 20f
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + thH, navyBg)
            for (i in colHeaders.indices) {
                canvas.drawRect(colLefts[i], y, colLefts[i + 1], y + thH, borderPaint)
                val cx = (colLefts[i] + colLefts[i + 1]) / 2f
                val headerP = Paint(whiteCellPaint).apply { textSize = 6.3f }
                canvas.drawText(colHeaders[i], cx, y + 13f, headerP)
            }
            y += thH

            // Daily rows (31 max fit in ~520pt -> ~16.6pt each)
            val availableForRows = (PAGE_HEIGHT - 132f) - y
            val dayCount = record.days.size.coerceAtLeast(1)
            val rowH = (availableForRows / dayCount).coerceIn(14.5f, 17.8f)
            val textOffsetY = rowH * 0.68f

            record.days.forEach { day ->
                for (i in 0 until 9) {
                    canvas.drawRect(colLefts[i], y, colLefts[i + 1], y + rowH, borderPaint)
                }
                canvas.drawText(day.date, (colLefts[0] + colLefts[1]) / 2f, y + textOffsetY, darkCenterPaint)
                canvas.drawText(
                    day.dayName,
                    (colLefts[1] + colLefts[2]) / 2f,
                    y + textOffsetY,
                    if (day.isSunday) sundayPaint else darkCenterPaint
                )
                canvas.drawText(day.route.take(36), colLefts[2] + 4f, y + textOffsetY, routePaint)
                canvas.drawText(day.openingKm.toString(), (colLefts[3] + colLefts[4]) / 2f, y + textOffsetY, darkCenterPaint)
                canvas.drawText(day.closingKm.toString(), (colLefts[4] + colLefts[5]) / 2f, y + textOffsetY, darkCenterPaint)
                canvas.drawText(day.km.toString(), (colLefts[5] + colLefts[6]) / 2f, y + textOffsetY, blueKmPaint)
                canvas.drawText(formatSimpleNumber(day.amount), (colLefts[6] + colLefts[7]) / 2f, y + textOffsetY, darkCenterPaint)
                canvas.drawText(formatSimpleNumber(day.otherExpense), (colLefts[7] + colLefts[8]) / 2f, y + textOffsetY, darkCenterPaint)
                canvas.drawText(formatMoney(day.subtotal), (colLefts[8] + colLefts[9]) / 2f, y + textOffsetY, greenSubtotalPaint)
                y += rowH
            }

            // TOTAL row
            val totalH = 20f
            canvas.drawRect(margin, y, colLefts[8], y + totalH, navyBg)
            canvas.drawRect(colLefts[8], y, colLefts[9], y + totalH, redTotalBg)
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + totalH, borderPaint)
            canvas.drawText("TOTAL", (colLefts[0] + colLefts[3]) / 2f, y + 13.5f, whiteCellPaint)
            canvas.drawText("-", (colLefts[3] + colLefts[4]) / 2f, y + 13.5f, whiteCellPaint)
            canvas.drawText("-", (colLefts[4] + colLefts[5]) / 2f, y + 13.5f, whiteCellPaint)
            canvas.drawText(record.totalKm.toString(), (colLefts[5] + colLefts[6]) / 2f, y + 13.5f, whiteCellPaint)
            canvas.drawText(formatMoney(record.totalAmount), (colLefts[6] + colLefts[7]) / 2f, y + 13.5f, whiteCellPaint)
            canvas.drawText(formatMoney(record.totalOtherExpense), (colLefts[7] + colLefts[8]) / 2f, y + 13.5f, whiteCellPaint)
            canvas.drawText(formatMoney(record.totalExpensesAmount), (colLefts[8] + colLefts[9]) / 2f, y + 13.5f, whiteCellPaint)
            y += totalH

            // Summary bar
            val sumH = 42f
            val midX = margin + contentW / 2f
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + sumH, summaryBoxBg)
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + sumH, borderPaint)

            val sumLabelP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#334155")
                textSize = 7f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val sumValP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0B0F17")
                textSize = 11.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val totalExpLabelP = Paint(sumLabelP).apply { color = Color.parseColor("#C62828") }
            val totalExpValP = Paint(sumValP).apply { color = Color.parseColor("#C62828") }

            canvas.drawText("SUBTOTAL", margin + contentW * 0.25f, y + 14f, sumLabelP)
            canvas.drawText(formatMoney(record.totalAmount), margin + contentW * 0.25f, y + 31f, sumValP)

            canvas.drawText("TOTAL EXPENSES AMOUNT", midX + contentW * 0.25f, y + 14f, totalExpLabelP)
            canvas.drawText(formatMoney(record.totalExpensesAmount), midX + contentW * 0.25f, y + 31f, totalExpValP)
            y += sumH

            // Signatures Box
            val sigBoxH = 54f
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + sigBoxH, borderPaint)
            val sigNameP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0B0F17")
                textSize = 7.8f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val leftSigX = margin + contentW * 0.22f
            val rightSigX = margin + contentW * 0.78f
            canvas.drawText(record.officerName.uppercase(), leftSigX, y + 20f, sigNameP)
            canvas.drawLine(leftSigX - 90f, y + 33f, leftSigX + 90f, y + 33f, borderPaint)
            canvas.drawText("OFFICER SIGNATURE", leftSigX, y + 44f, darkCenterPaint)

            canvas.drawText("DIRECTOR / MD", rightSigX, y + 20f, sigNameP)
            canvas.drawLine(rightSigX - 90f, y + 33f, rightSigX + 90f, y + 33f, borderPaint)
            canvas.drawText("AUTHORIZED SIGNATORY", rightSigX, y + 44f, darkCenterPaint)

            document.finishPage(page)
            FileOutputStream(targetFile).use { out -> document.writeTo(out) }
            document.close()
            targetFile
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Traveling Sheet - ${record.officerName} (${record.monthYearLabel})")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Traveling Sheet PDF"))
    }
}
