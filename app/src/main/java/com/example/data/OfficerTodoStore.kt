package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class OfficerTodoItem(
    val id: String,
    val title: String,
    val weight: Int = 10,
    val verificationType: String = "MANUAL", // PUNCH, COLLECTION, ORDER, TARGET, MANUAL
    val isCustom: Boolean = false,
    val completed: Boolean? = null, // true = Yes, false = No, null = Unanswered
    val remark: String = "",
    val updatedAtStamp: String = ""
)

data class LiveVerificationSnapshot(
    val hasPunchToday: Boolean = false,
    val collectionsCountToday: Int = 0,
    val ordersCountToday: Int = 0,
    val hasTargetActivity: Boolean = false
)

data class TodoPerformanceScore(
    val totalScorePercent: Int,
    val verifiedCount: Int,
    val unverifiedYesCount: Int,
    val gradeLabel: String
)

object OfficerTodoStore {
    private const val PREFS_NAME = "blackworm_officer_todo_v1"

    val DEFAULT_ACTIVITIES: List<OfficerTodoItem> = listOf(
        OfficerTodoItem("daily_reporting", "Daily reporting", weight = 15, verificationType = "PUNCH"),
        OfficerTodoItem("outstanding_followup", "Outstanding follow-up", weight = 12, verificationType = "COLLECTION"),
        OfficerTodoItem("new_dealer_appointment", "New Dealer appointment", weight = 10, verificationType = "MANUAL"),
        OfficerTodoItem("farmer_visit", "Farmer visit", weight = 10, verificationType = "MANUAL"),
        OfficerTodoItem("activity_video", "Activity / Video", weight = 8, verificationType = "MANUAL"),
        OfficerTodoItem("dealer_visit", "Dealer visit", weight = 12, verificationType = "PUNCH"),
        OfficerTodoItem("collection_followup", "Collection follow-up", weight = 13, verificationType = "COLLECTION"),
        OfficerTodoItem("product_promotion", "Product promotion", weight = 8, verificationType = "ORDER"),
        OfficerTodoItem("target_work", "Target work", weight = 7, verificationType = "TARGET"),
        OfficerTodoItem("other_activity", "Other", weight = 5, verificationType = "MANUAL")
    )

    fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun nowStamp(): String =
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).format(Date())

    private fun storageKey(userId: String, dateKey: String): String =
        "todo_${userId.ifBlank { "default" }}_$dateKey"

    fun loadForDate(context: Context, userId: String, dateKey: String): List<OfficerTodoItem> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(storageKey(userId, dateKey), null)
        if (raw.isNullOrBlank()) return DEFAULT_ACTIVITIES
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<OfficerTodoItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val completedVal = if (obj.isNull("completed")) null else obj.optBoolean("completed")
                list += OfficerTodoItem(
                    id = obj.optString("id", "item_$i"),
                    title = obj.optString("title"),
                    weight = obj.optInt("weight", 10).coerceAtLeast(1),
                    verificationType = obj.optString("verificationType", "MANUAL"),
                    isCustom = obj.optBoolean("isCustom", false),
                    completed = completedVal,
                    remark = obj.optString("remark"),
                    updatedAtStamp = obj.optString("updatedAtStamp")
                )
            }
            if (list.isEmpty()) DEFAULT_ACTIVITIES else list
        }.getOrDefault(DEFAULT_ACTIVITIES)
    }

    fun saveForDate(context: Context, userId: String, dateKey: String, items: List<OfficerTodoItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("weight", item.weight)
                put("verificationType", item.verificationType)
                put("isCustom", item.isCustom)
                if (item.completed == null) put("completed", JSONObject.NULL) else put("completed", item.completed)
                put("remark", item.remark)
                put("updatedAtStamp", item.updatedAtStamp)
            }
            arr.put(obj)
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(storageKey(userId, dateKey), arr.toString()).apply()
    }

    fun isVerifiedAgainstApp(item: OfficerTodoItem, snapshot: LiveVerificationSnapshot): Boolean? {
        return when (item.verificationType) {
            "PUNCH" -> snapshot.hasPunchToday
            "COLLECTION" -> snapshot.collectionsCountToday > 0
            "ORDER" -> snapshot.ordersCountToday > 0
            "TARGET" -> snapshot.hasTargetActivity
            else -> null // manual activity (no hard DB gate; remark boosts trust)
        }
    }

    /**
     * Weighted performance score:
     * - App-verified "Yes" items receive 100% of their weight.
     * - Unverified "Yes" claims for trackable activities receive only 30% credit (prevents fake ticking!).
     * - Manual "Yes" items with a non-blank remark receive 100%; without remark receive 75%.
     */
    fun calculateVerifiedScore(
        items: List<OfficerTodoItem>,
        snapshot: LiveVerificationSnapshot
    ): TodoPerformanceScore {
        if (items.isEmpty()) {
            return TodoPerformanceScore(0, 0, 0, "Pending")
        }
        val totalWeight = items.sumOf { it.weight }.coerceAtLeast(1)
        var earned = 0.0
        var verifiedCount = 0
        var unverifiedYes = 0

        items.forEach { item ->
            if (item.completed == true) {
                val appCheck = isVerifiedAgainstApp(item, snapshot)
                when (appCheck) {
                    true -> {
                        earned += item.weight.toDouble()
                        verifiedCount++
                    }
                    false -> {
                        earned += item.weight * 0.30
                        unverifiedYes++
                    }
                    null -> {
                        earned += if (item.remark.trim().isNotEmpty()) item.weight.toDouble() else item.weight * 0.75
                    }
                }
            }
        }

        val pct = ((earned / totalWeight.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        val grade = when {
            pct >= 85 -> "Excellent"
            pct >= 65 -> "Good"
            pct >= 40 -> "Average"
            else -> "Needs Focus"
        }
        return TodoPerformanceScore(pct, verifiedCount, unverifiedYes, grade)
    }
}
