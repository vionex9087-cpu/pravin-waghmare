package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object PhotoStorageHelper {

    private const val CACHE_SIZE_KB = 24 * 1024 // 24 MB in-memory thumbnail & logo cache

    private val bitmapCache = object : LruCache<String, Bitmap>(CACHE_SIZE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

    suspend fun savePickedPhoto(context: Context, uri: Uri, prefix: String): String =
        withContext(Dispatchers.IO) {
            val isLogo = prefix.contains("logo", ignoreCase = true)
            val dir = File(context.filesDir, "form_photos").apply { mkdirs() }
            val ext = if (isLogo) "png" else "jpg"
            val dest = File(dir, "${prefix}_${UUID.randomUUID()}.$ext")

            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Could not read image stream")

            val maxDim = if (isLogo) 640 else 1280
            val decoded = decodeBytesScaled(rawBytes, maxDim)
            if (decoded != null) {
                FileOutputStream(dest).use { out ->
                    if (isLogo) {
                        decoded.compress(Bitmap.CompressFormat.PNG, 100, out)
                    } else {
                        decoded.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    }
                }
                if (!decoded.isRecycled) decoded.recycle()
            } else {
                FileOutputStream(dest).use { it.write(rawBytes) }
            }
            dest.absolutePath
        }

    fun encodeLogoBase64(path: String): String {
        if (path.isBlank()) return ""
        val bmp = decodeScaledBitmap(path, maxSizePx = 480) ?: return ""
        return runCatching {
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.PNG, 95, baos)
            var bytes = baos.toByteArray()
            if (bytes.size > 150_000) {
                baos.reset()
                bmp.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                bytes = baos.toByteArray()
            }
            if (bytes.size > 180_000) "" else Base64.encodeToString(bytes, Base64.NO_WRAP)
        }.getOrDefault("")
    }

    suspend fun saveLogoFromBase64(context: Context, base64: String): String =
        withContext(Dispatchers.IO) {
            if (base64.isBlank()) return@withContext ""
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val dir = File(context.filesDir, "form_photos").apply { mkdirs() }
            val dest = File(dir, "company_logo_cloud_${bytes.contentHashCode()}.png")
            if (!dest.exists()) {
                FileOutputStream(dest).use { it.write(bytes) }
            }
            dest.absolutePath
        }

    fun decodeScaledBitmap(path: String, maxSizePx: Int = 512): Bitmap? {
        if (path.isBlank()) return null
        return try {
            val file = File(path)
            if (!file.exists()) return null

            val cacheKey = "${path}#${maxSizePx}#${file.lastModified()}"
            bitmapCache.get(cacheKey)?.let { cached ->
                if (!cached.isRecycled) return cached
                bitmapCache.remove(cacheKey)
            }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (bounds.outWidth / sample > maxSizePx || bounds.outHeight / sample > maxSizePx) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(path, opts) ?: return null
            bitmapCache.put(cacheKey, decoded)
            decoded
        } catch (_: Throwable) {
            null
        }
    }

    private fun decodeBytesScaled(bytes: ByteArray, maxSizePx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > maxSizePx || bounds.outHeight / sample > maxSizePx) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        val w = raw.width
        val h = raw.height
        val maxSide = maxOf(w, h)
        if (maxSide <= maxSizePx) return raw
        val ratio = maxSizePx.toFloat() / maxSide.toFloat()
        val scaled = Bitmap.createScaledBitmap(
            raw,
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
            true
        )
        if (scaled != raw && !raw.isRecycled) {
            raw.recycle()
        }
        return scaled
    }
}
