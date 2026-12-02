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
import com.example.data.UserFormRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object UserFormPdfGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842

    suspend fun generateAndSharePdf(context: Context, record: UserFormRecord, logoPath: String = "") {
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "user_forms").apply { mkdirs() }
            val safeName = record.fullName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifEmpty { "User_Form" }
            val targetFile = File(dir, "${safeName}.pdf")

            val document = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas

            val margin = 20f
            val contentW = PAGE_WIDTH - margin * 2

            val crimsonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#C62828") }
            val greenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#16A34A") }
            val orangePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F59E0B") }
            val navyBg = Paint().apply { color = Color.parseColor("#0F172A") }
            val borderPaint = Paint().apply {
                color = Color.parseColor("#1E293B")
                style = Paint.Style.STROKE
                strokeWidth = 0.9f
            }
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0B0F17")
                textSize = 8.2f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0B0F17")
                textSize = 8.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val accentValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#C62828")
                textSize = 8.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val greenValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#059669")
                textSize = 8.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bannerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }

            var y = 24f

            // Logo on left
            PdfLogoHelper.drawCompanyLogo(canvas, logoPath, 22f, y - 2f, 64f, 48f)

            // Header center
            val centerX = 290f
            val headerTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#C62828")
                textSize = 16.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("BLACKWORM AGRITECH PVT LTD", centerX, y + 18f, headerTitle)
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 7.5f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("CIN : U01409PN2022PTC217246, GST No. 27AALCB3069J1ZC", centerX, y + 30f, subPaint)
            canvas.drawText("Address - Gat No 17 Vijaynagar (Mhaisal), Tal - Miraj, Dist - Sangli. 416409.", centerX, y + 40f, subPaint)
            canvas.drawText("+91 7798716201      •      blackwormagritechpvtltd@gmail.com", centerX, y + 51f, subPaint)

            // Photo Box top-right
            val photoLeft = PAGE_WIDTH - margin - 78f
            val photoTop = y - 2f
            val photoRect = Rect(photoLeft.toInt(), photoTop.toInt(), (photoLeft + 78f).toInt(), (photoTop + 78f).toInt())
            canvas.drawRect(photoRect, borderPaint)
            val bmp = PhotoStorageHelper.decodeScaledBitmap(record.photoPath, 256)
            if (bmp != null) {
                canvas.drawBitmap(bmp, null, photoRect, null)
            } else {
                val pTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#475569")
                    textSize = 6.5f
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("PHOTO", photoLeft + 39f, photoTop + 42f, pTxt)
            }

            y += 82f

            fun drawBanner(title: String) {
                canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 22f, navyBg)
                canvas.drawText(title, PAGE_WIDTH / 2f, y + 14.5f, bannerTextPaint)
                y += 22f
            }

            fun drawFullRow(label: String, value: String, rowH: Float = 24f) {
                val labelW = contentW * 0.22f
                canvas.drawRect(margin, y, margin + labelW, y + rowH, borderPaint)
                canvas.drawRect(margin + labelW, y, PAGE_WIDTH - margin, y + rowH, borderPaint)
                canvas.drawText(label, margin + 6f, y + 15.5f, labelPaint)
                canvas.drawText(value.take(66), margin + labelW + 8f, y + 15.5f, valuePaint)
                y += rowH
            }

            fun drawSplitRow(
                l1: String, v1: String,
                l2: String, v2: String,
                v1Paint: Paint = valuePaint,
                v2Paint: Paint = valuePaint,
                rowH: Float = 24f
            ) {
                val c1 = contentW * 0.22f
                val c2 = contentW * 0.28f
                val c3 = contentW * 0.22f
                val x1 = margin + c1
                val x2 = x1 + c2
                val x3 = x2 + c3
                canvas.drawRect(margin, y, x1, y + rowH, borderPaint)
                canvas.drawRect(x1, y, x2, y + rowH, borderPaint)
                canvas.drawRect(x2, y, x3, y + rowH, borderPaint)
                canvas.drawRect(x3, y, PAGE_WIDTH - margin, y + rowH, borderPaint)

                canvas.drawText(l1, margin + 6f, y + 15.5f, labelPaint)
                canvas.drawText(v1.take(24), x1 + 8f, y + 15.5f, v1Paint)
                canvas.drawText(l2, x2 + 6f, y + 15.5f, labelPaint)
                canvas.drawText(v2.take(24), x3 + 8f, y + 15.5f, v2Paint)
                y += rowH
            }

            drawBanner("EMPLOYEE / USER REGISTRATION & PROFILE FORM")
            val codeText = record.empCode.ifBlank { record.autoCodeLabel }
            drawSplitRow("USER / EMP CODE NO -", "$codeText (${record.autoCodeLabel})", "JOINING DATE -", record.joiningDate, v1Paint = accentValuePaint)
            drawFullRow("FULL NAME -", record.fullName)
            drawSplitRow("DESIGNATION -", record.designation, "CENTER (HQ) -", record.centerHq)
            drawFullRow("SYSTEM ROLE -", record.systemRole)
            drawSplitRow("MOBILE NO -", record.mobileNo, "ALT / WHATSAPP -", record.altWhatsapp)
            drawSplitRow("EMAIL ID -", record.emailId, "STATE -", record.state)
            drawFullRow("FULL ADDRESS -", record.fullAddress)
            drawSplitRow("VILLAGE / CITY -", record.villageCity, "TALUKA / TEHSIL -", record.talukaTehsil)
            drawSplitRow("DISTRICT -", record.district, "PIN CODE -", record.pinCode)
            drawSplitRow("DATE OF BIRTH -", record.dateOfBirth, "AADHAAR NO -", record.aadhaarNo)
            drawFullRow("PAN CARD NO -", record.panCardNo)

            drawBanner("BANKING & SECURITY CHEQUE DETAILS")
            drawFullRow("BANK NAME -", record.bankName)
            drawFullRow("BANK ADDRESS -", record.bankAddress)
            drawSplitRow("ACCOUNT NO -", record.accountNo, "IFSC CODE -", record.ifscCode)
            drawSplitRow("SECURITY CHEQUE -", record.securityCheque, "CHEQUE NO -", record.chequeNo)

            drawBanner("LOGIN & ACCESS CREDENTIALS")
            val pdfPasswordDisplay = when {
                record.password.isNotBlank() -> record.password
                record.passwordHash.isNotBlank() -> "******** (Protected)"
                else -> "Not Set"
            }
            drawSplitRow("LOGIN ID -", record.loginId, "PASSWORD -", pdfPasswordDisplay, v1Paint = greenValuePaint)
            drawFullRow("ACCOUNT STATUS -", record.accountStatus)

            document.finishPage(page)
            FileOutputStream(targetFile).use { out -> document.writeTo(out) }
            document.close()
            targetFile
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Employee Profile - ${record.fullName}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share User Form PDF"))
    }
}
