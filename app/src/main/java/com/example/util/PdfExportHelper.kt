package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object PdfExportHelper {

    /**
     * Shares a generated PDF file using FileProvider and Android's share sheet.
     */
    fun sharePdfFile(
        context: Context,
        pdfFile: File,
        subject: String,
        chooserTitle: String
    ) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, chooserTitle))
    }

    /**
     * Saves a generated PDF into public Downloads/Blackworm on Android 10+ (zero permissions)
     * or app external Downloads folder on Android 7-9, and returns a user-friendly destination string.
     */
    suspend fun savePdfToDownloads(
        context: Context,
        sourceFile: File,
        fileNameWithExt: String
    ): Pair<Uri, String> = withContext(Dispatchers.IO) {
        val cleanName = fileNameWithExt
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .let { if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf" }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, cleanName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Blackworm")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create file in Downloads")
            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out)
                    }
                } ?: throw IllegalStateException("Could not write PDF to Downloads")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
                itemUri to "Downloads/Blackworm/$cleanName"
            } catch (e: Exception) {
                runCatching { resolver.delete(itemUri, null, null) }
                throw e
            }
        } else {
            val outDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            val blackwormDir = File(outDir, "Blackworm").apply { mkdirs() }
            val dest = File(blackwormDir, cleanName)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                }
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
            uri to "Blackworm Downloads/$cleanName"
        }
    }

    /**
     * Draws text cleanly inside a cell box, shrinking font size smoothly down to [minTextSize]
     * and wrapping up to 2 lines if still wider than [maxWidth], so text never overlaps or cuts off.
     */
    fun drawFittedTextInBox(
        canvas: Canvas,
        text: String,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        basePaint: Paint,
        horizontalPadding: Float = 6f,
        minTextSize: Float = 6.2f,
        centered: Boolean = false
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return

        val usableW = (width - horizontalPadding * 2).coerceAtLeast(16f)
        val workPaint = Paint(basePaint).apply {
            isAntiAlias = true
            isSubpixelText = true
            isFilterBitmap = true
            if (typeface == null) {
                typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
            }
        }
        val originalSize = basePaint.textSize

        while (workPaint.textSize > minTextSize && workPaint.measureText(clean) > usableW) {
            workPaint.textSize -= 0.3f
        }

        if (workPaint.measureText(clean) <= usableW) {
            val fm = workPaint.fontMetrics
            val baselineY = top + (height - (fm.bottom - fm.top)) / 2f - fm.top
            val drawX = if (centered) {
                workPaint.textAlign = Paint.Align.CENTER
                left + width / 2f
            } else {
                workPaint.textAlign = Paint.Align.LEFT
                left + horizontalPadding
            }
            canvas.drawText(clean, drawX, baselineY, workPaint)
            return
        }

        // Wrap into 2 lines cleanly if a long value (like full address) still exceeds usableW at minTextSize
        workPaint.textSize = (originalSize * 0.88f).coerceAtLeast(minTextSize)
        val words = clean.split(Regex("\\s+"))
        val line1 = StringBuilder()
        val line2 = StringBuilder()
        for (word in words) {
            val candidate = if (line1.isEmpty()) word else "$line1 $word"
            if (line2.isEmpty() && workPaint.measureText(candidate) <= usableW) {
                line1.clear().append(candidate)
            } else {
                if (line2.isNotEmpty()) line2.append(' ')
                line2.append(word)
            }
        }
        val firstLine = line1.toString().ifEmpty { clean }
        var secondLine = line2.toString()
        while (secondLine.length > 3 && workPaint.measureText(secondLine) > usableW) {
            secondLine = secondLine.dropLast(2).trimEnd() + "…"
        }

        val fm = workPaint.fontMetrics
        val singleH = fm.descent - fm.ascent
        val drawX = if (centered) {
            workPaint.textAlign = Paint.Align.CENTER
            left + width / 2f
        } else {
            workPaint.textAlign = Paint.Align.LEFT
            left + horizontalPadding
        }
        if (secondLine.isEmpty()) {
            var fitted = firstLine
            while (fitted.length > 3 && workPaint.measureText(fitted) > usableW) {
                fitted = fitted.dropLast(2).trimEnd() + "…"
            }
            val baselineY = top + (height - (fm.bottom - fm.top)) / 2f - fm.top
            canvas.drawText(fitted, drawX, baselineY, workPaint)
        } else {
            val lineGap = 2.4f
            val totalTextH = singleH * 2f + lineGap
            val startTop = top + (height - totalTextH) / 2f
            val y1 = startTop - fm.ascent
            val y2 = y1 + singleH + lineGap
            canvas.drawText(firstLine, drawX, y1, workPaint)
            canvas.drawText(secondLine, drawX, y2, workPaint)
        }
    }

    /**
     * Draws a bitmap aspect-filled (center-cropped, upper-biased for portraits) inside [destRect]
     * so ID/passport photos fill their frame edge-to-edge without stretching or white bars.
     */
    fun drawCenterCroppedBitmap(
        canvas: Canvas,
        bitmap: Bitmap,
        destRect: Rect,
        padding: Float = 1.5f
    ) {
        if (bitmap.width <= 0 || bitmap.height <= 0) return
        val dstLeft = destRect.left + padding
        val dstTop = destRect.top + padding
        val dstRight = destRect.right - padding
        val dstBottom = destRect.bottom - padding
        val dstW = (dstRight - dstLeft).coerceAtLeast(1f)
        val dstH = (dstBottom - dstTop).coerceAtLeast(1f)
        val targetRatio = dstW / dstH
        val srcW = bitmap.width
        val srcH = bitmap.height
        val srcRatio = srcW.toFloat() / srcH.toFloat()

        val srcRect = if (srcRatio > targetRatio) {
            val cropW = (srcH * targetRatio).toInt().coerceIn(1, srcW)
            val cropX = ((srcW - cropW) / 2).coerceIn(0, (srcW - cropW).coerceAtLeast(0))
            Rect(cropX, 0, cropX + cropW, srcH)
        } else {
            val cropH = (srcW / targetRatio).toInt().coerceIn(1, srcH)
            val cropY = ((srcH - cropH) * 0.25f).toInt().coerceIn(0, (srcH - cropH).coerceAtLeast(0))
            Rect(0, cropY, srcW, cropY + cropH)
        }
        canvas.drawBitmap(
            bitmap,
            srcRect,
            RectF(dstLeft, dstTop, dstRight, dstBottom),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        )
    }
}
