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

    suspend fun generateAndSharePdf(context: Context, record: DealerFormRecord, logoPath: String = "") {
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "dealer_forms").apply { mkdirs() }
            val safeName = record.dealerCode.ifBlank { "Dealer" }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val targetFile = File(dir, "Dealer_${safeName}.pdf")

            val document = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas

            val margin = 20f
            val contentW = PAGE_WIDTH - margin * 2

            val greenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#16A34A") }
            val orangePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F59E0B") }
            val coralBg = Paint().apply { color = Color.parseColor("#EF7A7A") }
            val emeraldBg = Paint().apply { color = Color.parseColor("#10B981") }
            val slateBg = Paint().apply { color = Color.parseColor("#64748B") }
            val yellowNoteBg = Paint().apply { color = Color.parseColor("#FEFCE8") }
            val darkBadgeBg = Paint().apply { color = Color.parseColor("#0F172A") }

            val borderPaint = Paint().apply {
                color = Color.parseColor("#1E293B")
                style = Paint.Style.STROKE
                strokeWidth = 0.85f
            }
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0B0F17")
                textSize = 7.8f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0B0F17")
                textSize = 8.2f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val redValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#C62828")
                textSize = 8.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val whiteBannerText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }

            var y = 24f

            // Logo left
            PdfLogoHelper.drawCompanyLogo(canvas, logoPath, 24f, y - 2f, 64f, 48f)

            // Company center
            val centerX = 286f
            val headerTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#C62828")
                textSize = 16.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("BLACKWORM AGRITECH PVT LTD", centerX, y + 14f, headerTitle)
            val taglinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#EA580C")
                textSize = 7.2f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("AGRICULTURE WITH NEW PERSPECTIVE", centerX, y + 24f, taglinePaint)
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 7.2f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("CIN : U01409PN2022PTC217246, GST No. 27AALCB3069J1ZC", centerX, y + 35f, subPaint)
            canvas.drawText("Address - Gat No 17 Vijaynagar (Mhaisal), Tal - Miraj, Dist - Sangli. 416409.", centerX, y + 44f, subPaint)
            canvas.drawText("+91 7798716201      •      blackwormagritechpvtltd@gmail.com", centerX, y + 54f, subPaint)

            // Photo box top-right
            val photoLeft = PAGE_WIDTH - margin - 76f
            val photoTop = y - 2f
            val photoRect = Rect(photoLeft.toInt(), photoTop.toInt(), (photoLeft + 76f).toInt(), (photoTop + 76f).toInt())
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
                canvas.drawText("CAMERA / GALLERY", photoLeft + 38f, photoTop + 40f, pTxt)
            }

            y += 78f

            // Title + DEALER DATA banners
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 20f, coralBg)
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 20f, borderPaint)
            canvas.drawText("APPLICATION FOR DEALERSHIP", PAGE_WIDTH / 2f, y + 13.5f, whiteBannerText)
            y += 20f

            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 18f, emeraldBg)
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 18f, borderPaint)
            canvas.drawText("DEALER DATA", PAGE_WIDTH / 2f, y + 12f, whiteBannerText.apply { textSize = 8.5f })
            y += 18f

            val halfW = contentW * 0.50f
            val lW = contentW * 0.21f
            val vW = contentW * 0.29f
            val rowH = 22f

            fun drawSplitRow(
                l1: String, v1: String,
                l2: String, v2: String,
                v2Paint: Paint = valuePaint
            ) {
                val x1 = margin + lW
                val x2 = margin + halfW
                val x3 = x2 + lW
                canvas.drawRect(margin, y, x1, y + rowH, borderPaint)
                canvas.drawRect(x1, y, x2, y + rowH, borderPaint)
                canvas.drawRect(x2, y, x3, y + rowH, borderPaint)
                canvas.drawRect(x3, y, PAGE_WIDTH - margin, y + rowH, borderPaint)

                canvas.drawText(l1, margin + 6f, y + 14f, labelPaint)
                canvas.drawText(v1.take(24), x1 + 6f, y + 14f, valuePaint)
                canvas.drawText(l2, x2 + 6f, y + 14f, labelPaint)
                canvas.drawText(v2.take(24), x3 + 6f, y + 14f, v2Paint)
                y += rowH
            }

            fun drawFullRow(label: String, value: String) {
                canvas.drawRect(margin, y, margin + lW, y + rowH, borderPaint)
                canvas.drawRect(margin + lW, y, PAGE_WIDTH - margin, y + rowH, borderPaint)
                canvas.drawText(label, margin + 6f, y + 14f, labelPaint)
                canvas.drawText(value.take(66), margin + lW + 6f, y + 14f, valuePaint)
                y += rowH
            }

            drawSplitRow("CENTER -", record.center, "DATE -", record.formDate)
            drawSplitRow("", "", "CODE (AUTO SERIAL)", record.dealerCode, v2Paint = redValuePaint)
            drawSplitRow("", "", "VILLAGE", record.village)
            drawSplitRow("", "", "DEPOSIT", record.deposit)
            drawFullRow("FIRM NAME -", record.firmName)
            drawFullRow("PROPRIETOR NAME -", record.proprietorName)
            drawSplitRow("CONTACT -", record.contact, "STATE", record.state)
            drawSplitRow("E-MAIL ID -", record.emailId, "TALUKA", record.taluka)
            drawSplitRow("RESPONSIBLE PERSON -", record.responsiblePerson, "CONTACT", record.responsibleContact)
            drawSplitRow("AADHAAR NO -", record.aadhaarNo, "DISTRICT", record.district)
            drawSplitRow("PAN NO -", record.panNo, "D.O.B.", record.dob)
            drawSplitRow("GST NO -", record.gstNo, "PIN CODE", record.pinCode)

            // DEPOSIT DETAILS banner
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 18f, emeraldBg)
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 18f, borderPaint)
            canvas.drawText("DEPOSIT DETAILS", PAGE_WIDTH / 2f, y + 12f, whiteBannerText)
            y += 18f

            drawSplitRow("DEPOSIT AMOUNT -", record.depositAmount, "PAYMENT MODE -", record.depositMode)
            drawSplitRow("CHEQUE / REF NO -", record.depositRefNo, "DEPOSIT NOTE -", record.depositNotes)

            // BANK DETAILS banner
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 18f, emeraldBg)
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 18f, borderPaint)
            canvas.drawText("BANK DETAILS", PAGE_WIDTH / 2f, y + 12f, whiteBannerText)
            y += 18f

            drawFullRow("BANK NAME -", record.bankName)
            drawFullRow("BANK ADDRESS -", record.bankAddress)
            drawSplitRow("ACCOUNT NO -", record.accountNo, "IFSC CODE -", record.ifscCode)

            // Yellow security cheque note
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 16f, yellowNoteBg)
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 16f, borderPaint)
            val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#854D0E")
                textSize = 6.8f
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

            drawFullRow("CHEQUE NO -", record.chequeNo)

            // DECLARATION banner
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 18f, slateBg)
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 18f, borderPaint)
            canvas.drawText("DECLARATION", PAGE_WIDTH / 2f, y + 12f, whiteBannerText)
            y += 18f

            val declH = 104f
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + declH, borderPaint)
            val declPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 7.4f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC)
            }
            val lines = listOf(
                "I / WE CERTIFY THAT THE FOREGOING INFORMATION IS CORRECT AND COMPLETE TO THE BEST OF MY/OUR KNOWLEDGE AND BELIEF AND",
                "NOTHING HAS BEEN CONCEALED. I SHALL ABIDE TO POLICIES & PROCEDURE LAID BY COMPANY FROM TIME TO TIME. IF AT ANY TIME, I / WE HAVE",
                "CONCEALED ANY MATERIAL / INFORMATION OR GIVEN ANY FALSE DETAILS, OUR APPOINTMENT SHALL BE LIABLE TO SUMMARY TERMINATION",
                "WITHOUT NOTICE OR COMPENSATION."
            )
            var ty = y + 16f
            lines.forEach { line ->
                canvas.drawText(line, margin + 10f, ty, declPaint)
                ty += 11f
            }

            canvas.drawText("VILLAGE - ${record.village.ifBlank { record.place }}", margin + 10f, y + declH - 22f, labelPaint)
            canvas.drawText("DATE - ${record.signDateTime}", margin + 10f, y + declH - 9f, labelPaint)

            val propSigLineX1 = PAGE_WIDTH - margin - 135f
            val propSigLineX2 = PAGE_WIDTH - margin - 14f
            canvas.drawLine(propSigLineX1, y + declH - 20f, propSigLineX2, y + declH - 20f, borderPaint)
            val sigCenter = (propSigLineX1 + propSigLineX2) / 2f
            canvas.drawText("PROPRIETOR SIGN", sigCenter, y + declH - 8f, labelPaint.apply { textAlign = Paint.Align.CENTER })
            labelPaint.textAlign = Paint.Align.LEFT

            y += declH + 10f

            // FOR OFFICE USE + REMARKS inline
            canvas.drawRect(margin, y, margin + 68f, y + 15f, darkBadgeBg)
            canvas.drawText("FOR OFFICE USE", margin + 34f, y + 10.5f, whiteBannerText.apply { textSize = 7f })
            canvas.drawText("REMARKS :- ${record.remarks.take(65)}", margin + 78f, y + 10.5f, labelPaint)
            y += 28f

            val offLineX1 = PAGE_WIDTH - margin - 150f
            val offLineX2 = PAGE_WIDTH - margin - 10f
            val offCenter = (offLineX1 + offLineX2) / 2f
            canvas.drawText(record.officerName.uppercase(), offCenter, y + 12f, valuePaint.apply { textAlign = Paint.Align.CENTER })
            canvas.drawLine(offLineX1, y + 17f, offLineX2, y + 17f, borderPaint)
            canvas.drawText("OFFICER NAME & SIGNATURE", offCenter, y + 27f, labelPaint.apply { textAlign = Paint.Align.CENTER })

            document.finishPage(page)
            FileOutputStream(targetFile).use { out -> document.writeTo(out) }
            document.close()
            targetFile
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Dealership Application #${record.dealerCode} - ${record.firmName}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Dealer Form PDF"))
    }
}
