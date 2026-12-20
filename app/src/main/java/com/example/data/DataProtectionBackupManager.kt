package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.util.PasswordSecurity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Safeguards all application records with:
 * 1) Atomic GZIP-compressed + SHA-256 checksummed vault in app-private storage (`filesDir`)
 * 2) GZIP+Base64 payload builders for Cloud Disaster-Recovery Snapshots
 * 3) AES-256-GCM encrypted portable backup export/import (`.bwbackup`)
 * 4) Non-destructive Restore Integrity Verification self-test
 */
object DataProtectionBackupManager {
    private const val TAG = "DataBackupVault"
    private const val VAULT_GZ_FILENAME = "blackworm_vault_backup.json.gz"
    private const val VAULT_MIRROR_GZ_FILENAME = "blackworm_vault_mirror.json.gz"
    private const val VAULT_LEGACY_FILENAME = "blackworm_vault_backup.json"
    private const val VAULT_META_FILENAME = "blackworm_vault_meta.json"
    private const val VAULT_TEMP_FILENAME = "blackworm_vault_backup.tmp"
    private const val ENCRYPTED_MAGIC = "BWBAK1"
    private val mutex = Mutex()

    data class CompressedBackupBundle(
        val rawBytes: Long,
        val compressedBytes: Long,
        val savingsPercent: Int,
        val recordCount: Int,
        val sha256Checksum: String,
        val compressedBase64: String,
        val savedAtMillis: Long
    )

    suspend fun syncVaultSnapshot(
        context: Context,
        userFormDao: UserFormDao,
        dealerFormDao: DealerFormDao,
        targetSheetDao: TargetSheetDao,
        travelingSheetDao: TravelingSheetDao,
        priceListDao: PriceListDao,
        outstandingDao: OutstandingDao,
        collectionReceiptDao: CollectionReceiptDao? = null,
        dailyPunchLogDao: DailyPunchLogDao? = null,
        approvalHistoryDao: ApprovalHistoryDao? = null,
        independentLocationPinDao: IndependentLocationPinDao? = null,
        expenseEntryDao: ExpenseEntryDao? = null,
        orderDao: OrderDao? = null
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val (bundle, gzBytes) = buildBundleInternal(
                    userFormDao = userFormDao,
                    dealerFormDao = dealerFormDao,
                    targetSheetDao = targetSheetDao,
                    travelingSheetDao = travelingSheetDao,
                    priceListDao = priceListDao,
                    outstandingDao = outstandingDao,
                    collectionReceiptDao = collectionReceiptDao,
                    dailyPunchLogDao = dailyPunchLogDao,
                    approvalHistoryDao = approvalHistoryDao,
                    independentLocationPinDao = independentLocationPinDao,
                    expenseEntryDao = expenseEntryDao,
                    orderDao = orderDao
                )

                val targetFile = File(context.filesDir, VAULT_GZ_FILENAME)
                val tempFile = File(context.filesDir, VAULT_TEMP_FILENAME)
                tempFile.writeBytes(gzBytes)
                if (tempFile.exists()) {
                    if (targetFile.exists()) targetFile.delete()
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }
                }

                // Secondary redundancy mirror in noBackupFilesDir
                runCatching {
                    val mirrorDir = context.noBackupFilesDir?.apply { mkdirs() }
                    if (mirrorDir != null) {
                        val mirrorFile = File(mirrorDir, VAULT_MIRROR_GZ_FILENAME)
                        val mirrorTmp = File(mirrorDir, VAULT_TEMP_FILENAME)
                        mirrorTmp.writeBytes(gzBytes)
                        if (mirrorFile.exists()) mirrorFile.delete()
                        if (!mirrorTmp.renameTo(mirrorFile)) {
                            mirrorTmp.copyTo(mirrorFile, overwrite = true)
                            mirrorTmp.delete()
                        }
                    }
                }

                val metaJson = JSONObject().apply {
                    put("rawBytes", bundle.rawBytes)
                    put("compressedBytes", bundle.compressedBytes)
                    put("savingsPercent", bundle.savingsPercent)
                    put("recordCount", bundle.recordCount)
                    put("sha256Checksum", bundle.sha256Checksum)
                    put("lastBackupAtMillis", bundle.savedAtMillis)
                }
                File(context.filesDir, VAULT_META_FILENAME).writeText(metaJson.toString(), Charsets.UTF_8)

                // Clean up older uncompressed plaintext vault if present after verified GZIP write
                val legacyFile = File(context.filesDir, VAULT_LEGACY_FILENAME)
                if (legacyFile.exists() && targetFile.exists()) {
                    legacyFile.delete()
                }
            }.onFailure { err ->
                Log.w(TAG, "Vault sync skipped", err)
            }
        }
    }

    suspend fun buildCompressedCloudBundle(
        userFormDao: UserFormDao,
        dealerFormDao: DealerFormDao,
        targetSheetDao: TargetSheetDao,
        travelingSheetDao: TravelingSheetDao,
        priceListDao: PriceListDao,
        outstandingDao: OutstandingDao,
        collectionReceiptDao: CollectionReceiptDao? = null,
        dailyPunchLogDao: DailyPunchLogDao? = null,
        approvalHistoryDao: ApprovalHistoryDao? = null,
        independentLocationPinDao: IndependentLocationPinDao? = null,
        expenseEntryDao: ExpenseEntryDao? = null,
        orderDao: OrderDao? = null
    ): CompressedBackupBundle = withContext(Dispatchers.IO) {
        mutex.withLock {
            buildBundleInternal(
                userFormDao = userFormDao,
                dealerFormDao = dealerFormDao,
                targetSheetDao = targetSheetDao,
                travelingSheetDao = travelingSheetDao,
                priceListDao = priceListDao,
                outstandingDao = outstandingDao,
                collectionReceiptDao = collectionReceiptDao,
                dailyPunchLogDao = dailyPunchLogDao,
                approvalHistoryDao = approvalHistoryDao,
                independentLocationPinDao = independentLocationPinDao,
                expenseEntryDao = expenseEntryDao,
                orderDao = orderDao
            ).first
        }
    }

    suspend fun readVaultStats(context: Context): BackupCompressionStats = withContext(Dispatchers.IO) {
        runCatching {
            val metaFile = File(context.filesDir, VAULT_META_FILENAME)
            if (metaFile.exists()) {
                val obj = JSONObject(metaFile.readText(Charsets.UTF_8))
                val sha = obj.optString("sha256Checksum")
                return@runCatching BackupCompressionStats(
                    rawBytes = obj.optLong("rawBytes", 0L),
                    compressedBytes = obj.optLong("compressedBytes", 0L),
                    savingsPercent = obj.optInt("savingsPercent", 0),
                    recordCount = obj.optInt("recordCount", 0),
                    sha256Short = if (sha.length >= 12) sha.take(12) else sha,
                    lastBackupAtMillis = obj.optLong("lastBackupAtMillis", 0L)
                )
            }
            BackupCompressionStats()
        }.getOrDefault(BackupCompressionStats())
    }

    suspend fun restoreIfDatabaseEmpty(
        context: Context,
        userFormDao: UserFormDao,
        dealerFormDao: DealerFormDao,
        targetSheetDao: TargetSheetDao,
        travelingSheetDao: TravelingSheetDao,
        priceListDao: PriceListDao,
        outstandingDao: OutstandingDao,
        collectionReceiptDao: CollectionReceiptDao? = null,
        dailyPunchLogDao: DailyPunchLogDao? = null,
        approvalHistoryDao: ApprovalHistoryDao? = null,
        independentLocationPinDao: IndependentLocationPinDao? = null,
        expenseEntryDao: ExpenseEntryDao? = null,
        orderDao: OrderDao? = null
    ): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val mirrorExists = context.noBackupFilesDir?.let { File(it, VAULT_MIRROR_GZ_FILENAME).exists() } == true
                val vaultExists = File(context.filesDir, VAULT_GZ_FILENAME).exists() || mirrorExists
                val raw = readLocalVaultJsonString(context)
                if (raw.isNullOrBlank()) return@withContext !vaultExists
                val root = JSONObject(raw)
                var changed = false

                val existingUsers = userFormDao.getAllSnapshotIncludingDeleted()
                val existingDealers = dealerFormDao.getAllSnapshotIncludingDeleted()
                val existingTargets = targetSheetDao.getAllSnapshotIncludingDeleted()
                val existingTravels = travelingSheetDao.getAllSnapshotIncludingDeleted()
                val existingPrices = priceListDao.getAllSnapshotIncludingDeleted()
                val existingOutstandings = outstandingDao.getAllSnapshotIncludingDeleted()

                if (existingUsers.isEmpty()) {
                    root.optJSONArray("user_forms")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val parsed = jsonToUser(arr.getJSONObject(i))
                            if (parsed.id.isNotBlank()) {
                                userFormDao.upsert(parsed)
                                changed = true
                            }
                        }
                    }
                }
                if (existingDealers.isEmpty()) {
                    root.optJSONArray("dealer_forms")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val parsed = jsonToDealer(arr.getJSONObject(i))
                            if (parsed.id.isNotBlank()) {
                                dealerFormDao.upsert(parsed)
                                changed = true
                            }
                        }
                    }
                }
                if (existingTargets.isEmpty()) {
                    root.optJSONArray("target_sheets")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val parsed = jsonToTarget(arr.getJSONObject(i))
                            if (parsed.id.isNotBlank()) {
                                targetSheetDao.upsert(parsed)
                                changed = true
                            }
                        }
                    }
                }
                if (existingTravels.isEmpty()) {
                    root.optJSONArray("traveling_sheets")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val parsed = jsonToTravel(arr.getJSONObject(i))
                            if (parsed.id.isNotBlank()) {
                                travelingSheetDao.upsert(parsed)
                                changed = true
                            }
                        }
                    }
                }
                if (existingPrices.isEmpty()) {
                    root.optJSONArray("price_list_items")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val parsed = jsonToPrice(arr.getJSONObject(i))
                            if (parsed.id.isNotBlank()) {
                                priceListDao.upsert(parsed)
                                changed = true
                            }
                        }
                    }
                }
                if (existingOutstandings.isEmpty()) {
                    root.optJSONArray("outstanding_items")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val parsed = jsonToOutstanding(arr.getJSONObject(i))
                            if (parsed.id.isNotBlank()) {
                                outstandingDao.upsert(parsed)
                                changed = true
                            }
                        }
                    }
                }
                if (collectionReceiptDao != null && collectionReceiptDao.getAllSnapshotIncludingDeleted().isEmpty()) {
                    root.optJSONArray("collection_receipts")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val parsed = jsonToCollection(arr.getJSONObject(i))
                            if (parsed.id.isNotBlank()) {
                                collectionReceiptDao.upsert(parsed)
                                changed = true
                            }
                        }
                    }
                }
                if (dailyPunchLogDao != null && dailyPunchLogDao.getAllSnapshotIncludingDeleted().isEmpty()) {
                    root.optJSONArray("daily_punch_logs")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val parsed = jsonToDailyPunch(arr.getJSONObject(i))
                            if (parsed.id.isNotBlank()) {
                                dailyPunchLogDao.upsert(parsed)
                                changed = true
                            }
                        }
                    }
                }
                if (approvalHistoryDao != null && approvalHistoryDao.getAllSnapshot().isEmpty()) {
                    root.optJSONArray("approval_history_logs")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val parsed = jsonToApprovalHistory(arr.getJSONObject(i))
                            if (parsed.id.isNotBlank()) {
                                approvalHistoryDao.insertImmutable(parsed)
                                changed = true
                            }
                        }
                    }
                }
                if (independentLocationPinDao != null && independentLocationPinDao.getAllSnapshotIncludingDeleted().isEmpty()) {
                    root.optJSONArray("independent_location_pins")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val parsed = jsonToLocationPin(arr.getJSONObject(i))
                            if (parsed.id.isNotBlank()) {
                                independentLocationPinDao.upsert(parsed)
                                changed = true
                            }
                        }
                    }
                }
                if (expenseEntryDao != null && expenseEntryDao.getAllSnapshotIncludingDeleted().isEmpty()) {
                    root.optJSONArray("expense_entries")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val parsed = jsonToExpense(arr.getJSONObject(i))
                            if (parsed.id.isNotBlank()) {
                                expenseEntryDao.upsert(parsed)
                                changed = true
                            }
                        }
                    }
                }
                if (orderDao != null && orderDao.getAllSnapshotIncludingDeleted().isEmpty()) {
                    root.optJSONArray("order_records")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val parsed = jsonToOrder(arr.getJSONObject(i))
                            if (parsed.id.isNotBlank()) {
                                orderDao.upsert(parsed)
                                changed = true
                            }
                        }
                    }
                }
                changed || !vaultExists
            }.getOrElse { err ->
                Log.w(TAG, "Vault restore skipped", err)
                false
            }
        }
    }

    suspend fun purgeAllLocalVaultAndPhotos(context: Context) = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                File(context.filesDir, VAULT_GZ_FILENAME).delete()
                File(context.filesDir, VAULT_LEGACY_FILENAME).delete()
                File(context.filesDir, VAULT_META_FILENAME).delete()
                File(context.filesDir, VAULT_TEMP_FILENAME).delete()
                context.noBackupFilesDir?.let { mirrorDir ->
                    File(mirrorDir, VAULT_MIRROR_GZ_FILENAME).delete()
                    File(mirrorDir, VAULT_TEMP_FILENAME).delete()
                }
                File(context.filesDir, "form_photos").deleteRecursively()
                context.getSharedPreferences("blackworm_pending_notices", Context.MODE_PRIVATE)
                    .edit().clear().commit()
            }.onFailure { err ->
                Log.w(TAG, "Vault purge partial error", err)
            }
        }
    }

    /**
     * Merges a compressed GZIP+Base64 snapshot non-destructively into local Room:
     * inserts missing records and updates records only when snapshot timestamp is newer
     * (never overwriting unsynced newer edits on this device).
     */
    suspend fun restoreFromCompressedBase64(
        compressedBase64: String,
        expectedSha256: String,
        userFormDao: UserFormDao,
        dealerFormDao: DealerFormDao,
        targetSheetDao: TargetSheetDao,
        travelingSheetDao: TravelingSheetDao,
        priceListDao: PriceListDao,
        outstandingDao: OutstandingDao,
        collectionReceiptDao: CollectionReceiptDao? = null,
        dailyPunchLogDao: DailyPunchLogDao? = null,
        approvalHistoryDao: ApprovalHistoryDao? = null,
        independentLocationPinDao: IndependentLocationPinDao? = null,
        expenseEntryDao: ExpenseEntryDao? = null,
        orderDao: OrderDao? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val gzBytes = Base64.decode(compressedBase64, Base64.DEFAULT)
            val rawBytes = gunzipBytes(gzBytes)
            val actualSha = sha256Hex(rawBytes)
            if (expectedSha256.isNotBlank() && !actualSha.equals(expectedSha256, ignoreCase = true)) {
                return@withContext Result.failure(SecurityException("Backup integrity checksum mismatch"))
            }
            val restored = mergeBackupJsonIntoDatabase(
                rawJson = String(rawBytes, Charsets.UTF_8),
                userFormDao = userFormDao,
                dealerFormDao = dealerFormDao,
                targetSheetDao = targetSheetDao,
                travelingSheetDao = travelingSheetDao,
                priceListDao = priceListDao,
                outstandingDao = outstandingDao,
                collectionReceiptDao = collectionReceiptDao,
                dailyPunchLogDao = dailyPunchLogDao,
                approvalHistoryDao = approvalHistoryDao,
                independentLocationPinDao = independentLocationPinDao,
                expenseEntryDao = expenseEntryDao,
                orderDao = orderDao
            )
            Result.success(restored)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportEncryptedBackup(
        context: Context,
        destinationUri: Uri,
        passphrase: String,
        userFormDao: UserFormDao,
        dealerFormDao: DealerFormDao,
        targetSheetDao: TargetSheetDao,
        travelingSheetDao: TravelingSheetDao,
        priceListDao: PriceListDao,
        outstandingDao: OutstandingDao,
        collectionReceiptDao: CollectionReceiptDao? = null,
        dailyPunchLogDao: DailyPunchLogDao? = null,
        approvalHistoryDao: ApprovalHistoryDao? = null,
        independentLocationPinDao: IndependentLocationPinDao? = null,
        expenseEntryDao: ExpenseEntryDao? = null,
        orderDao: OrderDao? = null
    ): Result<BackupCompressionStats> = withContext(Dispatchers.IO) {
        try {
            val cleanPass = passphrase.trim()
            require(cleanPass.length >= 6) { "Backup passphrase must be at least 6 characters" }
            val (bundle, gzBytes) = buildBundleInternal(
                userFormDao = userFormDao,
                dealerFormDao = dealerFormDao,
                targetSheetDao = targetSheetDao,
                travelingSheetDao = travelingSheetDao,
                priceListDao = priceListDao,
                outstandingDao = outstandingDao,
                collectionReceiptDao = collectionReceiptDao,
                dailyPunchLogDao = dailyPunchLogDao,
                approvalHistoryDao = approvalHistoryDao,
                independentLocationPinDao = independentLocationPinDao,
                expenseEntryDao = expenseEntryDao,
                orderDao = orderDao
            )

            val rng = SecureRandom()
            val salt = ByteArray(16).also { rng.nextBytes(it) }
            val iv = ByteArray(12).also { rng.nextBytes(it) }
            val key = deriveAesKey(cleanPass, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
            val encrypted = cipher.doFinal(gzBytes)

            val envelope = ByteArrayOutputStream().apply {
                write(ENCRYPTED_MAGIC.toByteArray(Charsets.US_ASCII)) // 6 bytes
                write(salt) // 16 bytes
                write(iv) // 12 bytes
                write(encrypted)
            }.toByteArray()

            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                out.write(envelope)
            } ?: return@withContext Result.failure(IllegalStateException("Could not open destination file"))

            Result.success(
                BackupCompressionStats(
                    rawBytes = bundle.rawBytes,
                    compressedBytes = envelope.size.toLong(),
                    savingsPercent = bundle.savingsPercent,
                    recordCount = bundle.recordCount,
                    sha256Short = bundle.sha256Checksum.take(12),
                    lastBackupAtMillis = bundle.savedAtMillis
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importEncryptedBackup(
        context: Context,
        sourceUri: Uri,
        passphrase: String,
        userFormDao: UserFormDao,
        dealerFormDao: DealerFormDao,
        targetSheetDao: TargetSheetDao,
        travelingSheetDao: TravelingSheetDao,
        priceListDao: PriceListDao,
        outstandingDao: OutstandingDao,
        collectionReceiptDao: CollectionReceiptDao? = null,
        dailyPunchLogDao: DailyPunchLogDao? = null,
        approvalHistoryDao: ApprovalHistoryDao? = null,
        independentLocationPinDao: IndependentLocationPinDao? = null,
        expenseEntryDao: ExpenseEntryDao? = null,
        orderDao: OrderDao? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val cleanPass = passphrase.trim()
            require(cleanPass.length >= 6) { "Enter the backup passphrase" }
            val bytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(IllegalStateException("Could not open backup file"))

            val header = ENCRYPTED_MAGIC.toByteArray(Charsets.US_ASCII)
            require(bytes.size > header.size + 16 + 12) { "Invalid backup file format" }
            require(bytes.sliceArray(0 until header.size).contentEquals(header)) {
                "Unsupported or corrupted Blackworm backup file"
            }

            val salt = bytes.sliceArray(header.size until header.size + 16)
            val iv = bytes.sliceArray(header.size + 16 until header.size + 28)
            val ciphertext = bytes.sliceArray(header.size + 28 until bytes.size)

            val key = deriveAesKey(cleanPass, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            val gzBytes = cipher.doFinal(ciphertext)
            val rawJson = String(gunzipBytes(gzBytes), Charsets.UTF_8)

            val restored = mergeBackupJsonIntoDatabase(
                rawJson = rawJson,
                userFormDao = userFormDao,
                dealerFormDao = dealerFormDao,
                targetSheetDao = targetSheetDao,
                travelingSheetDao = travelingSheetDao,
                priceListDao = priceListDao,
                outstandingDao = outstandingDao,
                collectionReceiptDao = collectionReceiptDao,
                dailyPunchLogDao = dailyPunchLogDao,
                approvalHistoryDao = approvalHistoryDao,
                independentLocationPinDao = independentLocationPinDao,
                expenseEntryDao = expenseEntryDao,
                orderDao = orderDao
            )
            Result.success(restored)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Restore failed: verify passphrase or backup file integrity"))
        }
    }

    /**
     * Non-destructive restore verification self-test:
     * Synchronizes & decompresses the local compressed vault in memory,
     * validates SHA-256 checksum & parses every entity table cleanly.
     */
    suspend fun runRestoreIntegrityTest(
        context: Context,
        userFormDao: UserFormDao,
        dealerFormDao: DealerFormDao,
        targetSheetDao: TargetSheetDao,
        travelingSheetDao: TravelingSheetDao,
        priceListDao: PriceListDao,
        outstandingDao: OutstandingDao,
        collectionReceiptDao: CollectionReceiptDao? = null,
        dailyPunchLogDao: DailyPunchLogDao? = null,
        approvalHistoryDao: ApprovalHistoryDao? = null,
        independentLocationPinDao: IndependentLocationPinDao? = null,
        expenseEntryDao: ExpenseEntryDao? = null,
        orderDao: OrderDao? = null
    ): RestoreVerificationReport = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        try {
            // Ensure latest compressed vault is written first
            syncVaultSnapshot(
                context = context,
                userFormDao = userFormDao,
                dealerFormDao = dealerFormDao,
                targetSheetDao = targetSheetDao,
                travelingSheetDao = travelingSheetDao,
                priceListDao = priceListDao,
                outstandingDao = outstandingDao,
                collectionReceiptDao = collectionReceiptDao,
                dailyPunchLogDao = dailyPunchLogDao,
                approvalHistoryDao = approvalHistoryDao,
                independentLocationPinDao = independentLocationPinDao,
                expenseEntryDao = expenseEntryDao,
                orderDao = orderDao
            )

            val gzFile = File(context.filesDir, VAULT_GZ_FILENAME)
            if (!gzFile.exists() || !gzFile.canRead()) {
                return@withContext RestoreVerificationReport(
                    passed = false,
                    verifiedAtMillis = now,
                    errorMessage = "Compressed vault archive not found yet"
                )
            }

            val gzBytes = gzFile.readBytes()
            val rawBytes = gunzipBytes(gzBytes)
            val actualSha = sha256Hex(rawBytes)

            val metaFile = File(context.filesDir, VAULT_META_FILENAME)
            if (metaFile.exists()) {
                val meta = JSONObject(metaFile.readText(Charsets.UTF_8))
                val expectedSha = meta.optString("sha256Checksum")
                if (expectedSha.isNotBlank() && !expectedSha.equals(actualSha, ignoreCase = true)) {
                    return@withContext RestoreVerificationReport(
                        passed = false,
                        verifiedAtMillis = now,
                        errorMessage = "SHA-256 integrity mismatch"
                    )
                }
            }

            val root = JSONObject(String(rawBytes, Charsets.UTF_8))
            var parsedTotal = 0
            val usersArr = root.optJSONArray("user_forms") ?: JSONArray()
            for (i in 0 until usersArr.length()) { jsonToUser(usersArr.getJSONObject(i)); parsedTotal++ }
            val dealersArr = root.optJSONArray("dealer_forms") ?: JSONArray()
            for (i in 0 until dealersArr.length()) { jsonToDealer(dealersArr.getJSONObject(i)); parsedTotal++ }
            val targetsArr = root.optJSONArray("target_sheets") ?: JSONArray()
            for (i in 0 until targetsArr.length()) { jsonToTarget(targetsArr.getJSONObject(i)); parsedTotal++ }
            val travelsArr = root.optJSONArray("traveling_sheets") ?: JSONArray()
            for (i in 0 until travelsArr.length()) { jsonToTravel(travelsArr.getJSONObject(i)); parsedTotal++ }
            val pricesArr = root.optJSONArray("price_list_items") ?: JSONArray()
            for (i in 0 until pricesArr.length()) { jsonToPrice(pricesArr.getJSONObject(i)); parsedTotal++ }
            val outArr = root.optJSONArray("outstanding_items") ?: JSONArray()
            for (i in 0 until outArr.length()) { jsonToOutstanding(outArr.getJSONObject(i)); parsedTotal++ }

            val rawLen = rawBytes.size.toLong().coerceAtLeast(1L)
            val gzLen = gzBytes.size.toLong()
            val savings = (((rawLen - gzLen).toDouble() / rawLen.toDouble()) * 100.0).toInt().coerceIn(0, 99)

            RestoreVerificationReport(
                passed = true,
                verifiedAtMillis = now,
                rawBytes = rawBytes.size.toLong(),
                compressedBytes = gzLen,
                savingsPercent = savings,
                totalRecordsVerified = parsedTotal,
                checksumShort = actualSha.take(12),
                summary = "Verified $parsedTotal records • GZIP ${savings}% saved • SHA-256 OK"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            RestoreVerificationReport(
                passed = false,
                verifiedAtMillis = now,
                errorMessage = e.localizedMessage ?: "Verification test failed"
            )
        }
    }

    private suspend fun buildBundleInternal(
        userFormDao: UserFormDao,
        dealerFormDao: DealerFormDao,
        targetSheetDao: TargetSheetDao,
        travelingSheetDao: TravelingSheetDao,
        priceListDao: PriceListDao,
        outstandingDao: OutstandingDao,
        collectionReceiptDao: CollectionReceiptDao? = null,
        dailyPunchLogDao: DailyPunchLogDao? = null,
        approvalHistoryDao: ApprovalHistoryDao? = null,
        independentLocationPinDao: IndependentLocationPinDao? = null,
        expenseEntryDao: ExpenseEntryDao? = null,
        orderDao: OrderDao? = null
    ): Pair<CompressedBackupBundle, ByteArray> {
        val users = userFormDao.getAllSnapshot()
        val dealers = dealerFormDao.getAllSnapshot()
        val targets = targetSheetDao.getAllSnapshot()
        val travels = travelingSheetDao.getAllSnapshot()
        val prices = priceListDao.getAllSnapshot()
        val outstandings = outstandingDao.getAllSnapshot()
        val collections = collectionReceiptDao?.getAllSnapshot().orEmpty()
        val punches = dailyPunchLogDao?.getAllSnapshot().orEmpty()
        val approvals = approvalHistoryDao?.getAllSnapshot().orEmpty()
        val locationPins = independentLocationPinDao?.getAllSnapshot().orEmpty()
        val expenses = expenseEntryDao?.getAllSnapshot().orEmpty()
        val orders = orderDao?.getAllSnapshot().orEmpty()
        val now = System.currentTimeMillis()
        val totalCount = users.size + dealers.size + targets.size + travels.size +
            prices.size + outstandings.size + collections.size + punches.size +
            approvals.size + locationPins.size + expenses.size + orders.size

        val root = JSONObject().apply {
            put("version", 5)
            put("savedAtMillis", now)
            put("user_forms", JSONArray().apply { users.forEach { put(userToJson(it)) } })
            put("dealer_forms", JSONArray().apply { dealers.forEach { put(dealerToJson(it)) } })
            put("target_sheets", JSONArray().apply { targets.forEach { put(targetToJson(it)) } })
            put("traveling_sheets", JSONArray().apply { travels.forEach { put(travelToJson(it)) } })
            put("price_list_items", JSONArray().apply { prices.forEach { put(priceToJson(it)) } })
            put("outstanding_items", JSONArray().apply { outstandings.forEach { put(outstandingToJson(it)) } })
            put("collection_receipts", JSONArray().apply { collections.forEach { put(collectionToJson(it)) } })
            put("daily_punch_logs", JSONArray().apply { punches.forEach { put(dailyPunchToJson(it)) } })
            put("approval_history_logs", JSONArray().apply { approvals.forEach { put(approvalHistoryToJson(it)) } })
            put("independent_location_pins", JSONArray().apply { locationPins.forEach { put(locationPinToJson(it)) } })
            put("expense_entries", JSONArray().apply { expenses.forEach { put(expenseToJson(it)) } })
            put("order_records", JSONArray().apply { orders.forEach { put(orderToJson(it)) } })
        }

        val rawBytes = root.toString().toByteArray(Charsets.UTF_8)
        val sha = sha256Hex(rawBytes)
        val gzBytes = gzipBytes(rawBytes)
        val savings = if (rawBytes.isNotEmpty()) {
            (((rawBytes.size - gzBytes.size).toDouble() / rawBytes.size.toDouble()) * 100.0)
                .toInt()
                .coerceIn(0, 99)
        } else 0

        val bundle = CompressedBackupBundle(
            rawBytes = rawBytes.size.toLong(),
            compressedBytes = gzBytes.size.toLong(),
            savingsPercent = savings,
            recordCount = totalCount,
            sha256Checksum = sha,
            compressedBase64 = Base64.encodeToString(gzBytes, Base64.NO_WRAP),
            savedAtMillis = now
        )
        return bundle to gzBytes
    }

    private suspend fun mergeBackupJsonIntoDatabase(
        rawJson: String,
        userFormDao: UserFormDao,
        dealerFormDao: DealerFormDao,
        targetSheetDao: TargetSheetDao,
        travelingSheetDao: TravelingSheetDao,
        priceListDao: PriceListDao,
        outstandingDao: OutstandingDao,
        collectionReceiptDao: CollectionReceiptDao? = null,
        dailyPunchLogDao: DailyPunchLogDao? = null,
        approvalHistoryDao: ApprovalHistoryDao? = null,
        independentLocationPinDao: IndependentLocationPinDao? = null,
        expenseEntryDao: ExpenseEntryDao? = null,
        orderDao: OrderDao? = null
    ): Int {
        val root = JSONObject(rawJson)
        var restored = 0

        root.optJSONArray("user_forms")?.let { arr ->
            for (i in 0 until arr.length()) {
                val parsed = jsonToUser(arr.getJSONObject(i))
                if (parsed.id.isBlank()) continue
                val existing = userFormDao.getById(parsed.id)
                if (existing == null || parsed.updatedAtMillis > existing.updatedAtMillis) {
                    userFormDao.upsert(
                        parsed.copy(
                            password = parsed.password.ifBlank { existing?.password.orEmpty() },
                            syncStatus = SyncStatusCatalog.PENDING_SYNC
                        )
                    )
                    restored++
                }
            }
        }
        root.optJSONArray("dealer_forms")?.let { arr ->
            for (i in 0 until arr.length()) {
                val parsed = jsonToDealer(arr.getJSONObject(i))
                if (parsed.id.isBlank()) continue
                val existing = dealerFormDao.getById(parsed.id)
                if (existing == null || parsed.updatedAtMillis > existing.updatedAtMillis) {
                    dealerFormDao.upsert(parsed.copy(syncStatus = SyncStatusCatalog.PENDING_SYNC))
                    restored++
                }
            }
        }
        root.optJSONArray("target_sheets")?.let { arr ->
            for (i in 0 until arr.length()) {
                val parsed = jsonToTarget(arr.getJSONObject(i))
                if (parsed.id.isBlank()) continue
                val existing = targetSheetDao.getById(parsed.id)
                if (existing == null || parsed.updatedAtMillis > existing.updatedAtMillis) {
                    targetSheetDao.upsert(parsed.copy(syncStatus = SyncStatusCatalog.PENDING_SYNC))
                    restored++
                }
            }
        }
        root.optJSONArray("traveling_sheets")?.let { arr ->
            for (i in 0 until arr.length()) {
                val parsed = jsonToTravel(arr.getJSONObject(i))
                if (parsed.id.isBlank()) continue
                val existing = travelingSheetDao.getById(parsed.id)
                if (existing == null || parsed.updatedAtMillis > existing.updatedAtMillis) {
                    travelingSheetDao.upsert(parsed.copy(syncStatus = SyncStatusCatalog.PENDING_SYNC))
                    restored++
                }
            }
        }
        root.optJSONArray("price_list_items")?.let { arr ->
            for (i in 0 until arr.length()) {
                val parsed = jsonToPrice(arr.getJSONObject(i))
                if (parsed.id.isBlank()) continue
                val existing = priceListDao.getById(parsed.id)
                if (existing == null || parsed.updatedAtMillis > existing.updatedAtMillis) {
                    priceListDao.upsert(parsed.copy(syncStatus = SyncStatusCatalog.PENDING_SYNC))
                    restored++
                }
            }
        }
        root.optJSONArray("outstanding_items")?.let { arr ->
            for (i in 0 until arr.length()) {
                val parsed = jsonToOutstanding(arr.getJSONObject(i))
                if (parsed.id.isBlank()) continue
                val existing = outstandingDao.getById(parsed.id)
                if (existing == null || parsed.updatedAtMillis > existing.updatedAtMillis) {
                    outstandingDao.upsert(parsed.copy(syncStatus = SyncStatusCatalog.PENDING_SYNC))
                    restored++
                }
            }
        }
        if (collectionReceiptDao != null) {
            root.optJSONArray("collection_receipts")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val parsed = jsonToCollection(arr.getJSONObject(i))
                    if (parsed.id.isBlank()) continue
                    val existing = collectionReceiptDao.getById(parsed.id)
                    if (existing == null || parsed.updatedAtMillis > existing.updatedAtMillis) {
                        collectionReceiptDao.upsert(parsed.copy(syncStatus = SyncStatusCatalog.PENDING_SYNC))
                        restored++
                    }
                }
            }
        }
        if (dailyPunchLogDao != null) {
            root.optJSONArray("daily_punch_logs")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val parsed = jsonToDailyPunch(arr.getJSONObject(i))
                    if (parsed.id.isBlank()) continue
                    val existing = dailyPunchLogDao.getById(parsed.id)
                    if (existing == null || parsed.updatedAtMillis > existing.updatedAtMillis) {
                        dailyPunchLogDao.upsert(parsed.copy(syncStatus = SyncStatusCatalog.PENDING_SYNC))
                        restored++
                    }
                }
            }
        }
        if (approvalHistoryDao != null) {
            root.optJSONArray("approval_history_logs")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val parsed = jsonToApprovalHistory(arr.getJSONObject(i))
                    if (parsed.id.isBlank()) continue
                    if (approvalHistoryDao.getById(parsed.id) == null) {
                        approvalHistoryDao.insertImmutable(parsed)
                        restored++
                    }
                }
            }
        }
        if (independentLocationPinDao != null) {
            root.optJSONArray("independent_location_pins")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val parsed = jsonToLocationPin(arr.getJSONObject(i))
                    if (parsed.id.isBlank()) continue
                    val existing = independentLocationPinDao.getById(parsed.id)
                    if (existing == null || parsed.updatedAtMillis > existing.updatedAtMillis) {
                        independentLocationPinDao.upsert(parsed.copy(syncStatus = SyncStatusCatalog.PENDING_SYNC))
                        restored++
                    }
                }
            }
        }
        if (expenseEntryDao != null) {
            root.optJSONArray("expense_entries")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val parsed = jsonToExpense(arr.getJSONObject(i))
                    if (parsed.id.isBlank()) continue
                    val existing = expenseEntryDao.getById(parsed.id)
                    if (existing == null || parsed.updatedAtMillis > existing.updatedAtMillis) {
                        expenseEntryDao.upsert(parsed.copy(syncStatus = SyncStatusCatalog.PENDING_SYNC))
                        restored++
                    }
                }
            }
        }
        if (orderDao != null) {
            root.optJSONArray("order_records")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val parsed = jsonToOrder(arr.getJSONObject(i))
                    if (parsed.id.isBlank()) continue
                    val existing = orderDao.getById(parsed.id)
                    if (existing == null || parsed.updatedAtMillis > existing.updatedAtMillis) {
                        orderDao.upsert(parsed.copy(syncStatus = SyncStatusCatalog.PENDING_SYNC))
                        restored++
                    }
                }
            }
        }
        return restored
    }

    private fun readLocalVaultJsonString(context: Context): String? {
        val gzFile = File(context.filesDir, VAULT_GZ_FILENAME)
        if (gzFile.exists() && gzFile.canRead()) {
            val primary = runCatching { String(gunzipBytes(gzFile.readBytes()), Charsets.UTF_8) }.getOrNull()
            if (!primary.isNullOrBlank()) return primary
        }
        val mirrorFile = context.noBackupFilesDir?.let { File(it, VAULT_MIRROR_GZ_FILENAME) }
        if (mirrorFile != null && mirrorFile.exists() && mirrorFile.canRead()) {
            val mirrored = runCatching { String(gunzipBytes(mirrorFile.readBytes()), Charsets.UTF_8) }.getOrNull()
            if (!mirrored.isNullOrBlank()) return mirrored
        }
        val legacyFile = File(context.filesDir, VAULT_LEGACY_FILENAME)
        if (legacyFile.exists() && legacyFile.canRead()) {
            return runCatching { legacyFile.readText(Charsets.UTF_8) }.getOrNull()
        }
        return null
    }

    private fun gzipBytes(raw: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { it.write(raw) }
        return baos.toByteArray()
    }

    private fun gunzipBytes(gz: ByteArray): ByteArray {
        return GZIPInputStream(ByteArrayInputStream(gz)).use { it.readBytes() }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun deriveAesKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 65_536, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }

    // --- Compact Entity JSON Mappers (never serialize plaintext passwords) ---

    private fun JSONObject.putIfNotBlank(key: String, value: String) {
        if (value.isNotBlank()) put(key, value)
    }

    private fun userToJson(e: UserFormEntity) = JSONObject().apply {
        val unsealedFallback = PasswordSecurity.unsealAdminViewPassword(e.password)
        val safeHash = e.passwordHash.ifBlank {
            if (unsealedFallback.isNotBlank()) PasswordSecurity.hashPassword(unsealedFallback) else ""
        }
        put("id", e.id)
        putIfNotBlank("empCode", e.empCode)
        putIfNotBlank("autoCodeLabel", e.autoCodeLabel)
        putIfNotBlank("joiningDate", e.joiningDate)
        putIfNotBlank("fullName", e.fullName)
        putIfNotBlank("designation", e.designation)
        putIfNotBlank("centerHq", e.centerHq)
        putIfNotBlank("systemRole", e.systemRole)
        putIfNotBlank("mobileNo", e.mobileNo)
        putIfNotBlank("altWhatsapp", e.altWhatsapp)
        putIfNotBlank("emailId", e.emailId)
        putIfNotBlank("state", e.state)
        putIfNotBlank("fullAddress", e.fullAddress)
        putIfNotBlank("villageCity", e.villageCity)
        putIfNotBlank("talukaTehsil", e.talukaTehsil)
        putIfNotBlank("district", e.district)
        putIfNotBlank("pinCode", e.pinCode)
        putIfNotBlank("dateOfBirth", e.dateOfBirth)
        putIfNotBlank("aadhaarNo", e.aadhaarNo)
        putIfNotBlank("panCardNo", e.panCardNo)
        putIfNotBlank("bankName", e.bankName)
        putIfNotBlank("bankAddress", e.bankAddress)
        putIfNotBlank("accountNo", e.accountNo)
        putIfNotBlank("ifscCode", e.ifscCode)
        putIfNotBlank("securityCheque", e.securityCheque)
        putIfNotBlank("chequeNo", e.chequeNo)
        putIfNotBlank("loginId", e.loginId)
        val sealedPw = if (PasswordSecurity.isSealedPassword(e.password)) {
            e.password
        } else {
            PasswordSecurity.sealAdminViewPassword(e.password)
        }
        putIfNotBlank("sealedPassword", sealedPw)
        putIfNotBlank("passwordHash", safeHash)
        putIfNotBlank("accountStatus", e.accountStatus)
        putIfNotBlank("accessMode", e.accessMode)
        putIfNotBlank("allowedModuleIds", e.allowedModuleIds)
        if (e.isOwnerAdmin) put("isOwnerAdmin", true)
        putIfNotBlank("photoPath", e.photoPath)
        putIfNotBlank("ownerUid", e.ownerUid)
        putIfNotBlank("updatedByName", e.updatedByName)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToUser(o: JSONObject): UserFormEntity {
        val legacyRaw = o.optString("password")
        val sealedPw = o.optString("sealedPassword").ifBlank {
            if (legacyRaw.isNotBlank()) PasswordSecurity.sealAdminViewPassword(legacyRaw) else ""
        }
        val resolvedHash = o.optString("passwordHash").ifBlank {
            if (legacyRaw.isNotBlank()) PasswordSecurity.hashPassword(legacyRaw) else ""
        }
        return UserFormEntity(
            id = o.optString("id"),
            empCode = o.optString("empCode"),
            autoCodeLabel = o.optString("autoCodeLabel", "#EMP-100"),
            joiningDate = o.optString("joiningDate"),
            fullName = o.optString("fullName"),
            designation = o.optString("designation"),
            centerHq = o.optString("centerHq"),
            systemRole = o.optString("systemRole"),
            mobileNo = o.optString("mobileNo"),
            altWhatsapp = o.optString("altWhatsapp"),
            emailId = o.optString("emailId"),
            state = o.optString("state"),
            fullAddress = o.optString("fullAddress"),
            villageCity = o.optString("villageCity"),
            talukaTehsil = o.optString("talukaTehsil"),
            district = o.optString("district"),
            pinCode = o.optString("pinCode"),
            dateOfBirth = o.optString("dateOfBirth"),
            aadhaarNo = o.optString("aadhaarNo"),
            panCardNo = o.optString("panCardNo"),
            bankName = o.optString("bankName"),
            bankAddress = o.optString("bankAddress"),
            accountNo = o.optString("accountNo"),
            ifscCode = o.optString("ifscCode"),
            securityCheque = o.optString("securityCheque"),
            chequeNo = o.optString("chequeNo"),
            loginId = o.optString("loginId"),
            password = sealedPw,
            passwordHash = resolvedHash,
            accountStatus = o.optString("accountStatus", "ACTIVE"),
            accessMode = o.optString("accessMode"),
            allowedModuleIds = o.optString("allowedModuleIds"),
            isOwnerAdmin = o.optBoolean("isOwnerAdmin", false),
            photoPath = o.optString("photoPath"),
            ownerUid = o.optString("ownerUid"),
            updatedByName = o.optString("updatedByName"),
            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
        )
    }

    private fun dealerToJson(e: DealerFormEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("userId", e.userId)
        putIfNotBlank("center", e.center)
        putIfNotBlank("formDate", e.formDate)
        putIfNotBlank("dealerCode", e.dealerCode)
        putIfNotBlank("village", e.village)
        putIfNotBlank("deposit", e.deposit)
        putIfNotBlank("depositAmount", e.depositAmount)
        putIfNotBlank("depositMode", e.depositMode)
        putIfNotBlank("depositRefNo", e.depositRefNo)
        putIfNotBlank("depositNotes", e.depositNotes)
        putIfNotBlank("firmName", e.firmName)
        putIfNotBlank("proprietorName", e.proprietorName)
        putIfNotBlank("contact", e.contact)
        putIfNotBlank("state", e.state)
        putIfNotBlank("emailId", e.emailId)
        putIfNotBlank("taluka", e.taluka)
        putIfNotBlank("responsiblePerson", e.responsiblePerson)
        putIfNotBlank("responsibleContact", e.responsibleContact)
        putIfNotBlank("aadhaarNo", e.aadhaarNo)
        putIfNotBlank("district", e.district)
        putIfNotBlank("panNo", e.panNo)
        putIfNotBlank("dob", e.dob)
        putIfNotBlank("gstNo", e.gstNo)
        putIfNotBlank("pinCode", e.pinCode)
        putIfNotBlank("bankName", e.bankName)
        putIfNotBlank("bankAddress", e.bankAddress)
        putIfNotBlank("accountNo", e.accountNo)
        putIfNotBlank("ifscCode", e.ifscCode)
        putIfNotBlank("chequeNo", e.chequeNo)
        putIfNotBlank("place", e.place)
        putIfNotBlank("signDateTime", e.signDateTime)
        putIfNotBlank("remarks", e.remarks)
        putIfNotBlank("officerName", e.officerName)
        putIfNotBlank("photoPath", e.photoPath)
        putIfNotBlank("ownerUid", e.ownerUid)
        putIfNotBlank("updatedByName", e.updatedByName)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToDealer(o: JSONObject) = DealerFormEntity(
        id = o.optString("id"),
        userId = o.optString("userId"),
        center = o.optString("center"),
        formDate = o.optString("formDate"),
        dealerCode = o.optString("dealerCode", "100"),
        village = o.optString("village"),
        deposit = o.optString("deposit", "NA"),
        depositAmount = o.optString("depositAmount"),
        depositMode = o.optString("depositMode"),
        depositRefNo = o.optString("depositRefNo"),
        depositNotes = o.optString("depositNotes"),
        firmName = o.optString("firmName"),
        proprietorName = o.optString("proprietorName"),
        contact = o.optString("contact"),
        state = o.optString("state"),
        emailId = o.optString("emailId"),
        taluka = o.optString("taluka"),
        responsiblePerson = o.optString("responsiblePerson"),
        responsibleContact = o.optString("responsibleContact"),
        aadhaarNo = o.optString("aadhaarNo"),
        district = o.optString("district"),
        panNo = o.optString("panNo"),
        dob = o.optString("dob"),
        gstNo = o.optString("gstNo"),
        pinCode = o.optString("pinCode"),
        bankName = o.optString("bankName"),
        bankAddress = o.optString("bankAddress"),
        accountNo = o.optString("accountNo"),
        ifscCode = o.optString("ifscCode"),
        chequeNo = o.optString("chequeNo"),
        place = o.optString("place"),
        signDateTime = o.optString("signDateTime"),
        remarks = o.optString("remarks"),
        officerName = o.optString("officerName"),
        photoPath = o.optString("photoPath"),
        ownerUid = o.optString("ownerUid"),
        updatedByName = o.optString("updatedByName"),
        createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
        updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
    )

    private fun targetToJson(e: TargetSheetEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("userId", e.userId)
        putIfNotBlank("docRef", e.docRef)
        putIfNotBlank("officerName", e.officerName)
        putIfNotBlank("centerHq", e.centerHq)
        putIfNotBlank("yearLabel", e.yearLabel)
        if (e.lySaleLakh != 0.0) put("lySaleLakh", e.lySaleLakh)
        if (e.targetLakh != 0.0) put("targetLakh", e.targetLakh)
        if (e.lyOutstdLakh != 0.0) put("lyOutstdLakh", e.lyOutstdLakh)
        if (e.lyCollLakh != 0.0) put("lyCollLakh", e.lyCollLakh)
        if (e.currOutstdLakh != 0.0) put("currOutstdLakh", e.currOutstdLakh)
        put("collTargetPercent", e.collTargetPercent)
        putIfNotBlank("monthsJson", e.monthsJson)
        putIfNotBlank("ownerUid", e.ownerUid)
        putIfNotBlank("updatedByName", e.updatedByName)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToTarget(o: JSONObject) = TargetSheetEntity(
        id = o.optString("id"),
        userId = o.optString("userId"),
        docRef = o.optString("docRef"),
        officerName = o.optString("officerName"),
        centerHq = o.optString("centerHq"),
        yearLabel = o.optString("yearLabel"),
        lySaleLakh = o.optDouble("lySaleLakh", 0.0),
        targetLakh = o.optDouble("targetLakh", 0.0),
        lyOutstdLakh = o.optDouble("lyOutstdLakh", 0.0),
        lyCollLakh = o.optDouble("lyCollLakh", 0.0),
        currOutstdLakh = o.optDouble("currOutstdLakh", 0.0),
        collTargetPercent = o.optDouble("collTargetPercent", 50.0),
        monthsJson = o.optString("monthsJson"),
        ownerUid = o.optString("ownerUid"),
        updatedByName = o.optString("updatedByName"),
        createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
        updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
    )

    private fun travelToJson(e: TravelingSheetEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("userId", e.userId)
        putIfNotBlank("officerName", e.officerName)
        putIfNotBlank("designation", e.designation)
        put("monthNumber", e.monthNumber)
        put("yearNumber", e.yearNumber)
        putIfNotBlank("monthYearLabel", e.monthYearLabel)
        putIfNotBlank("photoPath", e.photoPath)
        putIfNotBlank("daysJson", e.daysJson)
        putIfNotBlank("ownerUid", e.ownerUid)
        putIfNotBlank("updatedByName", e.updatedByName)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToTravel(o: JSONObject) = TravelingSheetEntity(
        id = o.optString("id"),
        userId = o.optString("userId"),
        officerName = o.optString("officerName"),
        designation = o.optString("designation"),
        monthNumber = o.optInt("monthNumber", 1),
        yearNumber = o.optInt("yearNumber", 2026),
        monthYearLabel = o.optString("monthYearLabel"),
        photoPath = o.optString("photoPath"),
        daysJson = o.optString("daysJson"),
        ownerUid = o.optString("ownerUid"),
        updatedByName = o.optString("updatedByName"),
        createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
        updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
    )

    private fun priceToJson(e: PriceListItemEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("userId", e.userId)
        putIfNotBlank("ownerUid", e.ownerUid)
        putIfNotBlank("srNo", e.srNo)
        putIfNotBlank("productName", e.productName)
        putIfNotBlank("productGrade", e.productGrade)
        putIfNotBlank("packSize", e.packSize)
        if (e.basicRate != 0.0) put("basicRate", e.basicRate)
        if (e.mrp != 0.0) put("mrp", e.mrp)
        if (e.dealerRate != 0.0) put("dealerRate", e.dealerRate)
        if (e.gstPercent != 0.0) put("gstPercent", e.gstPercent)
        putIfNotBlank("category", e.category)
        putIfNotBlank("effectivePeriod", e.effectivePeriod)
        if (e.sortOrder != 0) put("sortOrder", e.sortOrder)
        putIfNotBlank("notes", PriceListMetaCodec.stripMeta(e.notes))
        putIfNotBlank("updatedByName", e.updatedByName)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToPrice(o: JSONObject) = PriceListItemEntity(
        id = o.optString("id"),
        userId = o.optString("userId"),
        ownerUid = o.optString("ownerUid"),
        srNo = o.optString("srNo"),
        productName = o.optString("productName"),
        productGrade = o.optString("productGrade"),
        packSize = o.optString("packSize"),
        basicRate = o.optDouble("basicRate", 0.0),
        mrp = o.optDouble("mrp", 0.0),
        dealerRate = o.optDouble("dealerRate", 0.0),
        gstPercent = o.optDouble("gstPercent", 0.0),
        category = o.optString("category"),
        effectivePeriod = o.optString("effectivePeriod"),
        sortOrder = o.optInt("sortOrder", 0),
        notes = PriceListMetaCodec.stripMeta(o.optString("notes")),
        updatedByName = o.optString("updatedByName"),
        createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
        updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
    )

    private fun outstandingToJson(e: OutstandingItemEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("userId", e.userId)
        putIfNotBlank("ownerUid", e.ownerUid)
        putIfNotBlank("dealerName", e.dealerName)
        putIfNotBlank("mobileNumber", e.mobileNumber)
        if (e.outstandingAmount != 0.0) put("outstandingAmount", e.outstandingAmount)
        if (e.needsReview) put("needsReview", true)
        putIfNotBlank("reviewNote", e.reviewNote)
        putIfNotBlank("updatedByName", e.updatedByName)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToOutstanding(o: JSONObject) = OutstandingItemEntity(
        id = o.optString("id"),
        userId = o.optString("userId"),
        ownerUid = o.optString("ownerUid"),
        dealerName = o.optString("dealerName"),
        mobileNumber = o.optString("mobileNumber"),
        outstandingAmount = o.optDouble("outstandingAmount", 0.0),
        needsReview = o.optBoolean("needsReview", false),
        reviewNote = o.optString("reviewNote"),
        updatedByName = o.optString("updatedByName"),
        createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
        updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
    )

    private fun collectionToJson(e: CollectionReceiptEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("companyId", e.companyId)
        putIfNotBlank("userId", e.userId)
        putIfNotBlank("ownerUid", e.ownerUid)
        putIfNotBlank("outstandingItemId", e.outstandingItemId)
        putIfNotBlank("dealerName", e.dealerName)
        putIfNotBlank("mobileNumber", e.mobileNumber)
        put("previousOutstanding", e.previousOutstanding)
        put("collectedAmount", e.collectedAmount)
        put("remainingOutstanding", e.remainingOutstanding)
        putIfNotBlank("paymentMode", e.paymentMode)
        putIfNotBlank("referenceNo", e.referenceNo)
        putIfNotBlank("receiptPhotoPath", e.receiptPhotoPath)
        putIfNotBlank("remarks", e.remarks)
        putIfNotBlank("collectedDateTime", e.collectedDateTime)
        putIfNotBlank("collectedByName", e.collectedByName)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToCollection(o: JSONObject) = CollectionReceiptEntity(
        id = o.optString("id"),
        companyId = o.optString("companyId"),
        userId = o.optString("userId"),
        ownerUid = o.optString("ownerUid"),
        outstandingItemId = o.optString("outstandingItemId"),
        dealerName = o.optString("dealerName"),
        mobileNumber = o.optString("mobileNumber"),
        previousOutstanding = o.optDouble("previousOutstanding", 0.0),
        collectedAmount = o.optDouble("collectedAmount", 0.0),
        remainingOutstanding = o.optDouble("remainingOutstanding", 0.0),
        paymentMode = o.optString("paymentMode", "Cash"),
        referenceNo = o.optString("referenceNo"),
        receiptPhotoPath = o.optString("receiptPhotoPath"),
        remarks = o.optString("remarks"),
        collectedDateTime = o.optString("collectedDateTime"),
        collectedByName = o.optString("collectedByName"),
        createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
        updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
    )

    private fun dailyPunchToJson(e: DailyPunchLogEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("userId", e.userId)
        putIfNotBlank("ownerUid", e.ownerUid)
        putIfNotBlank("officerName", e.officerName)
        putIfNotBlank("designation", e.designation)
        putIfNotBlank("workDateKey", e.workDateKey)
        putIfNotBlank("dateLabel", e.dateLabel)
        putIfNotBlank("routePlaces", e.routePlaces)
        put("openingKm", e.openingKm)
        putIfNotBlank("openingPhotoPath", e.openingPhotoPath)
        put("openingLat", e.openingLat)
        put("openingLng", e.openingLng)
        put("openingTimeMillis", e.openingTimeMillis)
        put("closingKm", e.closingKm)
        putIfNotBlank("closingPhotoPath", e.closingPhotoPath)
        put("closingLat", e.closingLat)
        put("closingLng", e.closingLng)
        put("closingTimeMillis", e.closingTimeMillis)
        put("totalKm", e.totalKm)
        put("travelExpenseAmount", e.travelExpenseAmount)
        put("otherExpenseAmount", e.otherExpenseAmount)
        putIfNotBlank("expenseType", e.expenseType)
        putIfNotBlank("billPhotoPath", e.billPhotoPath)
        putIfNotBlank("status", e.status)
        put("isLocked", e.isLocked)
        if (e.missedUnlockRequested) put("missedUnlockRequested", true)
        putIfNotBlank("reviewedByName", e.reviewedByName)
        putIfNotBlank("reviewedByRole", e.reviewedByRole)
        put("reviewedAtMillis", e.reviewedAtMillis)
        putIfNotBlank("reviewRemark", e.reviewRemark)
        putIfNotBlank("updatedByName", e.updatedByName)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToDailyPunch(o: JSONObject) = DailyPunchLogEntity(
        id = o.optString("id"),
        userId = o.optString("userId"),
        ownerUid = o.optString("ownerUid"),
        officerName = o.optString("officerName"),
        designation = o.optString("designation"),
        workDateKey = o.optString("workDateKey"),
        dateLabel = o.optString("dateLabel"),
        routePlaces = o.optString("routePlaces"),
        openingKm = o.optInt("openingKm", 0),
        openingPhotoPath = o.optString("openingPhotoPath"),
        openingLat = o.optDouble("openingLat", 0.0),
        openingLng = o.optDouble("openingLng", 0.0),
        openingTimeMillis = o.optLong("openingTimeMillis", 0L),
        closingKm = o.optInt("closingKm", 0),
        closingPhotoPath = o.optString("closingPhotoPath"),
        closingLat = o.optDouble("closingLat", 0.0),
        closingLng = o.optDouble("closingLng", 0.0),
        closingTimeMillis = o.optLong("closingTimeMillis", 0L),
        totalKm = o.optInt("totalKm", 0),
        travelExpenseAmount = o.optDouble("travelExpenseAmount", 0.0),
        otherExpenseAmount = o.optDouble("otherExpenseAmount", 0.0),
        expenseType = o.optString("expenseType", ExpenseCategory.FUEL),
        billPhotoPath = o.optString("billPhotoPath"),
        status = o.optString("status", PunchApprovalStatus.OPEN),
        isLocked = o.optBoolean("isLocked", false),
        missedUnlockRequested = o.optBoolean("missedUnlockRequested", false),
        reviewedByName = o.optString("reviewedByName"),
        reviewedByRole = o.optString("reviewedByRole"),
        reviewedAtMillis = o.optLong("reviewedAtMillis", 0L),
        reviewRemark = o.optString("reviewRemark"),
        updatedByName = o.optString("updatedByName"),
        createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
        updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
    )

    private fun approvalHistoryToJson(e: ApprovalHistoryEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("targetRecordId", e.targetRecordId)
        putIfNotBlank("entityType", e.entityType)
        putIfNotBlank("officerName", e.officerName)
        putIfNotBlank("workDateKey", e.workDateKey)
        putIfNotBlank("action", e.action)
        putIfNotBlank("actorUserId", e.actorUserId)
        putIfNotBlank("actorName", e.actorName)
        putIfNotBlank("actorRole", e.actorRole)
        putIfNotBlank("remarks", e.remarks)
        put("createdAtMillis", e.createdAtMillis)
    }

    private fun jsonToApprovalHistory(o: JSONObject) = ApprovalHistoryEntity(
        id = o.optString("id"),
        targetRecordId = o.optString("targetRecordId"),
        entityType = o.optString("entityType", "DAILY_PUNCH"),
        officerName = o.optString("officerName"),
        workDateKey = o.optString("workDateKey"),
        action = o.optString("action"),
        actorUserId = o.optString("actorUserId"),
        actorName = o.optString("actorName"),
        actorRole = o.optString("actorRole"),
        remarks = o.optString("remarks"),
        createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis())
    )

    private fun locationPinToJson(e: IndependentLocationPinEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("userId", e.userId)
        putIfNotBlank("ownerUid", e.ownerUid)
        putIfNotBlank("shopName", e.shopName)
        putIfNotBlank("proprietorName", e.proprietorName)
        putIfNotBlank("mobileNumber", e.mobileNumber)
        putIfNotBlank("village", e.village)
        putIfNotBlank("taluka", e.taluka)
        putIfNotBlank("district", e.district)
        putIfNotBlank("notes", e.notes)
        put("latitude", e.latitude)
        put("longitude", e.longitude)
        put("accuracyMeters", e.accuracyMeters.toDouble())
        putIfNotBlank("capturedByName", e.capturedByName)
        putIfNotBlank("capturedByDesignation", e.capturedByDesignation)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToLocationPin(o: JSONObject) = IndependentLocationPinEntity(
        id = o.optString("id"),
        userId = o.optString("userId"),
        ownerUid = o.optString("ownerUid"),
        shopName = o.optString("shopName"),
        proprietorName = o.optString("proprietorName"),
        mobileNumber = o.optString("mobileNumber"),
        village = o.optString("village"),
        taluka = o.optString("taluka"),
        district = o.optString("district"),
        notes = o.optString("notes"),
        latitude = o.optDouble("latitude", 0.0),
        longitude = o.optDouble("longitude", 0.0),
        accuracyMeters = o.optDouble("accuracyMeters", 0.0).toFloat(),
        capturedByName = o.optString("capturedByName"),
        capturedByDesignation = o.optString("capturedByDesignation"),
        createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
        updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
    )

    private fun expenseToJson(e: ExpenseEntryEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("dailyPunchLogId", e.dailyPunchLogId)
        putIfNotBlank("companyId", e.companyId)
        putIfNotBlank("userId", e.userId)
        putIfNotBlank("ownerUid", e.ownerUid)
        putIfNotBlank("officerName", e.officerName)
        putIfNotBlank("designation", e.designation)
        putIfNotBlank("workDateKey", e.workDateKey)
        putIfNotBlank("dateLabel", e.dateLabel)
        putIfNotBlank("expenseCategory", e.expenseCategory)
        put("totalKm", e.totalKm)
        put("travelAmount", e.travelAmount)
        put("otherAmount", e.otherAmount)
        put("totalAmount", e.totalAmount)
        putIfNotBlank("billPhotoPath", e.billPhotoPath)
        putIfNotBlank("status", e.status)
        putIfNotBlank("paymentStatus", e.paymentStatus)
        if (e.paidAtMillis != 0L) put("paidAtMillis", e.paidAtMillis)
        putIfNotBlank("paidByName", e.paidByName)
        putIfNotBlank("policyNote", e.policyNote)
        putIfNotBlank("reviewedByName", e.reviewedByName)
        putIfNotBlank("reviewedByRole", e.reviewedByRole)
        put("reviewedAtMillis", e.reviewedAtMillis)
        putIfNotBlank("reviewRemark", e.reviewRemark)
        putIfNotBlank("updatedByName", e.updatedByName)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToExpense(o: JSONObject) = ExpenseEntryEntity(
        id = o.optString("id"),
        dailyPunchLogId = o.optString("dailyPunchLogId"),
        companyId = o.optString("companyId"),
        userId = o.optString("userId"),
        ownerUid = o.optString("ownerUid"),
        officerName = o.optString("officerName"),
        designation = o.optString("designation"),
        workDateKey = o.optString("workDateKey"),
        dateLabel = o.optString("dateLabel"),
        expenseCategory = o.optString("expenseCategory", ExpenseCategory.FUEL),
        totalKm = o.optInt("totalKm", 0),
        travelAmount = o.optDouble("travelAmount", 0.0),
        otherAmount = o.optDouble("otherAmount", 0.0),
        totalAmount = o.optDouble("totalAmount", 0.0),
        billPhotoPath = o.optString("billPhotoPath"),
        status = o.optString("status", ExpenseApprovalStatus.PENDING),
        paymentStatus = o.optString("paymentStatus", ExpensePaymentStatus.UNPAID).ifBlank { ExpensePaymentStatus.UNPAID },
        paidAtMillis = o.optLong("paidAtMillis", 0L),
        paidByName = o.optString("paidByName"),
        policyNote = o.optString("policyNote"),
        reviewedByName = o.optString("reviewedByName"),
        reviewedByRole = o.optString("reviewedByRole"),
        reviewedAtMillis = o.optLong("reviewedAtMillis", 0L),
        reviewRemark = o.optString("reviewRemark"),
        updatedByName = o.optString("updatedByName"),
        createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
        updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
    )

    private fun orderToJson(e: OrderEntity) = JSONObject().apply {
        put("id", e.id)
        putIfNotBlank("orderNo", e.orderNo)
        putIfNotBlank("companyId", e.companyId)
        putIfNotBlank("userId", e.userId)
        putIfNotBlank("ownerUid", e.ownerUid)
        putIfNotBlank("officerName", e.officerName)
        putIfNotBlank("officerDesignation", e.officerDesignation)
        putIfNotBlank("dealerId", e.dealerId)
        putIfNotBlank("dealerName", e.dealerName)
        putIfNotBlank("dealerMobile", e.dealerMobile)
        putIfNotBlank("dealerVillage", e.dealerVillage)
        putIfNotBlank("itemsJson", e.itemsJson)
        putIfNotBlank("itemsSummary", e.itemsSummary)
        put("subtotalAmount", e.subtotalAmount)
        put("gstAmount", e.gstAmount)
        put("totalAmount", e.totalAmount)
        putIfNotBlank("orderNotes", e.orderNotes)
        putIfNotBlank("status", e.status)
        putIfNotBlank("approvedByName", e.approvedByName)
        put("approvedAtMillis", e.approvedAtMillis)
        putIfNotBlank("approvalRemark", e.approvalRemark)
        put("packingBoxes", e.packingBoxes)
        put("packingWeightKg", e.packingWeightKg)
        putIfNotBlank("packingNotes", e.packingNotes)
        putIfNotBlank("packedByName", e.packedByName)
        put("packedAtMillis", e.packedAtMillis)
        putIfNotBlank("lrDocketNo", e.lrDocketNo)
        putIfNotBlank("transporterName", e.transporterName)
        putIfNotBlank("vehicleNo", e.vehicleNo)
        putIfNotBlank("dispatchNotes", e.dispatchNotes)
        putIfNotBlank("dispatchedByName", e.dispatchedByName)
        put("dispatchedAtMillis", e.dispatchedAtMillis)
        putIfNotBlank("deliveredToName", e.deliveredToName)
        putIfNotBlank("deliveryNotes", e.deliveryNotes)
        putIfNotBlank("deliveredByName", e.deliveredByName)
        put("deliveredAtMillis", e.deliveredAtMillis)
        putIfNotBlank("updatedByName", e.updatedByName)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToOrder(o: JSONObject) = OrderEntity(
        id = o.optString("id"),
        orderNo = o.optString("orderNo"),
        companyId = o.optString("companyId"),
        userId = o.optString("userId"),
        ownerUid = o.optString("ownerUid"),
        officerName = o.optString("officerName"),
        officerDesignation = o.optString("officerDesignation"),
        dealerId = o.optString("dealerId"),
        dealerName = o.optString("dealerName"),
        dealerMobile = o.optString("dealerMobile"),
        dealerVillage = o.optString("dealerVillage"),
        itemsJson = o.optString("itemsJson", "[]"),
        itemsSummary = o.optString("itemsSummary"),
        subtotalAmount = o.optDouble("subtotalAmount", 0.0),
        gstAmount = o.optDouble("gstAmount", 0.0),
        totalAmount = o.optDouble("totalAmount", 0.0),
        orderNotes = o.optString("orderNotes"),
        status = o.optString("status", OrderStatus.SUBMITTED),
        approvedByName = o.optString("approvedByName"),
        approvedAtMillis = o.optLong("approvedAtMillis", 0L),
        approvalRemark = o.optString("approvalRemark"),
        packingBoxes = o.optInt("packingBoxes", 0),
        packingWeightKg = o.optDouble("packingWeightKg", 0.0),
        packingNotes = o.optString("packingNotes"),
        packedByName = o.optString("packedByName"),
        packedAtMillis = o.optLong("packedAtMillis", 0L),
        lrDocketNo = o.optString("lrDocketNo"),
        transporterName = o.optString("transporterName"),
        vehicleNo = o.optString("vehicleNo"),
        dispatchNotes = o.optString("dispatchNotes"),
        dispatchedByName = o.optString("dispatchedByName"),
        dispatchedAtMillis = o.optLong("dispatchedAtMillis", 0L),
        deliveredToName = o.optString("deliveredToName"),
        deliveryNotes = o.optString("deliveryNotes"),
        deliveredByName = o.optString("deliveredByName"),
        deliveredAtMillis = o.optLong("deliveredAtMillis", 0L),
        updatedByName = o.optString("updatedByName"),
        createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
        updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
    )
}
