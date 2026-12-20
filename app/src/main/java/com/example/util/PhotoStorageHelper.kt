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

    const val MAX_UPLOAD_BYTES: Long = 20L * 1024L * 1024L // 20 MB

    private val BLOCKED_EXTENSIONS: Set<String> = setOf(
        "apk", "aab", "dex", "jar", "so", "exe", "bat", "cmd",
        "sh", "msi", "ps1", "vbs", "com", "scr", "elf", "bin",
        "js", "jse", "wsf", "hta"
    )

    private val BLOCKED_MIME_TYPES: Set<String> = setOf(
        "application/vnd.android.package-archive",
        "application/x-msdownload",
        "application/x-dosexec",
        "application/x-executable",
        "application/x-sharedlib",
        "application/x-sh",
        "application/x-shellscript",
        "application/java-archive",
        "application/x-bat",
        "text/javascript",
        "application/javascript"
    )

    data class FileValidationInfo(
        val displayName: String,
        val extension: String,
        val mimeType: String,
        val sizeBytes: Long
    )

    fun validateFileMetadata(
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        maxBytes: Long = MAX_UPLOAD_BYTES
    ): Result<FileValidationInfo> {
        val cleanName = fileName.trim().ifBlank { "attachment" }
        val ext = cleanName.substringAfterLast('.', "").lowercase(java.util.Locale.US)
        val cleanMime = mimeType.trim().lowercase(java.util.Locale.US)

        if (ext in BLOCKED_EXTENSIONS || cleanMime in BLOCKED_MIME_TYPES) {
            return Result.failure(
                SecurityException(
                    "Unsafe file type blocked (${ext.ifBlank { cleanMime }}). Please select a Photo, PDF, Excel, Word, CSV, or Video file."
                )
            )
        }
        if (sizeBytes > maxBytes) {
            val sizeMb = sizeBytes / (1024.0 * 1024.0)
            val maxMb = maxBytes / (1024L * 1024L)
            return Result.failure(
                IllegalArgumentException(
                    "Selected file (${"%.1f".format(java.util.Locale.US, sizeMb)} MB) exceeds the $maxMb MB safety limit."
                )
            )
        }
        return Result.success(
            FileValidationInfo(
                displayName = cleanName,
                extension = ext,
                mimeType = cleanMime,
                sizeBytes = sizeBytes
            )
        )
    }

    fun validatePickedFile(
        context: Context,
        uri: Uri,
        maxBytes: Long = MAX_UPLOAD_BYTES
    ): Result<FileValidationInfo> {
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
        var name = ""
        var reportedSize = -1L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(
                    android.provider.OpenableColumns.DISPLAY_NAME,
                    android.provider.OpenableColumns.SIZE
                ),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) name = c.getString(nameIdx).orEmpty()
                    val sizeIdx = c.getColumnIndex(android.provider.OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) {
                        reportedSize = c.getLong(sizeIdx)
                    }
                }
            }
        }
        val finalName = name.ifBlank { uri.lastPathSegment.orEmpty() }.ifBlank { "attachment" }
        return validateFileMetadata(
            fileName = finalName,
            mimeType = mime,
            sizeBytes = reportedSize,
            maxBytes = maxBytes
        )
    }

    suspend fun savePickedPhoto(context: Context, uri: Uri, prefix: String): String =
        withContext(Dispatchers.IO) {
            val validated = validatePickedFile(context, uri, MAX_UPLOAD_BYTES).getOrThrow()
            val isLogo = prefix.contains("logo", ignoreCase = true)
            val dir = File(context.filesDir, "form_photos").apply { mkdirs() }
            val ext = if (isLogo) "png" else "jpg"
            val dest = File(dir, "${prefix}_${UUID.randomUUID()}.$ext")
            val maxDim = 1200

            val mime = validated.mimeType
            val displayName = validated.displayName
            val fileExt = validated.extension

            val rawBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = stream.read(chunk)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_UPLOAD_BYTES) {
                        throw IllegalArgumentException(
                            "Selected file exceeds the ${MAX_UPLOAD_BYTES / (1024L * 1024L)} MB safety limit."
                        )
                    }
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            } ?: throw IllegalStateException("Could not read selected file stream")

            var decoded = decodeAnyImageBitmap(context, uri, rawBytes, maxDim)
            if (decoded == null && (mime == "application/pdf" || fileExt == "pdf" || startsWithPdfHeader(rawBytes))) {
                decoded = renderFirstPdfPage(context, uri, maxDim)
            }
            if (decoded == null && (mime.startsWith("video/") || fileExt in listOf("mp4", "mov", "mkv", "avi", "webm", "3gp", "m4v"))) {
                decoded = extractVideoFrame(context, uri, maxDim)
            }
            if (decoded == null) {
                decoded = renderFileBadgeBitmap(displayName, fileExt.ifBlank { mime.substringAfter('/', "FILE") })
            }

            if (isLogo) {
                FileOutputStream(dest).use { out ->
                    decoded.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            } else {
                val isIdFramePhoto = prefix.startsWith("user", ignoreCase = true) ||
                    prefix.startsWith("dealer", ignoreCase = true) ||
                    prefix.startsWith("travel", ignoreCase = true) ||
                    prefix.startsWith("loc_pin", ignoreCase = true)
                val finalBmp = if (isIdFramePhoto) {
                    val cropped = cropToIdPassportBitmap(
                        source = decoded,
                        targetWidthRatio = 3f,
                        targetHeightRatio = 4f,
                        targetMaxEdgePx = 1080
                    )
                    if (cropped !== decoded && !decoded.isRecycled) decoded.recycle()
                    cropped
                } else {
                    decoded
                }
                val compressed = compressJpegAdaptive(finalBmp, maxBytes = 340_000, qualities = intArrayOf(92, 86, 80))
                FileOutputStream(dest).use { out ->
                    out.write(compressed)
                }
                if (!finalBmp.isRecycled) finalBmp.recycle()
                return@withContext dest.absolutePath
            }
            if (!decoded.isRecycled) decoded.recycle()
            dest.absolutePath
        }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        var name = ""
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = c.getString(idx).orEmpty()
                }
            }
        }
        return name.ifBlank { uri.lastPathSegment.orEmpty() }.ifBlank { "attachment" }
    }

    private fun startsWithPdfHeader(bytes: ByteArray): Boolean =
        bytes.size >= 4 &&
            bytes[0] == '%'.code.toByte() &&
            bytes[1] == 'P'.code.toByte() &&
            bytes[2] == 'D'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()

    private fun decodeAnyImageBitmap(context: Context, uri: Uri, rawBytes: ByteArray, maxDim: Int): Bitmap? {
        val rawBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, rawBounds)
        val exifOrientation = readExifOrientation(rawBytes)

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            val imageDecoderBmp = runCatching {
                val source = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
                android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                    val maxSide = maxOf(info.size.width, info.size.height)
                    if (maxSide > maxDim) {
                        val ratio = maxDim.toFloat() / maxSide.toFloat()
                        decoder.setTargetSize(
                            (info.size.width * ratio).toInt().coerceAtLeast(1),
                            (info.size.height * ratio).toInt().coerceAtLeast(1)
                        )
                    }
                }
            }.getOrNull()
            if (imageDecoderBmp != null) {
                val expectsSwap = exifOrientation == android.media.ExifInterface.ORIENTATION_ROTATE_90 ||
                    exifOrientation == android.media.ExifInterface.ORIENTATION_ROTATE_270 ||
                    exifOrientation == android.media.ExifInterface.ORIENTATION_TRANSPOSE ||
                    exifOrientation == android.media.ExifInterface.ORIENTATION_TRANSVERSE
                val rawIsLandscape = rawBounds.outWidth > rawBounds.outHeight
                val decIsLandscape = imageDecoderBmp.width > imageDecoderBmp.height
                val imageDecoderAlreadyRotated = !expectsSwap || (rawIsLandscape != decIsLandscape)
                return if (imageDecoderAlreadyRotated) {
                    imageDecoderBmp
                } else {
                    applyExifOrientationIfNeeded(imageDecoderBmp, rawBytes)
                }
            }
        }
        val fallbackBmp = decodeBytesScaled(rawBytes, maxDim) ?: return null
        return applyExifOrientationIfNeeded(fallbackBmp, rawBytes)
    }

    private fun readExifOrientation(rawBytes: ByteArray): Int =
        runCatching {
            val exif = android.media.ExifInterface(java.io.ByteArrayInputStream(rawBytes))
            exif.getAttributeInt(
                android.media.ExifInterface.TAG_ORIENTATION,
                android.media.ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(android.media.ExifInterface.ORIENTATION_NORMAL)

    private fun applyExifOrientationIfNeeded(bitmap: Bitmap, rawBytes: ByteArray): Bitmap {
        return runCatching {
            val orientation = readExifOrientation(rawBytes)
            val matrix = android.graphics.Matrix()
            when (orientation) {
                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                android.media.ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.postRotate(90f)
                    matrix.postScale(-1f, 1f)
                }
                android.media.ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.postRotate(270f)
                    matrix.postScale(-1f, 1f)
                }
                else -> return bitmap
            }
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated != bitmap && !bitmap.isRecycled) bitmap.recycle()
            rotated
        }.getOrDefault(bitmap)
    }

    /**
     * Automatically frames any landscape, full-body, or portrait photo into an ID/passport frame
     * ([targetWidthRatio] : [targetHeightRatio], default 3:4). Uses Android FaceDetector when a face
     * is present to center head & shoulders cleanly; falls back to upper-third portrait crop.
     */
    fun cropToIdPassportBitmap(
        source: Bitmap,
        targetWidthRatio: Float = 3f,
        targetHeightRatio: Float = 4f,
        targetMaxEdgePx: Int = 1080
    ): Bitmap {
        val srcW = source.width.coerceAtLeast(1)
        val srcH = source.height.coerceAtLeast(1)
        val desiredRatio = (targetWidthRatio / targetHeightRatio.coerceAtLeast(0.1f)).coerceAtLeast(0.1f)
        val srcRatio = srcW.toFloat() / srcH.toFloat()

        var cropW: Int
        var cropH: Int
        var cropX: Int
        var cropY: Int

        val faceCrop = detectFacePassportRect(source, desiredRatio)
        if (faceCrop != null) {
            cropX = faceCrop.left.coerceIn(0, (srcW - 1).coerceAtLeast(0))
            cropY = faceCrop.top.coerceIn(0, (srcH - 1).coerceAtLeast(0))
            cropW = faceCrop.width().coerceIn(1, srcW - cropX)
            cropH = faceCrop.height().coerceIn(1, srcH - cropY)
        } else if (srcRatio > desiredRatio) {
            // Landscape / wider than frame -> trim sides evenly around center
            cropH = srcH
            cropW = (srcH * desiredRatio).toInt().coerceIn(1, srcW)
            cropX = ((srcW - cropW) / 2).coerceIn(0, (srcW - cropW).coerceAtLeast(0))
            cropY = 0
        } else {
            // Portrait / taller than frame -> bias crop slightly upward (~25%) to keep face centered
            cropW = srcW
            cropH = (srcW / desiredRatio).toInt().coerceIn(1, srcH)
            cropX = 0
            cropY = ((srcH - cropH) * 0.25f).toInt().coerceIn(0, (srcH - cropH).coerceAtLeast(0))
        }

        val cropped = if (cropX == 0 && cropY == 0 && cropW == srcW && cropH == srcH) {
            source
        } else {
            Bitmap.createBitmap(source, cropX, cropY, cropW, cropH)
        }

        val maxCroppedEdge = maxOf(cropped.width, cropped.height)
        if (maxCroppedEdge <= targetMaxEdgePx) return cropped
        val scale = targetMaxEdgePx.toFloat() / maxCroppedEdge.toFloat()
        val targetW = (cropped.width * scale).toInt().coerceAtLeast(1)
        val targetH = (cropped.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
        if (cropped !== source && cropped !== scaled && !cropped.isRecycled) {
            cropped.recycle()
        }
        return scaled
    }

    private fun detectFacePassportRect(source: Bitmap, desiredRatio: Float): android.graphics.Rect? {
        return runCatching {
            val srcW = source.width
            val srcH = source.height
            if (srcW < 64 || srcH < 64) return null
            val detectMax = 480
            val scale = (detectMax.toFloat() / maxOf(srcW, srcH).toFloat()).coerceAtMost(1f)
            val detW = ((srcW * scale).toInt() and 1.inv()).coerceAtLeast(2) // FaceDetector prefers even width
            val detH = (srcH * scale).toInt().coerceAtLeast(2)
            val scaled = Bitmap.createScaledBitmap(source, detW, detH, true)
            val rgb565 = if (scaled.config == Bitmap.Config.RGB_565) scaled else scaled.copy(Bitmap.Config.RGB_565, false)
            if (scaled !== source && scaled !== rgb565 && !scaled.isRecycled) scaled.recycle()
            if (rgb565 == null) return null

            val faces = arrayOfNulls<android.media.FaceDetector.Face>(1)
            val count = android.media.FaceDetector(detW, detH, 1).findFaces(rgb565, faces)
            if (rgb565 !== source && !rgb565.isRecycled) rgb565.recycle()
            val face = if (count > 0) faces[0] else null
            if (face == null || face.confidence() < 0.4f) return null

            val mid = android.graphics.PointF()
            face.getMidPoint(mid)
            val invScaleX = srcW.toFloat() / detW.toFloat()
            val invScaleY = srcH.toFloat() / detH.toFloat()
            val eyeDistPx = face.eyesDistance() * invScaleX
            if (eyeDistPx <= 4f) return null

            val centerX = mid.x * invScaleX
            val eyeY = mid.y * invScaleY
            // Passport head & shoulders height ~5.2x eye distance
            var boxH = (eyeDistPx * 5.2f).coerceIn(srcH * 0.25f, srcH.toFloat())
            var boxW = boxH * desiredRatio
            if (boxW > srcW) {
                boxW = srcW.toFloat()
                boxH = (boxW / desiredRatio).coerceAtMost(srcH.toFloat())
            }
            val left = (centerX - boxW / 2f).coerceIn(0f, (srcW - boxW).coerceAtLeast(0f))
            // Keep ~36% headroom above eyes
            val top = (eyeY - boxH * 0.36f).coerceIn(0f, (srcH - boxH).coerceAtLeast(0f))
            android.graphics.Rect(
                left.toInt(),
                top.toInt(),
                (left + boxW).toInt().coerceAtMost(srcW),
                (top + boxH).toInt().coerceAtMost(srcH)
            )
        }.getOrNull()
    }

    private fun renderFirstPdfPage(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        return runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                android.graphics.pdf.PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount <= 0) return@use null
                    renderer.openPage(0).use { page ->
                        val ratio = maxDim.toFloat() / maxOf(page.width, page.height).coerceAtLeast(1)
                        val w = (page.width * ratio).toInt().coerceIn(240, maxDim)
                        val h = (page.height * ratio).toInt().coerceIn(240, maxDim)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        android.graphics.Canvas(bmp).drawColor(android.graphics.Color.WHITE)
                        page.render(bmp, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }
        }.getOrNull()
    }

    private fun extractVideoFrame(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val retriever = android.media.MediaMetadataRetriever()
        return runCatching {
            retriever.setDataSource(context, uri)
            val raw = retriever.getFrameAtTime(500_000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
                ?: return@runCatching null
            val maxSide = maxOf(raw.width, raw.height)
            if (maxSide <= maxDim) raw else {
                val ratio = maxDim.toFloat() / maxSide.toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * ratio).toInt().coerceAtLeast(1),
                    (raw.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled != raw && !raw.isRecycled) raw.recycle()
                scaled
            }
        }.getOrNull().also {
            runCatching { retriever.release() }
        }
    }

    private fun renderFileBadgeBitmap(displayName: String, typeBadge: String): Bitmap {
        val bmp = Bitmap.createBitmap(480, 480, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        canvas.drawColor(android.graphics.Color.parseColor("#FFF5F5"))
        val badgePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#B91C1C")
        }
        canvas.drawRoundRect(64f, 110f, 416f, 290f, 28f, 28f, badgePaint)
        val typePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 64f
            isFakeBoldText = true
            textAlign = android.graphics.Paint.Align.CENTER
        }
        canvas.drawText(typeBadge.uppercase(java.util.Locale.US).take(6), 240f, 222f, typePaint)
        val namePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#111827")
            textSize = 28f
            isFakeBoldText = true
            textAlign = android.graphics.Paint.Align.CENTER
        }
        canvas.drawText(displayName.take(26), 240f, 360f, namePaint)
        return bmp
    }

    fun encodeLogoBase64(path: String): String {
        if (path.isBlank()) return ""
        val bmp = decodeScaledBitmap(path, maxSizePx = 1024) ?: return ""
        return runCatching {
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
            var bytes = baos.toByteArray()
            if (bytes.size > 220_000) {
                baos.reset()
                bmp.compress(Bitmap.CompressFormat.JPEG, 88, baos)
                bytes = baos.toByteArray()
            }
            if (bytes.size > 240_000) "" else Base64.encodeToString(bytes, Base64.NO_WRAP)
        }.getOrDefault("")
    }

    fun encodeSyncPhotoBase64(
        path: String,
        maxSizePx: Int = 640,
        maxBytes: Int = 85_000
    ): String {
        if (path.isBlank()) return ""
        val bmp = decodeScaledBitmap(path, maxSizePx = maxSizePx) ?: return ""
        return runCatching {
            var bytes = compressJpegAdaptive(
                bmp,
                maxBytes = maxBytes,
                qualities = intArrayOf(78, 68, 56, 44, 34)
            )
            if (bytes.size > maxBytes && maxSizePx > 400) {
                val ratio = 400f / maxOf(bmp.width, bmp.height).coerceAtLeast(1)
                val smaller = Bitmap.createScaledBitmap(
                    bmp,
                    (bmp.width * ratio).toInt().coerceAtLeast(1),
                    (bmp.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
                bytes = compressJpegAdaptive(
                    smaller,
                    maxBytes = maxBytes,
                    qualities = intArrayOf(64, 52, 40)
                )
                if (smaller != bmp && !smaller.isRecycled) {
                    smaller.recycle()
                }
            }
            if (bytes.size > maxBytes) "" else Base64.encodeToString(bytes, Base64.NO_WRAP)
        }.getOrDefault("")
    }

    suspend fun saveSyncPhotoFromBase64(
        context: Context,
        base64: String,
        prefix: String
    ): String = withContext(Dispatchers.IO) {
        if (base64.isBlank()) return@withContext ""
        runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            if (bytes.isEmpty()) return@withContext ""
            val safePrefix = prefix.trim().replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank { "photo" }.take(24)
            val sha12 = java.security.MessageDigest.getInstance("SHA-256")
                .digest(bytes)
                .take(6)
                .joinToString("") { "%02x".format(it) }
            val dir = File(context.filesDir, "form_photos").apply { mkdirs() }
            val dest = File(dir, "sync_${safePrefix}_$sha12.jpg")
            if (!dest.exists()) {
                val tmp = File(dir, "sync_${safePrefix}_$sha12.tmp")
                FileOutputStream(tmp).use { it.write(bytes) }
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                }
            }
            dest.absolutePath
        }.getOrDefault("")
    }

    suspend fun pruneOrphanedPhotos(
        context: Context,
        referencedPaths: Set<String>
    ): Int = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "form_photos")
            if (!dir.exists() || !dir.isDirectory) return@withContext 0
            val keepNormalized = referencedPaths
                .filter { it.isNotBlank() }
                .mapTo(HashSet()) { path -> runCatching { File(path).canonicalPath }.getOrDefault(path) }
            val minAgeCutoff = System.currentTimeMillis() - 60_000L
            var deletedCount = 0
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.lastModified() < minAgeCutoff) {
                    val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                    if (canonical !in keepNormalized && file.delete()) {
                        deletedCount++
                    }
                }
            }
            deletedCount
        }.getOrDefault(0)
    }

    private fun compressJpegAdaptive(
        bitmap: Bitmap,
        maxBytes: Int,
        qualities: IntArray
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        var best = ByteArray(0)
        for (q in qualities) {
            baos.reset()
            bitmap.compress(Bitmap.CompressFormat.JPEG, q, baos)
            best = baos.toByteArray()
            if (best.size <= maxBytes) break
        }
        return best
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
