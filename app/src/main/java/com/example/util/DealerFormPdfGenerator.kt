package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.CompanyProfileInfo
import com.example.data.DealerFormRecord
import com.example.data.FormDropdownCatalogs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object DealerFormPdfGenerator {

    internal const val PAGE_WIDTH = 595
    internal const val PAGE_HEIGHT = 842

    fun parseSecurityChequeNumbers(raw: String): Pair<String, String> {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return "" to ""
        val stripped = cleaned
            .replace(Regex("(?i)\\b[12]\\)\\s*che\\.?\\s*no\\.?\\s*\\.?\\s*"), " ")
            .replace("&", ",")
            .replace("/", ",")
            .replace("|", ",")
            .replace(";", ",")
        val parts = stripped.split(",")
            .flatMap { token ->
                val t = token.trim().trimEnd('.')
                if (t.contains(" ")) t.split(Regex("\\s+")) else listOf(t)
            }
            .map { it.trim().trimEnd('.') }
            .filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "" to ""
            parts.size == 1 -> parts[0] to ""
            else -> parts[0] to parts[1]
        }
    }

    fun formatSecurityChequeText(cheque1: String, cheque2: String): String {
        val c1 = cheque1.trim().trimEnd('.')
        val c2 = cheque2.trim().trimEnd('.')
        return when {
            c1.isNotEmpty() && c2.isNotEmpty() -> "1) Che. No . $c1 & 2) Che. No . $c2."
            c1.isNotEmpty() -> "1) Che. No . $c1."
            c2.isNotEmpty() -> "1) Che. No . $c2."
            else -> ""
        }
    }

    fun formatChequeForDisplay(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.equals("N/A", ignoreCase = true) || trimmed.equals("NA", ignoreCase = true)) {
            return "N/A"
        }
        val (c1, c2) = parseSecurityChequeNumbers(trimmed)
        return if (c1.isNotEmpty() || c2.isNotEmpty()) {
            formatSecurityChequeText(c1, c2)
        } else {
            trimmed
        }
    }

    suspend fun generatePdfFile(
        context: Context,
        record: DealerFormRecord,
        logoPath: String = "",
        companyProfile: CompanyProfileInfo = CompanyProfileInfo()
    ): File {
        return withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "dealer_forms").apply { mkdirs() }
            val safeName = record.dealerCode.ifBlank { "Dealer" }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val targetFile = File(dir, "Dealer_${safeName}.pdf")

            val document = PdfDocument()
            try {
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
                val page = document.startPage(pageInfo)
                renderPageToCanvas(
                    context = context,
                    canvas = page.canvas,
                    record = record,
                    logoPath = logoPath,
                    companyProfile = companyProfile
                )
                document.finishPage(page)
                FileOutputStream(targetFile).use { out -> document.writeTo(out) }
            } finally {
                runCatching { document.close() }
            }
            targetFile
        }
    }

    internal fun renderPageToCanvas(
        context: Context,
        canvas: Canvas,
        record: DealerFormRecord,
        logoPath: String = "",
        companyProfile: CompanyProfileInfo = CompanyProfileInfo()
    ) {
            val margin = 20f
            val contentW = PAGE_WIDTH - margin * 2

            val coralBg = Paint().apply { color = Color.parseColor("#EF7A7A") }
            val emeraldBg = Paint().apply { color = Color.parseColor("#10B981") }
            val slateBg = Paint().apply { color = Color.parseColor("#475569") }
            val yellowNoteBg = Paint().apply { color = Color.parseColor("#FEFCE8") }
            val darkBadgeBg = Paint().apply { color = Color.parseColor("#0F172A") }

            val borderPaint = Paint().apply {
                color = Color.parseColor("#1E293B")
                style = Paint.Style.STROKE
                strokeWidth = 0.9f
            }
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#090D16")
                textSize = 8.6f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#090D16")
                textSize = 9.0f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val redValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#C62828")
                textSize = 9.4f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val whiteBannerText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }

            var y = 20f

            // Logo left
            PdfLogoHelper.drawCompanyLogo(context, canvas, logoPath, 20f, y - 2f, 104f, 60f)

            // Company center
            val centerX = 308f
            val headerLeft = 128f
            val headerWidth = (PAGE_WIDTH - margin - 78f) - headerLeft
            val headerTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#C62828")
                textSize = 15.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            PdfExportHelper.drawFittedTextInBox(
                canvas = canvas,
                text = companyProfile.displayCompanyName,
                left = headerLeft,
                top = y,
                width = headerWidth,
                height = 18f,
                basePaint = headerTitle,
                horizontalPadding = 2f,
                minTextSize = 9.0f,
                centered = true
            )
            val taglinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#EA580C")
                textSize = 7.4f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(companyProfile.displayTagline, centerX, y + 24f, taglinePaint)
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#090D16")
                textSize = 7.3f
                textAlign = Paint.Align.CENTER
            }
            val infoLines = listOfNotNull(
                companyProfile.cinGstDisplayLine.takeIf { it.isNotBlank() },
                companyProfile.displayAddress.takeIf { it.isNotBlank() }?.let { "Address - $it" },
                companyProfile.contactDisplayLine.takeIf { it.isNotBlank() }
            )
            var subY = y + 35f
            infoLines.forEach { line ->
                canvas.drawText(line, centerX, subY, subPaint)
                subY += 9.5f
            }

            // Photo box top-right
            val photoLeft = PAGE_WIDTH - margin - 72f
            val photoTop = y - 2f
            val photoRect = Rect(photoLeft.toInt(), photoTop.toInt(), (photoLeft + 72f).toInt(), (photoTop + 70f).toInt())
            canvas.drawRect(photoRect, borderPaint)
            val bmp = PhotoStorageHelper.decodeScaledBitmap(record.photoPath, 512)
            if (bmp != null && bmp.width > 0 && bmp.height > 0) {
                PdfExportHelper.drawCenterCroppedBitmap(canvas, bmp, photoRect, padding = 1.5f)
            } else {
                val pTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#475569")
                    textSize = 6.2f
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("CAMERA / GALLERY", photoLeft + 36f, photoTop + 37f, pTxt)
            }

            y += 72f

            // Title + DEALER DATA banners
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 20f, coralBg)
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 20f, borderPaint)
            canvas.drawText("APPLICATION FOR DEALERSHIP", PAGE_WIDTH / 2f, y + 13.5f, whiteBannerText)
            y += 20f

            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 18f, emeraldBg)
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 18f, borderPaint)
            canvas.drawText("DEALER DATA", PAGE_WIDTH / 2f, y + 12.2f, Paint(whiteBannerText).apply { textSize = 8.6f })
            y += 18f

            val halfW = contentW * 0.50f
            val leftLW = contentW * 0.19f
            val rightLW = contentW * 0.19f
            val fullLW = contentW * 0.19f
            val rowH = 22f

            fun drawSplitRow(
                l1: String, v1: String,
                l2: String, v2: String,
                v1Paint: Paint = valuePaint,
                v2Paint: Paint = valuePaint
            ) {
                val x1 = margin + leftLW
                val x2 = margin + halfW
                val x3 = x2 + rightLW
                val x4 = PAGE_WIDTH - margin
                canvas.drawRect(margin, y, x1, y + rowH, borderPaint)
                canvas.drawRect(x1, y, x2, y + rowH, borderPaint)
                canvas.drawRect(x2, y, x3, y + rowH, borderPaint)
                canvas.drawRect(x3, y, x4, y + rowH, borderPaint)

                PdfExportHelper.drawFittedTextInBox(canvas, l1, margin, y, leftLW, rowH, labelPaint, horizontalPadding = 4.5f, minTextSize = 6.8f)
                PdfExportHelper.drawFittedTextInBox(canvas, v1, x1, y, x2 - x1, rowH, v1Paint, horizontalPadding = 4.5f, minTextSize = 6.8f)
                PdfExportHelper.drawFittedTextInBox(canvas, l2, x2, y, rightLW, rowH, labelPaint, horizontalPadding = 4.5f, minTextSize = 6.8f)
                PdfExportHelper.drawFittedTextInBox(canvas, v2, x3, y, x4 - x3, rowH, v2Paint, horizontalPadding = 4.5f, minTextSize = 6.8f)
                y += rowH
            }

            fun drawFullRow(label: String, value: String) {
                val x1 = margin + fullLW
                val x2 = PAGE_WIDTH - margin
                canvas.drawRect(margin, y, x1, y + rowH, borderPaint)
                canvas.drawRect(x1, y, x2, y + rowH, borderPaint)
                PdfExportHelper.drawFittedTextInBox(canvas, label, margin, y, fullLW, rowH, labelPaint, horizontalPadding = 4.5f, minTextSize = 6.8f)
                PdfExportHelper.drawFittedTextInBox(canvas, value, x1, y, x2 - x1, rowH, valuePaint, horizontalPadding = 4.5f, minTextSize = 6.8f)
                y += rowH
            }

            drawSplitRow("DEALER CODE -", record.dealerCode, "DATE -", record.formDate, v1Paint = redValuePaint)
            drawSplitRow("CENTER -", record.center, "D.O.B. -", record.dob)
            drawFullRow("FIRM NAME -", record.firmName)
            drawFullRow("PROPRIETOR NAME -", record.proprietorName)
            drawSplitRow("CONTACT -", record.contact, "E-MAIL ID -", record.emailId)
            drawSplitRow("RESP. PERSON -", record.responsiblePerson, "RESP. CONTACT -", record.responsibleContact)
            drawSplitRow("STATE -", FormDropdownCatalogs.toEnglishState(record.state), "DISTRICT -", record.district)
            drawSplitRow("TEHSIL -", record.taluka, "VILLAGE -", record.village.ifBlank { record.place })
            drawSplitRow("PIN CODE -", record.pinCode, "PAN NO -", record.panNo)
            drawSplitRow("AADHAAR NO -", record.aadhaarNo, "GST NO -", record.gstNo)

            // DEPOSIT DETAILS banner
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 18f, emeraldBg)
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 18f, borderPaint)
            canvas.drawText("DEPOSIT DETAILS", PAGE_WIDTH / 2f, y + 12.2f, Paint(whiteBannerText).apply { textSize = 8.6f })
            y += 18f

            drawSplitRow("DEPOSIT AMT (₹) -", record.depositAmount, "PAYMENT MODE -", record.depositMode)
            drawSplitRow("CHEQUE / REF NO -", record.depositRefNo, "DEPOSIT NOTE -", record.depositNotes)

            // BANK DETAILS banner
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 18f, emeraldBg)
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 18f, borderPaint)
            canvas.drawText("BANK DETAILS", PAGE_WIDTH / 2f, y + 12.2f, Paint(whiteBannerText).apply { textSize = 8.6f })
            y += 18f

            drawFullRow("BANK NAME -", record.bankName)
            drawFullRow("BANK ADDRESS -", record.bankAddress)
            drawSplitRow("ACCOUNT NO -", record.accountNo, "IFSC CODE -", record.ifscCode)

            // Yellow security cheque note
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 16f, yellowNoteBg)
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 16f, borderPaint)
            val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#854D0E")
                textSize = 6.9f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                "SECURITY CHEQUE DETAILS (BLANK CHEQUE CROSSED ON '${companyProfile.displayCompanyName}'. ISSUE NATIONALISED BANK CHEQUE ONLY.)",
                PAGE_WIDTH / 2f,
                y + 10.5f,
                notePaint
            )
            y += 16f

            drawFullRow("CHEQUE NO -", formatChequeForDisplay(record.chequeNo))

            // DECLARATION banner
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 18f, slateBg)
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 18f, borderPaint)
            canvas.drawText("DECLARATION", PAGE_WIDTH / 2f, y + 12.2f, Paint(whiteBannerText).apply { textSize = 8.6f })
            y += 18f

            val declH = 142f
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + declH, borderPaint)
            val declPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#090D16")
                textSize = 7.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC)
            }
            val lines = listOf(
                "I / WE CERTIFY THAT THE FOREGOING INFORMATION IS CORRECT AND COMPLETE TO THE BEST OF MY/OUR KNOWLEDGE AND BELIEF AND",
                "NOTHING HAS BEEN CONCEALED. I SHALL ABIDE TO POLICIES & PROCEDURE LAID BY COMPANY FROM TIME TO TIME. IF AT ANY TIME, I / WE HAVE",
                "CONCEALED ANY MATERIAL / INFORMATION OR GIVEN ANY FALSE DETAILS, OUR APPOINTMENT SHALL BE LIABLE TO SUMMARY TERMINATION",
                "WITHOUT NOTICE OR COMPENSATION."
            )
            var ty = y + 14f
            lines.forEach { line ->
                PdfExportHelper.drawFittedTextInBox(
                    canvas = canvas,
                    text = line,
                    left = margin + 8f,
                    top = ty - 9f,
                    width = contentW - 16f,
                    height = 12f,
                    basePaint = declPaint,
                    horizontalPadding = 1f,
                    minTextSize = 6.2f
                )
                ty += 11f
            }

            val declVillage = record.village.ifBlank { record.place }.trim()
            val declDate = com.example.data.formatSignDateTimeForDisplay(record.signDateTime.ifBlank { record.formDate })
            val villageLine = if (declVillage.isNotEmpty()) "VILLAGE - $declVillage" else "VILLAGE -"
            val dateLine = if (declDate.isNotEmpty()) "DATE - $declDate" else "DATE -"

            PdfExportHelper.drawFittedTextInBox(
                canvas = canvas,
                text = villageLine,
                left = margin + 8f,
                top = y + declH - 42f,
                width = contentW - 196f,
                height = 16f,
                basePaint = labelPaint,
                horizontalPadding = 2f,
                minTextSize = 7.0f
            )
            PdfExportHelper.drawFittedTextInBox(
                canvas = canvas,
                text = dateLine,
                left = margin + 8f,
                top = y + declH - 22f,
                width = contentW - 196f,
                height = 16f,
                basePaint = labelPaint,
                horizontalPadding = 2f,
                minTextSize = 7.0f
            )

            // Generous open white area above line for physical Dealer Rubber Stamp & Proprietor Signature
            val propSigLineX1 = PAGE_WIDTH - margin - 176f
            val propSigLineX2 = PAGE_WIDTH - margin - 10f
            canvas.drawLine(propSigLineX1, y + declH - 22f, propSigLineX2, y + declH - 22f, borderPaint)
            val sigCenter = (propSigLineX1 + propSigLineX2) / 2f
            canvas.drawText(
                "PROPRIETOR SIGN & STAMP",
                sigCenter,
                y + declH - 9f,
                Paint(labelPaint).apply { textAlign = Paint.Align.CENTER }
            )

            y += declH + 10f

            // FOR OFFICE USE + multi-line clean Remarks box
            val officeBadgeW = 86f
            val remarkBoxH = 28f
            canvas.drawRect(margin, y, margin + officeBadgeW, y + remarkBoxH, darkBadgeBg)
            canvas.drawRect(margin, y, margin + officeBadgeW, y + remarkBoxH, borderPaint)
            canvas.drawText(
                "FOR OFFICE USE",
                margin + officeBadgeW / 2f,
                y + remarkBoxH / 2f + 2.8f,
                Paint(whiteBannerText).apply { textSize = 7.5f }
            )

            val remarkLeft = margin + officeBadgeW + 6f
            val remarkWidth = (PAGE_WIDTH - margin) - remarkLeft
            canvas.drawRect(remarkLeft, y, PAGE_WIDTH - margin, y + remarkBoxH, borderPaint)
            val cleanRemark = record.remarks.trim()
            if (cleanRemark.isNotEmpty()) {
                val remarkTextPaint = TextPaint(valuePaint).apply { textSize = 8.4f }
                val availW = (remarkWidth - 10f).toInt().coerceAtLeast(32)
                val staticLayout = StaticLayout.Builder.obtain(
                    cleanRemark,
                    0,
                    cleanRemark.length,
                    remarkTextPaint,
                    availW
                )
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setMaxLines(2)
                    .build()
                canvas.save()
                val textY = y + ((remarkBoxH - staticLayout.height) / 2f).coerceAtLeast(3f)
                canvas.translate(remarkLeft + 5f, textY)
                staticLayout.draw(canvas)
                canvas.restore()
            }

            // Anchor Officer Name & Signature flush onto the bottom border line of the A4 frame
            val outerBottom = PAGE_HEIGHT - 14f
            val sigTextBaseline = outerBottom - 6f
            val sigLineY = outerBottom - 17f
            val offLineX1 = PAGE_WIDTH - margin - 176f
            val offLineX2 = PAGE_WIDTH - margin - 8f
            val offCenter = (offLineX1 + offLineX2) / 2f
            val offDisplay = record.officerName.trim().uppercase()
            if (offDisplay.isNotEmpty()) {
                PdfExportHelper.drawFittedTextInBox(
                    canvas = canvas,
                    text = offDisplay,
                    left = offLineX1,
                    top = sigLineY - 17f,
                    width = offLineX2 - offLineX1,
                    height = 16f,
                    basePaint = valuePaint,
                    horizontalPadding = 4f,
                    minTextSize = 6.5f,
                    centered = true
                )
            }
            canvas.drawLine(offLineX1, sigLineY, offLineX2, sigLineY, borderPaint)
            canvas.drawText(
                "OFFICER NAME & SIGNATURE",
                offCenter,
                sigTextBaseline,
                Paint(labelPaint).apply { textAlign = Paint.Align.CENTER }
            )

            val outerFramePaint = Paint().apply {
                color = Color.parseColor("#1E293B")
                style = Paint.Style.STROKE
                strokeWidth = 1.2f
            }
            canvas.drawRect(margin - 4f, 14f, PAGE_WIDTH - margin + 4f, outerBottom, outerFramePaint)
    }

    suspend fun downloadPdf(
        context: Context,
        record: DealerFormRecord,
        logoPath: String = "",
        companyProfile: CompanyProfileInfo = CompanyProfileInfo()
    ): Pair<android.net.Uri, String> {
        val file = generatePdfFile(context, record, logoPath, companyProfile)
        return PdfExportHelper.savePdfToDownloads(context, file, file.name)
    }

    suspend fun generateAndSharePdf(
        context: Context,
        record: DealerFormRecord,
        logoPath: String = "",
        companyProfile: CompanyProfileInfo = CompanyProfileInfo()
    ) {
        val file = generatePdfFile(context, record, logoPath, companyProfile)
        PdfExportHelper.sharePdfFile(
            context = context,
            pdfFile = file,
            subject = "Dealership Application #${record.dealerCode} - ${record.firmName}",
            chooserTitle = "Share Dealer Form PDF"
        )
    }
}
