package com.example.data

import android.content.Context
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Durable per-session store tracking notification IDs that were read or cleared by the user.
 * Backed by SharedPreferences when a Context is available, plus in-memory state so read/cleared
 * notices never reappear from Firestore pulls, realtime snapshots, or app restarts.
 */
object NotificationLocalStateStore {
    private const val PREFS_NAME = "blackworm_pending_notices"
    private const val KEY_READ_PREFIX = "read_notice_ids_"
    private const val KEY_DISMISSED_PREFIX = "dismissed_notice_ids_"
    private const val KEY_GLOBAL_READ = "read_notice_ids_global"
    private const val KEY_GLOBAL_DISMISSED = "dismissed_notice_ids_global"
    private const val MAX_STORED_IDS = 1500

    private val memoryReadBySession = ConcurrentHashMap<String, MutableSet<String>>()
    private val memoryDismissedBySession = ConcurrentHashMap<String, MutableSet<String>>()

    fun sessionKeyFor(profile: UserProfile): String =
        sessionKeyFor(isAdmin = profile.isAdmin, userId = profile.loggedInUserId, fullName = profile.fullName)

    fun sessionKeyFor(isAdmin: Boolean, userId: String = "", fullName: String = ""): String {
        if (isAdmin) return "ADMIN"
        val cleanId = userId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "")
        if (cleanId.isNotBlank()) return "USER_$cleanId"
        val cleanName = fullName.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
        return if (cleanName.isNotBlank()) "NAME_$cleanName" else "DEFAULT"
    }

    fun markRead(context: Context?, noticeIds: Collection<String>, sessionKey: String = "DEFAULT") {
        val clean = noticeIds.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return
        val keys = listOf(sessionKey.ifBlank { "DEFAULT" }, "GLOBAL")
        keys.forEach { key ->
            val memSet = memoryReadBySession.getOrPut(key) { java.util.Collections.synchronizedSet(linkedSetOf()) }
            memSet.addAll(clean)
        }
        val ctx = context?.applicationContext ?: return
        runCatching {
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val sKey = "$KEY_READ_PREFIX${sessionKey.ifBlank { "DEFAULT" }}"
            val existingSession = prefs.getStringSet(sKey, emptySet()) ?: emptySet()
            val updatedSession = trimSet(existingSession + clean)
            val existingGlobal = prefs.getStringSet(KEY_GLOBAL_READ, emptySet()) ?: emptySet()
            val updatedGlobal = trimSet(existingGlobal + clean)
            prefs.edit()
                .putStringSet(sKey, updatedSession)
                .putStringSet(KEY_GLOBAL_READ, updatedGlobal)
                .commit()
        }
    }

    fun markDismissed(context: Context?, noticeIds: Collection<String>, sessionKey: String = "DEFAULT") {
        val clean = noticeIds.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return
        markRead(context, clean, sessionKey)
        val keys = listOf(sessionKey.ifBlank { "DEFAULT" }, "GLOBAL")
        keys.forEach { key ->
            val memSet = memoryDismissedBySession.getOrPut(key) { java.util.Collections.synchronizedSet(linkedSetOf()) }
            memSet.addAll(clean)
        }
        val ctx = context?.applicationContext ?: return
        runCatching {
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val sKey = "$KEY_DISMISSED_PREFIX${sessionKey.ifBlank { "DEFAULT" }}"
            val existingSession = prefs.getStringSet(sKey, emptySet()) ?: emptySet()
            val updatedSession = trimSet(existingSession + clean)
            val existingGlobal = prefs.getStringSet(KEY_GLOBAL_DISMISSED, emptySet()) ?: emptySet()
            val updatedGlobal = trimSet(existingGlobal + clean)
            prefs.edit()
                .putStringSet(sKey, updatedSession)
                .putStringSet(KEY_GLOBAL_DISMISSED, updatedGlobal)
                .commit()
        }
    }

    fun isRead(context: Context?, noticeId: String, sessionKey: String = ""): Boolean {
        val clean = noticeId.trim()
        if (clean.isEmpty()) return false
        if (sessionKey.isNotBlank()) {
            if (memoryReadBySession[sessionKey]?.contains(clean) == true) return true
        } else {
            if (memoryReadBySession["GLOBAL"]?.contains(clean) == true) return true
        }
        val ctx = context?.applicationContext ?: return false
        return runCatching {
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (sessionKey.isNotBlank()) {
                val set = prefs.getStringSet("$KEY_READ_PREFIX$sessionKey", emptySet()) ?: emptySet()
                clean in set
            } else {
                val set = prefs.getStringSet(KEY_GLOBAL_READ, emptySet()) ?: emptySet()
                clean in set
            }
        }.getOrDefault(false)
    }

    fun isDismissed(context: Context?, noticeId: String, sessionKey: String = ""): Boolean {
        val clean = noticeId.trim()
        if (clean.isEmpty()) return false
        if (sessionKey.isNotBlank()) {
            if (memoryDismissedBySession[sessionKey]?.contains(clean) == true) return true
        } else {
            if (memoryDismissedBySession["GLOBAL"]?.contains(clean) == true) return true
        }
        val ctx = context?.applicationContext ?: return false
        return runCatching {
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (sessionKey.isNotBlank()) {
                val set = prefs.getStringSet("$KEY_DISMISSED_PREFIX$sessionKey", emptySet()) ?: emptySet()
                clean in set
            } else {
                val set = prefs.getStringSet(KEY_GLOBAL_DISMISSED, emptySet()) ?: emptySet()
                clean in set
            }
        }.getOrDefault(false)
    }

    fun clearAllInMemoryForTesting() {
        memoryReadBySession.clear()
        memoryDismissedBySession.clear()
    }

    private fun trimSet(input: Set<String>): Set<String> {
        if (input.size <= MAX_STORED_IDS) return input
        return input.toList().takeLast(MAX_STORED_IDS).toSet()
    }
}
