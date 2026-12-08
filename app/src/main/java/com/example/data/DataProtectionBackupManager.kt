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
        outstandingDao: OutstandingDao
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val (bundle, gzBytes) = buildBundleInternal(
                    userFormDao = userFormDao,
                    dealerFormDao = dealerFormDao,
                    targetSheetDao = targetSheetDao,
                    travelingSheetDao = travelingSheetDao,
                    priceListDao = priceListDao,
                    outstandingDao = outstandingDao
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
        outstandingDao: OutstandingDao
    ): CompressedBackupBundle = withContext(Dispatchers.IO) {
        mutex.withLock {
            buildBundleInternal(
                userFormDao = userFormDao,
                dealerFormDao = dealerFormDao,
                targetSheetDao = targetSheetDao,
                travelingSheetDao = travelingSheetDao,
                priceListDao = priceListDao,
                outstandingDao = outstandingDao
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
        outstandingDao: OutstandingDao
    ): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val vaultExists = File(context.filesDir, VAULT_GZ_FILENAME).exists()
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
                changed || !vaultExists
            }.getOrElse { err ->
                Log.w(TAG, "Vault restore skipped", err)
                false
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
        outstandingDao: OutstandingDao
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
                outstandingDao = outstandingDao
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
        outstandingDao: OutstandingDao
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
                outstandingDao = outstandingDao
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
        outstandingDao: OutstandingDao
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
                outstandingDao = outstandingDao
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
        outstandingDao: OutstandingDao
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
                outstandingDao = outstandingDao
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
        outstandingDao: OutstandingDao
    ): Pair<CompressedBackupBundle, ByteArray> {
        val users = userFormDao.getAllSnapshot()
        val dealers = dealerFormDao.getAllSnapshot()
        val targets = targetSheetDao.getAllSnapshot()
        val travels = travelingSheetDao.getAllSnapshot()
        val prices = priceListDao.getAllSnapshot()
        val outstandings = outstandingDao.getAllSnapshot()
        val now = System.currentTimeMillis()
        val totalCount = users.size + dealers.size + targets.size + travels.size + prices.size + outstandings.size

        val root = JSONObject().apply {
            put("version", 3)
            put("savedAtMillis", now)
            put("user_forms", JSONArray().apply { users.forEach { put(userToJson(it)) } })
            put("dealer_forms", JSONArray().apply { dealers.forEach { put(dealerToJson(it)) } })
            put("target_sheets", JSONArray().apply { targets.forEach { put(targetToJson(it)) } })
            put("traveling_sheets", JSONArray().apply { travels.forEach { put(travelToJson(it)) } })
            put("price_list_items", JSONArray().apply { prices.forEach { put(priceToJson(it)) } })
            put("outstanding_items", JSONArray().apply { outstandings.forEach { put(outstandingToJson(it)) } })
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
        outstandingDao: OutstandingDao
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
                            password = existing?.password.orEmpty(),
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
        return restored
    }

    private fun readLocalVaultJsonString(context: Context): String? {
        val gzFile = File(context.filesDir, VAULT_GZ_FILENAME)
        if (gzFile.exists() && gzFile.canRead()) {
            return runCatching { String(gunzipBytes(gzFile.readBytes()), Charsets.UTF_8) }.getOrNull()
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

    // --- Entity JSON Mappers (never serialize plaintext passwords) ---

    private fun userToJson(e: UserFormEntity) = JSONObject().apply {
        val unsealedFallback = PasswordSecurity.unsealAdminViewPassword(e.password)
        val safeHash = e.passwordHash.ifBlank {
            if (unsealedFallback.isNotBlank()) PasswordSecurity.hashPassword(unsealedFallback) else ""
        }
        put("id", e.id)
        put("empCode", e.empCode)
        put("autoCodeLabel", e.autoCodeLabel)
        put("joiningDate", e.joiningDate)
        put("fullName", e.fullName)
        put("designation", e.designation)
        put("centerHq", e.centerHq)
        put("systemRole", e.systemRole)
        put("mobileNo", e.mobileNo)
        put("altWhatsapp", e.altWhatsapp)
        put("emailId", e.emailId)
        put("state", e.state)
        put("fullAddress", e.fullAddress)
        put("villageCity", e.villageCity)
        put("talukaTehsil", e.talukaTehsil)
        put("district", e.district)
        put("pinCode", e.pinCode)
        put("dateOfBirth", e.dateOfBirth)
        put("aadhaarNo", e.aadhaarNo)
        put("panCardNo", e.panCardNo)
        put("bankName", e.bankName)
        put("bankAddress", e.bankAddress)
        put("accountNo", e.accountNo)
        put("ifscCode", e.ifscCode)
        put("securityCheque", e.securityCheque)
        put("chequeNo", e.chequeNo)
        put("loginId", e.loginId)
        put("passwordHash", safeHash)
        put("accountStatus", e.accountStatus)
        put("accessMode", e.accessMode)
        put("allowedModuleIds", e.allowedModuleIds)
        put("isOwnerAdmin", e.isOwnerAdmin)
        put("photoPath", e.photoPath)
        put("ownerUid", e.ownerUid)
        put("updatedByName", e.updatedByName)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToUser(o: JSONObject): UserFormEntity {
        val legacyRaw = o.optString("password")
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
            password = "",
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
        put("userId", e.userId)
        put("center", e.center)
        put("formDate", e.formDate)
        put("dealerCode", e.dealerCode)
        put("village", e.village)
        put("deposit", e.deposit)
        put("depositAmount", e.depositAmount)
        put("depositMode", e.depositMode)
        put("depositRefNo", e.depositRefNo)
        put("depositNotes", e.depositNotes)
        put("firmName", e.firmName)
        put("proprietorName", e.proprietorName)
        put("contact", e.contact)
        put("state", e.state)
        put("emailId", e.emailId)
        put("taluka", e.taluka)
        put("responsiblePerson", e.responsiblePerson)
        put("responsibleContact", e.responsibleContact)
        put("aadhaarNo", e.aadhaarNo)
        put("district", e.district)
        put("panNo", e.panNo)
        put("dob", e.dob)
        put("gstNo", e.gstNo)
        put("pinCode", e.pinCode)
        put("bankName", e.bankName)
        put("bankAddress", e.bankAddress)
        put("accountNo", e.accountNo)
        put("ifscCode", e.ifscCode)
        put("chequeNo", e.chequeNo)
        put("place", e.place)
        put("signDateTime", e.signDateTime)
        put("remarks", e.remarks)
        put("officerName", e.officerName)
        put("photoPath", e.photoPath)
        put("ownerUid", e.ownerUid)
        put("updatedByName", e.updatedByName)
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
        put("userId", e.userId)
        put("docRef", e.docRef)
        put("officerName", e.officerName)
        put("centerHq", e.centerHq)
        put("yearLabel", e.yearLabel)
        put("lySaleLakh", e.lySaleLakh)
        put("targetLakh", e.targetLakh)
        put("lyOutstdLakh", e.lyOutstdLakh)
        put("lyCollLakh", e.lyCollLakh)
        put("currOutstdLakh", e.currOutstdLakh)
        put("collTargetPercent", e.collTargetPercent)
        put("monthsJson", e.monthsJson)
        put("ownerUid", e.ownerUid)
        put("updatedByName", e.updatedByName)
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
        put("userId", e.userId)
        put("officerName", e.officerName)
        put("designation", e.designation)
        put("monthNumber", e.monthNumber)
        put("yearNumber", e.yearNumber)
        put("monthYearLabel", e.monthYearLabel)
        put("photoPath", e.photoPath)
        put("daysJson", e.daysJson)
        put("ownerUid", e.ownerUid)
        put("updatedByName", e.updatedByName)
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
        put("userId", e.userId)
        put("ownerUid", e.ownerUid)
        put("productName", e.productName)
        put("packSize", e.packSize)
        put("mrp", e.mrp)
        put("dealerRate", e.dealerRate)
        put("gstPercent", e.gstPercent)
        put("category", e.category)
        put("notes", e.notes)
        put("updatedByName", e.updatedByName)
        put("createdAtMillis", e.createdAtMillis)
        put("updatedAtMillis", e.updatedAtMillis)
    }

    private fun jsonToPrice(o: JSONObject) = PriceListItemEntity(
        id = o.optString("id"),
        userId = o.optString("userId"),
        ownerUid = o.optString("ownerUid"),
        productName = o.optString("productName"),
        packSize = o.optString("packSize"),
        mrp = o.optDouble("mrp", 0.0),
        dealerRate = o.optDouble("dealerRate", 0.0),
        gstPercent = o.optDouble("gstPercent", 0.0),
        category = o.optString("category"),
        notes = o.optString("notes"),
        updatedByName = o.optString("updatedByName"),
        createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
        updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
    )

    private fun outstandingToJson(e: OutstandingItemEntity) = JSONObject().apply {
        put("id", e.id)
        put("userId", e.userId)
        put("ownerUid", e.ownerUid)
        put("dealerName", e.dealerName)
        put("mobileNumber", e.mobileNumber)
        put("outstandingAmount", e.outstandingAmount)
        put("needsReview", e.needsReview)
        put("reviewNote", e.reviewNote)
        put("updatedByName", e.updatedByName)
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
}
