package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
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
    val reviewNote: String = ""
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
    private const val MAX_PDF_PAGES = 6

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
                "items" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "productName" to Schema.string("Product or item name"),
                            "packSize" to Schema.string("Pack size or weight/volume unit such as 1 Ltr, 500 ml, 10 kg"),
                            "mrp" to Schema.double("MRP / maximum retail price as number (0 if not listed)"),
                            "dealerRate" to Schema.double("Dealer / wholesale / billing rate as number (0 if not listed)"),
                            "gstPercent" to Schema.double("GST percentage (0 if not listed)"),
                            "category" to Schema.string("Product category if present"),
                            "notes" to Schema.string("Any short remark or scheme note"),
                            "needsReview" to Schema.boolean("true if any value looks ambiguous or partially illegible"),
                            "reviewNote" to Schema.string("Short reason if needsReview is true, otherwise empty")
                        ),
                        optionalProperties = listOf("packSize", "category", "notes", "reviewNote")
                    )
                )
            )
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

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; failing over to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun parsePriceListFile(
        context: Context,
        uri: Uri
    ): Result<List<ImportedPriceRow>> = withContext(Dispatchers.IO) {
        try {
            val meta = resolveFileMeta(context, uri)
            val ext = meta.extension

            if (ext in listOf("csv", "tsv", "txt")) {
                val text = readTextContent(context, uri)
                val rows = parseTabularText(text, isTsv = ext == "tsv" || text.contains('\t'))
                val mapped = mapTabularToPriceList(rows)
                if (mapped.isNotEmpty()) return@withContext Result.success(mapped)
                // Fall back to AI text parsing if text format is unstructured
                val aiJson = callAiOnText(
                    primary = primaryPriceModel,
                    fallback = fallbackPriceModel,
                    promptText = buildPriceTextPrompt(text)
                )
                return@withContext Result.success(parsePriceListJson(aiJson))
            }

            if (ext == "xlsx") {
                val rows = parseXlsxRows(context, uri)
                val mapped = mapTabularToPriceList(rows)
                if (mapped.isNotEmpty()) return@withContext Result.success(mapped)
                val flatText = rows.joinToString("\n") { it.joinToString(" | ") }
                val aiJson = callAiOnText(
                    primary = primaryPriceModel,
                    fallback = fallbackPriceModel,
                    promptText = buildPriceTextPrompt(flatText)
                )
                return@withContext Result.success(parsePriceListJson(aiJson))
            }

            val bitmaps = when {
                meta.mimeType == "application/pdf" || ext == "pdf" -> renderPdfBitmaps(context, uri)
                meta.mimeType.startsWith("image/") || ext in listOf("jpg", "jpeg", "png", "webp", "bmp") -> {
                    listOfNotNull(decodeScaledBitmap(context, uri))
                }
                else -> {
                    // Try reading as text first; if binary/unknown, try PDF renderer or fail clearly
                    val textTry = runCatching { readTextContent(context, uri) }.getOrNull()
                    if (!textTry.isNullOrBlank() && textTry.any { it.isLetterOrDigit() }) {
                        val aiJson = callAiOnText(
                            primary = primaryPriceModel,
                            fallback = fallbackPriceModel,
                            promptText = buildPriceTextPrompt(textTry)
                        )
                        return@withContext Result.success(parsePriceListJson(aiJson))
                    }
                    emptyList()
                }
            }

            if (bitmaps.isEmpty()) {
                return@withContext Result.failure(
                    IllegalArgumentException("Unsupported or unreadable file (${meta.displayName}). Upload PDF, Excel (.xlsx), CSV, or Photo.")
                )
            }

            val aiJson = callAiOnBitmaps(
                primary = primaryPriceModel,
                fallback = fallbackPriceModel,
                bitmaps = bitmaps,
                instruction = buildPriceImagePrompt()
            )
            val parsed = parsePriceListJson(aiJson)
            if (parsed.isEmpty()) {
                Result.failure(IllegalStateException("No product rows could be extracted from ${meta.displayName}."))
            } else {
                Result.success(parsed)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Price list file parsing timed out", e)
            Result.failure(IllegalStateException("File analysis timed out. Please try a smaller file or clearer image."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse price list file", e)
            Result.failure(e)
        }
    }

    suspend fun parseOutstandingFile(
        context: Context,
        uri: Uri
    ): Result<List<ImportedOutstandingRow>> = withContext(Dispatchers.IO) {
        try {
            val meta = resolveFileMeta(context, uri)
            val ext = meta.extension

            if (ext in listOf("csv", "tsv", "txt")) {
                val text = readTextContent(context, uri)
                val rows = parseTabularText(text, isTsv = ext == "tsv" || text.contains('\t'))
                val mapped = mapTabularToOutstanding(rows)
                if (mapped.isNotEmpty()) return@withContext Result.success(mapped)
                val aiJson = callAiOnText(
                    primary = primaryOutstandingModel,
                    fallback = fallbackOutstandingModel,
                    promptText = buildOutstandingTextPrompt(text)
                )
                return@withContext Result.success(parseOutstandingJson(aiJson))
            }

            if (ext == "xlsx") {
                val rows = parseXlsxRows(context, uri)
                val mapped = mapTabularToOutstanding(rows)
                if (mapped.isNotEmpty()) return@withContext Result.success(mapped)
                val flatText = rows.joinToString("\n") { it.joinToString(" | ") }
                val aiJson = callAiOnText(
                    primary = primaryOutstandingModel,
                    fallback = fallbackOutstandingModel,
                    promptText = buildOutstandingTextPrompt(flatText)
                )
                return@withContext Result.success(parseOutstandingJson(aiJson))
            }

            val bitmaps = when {
                meta.mimeType == "application/pdf" || ext == "pdf" -> renderPdfBitmaps(context, uri)
                meta.mimeType.startsWith("image/") || ext in listOf("jpg", "jpeg", "png", "webp", "bmp") -> {
                    listOfNotNull(decodeScaledBitmap(context, uri))
                }
                else -> {
                    val textTry = runCatching { readTextContent(context, uri) }.getOrNull()
                    if (!textTry.isNullOrBlank() && textTry.any { it.isLetterOrDigit() }) {
                        val aiJson = callAiOnText(
                            primary = primaryOutstandingModel,
                            fallback = fallbackOutstandingModel,
                            promptText = buildOutstandingTextPrompt(textTry)
                        )
                        return@withContext Result.success(parseOutstandingJson(aiJson))
                    }
                    emptyList()
                }
            }

            if (bitmaps.isEmpty()) {
                return@withContext Result.failure(
                    IllegalArgumentException("Unsupported or unreadable file (${meta.displayName}). Upload PDF, Excel (.xlsx), CSV, or Photo.")
                )
            }

            val aiJson = callAiOnBitmaps(
                primary = primaryOutstandingModel,
                fallback = fallbackOutstandingModel,
                bitmaps = bitmaps,
                instruction = buildOutstandingImagePrompt()
            )
            val parsed = parseOutstandingJson(aiJson)
            if (parsed.isEmpty()) {
                Result.failure(IllegalStateException("No dealer outstanding rows found in ${meta.displayName}."))
            } else {
                Result.success(parsed)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Outstanding file parsing timed out", e)
            Result.failure(IllegalStateException("File analysis timed out. Please try fewer pages or a clearer PDF/photo."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse outstanding file", e)
            Result.failure(e)
        }
    }

    private suspend fun callAiOnBitmaps(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        bitmaps: List<Bitmap>,
        instruction: String
    ): String {
        val prompt = content {
            text(instruction)
            bitmaps.forEach { bmp -> image(bmp) }
        }
        return runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { buffer.append(it) }
            }
            buffer.toString()
        }
    }

    private suspend fun callAiOnText(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        promptText: String
    ): String {
        return runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                chunk.text?.let { buffer.append(it) }
            }
            buffer.toString()
        }
    }

    private fun buildPriceImagePrompt(): String = """
        Read this BLACKWORM / agriculture product Price List page image(s) carefully row by row.
        Align columns strictly left-to-right per row so numbers never shift between products.
        Extract each product row into JSON: productName, packSize, mrp (numeric), dealerRate (numeric, dealer/billing price), gstPercent (numeric), category, notes.
        Skip grand headers/footers. Mark needsReview=true with reviewNote if a row's rate or name is blurry or uncertain.
    """.trimIndent()

    private fun buildPriceTextPrompt(rawText: String): String = """
        Extract product price list rows from the following spreadsheet/document text.
        Keep each row's productName, packSize, mrp, dealerRate, gstPercent, category, notes aligned accurately.
        Mark needsReview=true if any column is ambiguous.

        DATA:
        ${rawText.take(24000)}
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
        ${rawText.take(24000)}
    """.trimIndent()

    private fun parsePriceListJson(jsonStr: String): List<ImportedPriceRow> {
        if (jsonStr.isBlank()) return emptyList()
        val root = JSONObject(jsonStr)
        val arr = root.optJSONArray("items") ?: return emptyList()
        val list = mutableListOf<ImportedPriceRow>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("productName").trim()
            if (name.isEmpty()) continue
            val pack = o.optString("packSize").trim()
            val mrp = o.optDouble("mrp", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
            val rate = o.optDouble("dealerRate", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
            val gst = o.optDouble("gstPercent", 0.0).takeIf { !it.isNaN() && it in 0.0..100.0 } ?: 0.0
            val aiReview = o.optBoolean("needsReview", false)
            val note = o.optString("reviewNote").trim()
            val missingPrice = mrp <= 0.0 && rate <= 0.0
            val finalReview = aiReview || missingPrice
            val finalNote = when {
                note.isNotBlank() -> note
                missingPrice -> "Rate/MRP is 0 — please verify"
                else -> ""
            }
            list.add(
                ImportedPriceRow(
                    tempId = "pl_${i}_${System.nanoTime()}",
                    productName = name,
                    packSize = pack,
                    mrp = formatCleanNumber(mrp),
                    dealerRate = formatCleanNumber(rate),
                    gstPercent = formatCleanNumber(gst),
                    category = o.optString("category").trim(),
                    notes = o.optString("notes").trim(),
                    needsReview = finalReview,
                    reviewNote = finalNote
                )
            )
        }
        return list
    }

    private fun parseOutstandingJson(jsonStr: String): List<ImportedOutstandingRow> {
        if (jsonStr.isBlank()) return emptyList()
        val root = JSONObject(jsonStr)
        val arr = root.optJSONArray("items") ?: return emptyList()
        val list = mutableListOf<ImportedOutstandingRow>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val dealer = o.optString("dealerName").trim()
            if (dealer.isEmpty()) continue
            val rawMobile = o.optString("mobileNumber").trim()
            val cleanedMobile = sanitizeMobileNumber(rawMobile)
            val amount = o.optDouble("outstandingAmount", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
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
        val nameCol = header.indexOfFirst { it.contains("product") || it.contains("item") || it.contains("name") || it.contains("particular") }
        val packCol = header.indexOfFirst { it.contains("pack") || it.contains("size") || it.contains("unit") || it.contains("qty") }
        val mrpCol = header.indexOfFirst { it.contains("mrp") }
        val rateCol = header.indexOfFirst { it.contains("dealer") || it.contains("rate") || it.contains("dp") || it.contains("price") }
        val gstCol = header.indexOfFirst { it.contains("gst") || it.contains("tax") }
        val catCol = header.indexOfFirst { it.contains("cat") || it.contains("group") }

        if (nameCol < 0 && mrpCol < 0 && rateCol < 0) return emptyList()

        val result = mutableListOf<ImportedPriceRow>()
        for (rIdx in (headerIdx + 1) until rows.size) {
            val row = rows[rIdx]
            val name = row.getOrNull(if (nameCol >= 0) nameCol else 0)?.trim().orEmpty()
            if (name.isEmpty() || name.equals("total", ignoreCase = true)) continue
            val pack = if (packCol >= 0) row.getOrNull(packCol)?.trim().orEmpty() else ""
            val mrp = parseAmountDouble(if (mrpCol >= 0) row.getOrNull(mrpCol).orEmpty() else "")
            val rate = parseAmountDouble(if (rateCol >= 0) row.getOrNull(rateCol).orEmpty() else "")
            val gst = parseAmountDouble(if (gstCol >= 0) row.getOrNull(gstCol).orEmpty() else "")
            val cat = if (catCol >= 0) row.getOrNull(catCol)?.trim().orEmpty() else ""
            val missingPrice = mrp <= 0.0 && rate <= 0.0
            result.add(
                ImportedPriceRow(
                    tempId = "pl_tab_${rIdx}_${System.nanoTime()}",
                    productName = name,
                    packSize = pack,
                    mrp = formatCleanNumber(mrp),
                    dealerRate = formatCleanNumber(rate),
                    gstPercent = formatCleanNumber(gst),
                    category = cat,
                    notes = "",
                    needsReview = missingPrice,
                    reviewNote = if (missingPrice) "Rate/MRP is 0 — verify column" else ""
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
                joined.contains("outstanding") || joined.contains("mobile") || joined.contains("amount")
        }.takeIf { it >= 0 } ?: 0

        val header = rows[headerIdx].map { it.trim().lowercase(Locale.US) }
        val dealerCol = header.indexOfFirst {
            it.contains("dealer") || it.contains("shop") || it.contains("party") || it.contains("firm") || it.contains("name")
        }
        val mobileCol = header.indexOfFirst {
            it.contains("mobile") || it.contains("phone") || it.contains("contact") || it.contains("mob") || it.contains("whatsapp")
        }
        val amountCol = header.indexOfFirst {
            it.contains("outstanding") || it.contains("balance") || it.contains("due") || it.contains("pending") || it.contains("closing") || it.contains("amount")
        }

        if (dealerCol < 0 || amountCol < 0) return emptyList()

        val result = mutableListOf<ImportedOutstandingRow>()
        for (rIdx in (headerIdx + 1) until rows.size) {
            val row = rows[rIdx]
            val dealer = row.getOrNull(dealerCol)?.trim().orEmpty()
            if (dealer.isEmpty() || dealer.contains("grand total", ignoreCase = true) || dealer.equals("total", ignoreCase = true)) {
                continue
            }
            val rawMobile = if (mobileCol >= 0) row.getOrNull(mobileCol)?.trim().orEmpty() else ""
            val cleanMobile = sanitizeMobileNumber(rawMobile)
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

    private fun parseXlsxRows(context: Context, uri: Uri): List<List<String>> {
        val sharedStrings = mutableListOf<String>()
        var sheetXmlBytes: ByteArray? = null

        context.contentResolver.openInputStream(uri)?.use { stream ->
            ZipInputStream(stream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    when {
                        entry.name.equals("xl/sharedStrings.xml", ignoreCase = true) -> {
                            val bytes = zis.readBytes()
                            sharedStrings.addAll(parseSharedStringsXml(bytes.inputStream()))
                        }
                        entry.name.startsWith("xl/worksheets/sheet", ignoreCase = true) && sheetXmlBytes == null -> {
                            sheetXmlBytes = zis.readBytes()
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }

        val sheetBytes = sheetXmlBytes ?: return emptyList()
        return parseWorksheetXml(sheetBytes.inputStream(), sharedStrings)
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

    private fun renderPdfBitmaps(context: Context, uri: Uri): List<Bitmap> {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return emptyList()
        val bitmaps = mutableListOf<Bitmap>()
        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val pageCount = minOf(renderer.pageCount, MAX_PDF_PAGES)
                for (i in 0 until pageCount) {
                    renderer.openPage(i).use { page ->
                        val targetWidth = 1400
                        val scale = targetWidth.toFloat() / maxOf(1, page.width)
                        val targetHeight = (page.height * scale).toInt().coerceIn(400, 2200)
                        val bmp = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                        Canvas(bmp).drawColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmaps.add(bmp)
                    }
                }
            }
        }
        return bitmaps
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }

    private fun readTextContent(context: Context, uri: Uri): String {
        return context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
            it.readText()
        }.orEmpty()
    }

    private data class FileMeta(val displayName: String, val mimeType: String, val extension: String)

    private fun resolveFileMeta(context: Context, uri: Uri): FileMeta {
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase(Locale.US)
        var name = ""
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) name = c.getString(idx).orEmpty()
            }
        }
        if (name.isBlank()) {
            name = uri.lastPathSegment.orEmpty()
        }
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        return FileMeta(name.ifBlank { "file" }, mime, ext)
    }
}
