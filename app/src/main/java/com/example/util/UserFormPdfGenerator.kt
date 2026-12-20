package com.example.util

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.example.data.CompanyProfileInfo
import com.example.data.FormDropdownCatalogs
import com.example.data.UserFormRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object UserFormPdfGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842

    suspend fun generatePdfFile(
        context: Context,
        record: UserFormRecord,
        logoPath: String = "",
        includeCredentials: Boolean = true,
        companyProfile: CompanyProfileInfo = CompanyProfileInfo()
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "user_forms").apply { mkdirs() }
        val safeName = record.fullName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifEmpty { "Profile_Form" }
        val targetFile = File(dir, "Profile_${safeName}.pdf")

        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        val margin = 22f
        val contentW = PAGE_WIDTH - margin * 2

        val navyBg = Paint().apply { color = Color.parseColor("#0F172A") }
        val altBg = Paint().apply { color = Color.parseColor("#F8FAFC") }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#1E293B")
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B0F17")
            textSize = 9.0f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#090D16")
            textSize = 9.8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val accentValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C62828")
            textSize = 9.8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val greenValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#059669")
            textSize = 9.8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bannerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        var y = 22f

        // Logo left
        PdfLogoHelper.drawCompanyLogo(context, canvas, logoPath, margin, y - 2f, 102f, 60f)

        // Header center
        val centerX = 308f
        val headerLeft = 128f
        val headerWidth = (PAGE_WIDTH - margin - 82f) - headerLeft
        val headerTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C62828")
            textSize = 16.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        PdfExportHelper.drawFittedTextInBox(
            canvas = canvas,
            text = companyProfile.displayCompanyName,
            left = headerLeft,
            top = y + 2f,
            width = headerWidth,
            height = 20f,
            basePaint = headerTitle,
            horizontalPadding = 2f,
            minTextSize = 9.5f,
            centered = true
        )
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 7.6f
            textAlign = Paint.Align.CENTER
        }
        val infoLines = listOfNotNull(
            companyProfile.cinGstDisplayLine.takeIf { it.isNotBlank() },
            companyProfile.displayAddress.takeIf { it.isNotBlank() }?.let { "Address - $it" },
            companyProfile.contactDisplayLine.takeIf { it.isNotBlank() }
        )
        var subY = y + 30f
        infoLines.forEach { line ->
            canvas.drawText(line, centerX, subY, subPaint)
            subY += 10.5f
        }

        // Photo Box top-right
        val photoLeft = PAGE_WIDTH - margin - 76f
        val photoTop = y - 2f
        val photoRect = Rect(photoLeft.toInt(), photoTop.toInt(), (photoLeft + 76f).toInt(), (photoTop + 76f).toInt())
        canvas.drawRect(photoRect, borderPaint)
        val bmp = PhotoStorageHelper.decodeScaledBitmap(record.photoPath, 512)
        if (bmp != null && bmp.width > 0 && bmp.height > 0) {
            PdfExportHelper.drawCenterCroppedBitmap(canvas, bmp, photoRect, padding = 1.5f)
        } else {
            val pTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                textSize = 7f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("PHOTO", photoLeft + 38f, photoTop + 41f, pTxt)
        }

        y += 80f

        fun drawBanner(title: String) {
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 23f, navyBg)
            canvas.drawRect(margin, y, PAGE_WIDTH - margin, y + 23f, borderPaint)
            PdfExportHelper.drawFittedTextInBox(
                canvas = canvas,
                text = title,
                left = margin,
                top = y,
                width = contentW,
                height = 23f,
                basePaint = bannerTextPaint,
                minTextSize = 8f,
                centered = true
            )
            y += 23f
        }

        fun drawFullRow(label: String, value: String, rowH: Float = 26f, vPaint: Paint = valuePaint) {
            val labelW = contentW * 0.22f
            val valW = contentW - labelW
            canvas.drawRect(margin, y, margin + labelW, y + rowH, altBg)
            canvas.drawRect(margin, y, margin + labelW, y + rowH, borderPaint)
            canvas.drawRect(margin + labelW, y, PAGE_WIDTH - margin, y + rowH, borderPaint)
            PdfExportHelper.drawFittedTextInBox(canvas, label, margin, y, labelW, rowH, labelPaint, 6f, 6.8f)
            PdfExportHelper.drawFittedTextInBox(canvas, value, margin + labelW, y, valW, rowH, vPaint, 7f, 6.8f)
            y += rowH
        }

        fun drawSplitRow(
            l1: String, v1: String,
            l2: String, v2: String,
            v1Paint: Paint = valuePaint,
            v2Paint: Paint = valuePaint,
            rowH: Float = 26f,
            c1Ratio: Float = 0.22f,
            c2Ratio: Float = 0.28f,
            c3Ratio: Float = 0.22f
        ) {
            val c1 = contentW * c1Ratio
            val c2 = contentW * c2Ratio
            val c3 = contentW * c3Ratio
            val c4 = contentW - (c1 + c2 + c3)
            val x1 = margin + c1
            val x2 = x1 + c2
            val x3 = x2 + c3
            canvas.drawRect(margin, y, x1, y + rowH, altBg)
            canvas.drawRect(x2, y, x3, y + rowH, altBg)
            canvas.drawRect(margin, y, x1, y + rowH, borderPaint)
            canvas.drawRect(x1, y, x2, y + rowH, borderPaint)
            canvas.drawRect(x2, y, x3, y + rowH, borderPaint)
            canvas.drawRect(x3, y, PAGE_WIDTH - margin, y + rowH, borderPaint)

            PdfExportHelper.drawFittedTextInBox(canvas, l1, margin, y, c1, rowH, labelPaint, 6f, 6.8f)
            PdfExportHelper.drawFittedTextInBox(canvas, v1, x1, y, c2, rowH, v1Paint, 7f, 6.5f)
            PdfExportHelper.drawFittedTextInBox(canvas, l2, x2, y, c3, rowH, labelPaint, 6f, 6.8f)
            PdfExportHelper.drawFittedTextInBox(canvas, v2, x3, y, c4, rowH, v2Paint, 7f, 6.5f)
            y += rowH
        }

        drawBanner("PROFILE FORM")
        val codeText = record.empCode.ifBlank { record.autoCodeLabel }
        drawSplitRow("USER / EMP CODE NO -", "$codeText (${record.autoCodeLabel})", "JOINING DATE -", record.joiningDate, v1Paint = accentValuePaint)
        drawSplitRow("FULL NAME -", record.fullName, "DATE OF BIRTH -", record.dateOfBirth)
        drawSplitRow("DESIGNATION -", record.designation, "CENTER (HQ) -", record.centerHq)
        drawSplitRow("MOBILE NO -", record.mobileNo, "ALT / WHATSAPP -", record.altWhatsapp)
        drawSplitRow("EMAIL ID -", record.emailId, "AADHAAR NO -", record.aadhaarNo)
        drawSplitRow("PIN CODE -", record.pinCode, "PAN CARD NO -", record.panCardNo, rowH = 24f)
        drawSplitRow("STATE -", FormDropdownCatalogs.toEnglishState(record.state), "DISTRICT -", record.district, rowH = 28f)
        drawSplitRow("TEHSIL -", record.talukaTehsil, "VILLAGE -", record.villageCity)
        drawFullRow("FULL ADDRESS -", record.fullAddress, rowH = 30f)

        drawBanner("BANKING & SECURITY CHEQUE DETAILS")
        drawFullRow("BANK NAME -", record.bankName)
        drawFullRow("BANK ADDRESS -", record.bankAddress, rowH = 28f)
        drawSplitRow("ACCOUNT NO -", record.accountNo, "IFSC CODE -", record.ifscCode)
        drawSplitRow(
            l1 = "SECURITY CHEQUE -",
            v1 = record.securityCheque,
            l2 = "CHEQUE NO -",
            v2 = DealerFormPdfGenerator.formatChequeForDisplay(record.chequeNo),
            rowH = 26f
        )

        if (includeCredentials) {
            drawBanner("LOGIN & ACCESS CREDENTIALS")
            val unsealedPdfPassword = if (record.password.isNotBlank()) {
                PasswordSecurity.unsealAdminViewPassword(record.password).ifBlank { record.password }
            } else {
                ""
            }
            val pdfPasswordDisplay = when {
                unsealedPdfPassword.isNotBlank() -> unsealedPdfPassword
                record.passwordHash.isNotBlank() -> "******** (Protected)"
                else -> "Not Set"
            }
            drawSplitRow("LOGIN ID -", record.loginId, "PASSWORD -", pdfPasswordDisplay, v1Paint = greenValuePaint)
            drawFullRow("ACCOUNT STATUS -", record.accountStatus)
        }

        document.finishPage(page)
        FileOutputStream(targetFile).use { out -> document.writeTo(out) }
        document.close()
        targetFile
    }

    suspend fun downloadPdf(
        context: Context,
        record: UserFormRecord,
        logoPath: String = "",
        includeCredentials: Boolean = true,
        companyProfile: CompanyProfileInfo = CompanyProfileInfo()
    ): Pair<Uri, String> {
        val file = generatePdfFile(context, record, logoPath, includeCredentials, companyProfile)
        val safeName = record.fullName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifEmpty { "Profile_Form" }
        return PdfExportHelper.savePdfToDownloads(context, file, "Profile_${safeName}.pdf")
    }

    suspend fun generateAndSharePdf(
        context: Context,
        record: UserFormRecord,
        logoPath: String = "",
        includeCredentials: Boolean = true,
        companyProfile: CompanyProfileInfo = CompanyProfileInfo()
    ) {
        val file = generatePdfFile(context, record, logoPath, includeCredentials, companyProfile)
        PdfExportHelper.sharePdfFile(
            context = context,
            pdfFile = file,
            subject = "Profile Form - ${record.fullName}",
            chooserTitle = "Share Profile Form PDF"
        )
    }
}
