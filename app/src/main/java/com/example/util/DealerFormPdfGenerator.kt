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
import com.example.data.DealerFormRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object DealerFormPdfGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842

    fun parseSecurityChequeNumbers(raw: String): Pair<String, String> {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return "" to ""
        val stripped = cleaned
            .replace(Regex("(?i)\\b[12]\\)\\s*che\\.?\\s*no\\.?\\s*\\.?\\s*"), " ")
            .replace("&", ",")
            .replace("/", ",")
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
        val (c1, c2) = parseSecurityChequeNumbers(trimmed)
        return if (c1.isNotEmpty() || c2.isNotEmpty()) {
            formatSecurityChequeText(c1, c2)
        } else {
            trimmed
        }
    }

    suspend fun generatePdfFile(context: Context, record: DealerFormRecord, logoPath: String = ""): File {
        return withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "dealer_forms").apply { mkdirs() }
            val safeName = record.dealerCode.ifBlank { "Dealer" }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val targetFile = File(dir, "Dealer_${safeName}.pdf")

            val document = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas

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
                textSize = 8.0f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#090D16")
                textSize = 8.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val redValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#C62828")
                textSize = 8.8f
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
            val headerTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#C62828")
                textSize = 15.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("BLACKWORM AGRITECH PVT LTD", centerX, y + 14f, headerTitle)
            val taglinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#EA580C")
                textSize = 7.4f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("AGRICULTURE WITH NEW PERSPECTIVE", centerX, y + 24f, taglinePaint)
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#090D16")
                textSize = 7.3f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("CIN : U01409PN2022PTC217246, GST No. 27AALCB3069J1ZC", centerX, y + 35f, subPaint)
            canvas.drawText("Address - Gat No 17 Vijaynagar (Mhaisal), Tal - Miraj, Dist - Sangli. 416409.", centerX, y + 44f, subPaint)
            canvas.drawText("+91 7798716201      •      blackwormagritechpvtltd@gmail.com", centerX, y + 54f, subPaint)

            // Photo box top-right
            val photoLeft = PAGE_WIDTH - margin - 72f
            val photoTop = y - 2f
            val photoRect = Rect(photoLeft.toInt(), photoTop.toInt(), (photoLeft + 72f).toInt(), (photoTop + 70f).toInt())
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
            val lW = contentW * 0.21f
            val rowH = 22f

            fun drawSplitRow(
                l1: String, v1: String,
                l2: String, v2: String,
                v1Paint: Paint = valuePaint,
                v2Paint: Paint = valuePaint
            ) {
                val x1 = margin + lW
                val x2 = margin + halfW
                val x3 = x2 + lW
                val x4 = PAGE_WIDTH - margin
                canvas.drawRect(margin, y, x1, y + rowH, borderPaint)
                canvas.drawRect(x1, y, x2, y + rowH, borderPaint)
                canvas.drawRect(x2, y, x3, y + rowH, borderPaint)
                canvas.drawRect(x3, y, x4, y + rowH, borderPaint)

                PdfExportHelper.drawFittedTextInBox(canvas, l1, margin, y, lW, rowH, labelPaint, horizontalPadding = 5f, minTextSize = 6.2f)
                PdfExportHelper.drawFittedTextInBox(canvas, v1, x1, y, x2 - x1, rowH, v1Paint, horizontalPadding = 5f, minTextSize = 6.0f)
                PdfExportHelper.drawFittedTextInBox(canvas, l2, x2, y, lW, rowH, labelPaint, horizontalPadding = 5f, minTextSize = 6.2f)
                PdfExportHelper.drawFittedTextInBox(canvas, v2, x3, y, x4 - x3, rowH, v2Paint, horizontalPadding = 5f, minTextSize = 6.0f)
                y += rowH
            }

            fun drawFullRow(label: String, value: String) {
                val x1 = margin + lW
                val x2 = PAGE_WIDTH - margin
                canvas.drawRect(margin, y, x1, y + rowH, borderPaint)
                canvas.drawRect(x1, y, x2, y + rowH, borderPaint)
                PdfExportHelper.drawFittedTextInBox(canvas, label, margin, y, lW, rowH, labelPaint, horizontalPadding = 5f, minTextSize = 6.2f)
                PdfExportHelper.drawFittedTextInBox(canvas, value, x1, y, x2 - x1, rowH, valuePaint, horizontalPadding = 5f, minTextSize = 6.0f)
                y += rowH
            }

            drawSplitRow("CENTER -", record.center, "DATE -", record.formDate)
            drawSplitRow("DEALER CODE -", record.dealerCode, "D.O.B. -", record.dob, v1Paint = redValuePaint)
            drawFullRow("FIRM NAME -", record.firmName)
            drawFullRow("PROPRIETOR NAME -", record.proprietorName)
            drawSplitRow("CONTACT -", record.contact, "E-MAIL ID -", record.emailId)
            drawSplitRow("RESPONSIBLE PERSON -", record.responsiblePerson, "RESP. CONTACT -", record.responsibleContact)
            drawSplitRow("STATE -", record.state, "DISTRICT -", record.district)
            drawSplitRow("TEHSIL -", record.taluka, "VILLAGE -", record.village)
            drawFullRow("PIN CODE -", record.pinCode)
            drawSplitRow("AADHAAR NO -", record.aadhaarNo, "PAN NO -", record.panNo)
            drawFullRow("GST NO -", record.gstNo)

            // DEPOSIT DETAILS banner
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 18f, emeraldBg)
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 18f, borderPaint)
            canvas.drawText("DEPOSIT DETAILS", PAGE_WIDTH / 2f, y + 12.2f, Paint(whiteBannerText).apply { textSize = 8.6f })
            y += 18f

            drawSplitRow("DEPOSIT AMOUNT -", record.depositAmount, "PAYMENT MODE -", record.depositMode)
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
                "SECURITY CHEQUE DETAILS (BLANK CHEQUE CROSSED ON 'BLACKWORM AGRITECH PVT LTD'. ISSUE NATIONALISED BANK CHEQUE ONLY.)",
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

            val declH = 98f
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + declH, borderPaint)
            val declPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#090D16")
                textSize = 7.4f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC)
            }
            val lines = listOf(
                "I / WE CERTIFY THAT THE FOREGOING INFORMATION IS CORRECT AND COMPLETE TO THE BEST OF MY/OUR KNOWLEDGE AND BELIEF AND",
                "NOTHING HAS BEEN CONCEALED. I SHALL ABIDE TO POLICIES & PROCEDURE LAID BY COMPANY FROM TIME TO TIME. IF AT ANY TIME, I / WE HAVE",
                "CONCEALED ANY MATERIAL / INFORMATION OR GIVEN ANY FALSE DETAILS, OUR APPOINTMENT SHALL BE LIABLE TO SUMMARY TERMINATION",
                "WITHOUT NOTICE OR COMPENSATION."
            )
            var ty = y + 15f
            lines.forEach { line ->
                canvas.drawText(line, margin + 10f, ty, declPaint)
                ty += 11f
            }

            val declVillage = record.village.ifBlank { record.place }
            val declDate = record.signDateTime.ifBlank { record.formDate }
            PdfExportHelper.drawFittedTextInBox(
                canvas = canvas,
                text = "VILLAGE - $declVillage",
                left = margin + 8f,
                top = y + declH - 36f,
                width = contentW - 170f,
                height = 14f,
                basePaint = labelPaint,
                horizontalPadding = 2f,
                minTextSize = 6.5f
            )
            PdfExportHelper.drawFittedTextInBox(
                canvas = canvas,
                text = "DATE - $declDate",
                left = margin + 8f,
                top = y + declH - 20f,
                width = contentW - 170f,
                height = 14f,
                basePaint = labelPaint,
                horizontalPadding = 2f,
                minTextSize = 6.5f
            )

            val propSigLineX1 = PAGE_WIDTH - margin - 140f
            val propSigLineX2 = PAGE_WIDTH - margin - 14f
            canvas.drawLine(propSigLineX1, y + declH - 20f, propSigLineX2, y + declH - 20f, borderPaint)
            val sigCenter = (propSigLineX1 + propSigLineX2) / 2f
            canvas.drawText("PROPRIETOR SIGN", sigCenter, y + declH - 8f, Paint(labelPaint).apply { textAlign = Paint.Align.CENTER })

            y += declH + 14f

            // FOR OFFICE USE + Remarks box
            val officeBadgeW = 84f
            val remarkBoxH = 22f
            canvas.drawRect(margin, y, margin + officeBadgeW, y + remarkBoxH, darkBadgeBg)
            canvas.drawRect(margin, y, margin + officeBadgeW, y + remarkBoxH, borderPaint)
            canvas.drawText("FOR OFFICE USE", margin + officeBadgeW / 2f, y + 13.8f, Paint(whiteBannerText).apply { textSize = 7.3f })

            val remarkLeft = margin + officeBadgeW + 6f
            canvas.drawRect(remarkLeft, y, PAGE_WIDTH - margin, y + remarkBoxH, borderPaint)
            val cleanRemark = record.remarks.trim()
            if (cleanRemark.isNotEmpty()) {
                PdfExportHelper.drawFittedTextInBox(
                    canvas = canvas,
                    text = cleanRemark,
                    left = remarkLeft,
                    top = y,
                    width = (PAGE_WIDTH - margin) - remarkLeft,
                    height = remarkBoxH,
                    basePaint = valuePaint,
                    horizontalPadding = 6f,
                    minTextSize = 6.0f
                )
            } else {
                val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#64748B")
                    textSize = 7.6f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
                }
                canvas.drawText("Remarks", remarkLeft + 8f, y + 14f, hintPaint)
            }

            // Extra breathing space above Officer signature, Officer Name cleanly above line without box
            y += remarkBoxH + 38f

            val offLineX1 = PAGE_WIDTH - margin - 176f
            val offLineX2 = PAGE_WIDTH - margin - 10f
            val offCenter = (offLineX1 + offLineX2) / 2f
            val offDisplay = record.officerName.trim().uppercase()
            if (offDisplay.isNotEmpty()) {
                PdfExportHelper.drawFittedTextInBox(
                    canvas = canvas,
                    text = offDisplay,
                    left = offLineX1,
                    top = y - 4f,
                    width = offLineX2 - offLineX1,
                    height = 18f,
                    basePaint = valuePaint,
                    horizontalPadding = 4f,
                    minTextSize = 6.0f,
                    centered = true
                )
            }
            canvas.drawLine(offLineX1, y + 16f, offLineX2, y + 16f, borderPaint)
            canvas.drawText("OFFICER NAME & SIGNATURE", offCenter, y + 27f, Paint(labelPaint).apply { textAlign = Paint.Align.CENTER })

            document.finishPage(page)
            FileOutputStream(targetFile).use { out -> document.writeTo(out) }
            document.close()
            targetFile
        }
    }

    suspend fun downloadPdf(context: Context, record: DealerFormRecord, logoPath: String = ""): Pair<android.net.Uri, String> {
        val file = generatePdfFile(context, record, logoPath)
        return PdfExportHelper.savePdfToDownloads(context, file, file.name)
    }

    suspend fun generateAndSharePdf(context: Context, record: DealerFormRecord, logoPath: String = "") {
        val file = generatePdfFile(context, record, logoPath)
        PdfExportHelper.sharePdfFile(
            context = context,
            pdfFile = file,
            subject = "Dealership Application #${record.dealerCode} - ${record.firmName}",
            chooserTitle = "Share Dealer Form PDF"
        )
    }
}
