package com.example.util

import android.app.Activity
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.CompanyProfileInfo
import com.example.data.OrderRecord
import com.example.data.OrderStatus
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object OrderImageHelper {

    private val boxMultiplierRegex = Regex("(?:\\*|x|X|×)\\s*(\\d+)")

    private fun normalizeDigits(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '०'..'९' -> sb.append((ch - '०').digitToChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Parses how many single units are inside one box/case from a pack size label.
     * Examples:
     *   "250 ml * 40 नग" -> 40
     *   "500 ml x 20" -> 20
     *   "1 Ltr × 10" -> 10
     *   "2.5 Kg" -> 1
     */
    fun parseUnitsPerBox(packSize: String): Int {
        if (packSize.isBlank()) return 1
        val normalized = normalizeDigits(packSize)
        val match = boxMultiplierRegex.find(normalized) ?: return 1
        val parsed = match.groupValues.getOrNull(1)?.toIntOrNull() ?: return 1
        return if (parsed > 1) parsed else 1
    }

    private fun formatNum(value: Double): String {
        return if (value % 1.0 == 0.0) {
            value.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
        }
    }

    private fun sanitizeFileName(raw: String): String =
        raw.trim().replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "Order" }

    private fun makeStaticLayout(
        text: String,
        paint: TextPaint,
        width: Int,
        align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ): StaticLayout {
        val safeW = width.coerceAtLeast(24)
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, safeW)
            .setAlignment(align)
            .setLineSpacing(2f, 1.08f)
            .setIncludePad(false)
            .build()
    }

    fun renderOrderBitmap(
        context: Context,
        companyName: String,
        logoPath: String = "",
        order: OrderRecord,
        hideRatesAndTotals: Boolean,
        companyProfile: CompanyProfileInfo? = null
    ): Bitmap {
        val resolvedProfile = companyProfile ?: CompanyProfileInfo(companyName = companyName)
        val displayCompanyName = companyName.ifBlank { resolvedProfile.displayCompanyName }
        val width = 1080
        val pad = 40f
        val contentW = width - pad * 2f

        val boldTypeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val regularTypeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)

        val productTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 23f
            typeface = boldTypeface
        }
        val packTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#374151")
            textSize = 21f
            typeface = regularTypeface
        }

        // Column widths
        val srW = 68f
        val qtyW: Float
        val rateW: Float
        val amtW: Float
        val packW: Float
        val prodW: Float

        if (hideRatesAndTotals) {
            rateW = 0f
            amtW = 0f
            qtyW = 190f
            packW = 260f
            prodW = contentW - srW - packW - qtyW
        } else {
            amtW = 165f
            rateW = 145f
            qtyW = 125f
            packW = 205f
            prodW = contentW - srW - packW - qtyW - rateW - amtW
        }

        // Pre-measure row heights & wrapped headers/notes so long Marathi/English text never clips
        val dealerValuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 26f
            typeface = boldTypeface
        }
        val companyLayoutPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C62828")
            textSize = 31f
            typeface = boldTypeface
        }
        val letterheadDetailPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 18.5f
            typeface = boldTypeface
        }
        val letterheadContactPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 17.5f
            typeface = regularTypeface
        }
        val letterheadTextW = (contentW - 160f).toInt().coerceAtLeast(320)
        val companyLayout = makeStaticLayout(displayCompanyName, companyLayoutPaint, letterheadTextW, Layout.Alignment.ALIGN_CENTER)
        val cinGstLayout = resolvedProfile.cinGstDisplayLine.takeIf { it.isNotBlank() }?.let {
            makeStaticLayout(it, letterheadDetailPaint, letterheadTextW, Layout.Alignment.ALIGN_CENTER)
        }
        val addressLayout = resolvedProfile.displayAddress.takeIf { it.isNotBlank() }?.let {
            makeStaticLayout("Address: $it", letterheadDetailPaint, letterheadTextW, Layout.Alignment.ALIGN_CENTER)
        }
        val contactLayout = resolvedProfile.contactDisplayLine.takeIf { it.isNotBlank() }?.let {
            makeStaticLayout(it, letterheadContactPaint, letterheadTextW, Layout.Alignment.ALIGN_CENTER)
        }
        val letterheadTextTotalH = companyLayout.height +
            (cinGstLayout?.height?.plus(6) ?: 0) +
            (addressLayout?.height?.plus(6) ?: 0) +
            (contactLayout?.height?.plus(6) ?: 0)
        val letterheadTopH = maxOf(130f, 24f + letterheadTextTotalH + 24f)
        val metaBarH = 56f
        val headerH = letterheadTopH + metaBarH

        val dealerNameLayout = makeStaticLayout(
            order.dealerName.ifBlank { "-" },
            dealerValuePaint,
            (contentW - 40f).toInt()
        )
        val dealerBoxH = maxOf(146f, 44f + dealerNameLayout.height + 76f)
        val tableHeaderH = 54f
        val rowLayouts = order.items.map { item ->
            val pLayout = makeStaticLayout(item.productName.ifBlank { "-" }, productTextPaint, (prodW - 20f).toInt())
            val pkLayout = makeStaticLayout(item.packSize.ifBlank { "-" }, packTextPaint, (packW - 16f).toInt(), Layout.Alignment.ALIGN_CENTER)
            val unitsPerBox = parseUnitsPerBox(item.packSize)
            val qtyLabel = if (unitsPerBox > 1) "${formatNum(item.qty)} Box" else formatNum(item.qty)
            val rowH = maxOf(56f, pLayout.height + 24f, pkLayout.height + 24f)
            Triple(pLayout, pkLayout, Pair(qtyLabel, rowH))
        }
        val totalRowsH = rowLayouts.sumOf { it.third.second.toDouble() }.toFloat().coerceAtLeast(56f)
        val totalRowH = if (hideRatesAndTotals) 0f else 62f

        val extraNotes = buildList {
            if (order.orderNotes.isNotBlank()) add("Order Note: ${order.orderNotes}")
            if (order.packingBoxes > 0) add("Packed: ${order.packingBoxes} boxes (${formatNum(order.packingWeightKg)} kg)")
            if (order.lrDocketNo.isNotBlank() || order.vehicleNo.isNotBlank()) {
                add("LR: ${order.lrDocketNo.ifBlank { "-" }}  |  Vehicle: ${order.vehicleNo.ifBlank { "-" }}  |  Transport: ${order.transporterName.ifBlank { "-" }}")
            }
            if (order.deliveredToName.isNotBlank()) add("POD: ${order.deliveredToName} ${order.deliveryNotes}".trim())
        }
        val noteTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#78350F")
            textSize = 19f
            typeface = boldTypeface
        }
        val noteLayouts = extraNotes.map { line ->
            makeStaticLayout(line, noteTextPaint, (contentW - 36f).toInt())
        }
        val notesH = if (noteLayouts.isNotEmpty()) {
            28f + noteLayouts.sumOf { (it.height + 10).toDouble() }.toFloat()
        } else 0f
        val footerH = 74f

        val height = (pad + headerH + 20f + dealerBoxH + 24f + tableHeaderH + totalRowsH + totalRowH + (if (notesH > 0f) 20f + notesH else 0f) + 24f + footerH + pad).toInt()
            .coerceAtLeast(720)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val outerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRect(18f, 18f, width - 18f, height - 18f, outerBorderPaint)

        // Complete Target-Sheet-style company letterhead on pure white
        var y = pad
        val brandColor = Color.parseColor("#0F766E")
        val headerRect = RectF(pad, y, width - pad, y + headerH)
        val headerBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
        }
        canvas.drawRect(headerRect, headerBorder)

        val logoBoxSize = 112f
        val logoTop = y + (letterheadTopH - logoBoxSize) / 2f
        PdfLogoHelper.drawCompanyLogo(
            context = context,
            canvas = canvas,
            logoPath = logoPath,
            left = pad + 18f,
            top = logoTop,
            boxWidth = logoBoxSize,
            boxHeight = logoBoxSize
        )

        val textStartX = pad + 144f
        var curTextY = y + (letterheadTopH - letterheadTextTotalH) / 2f
        canvas.save()
        canvas.translate(textStartX, curTextY)
        companyLayout.draw(canvas)
        canvas.restore()
        curTextY += companyLayout.height + 6f
        cinGstLayout?.let {
            canvas.save()
            canvas.translate(textStartX, curTextY)
            it.draw(canvas)
            canvas.restore()
            curTextY += it.height + 6f
        }
        addressLayout?.let {
            canvas.save()
            canvas.translate(textStartX, curTextY)
            it.draw(canvas)
            canvas.restore()
            curTextY += it.height + 6f
        }
        contactLayout?.let {
            canvas.save()
            canvas.translate(textStartX, curTextY)
            it.draw(canvas)
            canvas.restore()
        }

        // Divider between letterhead and document meta strip
        val metaTopY = y + letterheadTopH
        canvas.drawLine(pad, metaTopY, width - pad, metaTopY, headerBorder)
        canvas.drawRect(
            RectF(pad + 1f, metaTopY + 1f, width - pad - 1f, y + headerH - 1f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E6F7F5") }
        )

        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F766E")
            textSize = 21f
            typeface = boldTypeface
        }
        val metaRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 18.5f
            typeface = boldTypeface
            textAlign = Paint.Align.RIGHT
        }
        val dateFmt = SimpleDateFormat("dd/MM/yyyy, hh:mm a", Locale.US)

        canvas.drawText(
            if (hideRatesAndTotals) "DISPATCH SLIP" else "ORDER SHEET",
            pad + 20f,
            metaTopY + 35f,
            subtitlePaint
        )

        // Status pill
        val statusColor = when (order.status) {
            OrderStatus.SUBMITTED -> Color.parseColor("#B45309")
            OrderStatus.APPROVED -> Color.parseColor("#1D4ED8")
            OrderStatus.PACKING -> Color.parseColor("#C2410C")
            OrderStatus.DISPATCHED -> Color.parseColor("#6D28D9")
            OrderStatus.DELIVERED -> Color.parseColor("#047857")
            OrderStatus.REJECTED -> Color.parseColor("#B91C1C")
            else -> Color.parseColor("#1D4ED8")
        }
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 16f
            typeface = boldTypeface
            textAlign = Paint.Align.CENTER
        }
        val badgeW = maxOf(122f, badgeTextPaint.measureText(order.status) + 28f)
        val badgeRect = RectF(width - pad - 16f - badgeW, metaTopY + 13f, width - pad - 16f, metaTopY + 43f)
        canvas.drawRoundRect(badgeRect, 7f, 7f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = statusColor })
        val badgeFm = badgeTextPaint.fontMetrics
        canvas.drawText(order.status, badgeRect.centerX(), badgeRect.centerY() - (badgeFm.ascent + badgeFm.descent) / 2f, badgeTextPaint)

        canvas.drawText(
            "Order: ${order.orderNo}   |   ${dateFmt.format(Date(order.createdAtMillis))}",
            badgeRect.left - 18f,
            metaTopY + 35f,
            metaRightPaint
        )

        y += headerH + 20f

        // Dealer Box
        val dealerRect = RectF(pad, y, width - pad, y + dealerBoxH)
        canvas.drawRoundRect(dealerRect, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") })
        canvas.drawRoundRect(dealerRect, 12f, 12f, outerBorderPaint.apply { strokeWidth = 2f; color = Color.parseColor("#CBD5E1") })

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 17f
            typeface = boldTypeface
        }
        val subValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 20f
            typeface = regularTypeface
        }

        canvas.drawText("DEALER / PARTY NAME", pad + 20f, y + 32f, labelPaint)
        canvas.save()
        canvas.translate(pad + 20f, y + 44f)
        dealerNameLayout.draw(canvas)
        canvas.restore()
        val dealerMetaStartY = y + 44f + dealerNameLayout.height + 28f
        val contactLine = listOfNotNull(
            order.dealerMobile.takeIf { it.isNotBlank() }?.let { "Mobile: $it" },
            order.dealerVillage.takeIf { it.isNotBlank() }?.let { "Place: $it" }
        ).joinToString("   •   ")
        if (contactLine.isNotBlank()) {
            canvas.drawText(contactLine, pad + 20f, dealerMetaStartY, subValuePaint)
            canvas.drawText("Order By: ${order.officerName.ifBlank { "-" }}", pad + 20f, dealerMetaStartY + 30f, subValuePaint)
        } else {
            canvas.drawText("Order By: ${order.officerName.ifBlank { "-" }}", pad + 20f, dealerMetaStartY, subValuePaint)
        }

        y += dealerBoxH + 24f

        // Table Header
        val tableLeft = pad
        val tableRight = width - pad
        val tableTop = y
        val headerFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = brandColor }
        canvas.drawRect(tableLeft, y, tableRight, y + tableHeaderH, headerFill)

        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 20f
            typeface = boldTypeface
            textAlign = Paint.Align.CENTER
        }
        val thFm = thPaint.fontMetrics
        val thBaseline = y + tableHeaderH / 2f - (thFm.ascent + thFm.descent) / 2f

        val colXs = mutableListOf(tableLeft)
        colXs.add(colXs.last() + srW)
        colXs.add(colXs.last() + prodW)
        colXs.add(colXs.last() + packW)
        colXs.add(colXs.last() + qtyW)
        if (!hideRatesAndTotals) {
            colXs.add(colXs.last() + rateW)
            colXs.add(colXs.last() + amtW)
        }

        canvas.drawText("Sr.", (colXs[0] + colXs[1]) / 2f, thBaseline, thPaint)
        canvas.drawText("Product Name", (colXs[1] + colXs[2]) / 2f, thBaseline, thPaint)
        canvas.drawText("Packing Size", (colXs[2] + colXs[3]) / 2f, thBaseline, thPaint)
        canvas.drawText(if (hideRatesAndTotals) "Qty / Box" else "Qty", (colXs[3] + colXs[4]) / 2f, thBaseline, thPaint)
        if (!hideRatesAndTotals) {
            canvas.drawText("Rate ₹", (colXs[4] + colXs[5]) / 2f, thBaseline, thPaint)
            canvas.drawText("Amount ₹", (colXs[5] + colXs[6]) / 2f, thBaseline, thPaint)
        }

        y += tableHeaderH

        val cellNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 21f
            typeface = boldTypeface
            textAlign = Paint.Align.CENTER
        }
        val zebraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") }
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1.6f
        }

        order.items.forEachIndexed { idx, item ->
            val (pLayout, pkLayout, qtyAndH) = rowLayouts[idx]
            val qtyLabel = qtyAndH.first
            val rowH = qtyAndH.second
            if (idx % 2 == 1) {
                canvas.drawRect(tableLeft, y, tableRight, y + rowH, zebraPaint)
            }
            val centerY = y + rowH / 2f
            val fm = cellNumPaint.fontMetrics
            val baseline = centerY - (fm.ascent + fm.descent) / 2f

            canvas.drawText("${idx + 1}", (colXs[0] + colXs[1]) / 2f, baseline, cellNumPaint)

            canvas.save()
            canvas.translate(colXs[1] + 10f, centerY - pLayout.height / 2f)
            pLayout.draw(canvas)
            canvas.restore()

            canvas.save()
            canvas.translate(colXs[2] + 8f, centerY - pkLayout.height / 2f)
            pkLayout.draw(canvas)
            canvas.restore()

            canvas.drawText(qtyLabel, (colXs[3] + colXs[4]) / 2f, baseline, cellNumPaint)

            if (!hideRatesAndTotals) {
                canvas.drawText("₹${formatNum(item.rate)}", (colXs[4] + colXs[5]) / 2f, baseline, cellNumPaint)
                canvas.drawText("₹${formatNum(item.lineTotal)}", (colXs[5] + colXs[6]) / 2f, baseline, cellNumPaint)
            }

            y += rowH
            canvas.drawLine(tableLeft, y, tableRight, y, gridPaint)
        }

        if (order.items.isEmpty()) {
            val rowH = 56f
            val fm = cellNumPaint.fontMetrics
            canvas.drawText("No items", (tableLeft + tableRight) / 2f, y + rowH / 2f - (fm.ascent + fm.descent) / 2f, cellNumPaint)
            y += rowH
            canvas.drawLine(tableLeft, y, tableRight, y, gridPaint)
        }

        // Total row (ONLY when rates & totals are visible)
        if (!hideRatesAndTotals) {
            canvas.drawRect(tableLeft, y, tableRight, y + totalRowH, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EDE9FE") })
            val totalLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = brandColor
                textSize = 24f
                typeface = boldTypeface
                textAlign = Paint.Align.RIGHT
            }
            val totalValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = brandColor
                textSize = 25f
                typeface = boldTypeface
                textAlign = Paint.Align.CENTER
            }
            val fm = totalValPaint.fontMetrics
            val baseline = y + totalRowH / 2f - (fm.ascent + fm.descent) / 2f
            canvas.drawText("Total Bill (${order.items.size} items):", colXs[5] - 16f, baseline, totalLabelPaint)
            canvas.drawText("₹${formatNum(order.totalAmount)}", (colXs[5] + colXs[6]) / 2f, baseline, totalValPaint)
            y += totalRowH
            canvas.drawLine(tableLeft, y, tableRight, y, gridPaint)
        }

        // Continuous vertical & outer table gridlines
        val tableBottom = y
        val borderStrong = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            strokeWidth = 2f
            style = Paint.Style.STROKE
        }
        canvas.drawRect(tableLeft, tableTop, tableRight, tableBottom, borderStrong)
        for (i in 1 until colXs.lastIndex) {
            canvas.drawLine(colXs[i], tableTop, colXs[i], tableBottom, gridPaint)
        }

        if (noteLayouts.isNotEmpty()) {
            y += 20f
            val noteBox = RectF(pad, y, width - pad, y + notesH)
            canvas.drawRoundRect(noteBox, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFFBEB") })
            canvas.drawRoundRect(noteBox, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FCD34D")
                style = Paint.Style.STROKE
                strokeWidth = 1.6f
            })
            var ny = y + 16f
            noteLayouts.forEach { layout ->
                canvas.save()
                canvas.translate(pad + 18f, ny)
                layout.draw(canvas)
                canvas.restore()
                ny += layout.height + 10f
            }
            y += notesH
        }

        val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 17f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "Generated on ${dateFmt.format(Date())}  •  ${companyName.ifBlank { "Blackworm Agritech" }}",
            width / 2f,
            height - pad - 14f,
            footPaint
        )

        return bitmap
    }

    fun writeOrderImageToCache(
        context: Context,
        companyName: String,
        logoPath: String = "",
        order: OrderRecord,
        hideRatesAndTotals: Boolean,
        companyProfile: CompanyProfileInfo? = null
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, "order_sheets").apply { mkdirs() }
        // Prune old cached order PNGs (> 24 hours) so cache stays small
        val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        dir.listFiles()?.forEach { f ->
            if (f.isFile && f.lastModified() < cutoff) runCatching { f.delete() }
        }
        val fileName = "${sanitizeFileName(order.orderNo)}_${System.currentTimeMillis()}.png"
        val file = File(dir, fileName)
        val bitmap = renderOrderBitmap(context, companyName, logoPath, order, hideRatesAndTotals, companyProfile)
        try {
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
        } finally {
            bitmap.recycle()
        }
        file
    }

    fun saveOrderImageToGallery(
        context: Context,
        companyName: String,
        logoPath: String = "",
        order: OrderRecord,
        hideRatesAndTotals: Boolean,
        companyProfile: CompanyProfileInfo? = null
    ): Result<Uri> = runCatching {
        val displayName = "Order_${sanitizeFileName(order.orderNo)}_${System.currentTimeMillis()}.png"
        val bitmap = renderOrderBitmap(context, companyName, logoPath, order, hideRatesAndTotals, companyProfile)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/BlackwormOrders")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Could not create gallery entry.")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                    } ?: throw IllegalStateException("Could not open gallery stream.")
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    uri
                } catch (e: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw e
                }
            } else {
                val dir = File(context.cacheDir, "order_sheets").apply { mkdirs() }
                val file = File(dir, displayName)
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                }
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
        } finally {
            bitmap.recycle()
        }
    }

    fun shareOrderImageOnWhatsApp(
        context: Context,
        companyName: String,
        logoPath: String = "",
        order: OrderRecord,
        hideRatesAndTotals: Boolean,
        companyProfile: CompanyProfileInfo? = null
    ): Result<Unit> = runCatching {
        val file = writeOrderImageToCache(context, companyName, logoPath, order, hideRatesAndTotals, companyProfile).getOrThrow()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val dealerCaption = order.dealerName.trim()
        val isActivity = context is Activity

        val waIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, dealerCaption)
            clipData = ClipData.newRawUri("Order Image", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (!isActivity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            setPackage("com.whatsapp")
        }
        runCatching {
            context.startActivity(waIntent)
        }.onFailure {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, dealerCaption)
                clipData = ClipData.newRawUri("Order Image", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(fallback, "Share Order Image").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (!isActivity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
    }
}
