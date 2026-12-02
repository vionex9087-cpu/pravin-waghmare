package com.example.util

import java.security.MessageDigest
import java.security.SecureRandom

object PasswordSecurity {
    private const val HASH_PREFIX = "sha256$"
    private const val ITERATIONS = 10_000
    private val random = SecureRandom()

    fun hashPassword(rawPassword: String): String {
        val clean = rawPassword.trim()
        if (clean.isEmpty()) return ""
        val salt = ByteArray(16)
        random.nextBytes(salt)
        val digest = derive(clean, salt)
        return "$HASH_PREFIX${salt.toHex()}$${digest.toHex()}"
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
