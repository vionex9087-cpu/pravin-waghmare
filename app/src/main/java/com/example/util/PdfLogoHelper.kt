package com.example.util

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.example.R

object PdfLogoHelper {

    fun drawCompanyLogo(
        context: Context,
        canvas: Canvas,
        logoPath: String,
        left: Float,
        top: Float,
        boxWidth: Float,
        boxHeight: Float
    ) {
        val customBitmap = PhotoStorageHelper.decodeScaledBitmap(logoPath, 1024)
        val bitmap = customBitmap ?: runCatching {
            BitmapFactory.decodeResource(
                context.resources,
                R.drawable.company_logo_official,
                BitmapFactory.Options().apply { inScaled = false }
            )
        }.getOrNull()
        if (bitmap != null && bitmap.width > 0 && bitmap.height > 0) {
            val scale = minOf(boxWidth / bitmap.width.toFloat(), boxHeight / bitmap.height.toFloat())
            val drawW = bitmap.width * scale
            val drawH = bitmap.height * scale
            val drawLeft = left + (boxWidth - drawW) / 2f
            val drawTop = top + (boxHeight - drawH) / 2f
            val dest = RectF(drawLeft, drawTop, drawLeft + drawW, drawTop + drawH)
            canvas.drawBitmap(bitmap, null, dest, Paint(Paint.FILTER_BITMAP_FLAG))
            return
        }

        // Minimal fallback if bitmap decode is unavailable
        val greenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#16A34A") }
        val orangePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F59E0B") }
        val logoX = left + (boxWidth - 38f) / 2f
        val y = top

        val leftLeaf = Path().apply {
            moveTo(logoX + 18f, y + 14f)
            cubicTo(logoX + 16f, y + 4f, logoX + 8f, y + 1f, logoX + 2f, y)
            cubicTo(logoX + 3f, y + 9f, logoX + 10f, y + 13f, logoX + 18f, y + 14f)
            close()
        }
        canvas.drawPath(leftLeaf, greenPaint)

        val rightLeaf = Path().apply {
            moveTo(logoX + 20f, y + 14f)
            cubicTo(logoX + 22f, y + 4f, logoX + 30f, y + 1f, logoX + 36f, y)
            cubicTo(logoX + 35f, y + 9f, logoX + 28f, y + 13f, logoX + 20f, y + 14f)
            close()
        }
        canvas.drawPath(rightLeaf, orangePaint)

        val baPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C62828")
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("BA", logoX + 19f, y + 28f, baPaint)

        val bwPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C62828")
            textSize = 7.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("BLACKWORM", logoX + 19f, y + 38f, bwPaint)
    }
}
