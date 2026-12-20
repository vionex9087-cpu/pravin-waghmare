package com.example.util

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

object PasswordSecurity {
    private const val HASH_PREFIX = "sha256$"
    private const val SEALED_PREFIX = "aesgcm$"
    private const val ADMIN_CLOUD_PREFIX = "avault$"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEYSTORE_ALIAS = "blackworm_admin_pw_vault_v1"
    private const val VAULT_PREFS_NAME = "blackworm_pw_vault"
    private const val KEY_FALLBACK_AES = "fallback_aes_key_b64"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12
    private const val ITERATIONS = 10_000
    private val random = SecureRandom()

    @Volatile
    private var jvmFallbackKey: SecretKey? = null

    @Volatile
    private var vaultPrefs: SharedPreferences? = null

    fun init(context: Context) {
        if (vaultPrefs != null) return
        synchronized(this) {
            if (vaultPrefs == null) {
                runCatching {
                    vaultPrefs = context.applicationContext.getSharedPreferences(
                        VAULT_PREFS_NAME,
                        Context.MODE_PRIVATE
                    )
                }
            }
        }
    }

    fun hashPassword(rawPassword: String): String {
        val clean = rawPassword.trim()
        if (clean.isEmpty()) return ""
        val salt = ByteArray(16)
        random.nextBytes(salt)
        val digest = derive(clean, salt)
        return "$HASH_PREFIX${salt.toHex()}$${digest.toHex()}"
    }

    fun isSealedPassword(storedPassword: String): Boolean =
        storedPassword.trim().startsWith(SEALED_PREFIX)

    fun sealAdminViewPassword(rawPassword: String): String {
        val clean = rawPassword.trim()
        if (clean.isEmpty()) return ""
        if (clean.startsWith(SEALED_PREFIX)) return clean
        if (clean.startsWith(HASH_PREFIX)) return ""
        return try {
            val key = getOrCreateVaultKey()
            encryptWithKey(clean, key, SEALED_PREFIX)
        } catch (_: Throwable) {
            try {
                val fallback = getOrCreatePrefsFallbackKey()
                encryptWithKey(clean, fallback, SEALED_PREFIX)
            } catch (_: Throwable) {
                ""
            }
        }
    }

    fun unsealAdminViewPassword(storedPassword: String): String {
        val clean = storedPassword.trim()
        if (clean.isEmpty()) return ""
        if (clean.startsWith(HASH_PREFIX)) return ""
        if (!clean.startsWith(SEALED_PREFIX)) {
            // Compatibility for pre-existing legacy rows
            return clean
        }
        val primary = try {
            val key = getOrCreateVaultKey()
            decryptWithKey(clean, key, SEALED_PREFIX)
        } catch (_: Throwable) {
            ""
        }
        if (primary.isNotEmpty()) return primary
        return try {
            val fallback = getOrCreatePrefsFallbackKey()
            decryptWithKey(clean, fallback, SEALED_PREFIX)
        } catch (_: Throwable) {
            ""
        }
    }

    /**
     * Seals a user's password for cross-device Admin viewing using key material derived from
     * Admin's `ownerPasswordHash` and `ownerUid`, which only `isAdmin()` can read in Firestore.
     */
    fun sealForAdminCloudSync(
        rawPassword: String,
        ownerPasswordHash: String,
        ownerUid: String
    ): String {
        val clean = rawPassword.trim()
        if (clean.isEmpty() || ownerPasswordHash.isBlank() || ownerUid.isBlank()) return ""
        if (clean.startsWith(HASH_PREFIX) || clean.startsWith(SEALED_PREFIX)) return ""
        return try {
            val key = deriveAdminCloudKey(ownerPasswordHash, ownerUid)
            encryptWithKey(clean, key, ADMIN_CLOUD_PREFIX)
        } catch (_: Throwable) {
            ""
        }
    }

    fun unsealFromAdminCloudSync(
        cipherText: String,
        ownerPasswordHash: String,
        ownerUid: String
    ): String {
        val clean = cipherText.trim()
        if (!clean.startsWith(ADMIN_CLOUD_PREFIX) || ownerPasswordHash.isBlank() || ownerUid.isBlank()) {
            return ""
        }
        return try {
            val key = deriveAdminCloudKey(ownerPasswordHash, ownerUid)
            decryptWithKey(clean, key, ADMIN_CLOUD_PREFIX)
        } catch (_: Throwable) {
            ""
        }
    }

    private fun deriveAdminCloudKey(ownerPasswordHash: String, ownerUid: String): SecretKey {
        val salt = "bw_admin_cloud_v1|${ownerUid.trim()}".toByteArray(Charsets.UTF_8)
        val keyBytes = derive(ownerPasswordHash.trim(), salt)
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun encryptWithKey(plainText: String, key: SecretKey, prefix: String): String {
        val iv = ByteArray(GCM_IV_BYTES)
        random.nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return "$prefix${iv.toHex()}$${encrypted.toHex()}"
    }

    private fun decryptWithKey(sealed: String, key: SecretKey, prefix: String): String {
        val parts = sealed.removePrefix(prefix).split('$')
        if (parts.size != 2) return ""
        val iv = parts[0].fromHexOrNull() ?: return ""
        val cipherText = parts[1].fromHexOrNull() ?: return ""
        if (iv.size != GCM_IV_BYTES || cipherText.isEmpty()) return ""
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(cipherText), Charsets.UTF_8)
    }

    private fun getOrCreateVaultKey(): SecretKey {
        return try {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val byKey = runCatching { ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey }.getOrNull()
            if (byKey != null) return byKey
            val existing = runCatching {
                (ks.getEntry(KEYSTORE_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
            }.getOrNull()
            if (existing != null) return existing

            val specClass = Class.forName("android.security.keystore.KeyGenParameterSpec\$Builder")
            val propertiesClass = Class.forName("android.security.keystore.KeyProperties")
            val purposeEncrypt = propertiesClass.getField("PURPOSE_ENCRYPT").getInt(null)
            val purposeDecrypt = propertiesClass.getField("PURPOSE_DECRYPT").getInt(null)
            val blockGcm = propertiesClass.getField("BLOCK_MODE_GCM").get(null) as String
            val paddingNone = propertiesClass.getField("ENCRYPTION_PADDING_NONE").get(null) as String

            val builder = specClass
                .getConstructor(String::class.java, Int::class.javaPrimitiveType)
                .newInstance(KEYSTORE_ALIAS, purposeEncrypt or purposeDecrypt)
            specClass.getMethod("setBlockModes", Array<String>::class.java)
                .invoke(builder, arrayOf(blockGcm))
            specClass.getMethod("setEncryptionPaddings", Array<String>::class.java)
                .invoke(builder, arrayOf(paddingNone))
            specClass.getMethod("setKeySize", Int::class.javaPrimitiveType)
                .invoke(builder, 256)
            val spec = specClass.getMethod("build").invoke(builder) as java.security.spec.AlgorithmParameterSpec

            val keyGen = KeyGenerator.getInstance("AES", KEYSTORE_PROVIDER)
            keyGen.init(spec)
            keyGen.generateKey()
        } catch (_: Throwable) {
            getOrCreatePrefsFallbackKey()
        }
    }

    private fun getOrCreatePrefsFallbackKey(): SecretKey {
        return jvmFallbackKey ?: synchronized(this) {
            jvmFallbackKey ?: loadOrCreatePrefsFallbackKey().also { jvmFallbackKey = it }
        }
    }

    private fun loadOrCreatePrefsFallbackKey(): SecretKey {
        val prefs = vaultPrefs
        if (prefs != null) {
            val savedB64 = runCatching { prefs.getString(KEY_FALLBACK_AES, null) }.getOrNull()
            if (!savedB64.isNullOrBlank()) {
                val raw = runCatching { Base64.decode(savedB64, Base64.NO_WRAP) }.getOrNull()
                if (raw != null && raw.size == 32) {
                    return SecretKeySpec(raw, "AES")
                }
            }
        }
        val generated = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        if (prefs != null) {
            runCatching {
                val encoded = Base64.encodeToString(generated.encoded, Base64.NO_WRAP)
                prefs.edit().putString(KEY_FALLBACK_AES, encoded).commit()
            }
        }
        return generated
    }

    fun verifyPassword(rawPassword: String, storedValue: String): Boolean {
        val cleanInput = rawPassword.trim()
        val cleanStored = storedValue.trim()
        if (cleanStored.isEmpty()) return false
        if (cleanStored.startsWith(HASH_PREFIX)) {
            val parts = cleanStored.removePrefix(HASH_PREFIX).split('$')
            if (parts.size != 2) return false
            val salt = parts[0].fromHexOrNull() ?: return false
            val expected = parts[1].fromHexOrNull() ?: return false
            val actual = derive(cleanInput, salt)
            return MessageDigest.isEqual(actual, expected)
        }
        if (cleanStored.startsWith(SEALED_PREFIX)) {
            val unsealed = unsealAdminViewPassword(cleanStored)
            if (unsealed.isEmpty()) return false
            return MessageDigest.isEqual(
                cleanInput.toByteArray(Charsets.UTF_8),
                unsealed.toByteArray(Charsets.UTF_8)
            )
        }
        // Compatibility check for pre-existing legacy rows stored prior to hashing upgrade
        return MessageDigest.isEqual(
            cleanInput.toByteArray(Charsets.UTF_8),
            cleanStored.toByteArray(Charsets.UTF_8)
        )
    }

    fun generateSimplePassword(): String {
        val digits = "23456789"
        val suffix = buildString(4) {
            repeat(4) {
                append(digits[random.nextInt(digits.length)])
            }
        }
        return "bw$suffix"
    }

    fun generateTemporaryPassword(length: Int = 6): String {
        if (length == 6) return generateSimplePassword()
        val chars = "abcdefghjkmnpqrstuvwxyz23456789"
        return buildString(length) {
            repeat(length) {
                append(chars[random.nextInt(chars.length)])
            }
        }
    }

    fun sha256Hex(input: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(input.toByteArray(Charsets.UTF_8)).toHex()
    }

    fun deriveCloudAccessSecret(companyId: String, loginId: String, rawPassword: String): String {
        val cleanCompany = companyId.trim().uppercase(java.util.Locale.US)
        val cleanLogin = loginId.trim().lowercase(java.util.Locale.US)
        val cleanPass = rawPassword.trim()
        if (cleanCompany.isEmpty() || cleanLogin.isEmpty() || cleanPass.isEmpty()) return ""
        return sha256Hex("bw_cloud_link_v1|$cleanCompany|$cleanLogin|$cleanPass")
    }

    private fun derive(password: String, salt: ByteArray): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt)
        var current = md.digest(password.toByteArray(Charsets.UTF_8))
        repeat(ITERATIONS - 1) {
            md.reset()
            md.update(salt)
            current = md.digest(current)
        }
        return current
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.fromHexOrNull(): ByteArray? {
        if (length % 2 != 0) return null
        return try {
            ByteArray(length / 2) { i ->
                substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        } catch (_: NumberFormatException) {
            null
        }
    }
}
