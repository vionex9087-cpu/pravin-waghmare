package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream

data class ImportedPriceRow(
    val tempId: String,
    val productName: String,
    val packSize: String,
    val mrp: String,
    val dealerRate: String,
    val gstPercent: String,
    val category: String,
    val notes: String,
    val needsReview: Boolean = false,
    val reviewNote: String = "",
    val srNo: String = "",
    val productGrade: String = "",
    val basicRate: String = "",
    val effectivePeriod: String = ""
)

data class PriceListParseReport(
    val rows: List<ImportedPriceRow>,
    val totalPages: Int = 0,
    val skippedPages: List<Int> = emptyList()
)

data class ImportedOutstandingRow(
    val tempId: String,
    val dealerName: String,
    val mobileNumber: String,
    val outstandingAmount: String,
    val needsReview: Boolean = false,
    val reviewNote: String = ""
)

object DocumentImportParser {
    private const val TAG = "DocumentImportParser"
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L
    private const val MAX_PDF_PAGES = 30
    private const val PDF_DIRECT_INLINE_MAX_PAGES = 1
    private const val PDF_DIRECT_INLINE_MAX_BYTES = 2L * 1024L * 1024L // 2 MB
    private const val PDF_FALLBACK_NO_RENDERER_MAX_BYTES = 4L * 1024L * 1024L // 4 MB
    private const val PDF_RENDER_TARGET_WIDTH_PX = 1800
    private const val PDF_RENDER_MAX_HEIGHT_PX = 2600
    private const val PDF_JPEG_QUALITY = 92
    private const val IMAGE_MAX_DIM_PX = 1600
    private const val IMAGE_JPEG_QUALITY = 90
    private const val MAX_TEXT_PROMPT_CHARS = 80_000

    private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
    private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
    private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
        "unavailable",
        "overloaded",
        "high demand",
        "resource exhausted",
        "resource_exhausted",
        "quota",
        "rate limit",
        "too many requests",
        "deadline exceeded",
    )

    private val priceListSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "effectivePeriod" to Schema.string("Optional pricelist effective dates e.g. '15/11/2026 to 31/03/2027' if shown in document header"),
                "items" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "srNo" to Schema.string("Serial number such as 'A 1.', 'S 1.', or '1' if present"),
                            "productName" to Schema.string("Product brand or item name"),
                            "productGrade" to Schema.string("Grade, chemical composition, or subtitle under product name if present"),
                            "packSize" to Schema.string("Pack size or weight/volume unit such as 1 Kg, 2.5 Kg, 25 Kg, 250 ml, 500 ml"),
                            "basicRate" to Schema.double("REQUIRED numeric Basic Rate BEFORE GST from the 'Basic Rate' column (strip ₹, commas, '/-'; e.g. '₹ 195/-' -> 195, '₹ 3,710/-' -> 3710). NEVER put With GST Rate, MRP, or GST% here."),
                            "gstPercent" to Schema.double("GST percentage number from the 'GST Rate' column (e.g. '5 %' -> 5, '18 %' -> 18). Repeat merged GST% on every sub-row."),
                            "dealerRate" to Schema.double("Numeric With GST Rate / Dealer Billing Rate from the 'With GST Rate' column (e.g. '₹ 204.75/-' -> 204.75, '₹ 3,895.50/-' -> 3895.5)."),
                            "mrp" to Schema.double("Numeric MRP from the 'MRP' column (e.g. '₹ 370/-' -> 370, '₹ 4,960/-' -> 4960)."),
                            "category" to Schema.string("Group / Category banner name such as 'Group A - Water Soluble Fertilizers'"),
                            "notes" to Schema.string("Any short remark or scheme note"),
                            "needsReview" to Schema.boolean("true if any digit or rate looks blurry, ambiguous, or inconsistent"),
                            "reviewNote" to Schema.string("Short reason if needsReview is true, otherwise empty")
                        ),
                        optionalProperties = listOf("srNo", "productGrade", "packSize", "category", "notes", "reviewNote")
                    )
                )
            ),
            optionalProperties = listOf("effectivePeriod")
        )
    }

    private val outstandingSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "items" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "dealerName" to Schema.string("Exact Dealer or Shop Name from the dealer/party column"),
                            "mobileNumber" to Schema.string("10-digit mobile number digits only if present, or empty if unreadable/missing"),
                            "outstandingAmount" to Schema.double("Exact Outstanding / Pending / Balance amount for this dealer row as positive number"),
                            "needsReview" to Schema.boolean("true if the column alignment was ambiguous, mobile is missing/uncertain, or amount is unclear"),
                            "reviewNote" to Schema.string("Clear explanation if needsReview is true, otherwise empty")
                        ),
                        optionalProperties = listOf("mobileNumber", "reviewNote")
                    )
                )
            )
        )
    }

    private fun createStructuredModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = 8192
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private val primaryPriceModel by lazy {
        createStructuredModel("gemini-4-hydrogen", ThinkingLevel.LOW, priceListSchema)
    }
    private val fallbackPriceModel by lazy {
        createStructuredModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, priceListSchema)
    }

    private val primaryOutstandingModel by lazy {
        createStructuredModel("gemini-4-hydrogen", ThinkingLevel.LOW, outstandingSchema)
    }
    private val fallbackOutstandingModel by lazy {
        createStructuredModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, outstandingSchema)
    }

    private fun isAuthOrAppCheckFailure(e: Throwable): Boolean {
        val msg = e.message.orEmpty().lowercase(Locale.US)
        return "app check" in msg ||
            Regex("\\b(?:401|403)\\b").containsMatchIn(msg) ||
            "api key" in msg ||
            "permission_denied" in msg ||
            "permission denied" in msg ||
            "unauthenticated" in msg
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase(Locale.US)
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private fun formatAiErrorMessage(e: Exception, fileName: String): String {
        val raw = e.message.orEmpty()
        val lower = raw.lowercase(Locale.US)
        return when {
            "app check" in lower || "403" in lower ->
                "AI file reader authorization failed (App Check / 403). Please reopen the app with internet connected."
            e is TimeoutCancellationException || "timeout" in lower || "timed out" in lower ->
                "Reading $fileName took too long. Check internet speed or try a smaller PDF / Excel / CSV file."
            "429" in lower || "quota" in lower || "rate limit" in lower ->
                "File reader is busy right now (rate limit). Please wait a few seconds and retry."
            "network" in lower || "unable to resolve host" in lower || "connection" in lower ->
                "No internet connection while reading PDF/image. Connect to internet or upload an Excel/CSV file."
            else -> e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Failed to read $fileName."
        }
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        preferFallback: Boolean = false,
        onFallbackTriggered: () -> Unit = {},
        onProgress: (String) -> Unit = {},
        block: suspend (GenerativeModel) -> T
    ): T {
        if (!preferFallback) {
            try {
                return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to flash-lite", e)
                onFallbackTriggered()
                onProgress("Switching to fast reader…")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientAiFailure(e)) throw e
                Log.w(TAG, "Primary model transient failure; failing over to flash-lite", e)
                onFallbackTriggered()
                onProgress("Retrying with fast reader…")
            }
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun openUriInputStream(context: Context, uri: Uri): InputStream? {
        runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()?.let { return it }
        return runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.let { pfd ->
                ParcelFileDescriptor.AutoCloseInputStream(pfd)
            }
        }.getOrNull()
    }

    private fun copyUriToTempFile(context: Context, uri: Uri, extHint: String): File {
        val dir = File(context.cacheDir, "import_temp").apply { mkdirs() }
        val cutoff = System.currentTimeMillis() - 10 * 60 * 1000L
        runCatching {
            dir.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
        }
        val safeExt = extHint.filter { it.isLetterOrDigit() }.take(8).ifBlank { "tmp" }
        val tempFile = File(dir, "imp_${System.nanoTime()}.$safeExt")
        val input = openUriInputStream(context, uri)
            ?: throw IllegalStateException("Could not open selected file. Please choose it from File Manager or Downloads.")
        var total = 0L
        input.use { src ->
            FileOutputStream(tempFile).use { dst ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = src.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > PhotoStorageHelper.MAX_UPLOAD_BYTES) {
                        tempFile.delete()
                        throw IllegalArgumentException(
                            "Selected file exceeds the ${PhotoStorageHelper.MAX_UPLOAD_BYTES / (1024L * 1024L)} MB safety limit."
                        )
                    }
                    dst.write(buf, 0, read)
                }
            }
        }
        if (total == 0L) {
            tempFile.delete()
            throw IllegalArgumentException("Selected file is empty (0 bytes).")
        }
        return tempFile
    }

    private fun formatFileSizeLabel(bytes: Long): String {
        return if (bytes >= 1024L * 1024L) {
            String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        } else {
            "${(bytes / 1024L).coerceAtLeast(1L)} KB"
        }
    }

    suspend fun parsePriceListFile(
        context: Context,
        uri: Uri,
        onProgress: (String) -> Unit = {}
    ): Result<List<ImportedPriceRow>> =
        parsePriceListFileDetailed(context, uri, onProgress).map { it.rows }

    suspend fun parsePriceListFileDetailed(
        context: Context,
        uri: Uri,
        onProgress: (String) -> Unit = {}
    ): Result<PriceListParseReport> = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        var fileName = "file"
        try {
            onProgress("Preparing selected file…")
            PhotoStorageHelper.validatePickedFile(context, uri).getOrThrow()
            val meta = resolveFileMeta(context, uri)
            fileName = meta.displayName
            val ext = meta.extension
            tempFile = copyUriToTempFile(context, uri, ext)
            val fileSizeBytes = tempFile.length()
            val header = peekHeaderBytesFromFile(tempFile, 1024)
            val isPdf = meta.mimeType == "application/pdf" || ext == "pdf" || containsAscii(header, "%PDF-")
            val isZip = startsWithBytes(header, 0x50, 0x4B, 0x03, 0x04)
            val isOle2 = startsWithBytes(header, 0xD0, 0xCF, 0x11, 0xE0)
            val isVideo = meta.mimeType.startsWith("video/") || ext in listOf("mp4", "mkv", "mov", "3gp", "webm", "avi")
            val isLikelyImage = meta.mimeType.startsWith("image/") ||
                ext in listOf("jpg", "jpeg", "png", "webp", "bmp", "heic", "heif")

            if (isZip || (!isOle2 && ext in listOf("xlsx", "xlsm", "docx", "ods", "odt", "et", "ett", "wps", "wpt", "dps"))) {
                onProgress("Reading spreadsheet rows…")
                val rows = runCatching { parseZipOfficeRowsFromFile(tempFile) }.getOrDefault(emptyList())
                if (rows.isNotEmpty()) {
                    val mapped = mapTabularToPriceList(rows)
                    if (mapped.isNotEmpty()) {
                        onProgress("Extracted ${mapped.size} products!")
                        return@withContext Result.success(PriceListParseReport(rows = mapped))
                    }
                    onProgress("Analyzing table with AI reader…")
                    val flatText = rows.joinToString("\n") { it.joinToString(" | ") }
                    val aiJson = callAiOnText(
                        primary = primaryPriceModel,
                        fallback = fallbackPriceModel,
                        promptText = buildPriceTextPrompt(flatText),
                        onProgress = onProgress
                    )
                    val parsed = carryForwardPriceMetadata(parsePriceListJson(aiJson))
                    return@withContext if (parsed.isEmpty()) {
                        Result.failure(IllegalStateException("No product rows found in ${meta.displayName}."))
                    } else {
                        Result.success(PriceListParseReport(rows = parsed))
                    }
                }
            }

            if (isPdf) {
                val pdfOutcome = parsePdfWithAiDetailed(
                    pdfFile = tempFile,
                    fileSizeBytes = fileSizeBytes,
                    fileName = meta.displayName,
                    primary = primaryPriceModel,
                    fallback = fallbackPriceModel,
                    instruction = buildPriceImagePrompt(),
                    onProgress = onProgress,
                    jsonParser = ::parsePriceListJson
                )
                val normalized = carryForwardPriceMetadata(pdfOutcome.rows)
                return@withContext if (normalized.isEmpty()) {
                    Result.failure(IllegalStateException("No product rows could be extracted from ${meta.displayName}."))
                } else {
                    Result.success(
                        PriceListParseReport(
                            rows = normalized,
                            totalPages = pdfOutcome.totalPages,
                            skippedPages = pdfOutcome.skippedPages
                        )
                    )
                }
            }

            val imageJpeg = if (isLikelyImage || (!isOle2 && !isVideo && ext !in listOf("csv", "tsv", "txt", "json", "xml", "html", "htm"))) {
                decodeCompressedJpegFromFile(tempFile)
            } else {
                null
            }
            if (imageJpeg != null) {
                onProgress("Reading image (${formatFileSizeLabel(imageJpeg.size.toLong())})…")
                val aiJson = callAiOnInlineMedia(
                    primary = primaryPriceModel,
                    fallback = fallbackPriceModel,
                    mediaParts = listOf(imageJpeg to "image/jpeg"),
                    instruction = buildPriceImagePrompt(),
                    onProgress = onProgress
                )
                val parsed = carryForwardPriceMetadata(parsePriceListJson(aiJson))
                return@withContext if (parsed.isEmpty()) {
                    Result.failure(IllegalStateException("No product rows could be extracted from ${meta.displayName}."))
                } else {
                    Result.success(PriceListParseReport(rows = parsed, totalPages = 1))
                }
            }

            if (isVideo) {
                onProgress("Extracting video frames…")
                val frames = extractCompressedVideoFramesFromFile(tempFile)
                if (frames.isNotEmpty()) {
                    val aiJson = callAiOnInlineMedia(
                        primary = primaryPriceModel,
                        fallback = fallbackPriceModel,
                        mediaParts = frames.map { it to "image/jpeg" },
                        instruction = buildPriceImagePrompt(),
                        onProgress = onProgress
                    )
                    val parsed = carryForwardPriceMetadata(parsePriceListJson(aiJson))
                    return@withContext if (parsed.isEmpty()) {
                        Result.failure(IllegalStateException("No product rows could be extracted from ${meta.displayName}."))
                    } else {
                        Result.success(PriceListParseReport(rows = parsed))
                    }
                }
            }

            onProgress("Reading document text…")
            val extractedText = extractUniversalTextOrTableFromFile(tempFile, ext)
            if (extractedText.isNotBlank()) {
                val rows = parseTabularText(extractedText, isTsv = ext == "tsv" || extractedText.contains('\t'))
                val mapped = mapTabularToPriceList(rows)
                if (mapped.isNotEmpty()) {
                    onProgress("Extracted ${mapped.size} products!")
                    return@withContext Result.success(PriceListParseReport(rows = mapped))
                }
                onProgress("Analyzing document with AI reader…")
                val aiJson = callAiOnText(
                    primary = primaryPriceModel,
                    fallback = fallbackPriceModel,
                    promptText = buildPriceTextPrompt(extractedText),
                    onProgress = onProgress
                )
                val parsed = carryForwardPriceMetadata(parsePriceListJson(aiJson))
                return@withContext if (parsed.isEmpty()) {
                    Result.failure(IllegalStateException("No product rows found in ${meta.displayName}."))
                } else {
                    Result.success(PriceListParseReport(rows = parsed))
                }
            }

            Result.failure(IllegalArgumentException("Selected file (${meta.displayName}) appears empty or contains no readable data."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse price list file: $fileName", e)
            Result.failure(IllegalStateException(formatAiErrorMessage(e, fileName), e))
        } finally {
            runCatching { tempFile?.delete() }
        }
    }

    suspend fun parseOutstandingFile(
        context: Context,
        uri: Uri,
        onProgress: (String) -> Unit = {}
    ): Result<List<ImportedOutstandingRow>> = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        var fileName = "file"
        try {
            onProgress("Preparing selected file…")
            PhotoStorageHelper.validatePickedFile(context, uri).getOrThrow()
            val meta = resolveFileMeta(context, uri)
            fileName = meta.displayName
            val ext = meta.extension
            tempFile = copyUriToTempFile(context, uri, ext)
            val fileSizeBytes = tempFile.length()
            val header = peekHeaderBytesFromFile(tempFile, 1024)
            val isPdf = meta.mimeType == "application/pdf" || ext == "pdf" || containsAscii(header, "%PDF-")
            val isZip = startsWithBytes(header, 0x50, 0x4B, 0x03, 0x04)
            val isOle2 = startsWithBytes(header, 0xD0, 0xCF, 0x11, 0xE0)
            val isVideo = meta.mimeType.startsWith("video/") || ext in listOf("mp4", "mkv", "mov", "3gp", "webm", "avi")
            val isLikelyImage = meta.mimeType.startsWith("image/") ||
                ext in listOf("jpg", "jpeg", "png", "webp", "bmp", "heic", "heif")

            if (isZip || (!isOle2 && ext in listOf("xlsx", "xlsm", "docx", "ods", "odt", "et", "ett", "wps", "wpt", "dps"))) {
                onProgress("Reading spreadsheet rows…")
                val rows = runCatching { parseZipOfficeRowsFromFile(tempFile) }.getOrDefault(emptyList())
                if (rows.isNotEmpty()) {
                    val mapped = mapTabularToOutstanding(rows)
                    if (mapped.isNotEmpty()) return@withContext Result.success(mapped)
                    onProgress("Analyzing table with AI reader…")
                    val flatText = rows.joinToString("\n") { it.joinToString(" | ") }
                    val aiJson = callAiOnText(
                        primary = primaryOutstandingModel,
                        fallback = fallbackOutstandingModel,
                        promptText = buildOutstandingTextPrompt(flatText),
                        onProgress = onProgress
                    )
                    return@withContext Result.success(parseOutstandingJson(aiJson))
                }
            }

            if (isPdf) {
                val parsed = parsePdfWithAi(
                    pdfFile = tempFile,
                    fileSizeBytes = fileSizeBytes,
                    fileName = meta.displayName,
                    primary = primaryOutstandingModel,
                    fallback = fallbackOutstandingModel,
                    instruction = buildOutstandingImagePrompt(),
                    onProgress = onProgress,
                    jsonParser = ::parseOutstandingJson
                )
                return@withContext if (parsed.isEmpty()) {
                    Result.failure(IllegalStateException("No dealer outstanding rows found in ${meta.displayName}."))
                } else {
                    Result.success(parsed)
                }
            }

            val imageJpeg = if (isLikelyImage || (!isOle2 && !isVideo && ext !in listOf("csv", "tsv", "txt", "json", "xml", "html", "htm"))) {
                decodeCompressedJpegFromFile(tempFile)
            } else {
                null
            }
            if (imageJpeg != null) {
                onProgress("Reading image (${formatFileSizeLabel(imageJpeg.size.toLong())})…")
                val aiJson = callAiOnInlineMedia(
                    primary = primaryOutstandingModel,
                    fallback = fallbackOutstandingModel,
                    mediaParts = listOf(imageJpeg to "image/jpeg"),
                    instruction = buildOutstandingImagePrompt(),
                    onProgress = onProgress
                )
                val parsed = parseOutstandingJson(aiJson)
                return@withContext if (parsed.isEmpty()) {
                    Result.failure(IllegalStateException("No dealer outstanding rows found in ${meta.displayName}."))
                } else {
                    Result.success(parsed)
                }
            }

            if (isVideo) {
                onProgress("Extracting video frames…")
                val frames = extractCompressedVideoFramesFromFile(tempFile)
                if (frames.isNotEmpty()) {
                    val aiJson = callAiOnInlineMedia(
                        primary = primaryOutstandingModel,
                        fallback = fallbackOutstandingModel,
                        mediaParts = frames.map { it to "image/jpeg" },
                        instruction = buildOutstandingImagePrompt(),
                        onProgress = onProgress
                    )
                    val parsed = parseOutstandingJson(aiJson)
                    return@withContext if (parsed.isEmpty()) {
                        Result.failure(IllegalStateException("No dealer outstanding rows found in ${meta.displayName}."))
                    } else {
                        Result.success(parsed)
                    }
                }
            }

            onProgress("Reading document text…")
            val extractedText = extractUniversalTextOrTableFromFile(tempFile, ext)
            if (extractedText.isNotBlank()) {
                val rows = parseTabularText(extractedText, isTsv = ext == "tsv" || extractedText.contains('\t'))
                val mapped = mapTabularToOutstanding(rows)
                if (mapped.isNotEmpty()) return@withContext Result.success(mapped)
                onProgress("Analyzing document with AI reader…")
                val aiJson = callAiOnText(
                    primary = primaryOutstandingModel,
                    fallback = fallbackOutstandingModel,
                    promptText = buildOutstandingTextPrompt(extractedText),
                    onProgress = onProgress
                )
                val parsed = parseOutstandingJson(aiJson)
                return@withContext if (parsed.isEmpty()) {
                    Result.failure(IllegalStateException("No dealer outstanding rows found in ${meta.displayName}."))
                } else {
                    Result.success(parsed)
                }
            }

            Result.failure(IllegalArgumentException("Selected file (${meta.displayName}) appears empty or contains no readable data."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse outstanding file: $fileName", e)
            Result.failure(IllegalStateException(formatAiErrorMessage(e, fileName), e))
        } finally {
            runCatching { tempFile?.delete() }
        }
    }

    private data class PdfParseOutcome<T>(
        val rows: List<T>,
        val totalPages: Int,
        val skippedPages: List<Int>
    )

    private suspend fun <T> parsePdfWithAi(
        pdfFile: File,
        fileSizeBytes: Long,
        fileName: String,
        primary: GenerativeModel,
        fallback: GenerativeModel,
        instruction: String,
        onProgress: (String) -> Unit,
        jsonParser: (String) -> List<T>
    ): List<T> = parsePdfWithAiDetailed(
        pdfFile = pdfFile,
        fileSizeBytes = fileSizeBytes,
        fileName = fileName,
        primary = primary,
        fallback = fallback,
        instruction = instruction,
        onProgress = onProgress,
        jsonParser = jsonParser
    ).rows

    private suspend fun <T> parsePdfWithAiDetailed(
        pdfFile: File,
        fileSizeBytes: Long,
        fileName: String,
        primary: GenerativeModel,
        fallback: GenerativeModel,
        instruction: String,
        onProgress: (String) -> Unit,
        jsonParser: (String) -> List<T>
    ): PdfParseOutcome<T> {
        val pageCount = countPdfPages(pdfFile)
        val sizeLabel = formatFileSizeLabel(fileSizeBytes)
        var preferFastModel = false
        var directError: Exception? = null

        val tryDirectInline = (pageCount == 1 && fileSizeBytes in 1L..PDF_DIRECT_INLINE_MAX_BYTES) ||
            (pageCount == 0 && fileSizeBytes in 1L..PDF_FALLBACK_NO_RENDERER_MAX_BYTES)

        if (tryDirectInline) {
            val pagesText = if (pageCount > 0) "1 page, $sizeLabel" else sizeLabel
            onProgress("Reading PDF ($pagesText)…")
            val directAttempt = runCatching {
                val pdfBytes = pdfFile.readBytes()
                val aiJson = callAiOnInlineMedia(
                    primary = primary,
                    fallback = fallback,
                    mediaParts = listOf(pdfBytes to "application/pdf"),
                    instruction = instruction,
                    preferFallback = preferFastModel,
                    onFallbackTriggered = { preferFastModel = true },
                    onProgress = onProgress
                )
                jsonParser(aiJson)
            }
            directAttempt.onSuccess { rows ->
                if (rows.isNotEmpty()) {
                    onProgress("Extracted ${rows.size} rows!")
                    return PdfParseOutcome(rows = rows, totalPages = maxOf(1, pageCount), skippedPages = emptyList())
                }
            }.onFailure { err ->
                if (err is CancellationException || isAuthOrAppCheckFailure(err)) {
                    throw err
                }
                if (err is Exception) directError = err
                Log.w(TAG, "Direct PDF inline read failed for $fileName; falling back to JPEG pages", err)
            }
        }

        if (pageCount <= 0) {
            throw directError ?: IllegalStateException(
                "Could not open PDF ($fileName). It may be corrupted or password-protected."
            )
        }

        val cappedPages = minOf(pageCount, MAX_PDF_PAGES)
        val allRows = mutableListOf<T>()
        val skippedPages = mutableListOf<Int>()
        var lastError: Exception? = directError

        for (pageIndex in 0 until cappedPages) {
            currentCoroutineContext().ensureActive()
            val foundSuffix = if (allRows.isNotEmpty()) " (${allRows.size} rows found)" else ""
            onProgress("Reading page ${pageIndex + 1} of $cappedPages$foundSuffix…")

            var pageRows: List<T>? = null
            var pageError: Exception? = null
            val jpegs = runCatching { renderPdfPagesToJpegs(pdfFile, listOf(pageIndex)) }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    if (err is Exception) pageError = err
                }
                .getOrDefault(emptyList())

            if (jpegs.isNotEmpty()) {
                val attempt1 = runCatching {
                    val aiJson = callAiOnInlineMedia(
                        primary = primary,
                        fallback = fallback,
                        mediaParts = jpegs.map { it to "image/jpeg" },
                        instruction = instruction,
                        preferFallback = preferFastModel,
                        onFallbackTriggered = { preferFastModel = true },
                        onProgress = onProgress
                    )
                    jsonParser(aiJson)
                }
                attempt1.onSuccess { rows ->
                    pageRows = rows
                }.onFailure { err ->
                    if (err is CancellationException || isAuthOrAppCheckFailure(err)) throw err
                    if (err is Exception) pageError = err
                }

                // Retry failed or empty page once with fast model so transient issues don't drop products
                if (pageRows == null) {
                    currentCoroutineContext().ensureActive()
                    onProgress("Retrying page ${pageIndex + 1} of $cappedPages…")
                    val attempt2 = runCatching {
                        val aiJson = callAiOnInlineMedia(
                            primary = primary,
                            fallback = fallback,
                            mediaParts = jpegs.map { it to "image/jpeg" },
                            instruction = instruction,
                            preferFallback = true,
                            onFallbackTriggered = { preferFastModel = true },
                            onProgress = onProgress
                        )
                        jsonParser(aiJson)
                    }
                    attempt2.onSuccess { rows ->
                        pageRows = rows
                    }.onFailure { err ->
                        if (err is CancellationException || isAuthOrAppCheckFailure(err)) throw err
                        if (err is Exception) pageError = err
                    }
                }
            }

            if (pageRows != null) {
                allRows.addAll(pageRows)
            } else {
                skippedPages.add(pageIndex + 1)
                if (pageError != null) lastError = pageError
                Log.w(TAG, "Skipped PDF page ${pageIndex + 1} of $cappedPages in $fileName after retry", pageError)
            }
        }

        if (allRows.isEmpty() && lastError != null) {
            throw lastError
        }
        if (allRows.isNotEmpty()) {
            val warnSuffix = if (skippedPages.isNotEmpty()) " (${skippedPages.size} page skipped)" else ""
            onProgress("Extracted ${allRows.size} rows$warnSuffix!")
        }
        return PdfParseOutcome(rows = allRows, totalPages = cappedPages, skippedPages = skippedPages)
    }

    private fun canSalvagePartialItemsJson(raw: String): Boolean {
        return raw.contains("\"items\"") && parseJsonRootLenient(raw) != null
    }

    private suspend fun callAiOnInlineMedia(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        mediaParts: List<Pair<ByteArray, String>>,
        instruction: String,
        preferFallback: Boolean = false,
        onFallbackTriggered: () -> Unit = {},
        onProgress: (String) -> Unit = {}
    ): String {
        val prompt = content {
            text(instruction)
            mediaParts.forEach { (bytes, mimeType) ->
                inlineData(bytes, mimeType)
            }
        }
        return runWithFallback(
            primary = primary,
            fallback = fallback,
            preferFallback = preferFallback,
            onFallbackTriggered = onFallbackTriggered,
            onProgress = onProgress
        ) { model ->
            val buffer = StringBuilder()
            try {
                model.generateContentStream(prompt).collect { chunk ->
                    chunk.text?.let { buffer.append(it) }
                }
            } catch (e: ResponseStoppedException) {
                val partial = buffer.toString()
                if (canSalvagePartialItemsJson(partial)) {
                    Log.w(TAG, "Salvaged partial JSON after ResponseStoppedException (${partial.length} chars)", e)
                    return@runWithFallback partial
                }
                throw e
            } catch (e: TimeoutCancellationException) {
                val partial = buffer.toString()
                if (canSalvagePartialItemsJson(partial)) {
                    Log.w(TAG, "Salvaged partial JSON after timeout (${partial.length} chars)", e)
                    return@runWithFallback partial
                }
                throw e
            }
            buffer.toString()
        }
    }

    private suspend fun callAiOnText(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        promptText: String,
        preferFallback: Boolean = false,
        onFallbackTriggered: () -> Unit = {},
        onProgress: (String) -> Unit = {}
    ): String {
        return runWithFallback(
            primary = primary,
            fallback = fallback,
            preferFallback = preferFallback,
            onFallbackTriggered = onFallbackTriggered,
            onProgress = onProgress
        ) { model ->
            val buffer = StringBuilder()
            try {
                model.generateContentStream(promptText).collect { chunk ->
                    chunk.text?.let { buffer.append(it) }
                }
            } catch (e: ResponseStoppedException) {
                val partial = buffer.toString()
                if (canSalvagePartialItemsJson(partial)) {
                    Log.w(TAG, "Salvaged partial JSON after ResponseStoppedException (${partial.length} chars)", e)
                    return@runWithFallback partial
                }
                throw e
            } catch (e: TimeoutCancellationException) {
                val partial = buffer.toString()
                if (canSalvagePartialItemsJson(partial)) {
                    Log.w(TAG, "Salvaged partial JSON after timeout (${partial.length} chars)", e)
                    return@runWithFallback partial
                }
                throw e
            }
            buffer.toString()
        }
    }

    private fun carryForwardPriceMetadata(rows: List<ImportedPriceRow>): List<ImportedPriceRow> {
        if (rows.isEmpty()) return rows
        val firstPeriod = rows.firstOrNull { it.effectivePeriod.isNotBlank() }?.effectivePeriod.orEmpty()
        var lastCategory = ""
        return rows.map { row ->
            val resolvedCat = row.category.ifBlank { lastCategory }
            if (resolvedCat.isNotBlank()) lastCategory = resolvedCat
            val resolvedPeriod = row.effectivePeriod.ifBlank { firstPeriod }
            row.copy(category = resolvedCat, effectivePeriod = resolvedPeriod)
        }
    }

    private fun buildPriceImagePrompt(): String = """
        CRITICAL ACCURACY TASK: Read EVERY SINGLE product row and EVERY SINGLE packing-size sub-row on this BLACKWORM / agriculture product Price List page from very top to very bottom.
        Do NOT skip, truncate, merge, or summarize ANY rows — even the last rows at the bottom of the page or small pack sizes (50 ml, 100 gm, 250 ml, 500 ml, 1 Kg, 1 Ltr, 2.5 Kg, 5 Kg, 25 Kg, etc.).

        STRICT LEFT-TO-RIGHT COLUMN ORDER (7 columns):
        1. srNo         -> "Sr. No." (e.g. A 1., S 1., 1)
        2. productName & productGrade -> "Product Name & Grade" (first line = brand/productName, second line = grade/composition)
        3. packSize     -> "Packing Size" (e.g. 1 Kg, 25 Kg, 250 ml * 40)
        4. basicRate    -> "Basic Rate" (RATE BEFORE GST — strip ₹, commas, '/-'. Example: '₹ 195/-' -> 195, '₹ 3,710/-' -> 3710)
        5. gstPercent   -> "GST Rate" (percentage number ONLY. Example: '5 %' -> 5, '18 %' -> 18)
        6. dealerRate   -> "With GST Rate" (RATE INCLUDING GST — Example: '₹ 204.75/-' -> 204.75, '₹ 3,895.50/-' -> 3895.5)
        7. mrp          -> "MRP" (maximum retail price — Example: '₹ 370/-' -> 370, '₹ 4,960/-' -> 4960)

        MERGED CELL RULES:
        - If a product has multiple Packing Size sub-rows, output ONE separate item object for EACH Packing Size.
        - Repeat exact srNo, productName, productGrade, category/group header, AND vertically-merged gstPercent on EVERY sub-row!

        MANDATORY RATE CHECKS BEFORE RETURNING EACH ROW:
        - NEVER leave basicRate = 0 if a Basic Rate is printed in column 4!
        - NEVER copy With GST Rate, MRP, or GST% into basicRate!
        - Verify arithmetic: basicRate * (1 + gstPercent / 100) must approximately equal dealerRate, and basicRate <= dealerRate <= mrp.
        - Skip only footer Terms & Conditions notes. Mark needsReview=true with a clear reviewNote if any digit is blurry or uncertain.
    """.trimIndent()

    private fun buildPriceTextPrompt(rawText: String): String = """
        Extract EVERY product and EVERY packing-size sub-row from the following Price List text from start to finish — do NOT skip or summarize any rows.
        Repeat srNo, productName, productGrade, category, gstPercent, and effectivePeriod on every packing-size sub-row so no product or rate is lost.
        Align columns strictly: basicRate (BEFORE GST), gstPercent (e.g. 5 or 18), dealerRate (With GST Rate), and mrp.
        Verify basicRate * (1 + gstPercent / 100) ≈ dealerRate. Strip ₹, '/-', commas, and '%'. Never copy With GST Rate or MRP into basicRate.
        Mark needsReview=true if any column or rate is ambiguous.

        DATA:
        ${rawText.take(MAX_TEXT_PROMPT_CHARS)}
    """.trimIndent()

    private fun buildOutstandingImagePrompt(): String = """
        CRITICAL ACCURACY TASK: Extract a Dealer Outstanding List from the attached document page image(s).
        Extract ONLY these 3 data fields per dealer row:
        1. dealerName: Exact Dealer / Shop / Party Name from the dealer name column.
        2. mobileNumber: 10-digit mobile number (digits only) belonging to THAT exact dealer row. Leave empty if missing or unreadable — NEVER guess or copy from another row!
        3. outstandingAmount: Exact Pending / Closing / Outstanding Balance amount in Rupees for THAT exact dealer row. Do NOT confuse Invoice/Bill No, Sr No, Credit Limit, or Opening Balance columns with the Outstanding Amount!
        Ignore summary total rows ("Grand Total", "Total").
        If ANY row has ambiguous column alignment, missing mobile, illegible digits, or uncertainty between Dr/Cr columns, set needsReview=true and explain clearly in reviewNote.
    """.trimIndent()

    private fun buildOutstandingTextPrompt(rawText: String): String = """
        Extract ONLY 3 fields per dealer row from this document:
        1. dealerName (Dealer/Shop/Party Name)
        2. mobileNumber (10-digit digits only, or empty if absent)
        3. outstandingAmount (numeric rupee outstanding balance — never confuse Sr No or Bill No with amount)
        Ignore summary total rows. Set needsReview=true if any row's phone or amount is uncertain.

        DATA:
        ${rawText.take(MAX_TEXT_PROMPT_CHARS)}
    """.trimIndent()

    private fun parseJsonRootLenient(raw: String): JSONObject? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        runCatching { return JSONObject(trimmed) }
        // Salvage complete items if the JSON array was truncated mid-stream
        val itemsIdx = trimmed.indexOf("\"items\"")
        if (itemsIdx >= 0) {
            val arrStart = trimmed.indexOf('[', itemsIdx)
            val lastObjEnd = trimmed.lastIndexOf('}')
            if (arrStart >= 0 && lastObjEnd > arrStart) {
                val salvaged = "${trimmed.substring(0, lastObjEnd + 1)}]}"
                runCatching { return JSONObject(salvaged) }
            }
        }
        return null
    }

    internal data class ValidatedPriceRates(
        val basic: Double,
        val gst: Double,
        val dealer: Double,
        val mrp: Double,
        val issues: List<String>
    )

    private fun roundTo2(value: Double): Double = kotlin.math.round(value * 100.0) / 100.0

    internal fun normalizeAndValidatePriceRates(
        rawBasic: Double,
        rawGst: Double,
        rawDealer: Double,
        rawMrp: Double
    ): ValidatedPriceRates {
        val gst = rawGst.takeIf { it in 0.0..100.0 } ?: 0.0
        val mrp = rawMrp.takeIf { it >= 0.0 } ?: 0.0
        var basic = rawBasic.takeIf { it >= 0.0 } ?: 0.0
        var dealer = rawDealer.takeIf { it >= 0.0 } ?: 0.0
        val issues = mutableListOf<String>()

        if (basic <= 0.0 && dealer > 0.0) {
            if (gst > 0.0) {
                basic = roundTo2(dealer / (1.0 + gst / 100.0))
                issues.add("Basic Rate missing in PDF — calculated from With GST (verify)")
            } else {
                basic = dealer
                issues.add("Basic Rate/GST% missing — verify")
            }
        } else if (dealer <= 0.0 && basic > 0.0) {
            dealer = roundTo2(basic * (1.0 + gst / 100.0))
        } else if (basic > 0.0 && dealer > 0.0 && gst > 0.0) {
            val expectedDealer = roundTo2(basic * (1.0 + gst / 100.0))
            val tolerance = maxOf(2.0, dealer * 0.02)
            if (kotlin.math.abs(expectedDealer - dealer) > tolerance) {
                if (kotlin.math.abs(basic - dealer) <= 0.5) {
                    // Model accidentally copied With GST Rate into Basic Rate
                    basic = roundTo2(dealer / (1.0 + gst / 100.0))
                    issues.add("Basic Rate matched With GST — auto-adjusted, please verify")
                } else {
                    issues.add(
                        "Check Basic (${formatCleanNumber(basic)}) + ${formatCleanNumber(gst)}% ≠ With GST (${formatCleanNumber(dealer)})"
                    )
                }
            }
        }

        if (basic > 0.0 && dealer > 0.0 && basic > dealer + 1.0) {
            issues.add("Basic Rate is higher than With GST Rate — verify")
        }
        if (mrp > 0.0 && dealer > mrp + 1.0) {
            issues.add("With GST Rate exceeds MRP — verify")
        }
        if (mrp <= 0.0 && dealer <= 0.0 && basic <= 0.0) {
            issues.add("Rate/MRP is 0 — please verify")
        }

        return ValidatedPriceRates(
            basic = basic,
            gst = gst,
            dealer = dealer,
            mrp = mrp,
            issues = issues
        )
    }

    internal fun parsePriceListJson(jsonStr: String): List<ImportedPriceRow> {
        if (jsonStr.isBlank()) return emptyList()
        val root = parseJsonRootLenient(jsonStr) ?: return emptyList()
        val docPeriod = root.optString("effectivePeriod").trim()
        val arr = root.optJSONArray("items") ?: return emptyList()
        val list = mutableListOf<ImportedPriceRow>()
        var lastSr = ""
        var lastName = ""
        var lastGrade = ""
        var lastCategory = ""
        var lastGst = 0.0
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val rawName = o.optString("productName").trim()
            val rawSr = o.optString("srNo").trim()
            val rawGrade = o.optString("productGrade").trim()
            val rawCategory = o.optString("category").trim()
            val pack = o.optString("packSize").trim()
            val rawBasic = parseJsonDouble(o, "basicRate").takeIf { it >= 0.0 } ?: 0.0
            val rawMrp = parseJsonDouble(o, "mrp").takeIf { it >= 0.0 } ?: 0.0
            val rawGst = parseJsonDouble(o, "gstPercent").takeIf { it in 0.0..100.0 } ?: 0.0
            val rawRate = parseJsonDouble(o, "dealerRate").takeIf { it >= 0.0 } ?: 0.0
            val hasRowContent = pack.isNotEmpty() || rawBasic > 0.0 || rawMrp > 0.0 || rawRate > 0.0

            val isSameProductSubRow = (rawName.isEmpty() && hasRowContent && lastName.isNotEmpty()) ||
                (rawName.equals(lastName, ignoreCase = true) && (rawSr.isBlank() || rawSr.equals(lastSr, ignoreCase = true)))

            // Vision models often leave productName and merged GST% blank on multi-pack sub-rows.
            val name = when {
                rawName.isNotEmpty() -> {
                    val newProduct = !rawName.equals(lastName, ignoreCase = true) ||
                        (rawSr.isNotBlank() && !rawSr.equals(lastSr, ignoreCase = true))
                    lastName = rawName
                    lastSr = rawSr
                    lastGrade = rawGrade
                    if (rawCategory.isNotEmpty()) lastCategory = rawCategory
                    if (rawGst > 0.0) lastGst = rawGst else if (newProduct) lastGst = 0.0
                    rawName
                }
                hasRowContent && lastName.isNotEmpty() -> lastName
                else -> continue
            }
            val sr = if (rawName.isNotEmpty()) rawSr else rawSr.ifBlank { lastSr }
            val grade = if (rawName.isNotEmpty()) rawGrade else rawGrade.ifBlank { lastGrade }
            val category = rawCategory.ifBlank { lastCategory }
            if (category.isNotBlank()) lastCategory = category
            val resolvedGst = if (rawGst > 0.0) {
                lastGst = rawGst
                rawGst
            } else if (isSameProductSubRow && lastGst > 0.0) {
                lastGst
            } else {
                0.0
            }

            val validated = normalizeAndValidatePriceRates(
                rawBasic = rawBasic,
                rawGst = resolvedGst,
                rawDealer = rawRate,
                rawMrp = rawMrp
            )
            val aiReview = o.optBoolean("needsReview", false)
            val note = o.optString("reviewNote").trim()
            val allNotes = buildList {
                if (note.isNotBlank()) add(note)
                addAll(validated.issues)
            }.distinct()
            val finalReview = aiReview || validated.issues.isNotEmpty()
            list.add(
                ImportedPriceRow(
                    tempId = "pl_${i}_${System.nanoTime()}",
                    productName = name,
                    packSize = pack,
                    mrp = formatCleanNumber(validated.mrp),
                    dealerRate = formatCleanNumber(validated.dealer),
                    gstPercent = formatCleanNumber(validated.gst),
                    category = category,
                    notes = o.optString("notes").trim(),
                    needsReview = finalReview,
                    reviewNote = allNotes.joinToString(" • "),
                    srNo = sr,
                    productGrade = grade,
                    basicRate = formatCleanNumber(validated.basic),
                    effectivePeriod = o.optString("effectivePeriod").trim().ifBlank { docPeriod }
                )
            )
        }
        return list
    }

    private fun parseOutstandingJson(jsonStr: String): List<ImportedOutstandingRow> {
        if (jsonStr.isBlank()) return emptyList()
        val root = parseJsonRootLenient(jsonStr) ?: return emptyList()
        val arr = root.optJSONArray("items") ?: return emptyList()
        val list = mutableListOf<ImportedOutstandingRow>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val dealer = o.optString("dealerName").trim()
            if (dealer.isEmpty()) continue
            val rawMobile = o.optString("mobileNumber").trim()
            val cleanedMobile = sanitizeMobileNumber(rawMobile)
            val amount = parseJsonDouble(o, "outstandingAmount").takeIf { it >= 0.0 } ?: 0.0
            val aiReview = o.optBoolean("needsReview", false)
            val aiNote = o.optString("reviewNote").trim()

            val validationIssues = mutableListOf<String>()
            if (cleanedMobile.length != 10) {
                validationIssues.add("Mobile number missing or not 10 digits")
            }
            if (amount <= 0.0) {
                validationIssues.add("Outstanding amount is 0 or unclear")
            }
            if (aiNote.isNotBlank()) {
                validationIssues.add(aiNote)
            }

            list.add(
                ImportedOutstandingRow(
                    tempId = "ol_${i}_${System.nanoTime()}",
                    dealerName = dealer,
                    mobileNumber = cleanedMobile,
                    outstandingAmount = formatCleanNumber(amount),
                    needsReview = aiReview || validationIssues.isNotEmpty(),
                    reviewNote = validationIssues.distinct().joinToString(" • ")
                )
            )
        }
        return list
    }

    fun sanitizeMobileNumber(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.length == 10 -> digits
            digits.length == 12 && digits.startsWith("91") -> digits.substring(2)
            digits.length == 11 && digits.startsWith("0") -> digits.substring(1)
            else -> digits.take(15)
        }
    }

    private fun formatCleanNumber(value: Double): String {
        if (value <= 0.0) return "0"
        return if (value % 1.0 == 0.0) {
            value.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", value)
        }
    }

    // --- Offline Spreadsheet & Tabular Parsers ---

    private fun mapTabularToPriceList(rows: List<List<String>>): List<ImportedPriceRow> {
        if (rows.size < 2) return emptyList()
        val headerIdx = rows.indexOfFirst { row ->
            val joined = row.joinToString(" ").lowercase(Locale.US)
            joined.contains("product") || joined.contains("item") || joined.contains("mrp") || joined.contains("rate")
        }.takeIf { it >= 0 } ?: 0

        val header = rows[headerIdx].map { it.trim().lowercase(Locale.US) }
        val usedCols = mutableSetOf<Int>()
        fun findCol(predicate: (String) -> Boolean): Int {
            val idx = header.indices.firstOrNull { it !in usedCols && predicate(header[it]) } ?: -1
            if (idx >= 0) usedCols.add(idx)
            return idx
        }
        val srCol = findCol { it == "sr" || it.contains("sr.") || it.contains("sr no") || it.contains("s.no") }
        val nameCol = findCol { it.contains("product") || it.contains("item") || it.contains("name") || it.contains("particular") }
        val gradeCol = findCol { it.contains("grade") || it.contains("composition") || it.contains("content") || it.contains("technical") }
        val packCol = findCol { it.contains("pack") || it.contains("size") || it.contains("unit") || it.contains("qty") }
        val mrpCol = findCol { it.contains("mrp") }
        val basicCol = findCol { (it.contains("basic") || it.contains("base")) && !it.contains("with gst") }
        val withGstCol = findCol {
            it.contains("with gst") || it.contains("incl") || it.contains("dealer") || it.contains("billing") || it.contains("dp") ||
                (it.contains("rate") && !it.contains("basic") && !it.contains("gst")) || it.contains("price")
        }
        val gstCol = findCol { (it.contains("gst") && !it.contains("with gst")) || it.contains("tax") }
        val catCol = findCol { it.contains("cat") || it.contains("group") }

        if (nameCol < 0 && mrpCol < 0 && withGstCol < 0 && basicCol < 0) return emptyList()

        val result = mutableListOf<ImportedPriceRow>()
        var lastSr = ""
        var lastName = ""
        var lastGrade = ""
        var lastCat = ""
        var lastGst = 0.0
        for (rIdx in (headerIdx + 1) until rows.size) {
            val row = rows[rIdx]
            val rawName = row.getOrNull(if (nameCol >= 0) nameCol else 0)?.trim().orEmpty()
            val pack = if (packCol >= 0) row.getOrNull(packCol)?.trim().orEmpty() else ""
            val rawBasic = parseAmountDouble(if (basicCol >= 0) row.getOrNull(basicCol).orEmpty() else "")
            val rawMrp = parseAmountDouble(if (mrpCol >= 0) row.getOrNull(mrpCol).orEmpty() else "")
            val rawGst = parseAmountDouble(if (gstCol >= 0) row.getOrNull(gstCol).orEmpty() else "")
            val parsedRate = parseAmountDouble(if (withGstCol >= 0) row.getOrNull(withGstCol).orEmpty() else "")
            val hasValues = pack.isNotEmpty() || rawBasic > 0.0 || rawMrp > 0.0 || parsedRate > 0.0
            if (rawName.equals("total", ignoreCase = true) || rawName.equals("grand total", ignoreCase = true)) continue
            val name = when {
                rawName.isNotEmpty() -> rawName
                hasValues && lastName.isNotEmpty() -> lastName
                else -> continue
            }
            val isSubRow = rawName.isEmpty() && lastName.isNotEmpty()
            val sr = (if (srCol >= 0) row.getOrNull(srCol)?.trim().orEmpty() else "").ifBlank { if (isSubRow) lastSr else "" }
            val grade = (if (gradeCol >= 0) row.getOrNull(gradeCol)?.trim().orEmpty() else "").ifBlank { if (isSubRow) lastGrade else "" }
            val cat = (if (catCol >= 0) row.getOrNull(catCol)?.trim().orEmpty() else "").ifBlank { lastCat }
            val resolvedGst = if (rawGst > 0.0) rawGst else if (isSubRow) lastGst else 0.0

            if (rawName.isNotEmpty()) {
                lastName = rawName
                lastSr = sr
                lastGrade = grade
                if (rawGst > 0.0) lastGst = rawGst else lastGst = 0.0
            } else if (rawGst > 0.0) {
                lastGst = rawGst
            }
            if (cat.isNotBlank()) lastCat = cat

            val validated = normalizeAndValidatePriceRates(
                rawBasic = rawBasic,
                rawGst = resolvedGst,
                rawDealer = parsedRate,
                rawMrp = rawMrp
            )
            result.add(
                ImportedPriceRow(
                    tempId = "pl_tab_${rIdx}_${System.nanoTime()}",
                    productName = name,
                    packSize = pack,
                    mrp = formatCleanNumber(validated.mrp),
                    dealerRate = formatCleanNumber(validated.dealer),
                    gstPercent = formatCleanNumber(validated.gst),
                    category = cat,
                    notes = "",
                    needsReview = validated.issues.isNotEmpty(),
                    reviewNote = validated.issues.joinToString(" • "),
                    srNo = sr,
                    productGrade = grade,
                    basicRate = formatCleanNumber(validated.basic)
                )
            )
        }
        return result
    }

    private fun mapTabularToOutstanding(rows: List<List<String>>): List<ImportedOutstandingRow> {
        if (rows.size < 2) return emptyList()
        val headerIdx = rows.indexOfFirst { row ->
            val joined = row.joinToString(" ").lowercase(Locale.US)
            joined.contains("dealer") || joined.contains("shop") || joined.contains("party") ||
                joined.contains("outstanding") || joined.contains("mobile") || joined.contains("amount") ||
                joined.contains("pending") || joined.contains("balance")
        }.takeIf { it >= 0 } ?: 0

        val header = rows[headerIdx].map { it.trim().lowercase(Locale.US) }
        val dealerCol = header.indexOfFirst {
            it.contains("shop") || it.contains("dealer") || it.contains("party") || it.contains("firm") || it.contains("customer") || it.contains("name")
        }
        val mobileCol = header.indexOfFirst {
            it.contains("mobile") || it.contains("whatsapp") || it.contains("phone") || it.contains("contact") || it.contains("mob") || it.contains("cell")
        }
        val amountCol = header.indexOfFirst {
            it.contains("outstanding") || it.contains("closing") || it.contains("pending") || it.contains("net due") || it.contains("due")
        }.takeIf { it >= 0 } ?: header.indexOfFirst {
            it.contains("balance") && !it.contains("opening")
        }.takeIf { it >= 0 } ?: header.indexOfFirst {
            it.contains("amount") || it.contains("balance") || it.contains("total")
        }

        if (dealerCol < 0 || amountCol < 0) return emptyList()

        val mobileRegex = Regex("(?:\\+?91[-\\s]?|0)?([6-9]\\d{9})\\b")
        val result = mutableListOf<ImportedOutstandingRow>()
        for (rIdx in (headerIdx + 1) until rows.size) {
            val row = rows[rIdx]
            val dealer = row.getOrNull(dealerCol)?.trim().orEmpty()
            val dealerLower = dealer.lowercase(Locale.US)
            if (dealer.isEmpty() ||
                dealerLower.contains("grand total") ||
                dealerLower == "total" ||
                dealerLower == "sub total" ||
                dealerLower == "subtotal"
            ) {
                continue
            }
            val rawMobile = if (mobileCol >= 0) row.getOrNull(mobileCol)?.trim().orEmpty() else ""
            var cleanMobile = sanitizeMobileNumber(rawMobile)
            if (cleanMobile.length != 10) {
                val scanned = row.indices
                    .filter { it != amountCol }
                    .mapNotNull { idx -> mobileRegex.find(row[idx])?.groupValues?.getOrNull(1) }
                    .firstOrNull()
                if (!scanned.isNullOrBlank()) cleanMobile = scanned
            }
            val amount = parseAmountDouble(row.getOrNull(amountCol).orEmpty())

            val issues = mutableListOf<String>()
            if (cleanMobile.length != 10) issues.add("Mobile missing/invalid")
            if (amount <= 0.0) issues.add("Amount is 0")

            result.add(
                ImportedOutstandingRow(
                    tempId = "ol_tab_${rIdx}_${System.nanoTime()}",
                    dealerName = dealer,
                    mobileNumber = cleanMobile,
                    outstandingAmount = formatCleanNumber(amount),
                    needsReview = issues.isNotEmpty(),
                    reviewNote = issues.joinToString(" • ")
                )
            )
        }
        return result
    }

    private fun parseAmountDouble(raw: String): Double {
        val cleaned = raw.replace(",", "")
            .replace("₹", "")
            .replace("Rs.", "", ignoreCase = true)
            .replace("Rs", "", ignoreCase = true)
            .replace("Dr", "", ignoreCase = true)
            .replace("Cr", "", ignoreCase = true)
            .trim()
        val match = Regex("-?\\d+(?:\\.\\d+)?").find(cleaned)?.value ?: return 0.0
        return match.toDoubleOrNull()?.let { kotlin.math.abs(it) } ?: 0.0
    }

    private fun parseTabularText(text: String, isTsv: Boolean): List<List<String>> {
        val delimiter = if (isTsv) '\t' else ','
        return text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { line -> splitCsvLine(line, delimiter) }
    }

    private fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    out.add(cur.toString().trim())
                    cur.clear()
                }
                else -> cur.append(ch)
            }
            i++
        }
        out.add(cur.toString().trim())
        return out
    }

    private fun parseZipOfficeRowsFromFile(file: File): List<List<String>> {
        val sharedStrings = mutableListOf<String>()
        val sheetXmlEntries = mutableListOf<Pair<String, ByteArray>>()
        var wordXmlBytes: ByteArray? = null
        var odfContentXmlBytes: ByteArray? = null

        runCatching {
            FileInputStream(file).use { stream ->
                ZipInputStream(stream).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        when {
                            entry.name.equals("xl/sharedStrings.xml", ignoreCase = true) -> {
                                sharedStrings.addAll(parseSharedStringsXml(zis.readBytes().inputStream()))
                            }
                            entry.name.startsWith("xl/worksheets/sheet", ignoreCase = true) &&
                                entry.name.endsWith(".xml", ignoreCase = true) -> {
                                sheetXmlEntries.add(entry.name to zis.readBytes())
                            }
                            entry.name.equals("word/document.xml", ignoreCase = true) -> {
                                wordXmlBytes = zis.readBytes()
                            }
                            entry.name.equals("content.xml", ignoreCase = true) -> {
                                odfContentXmlBytes = zis.readBytes()
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
        }

        if (sheetXmlEntries.isNotEmpty()) {
            return sheetXmlEntries
                .sortedBy { it.first }
                .flatMap { (_, bytes) -> parseWorksheetXml(bytes.inputStream(), sharedStrings) }
        }
        wordXmlBytes?.let { bytes ->
            val rows = parseWordDocumentXml(bytes.inputStream())
            if (rows.isNotEmpty()) return rows
        }
        odfContentXmlBytes?.let { bytes ->
            val rows = parseOdfContentXml(bytes.inputStream())
            if (rows.isNotEmpty()) return rows
        }
        return emptyList()
    }

    private fun parseWordDocumentXml(input: InputStream): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(input, "UTF-8")

        var inTableRow = false
        var currentRow = mutableListOf<String>()
        var currentCell = StringBuilder()
        var currentPara = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when {
                        parser.name.endsWith("tr") -> {
                            inTableRow = true
                            currentRow = mutableListOf()
                        }
                        parser.name.endsWith("tc") -> currentCell.clear()
                        parser.name.endsWith(":p") || parser.name == "p" -> currentPara.clear()
                        parser.name.endsWith(":t") || parser.name == "t" -> {
                            val txt = parser.nextText()
                            if (inTableRow) currentCell.append(txt) else currentPara.append(txt)
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when {
                        parser.name.endsWith("tc") -> {
                            currentRow.add(currentCell.toString().trim())
                        }
                        parser.name.endsWith("tr") -> {
                            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
                            inTableRow = false
                        }
                        (parser.name.endsWith(":p") || parser.name == "p") && !inTableRow -> {
                            val line = currentPara.toString().trim()
                            if (line.isNotEmpty()) rows.add(listOf(line))
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun parseOdfContentXml(input: InputStream): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(input, "UTF-8")

        var inRow = false
        var currentRow = mutableListOf<String>()
        var currentCell = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when {
                        parser.name.endsWith("table-row") -> {
                            inRow = true
                            currentRow = mutableListOf()
                        }
                        parser.name.endsWith("table-cell") -> currentCell.clear()
                        inRow && (parser.name.endsWith(":p") || parser.name == "p") -> {
                            val txt = parser.nextText().trim()
                            if (txt.isNotEmpty()) {
                                if (currentCell.isNotEmpty()) currentCell.append(' ')
                                currentCell.append(txt)
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when {
                        parser.name.endsWith("table-cell") -> currentRow.add(currentCell.toString().trim())
                        parser.name.endsWith("table-row") -> {
                            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
                            inRow = false
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun parseSharedStringsXml(input: InputStream): List<String> {
        val list = mutableListOf<String>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(input, "UTF-8")

        var inSi = false
        val current = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "si") {
                        inSi = true
                        current.clear()
                    } else if (inSi && parser.name == "t") {
                        current.append(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "si") {
                        list.add(current.toString())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseWorksheetXml(input: InputStream, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(input, "UTF-8")

        var currentRow = mutableListOf<String>()
        var currentColIndex = -1
        var currentCellType = ""
        var inCell = false
        var event = parser.eventType

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> currentRow = mutableListOf()
                        "c" -> {
                            inCell = true
                            currentCellType = parser.getAttributeValue(null, "t").orEmpty()
                            val cellRef = parser.getAttributeValue(null, "r").orEmpty()
                            currentColIndex = columnRefToIndex(cellRef)
                        }
                        "v", "t" -> {
                            if (inCell) {
                                val raw = parser.nextText()
                                val value = if (currentCellType == "s") {
                                    raw.toIntOrNull()?.let { idx -> sharedStrings.getOrElse(idx) { "" } }.orEmpty()
                                } else {
                                    raw
                                }
                                if (currentColIndex >= 0) {
                                    while (currentRow.size <= currentColIndex) {
                                        currentRow.add("")
                                    }
                                    currentRow[currentColIndex] = value.trim()
                                } else {
                                    currentRow.add(value.trim())
                                }
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "c" -> inCell = false
                        "row" -> if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun columnRefToIndex(ref: String): Int {
        val letters = ref.takeWhile { it.isLetter() }.uppercase(Locale.US)
        if (letters.isEmpty()) return -1
        var idx = 0
        for (ch in letters) {
            idx = idx * 26 + (ch - 'A' + 1)
        }
        return idx - 1
    }

    private fun countPdfPages(pdfFile: File): Int {
        return runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer -> renderer.pageCount }
            }
        }.getOrDefault(0)
    }

    private fun renderPdfPagesToJpegs(pdfFile: File, pageIndices: List<Int>): List<ByteArray> {
        val output = mutableListOf<ByteArray>()
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                for (i in pageIndices) {
                    if (i !in 0 until renderer.pageCount) continue
                    renderer.openPage(i).use { page ->
                        val scale = PDF_RENDER_TARGET_WIDTH_PX.toFloat() / maxOf(1, page.width)
                        val targetHeight = (page.height * scale).toInt().coerceIn(400, PDF_RENDER_MAX_HEIGHT_PX)
                        val bmp = Bitmap.createBitmap(
                            PDF_RENDER_TARGET_WIDTH_PX,
                            targetHeight,
                            Bitmap.Config.ARGB_8888
                        )
                        try {
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val baos = ByteArrayOutputStream()
                            bmp.compress(Bitmap.CompressFormat.JPEG, PDF_JPEG_QUALITY, baos)
                            output.add(baos.toByteArray())
                        } finally {
                            if (!bmp.isRecycled) bmp.recycle()
                        }
                    }
                }
            }
        }
        return output
    }

    private fun decodeCompressedJpegFromFile(file: File): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeFile(file.absolutePath, bounds) }
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            var sample = 1
            while (bounds.outWidth / sample > IMAGE_MAX_DIM_PX || bounds.outHeight / sample > IMAGE_MAX_DIM_PX) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
            if (bmp != null) {
                return try {
                    val baos = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, IMAGE_JPEG_QUALITY, baos)
                    baos.toByteArray()
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val bmp = runCatching {
                val source = ImageDecoder.createSource(file)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    val maxDim = maxOf(w, h)
                    if (maxDim > IMAGE_MAX_DIM_PX) {
                        val ratio = IMAGE_MAX_DIM_PX.toFloat() / maxDim
                        decoder.setTargetSize(
                            (w * ratio).toInt().coerceAtLeast(1),
                            (h * ratio).toInt().coerceAtLeast(1)
                        )
                    }
                }
            }.getOrNull()
            if (bmp != null) {
                return try {
                    val baos = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, IMAGE_JPEG_QUALITY, baos)
                    baos.toByteArray()
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
        }
        return null
    }

    private fun extractCompressedVideoFramesFromFile(file: File): List<ByteArray> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val timestampsUs = if (durationMs > 1000L) {
                listOf(0L, (durationMs / 3) * 1000L, ((durationMs * 2) / 3) * 1000L, (durationMs - 200L) * 1000L)
            } else {
                listOf(0L)
            }
            timestampsUs.distinct().mapNotNull { timeUs ->
                val bmp = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return@mapNotNull null
                try {
                    val scaled = if (bmp.width > IMAGE_MAX_DIM_PX || bmp.height > IMAGE_MAX_DIM_PX) {
                        val ratio = IMAGE_MAX_DIM_PX.toFloat() / maxOf(bmp.width, bmp.height)
                        Bitmap.createScaledBitmap(
                            bmp,
                            (bmp.width * ratio).toInt().coerceAtLeast(1),
                            (bmp.height * ratio).toInt().coerceAtLeast(1),
                            true
                        )
                    } else {
                        bmp
                    }
                    try {
                        val baos = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, PDF_JPEG_QUALITY, baos)
                        baos.toByteArray()
                    } finally {
                        if (scaled !== bmp && !scaled.isRecycled) scaled.recycle()
                    }
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
        } catch (_: Throwable) {
            emptyList()
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractUniversalTextOrTableFromFile(file: File, ext: String): String {
        val rawBytes = runCatching {
            FileInputStream(file).use { input ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                var total = 0
                val maxBytes = 4 * 1024 * 1024
                while (total < maxBytes) {
                    val read = input.read(chunk)
                    if (read <= 0) break
                    buffer.write(chunk, 0, read)
                    total += read
                }
                buffer.toByteArray()
            }
        }.getOrNull() ?: return ""
        if (rawBytes.isEmpty()) return ""

        val nullCount = rawBytes.take(4096).count { it == 0.toByte() }
        val looksBinary = nullCount > 24 && ext !in listOf("csv", "tsv", "txt", "json", "xml", "html", "htm")

        val text = if (looksBinary) {
            extractReadableStringsFromBinary(rawBytes)
        } else {
            rawBytes.toString(Charsets.UTF_8)
        }
        val trimmed = text.trim()
        if (trimmed.contains("<tr", ignoreCase = true) && trimmed.contains("<td", ignoreCase = true)) {
            return extractHtmlTableRows(trimmed)
        }
        return text
    }

    private fun extractHtmlTableRows(html: String): String {
        val rowSplit = html.split(Regex("</tr>", RegexOption.IGNORE_CASE))
        val out = mutableListOf<String>()
        for (rowHtml in rowSplit) {
            val cells = Regex("<t[dh][^>]*>(.*?)</t[dh]>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .findAll(rowHtml)
                .map { match ->
                    match.groupValues[1]
                        .replace(Regex("<[^>]+>"), " ")
                        .replace("&nbsp;", " ")
                        .replace("&amp;", "&")
                        .replace(Regex("\\s+"), " ")
                        .trim()
                }
                .filter { it.isNotEmpty() }
                .toList()
            if (cells.isNotEmpty()) {
                out.add(cells.joinToString("\t"))
            }
        }
        return if (out.isNotEmpty()) out.joinToString("\n") else html.replace(Regex("<[^>]+>"), " ")
    }

    private fun extractReadableStringsFromBinary(bytes: ByteArray): String {
        val lines = mutableListOf<String>()
        val ascii = StringBuilder()
        for (b in bytes) {
            val ch = b.toInt() and 0xFF
            if (ch in 32..126 || ch == 9 || ch == 10 || ch == 13) {
                ascii.append(ch.toChar())
            } else {
                if (ascii.length >= 3) {
                    val s = ascii.toString().trim()
                    if (s.any { it.isLetterOrDigit() }) lines.add(s)
                }
                ascii.clear()
            }
        }
        if (ascii.length >= 3) {
            val s = ascii.toString().trim()
            if (s.any { it.isLetterOrDigit() }) lines.add(s)
        }
        // Also extract UTF-16LE strings commonly used inside legacy .xls / .doc files
        val utf16 = StringBuilder()
        var i = 0
        while (i + 1 < bytes.size) {
            val lo = bytes[i].toInt() and 0xFF
            val hi = bytes[i + 1].toInt() and 0xFF
            if (hi == 0 && lo in 32..126) {
                utf16.append(lo.toChar())
                i += 2
            } else {
                if (utf16.length >= 3) {
                    val s = utf16.toString().trim()
                    if (s.any { it.isLetterOrDigit() }) lines.add(s)
                }
                utf16.clear()
                i += 1
            }
        }
        return lines.distinct().joinToString("\n")
    }

    private fun peekHeaderBytesFromFile(file: File, count: Int): ByteArray {
        return runCatching {
            FileInputStream(file).use { input ->
                val buf = ByteArray(count)
                val n = input.read(buf)
                if (n > 0) buf.copyOf(n) else ByteArray(0)
            }
        }.getOrDefault(ByteArray(0))
    }

    private fun parseJsonDouble(o: JSONObject, key: String): Double {
        val raw = o.optDouble(key, Double.NaN)
        if (!raw.isNaN() && !raw.isInfinite()) return raw
        return parseAmountDouble(o.optString(key, ""))
    }

    private fun containsAscii(bytes: ByteArray, token: String): Boolean {
        if (bytes.size < token.length) return false
        return bytes.toString(Charsets.ISO_8859_1).contains(token)
    }

    private fun startsWithAscii(bytes: ByteArray, prefix: String): Boolean {
        if (bytes.size < prefix.length) return false
        return bytes.copyOf(prefix.length).toString(Charsets.US_ASCII) == prefix
    }

    private fun startsWithBytes(bytes: ByteArray, vararg expected: Int): Boolean {
        if (bytes.size < expected.size) return false
        for (i in expected.indices) {
            if ((bytes[i].toInt() and 0xFF) != expected[i]) return false
        }
        return true
    }

    private data class FileMeta(val displayName: String, val mimeType: String, val extension: String)

    private fun resolveFileMeta(context: Context, uri: Uri): FileMeta {
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
            .orEmpty().lowercase(Locale.US)
        var name = ""
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = c.getString(idx).orEmpty()
                }
            }
        }
        if (name.isBlank()) {
            name = uri.lastPathSegment.orEmpty()
        }
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        return FileMeta(name.ifBlank { "file" }, mime, ext)
    }
}
