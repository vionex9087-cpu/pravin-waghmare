package com.example.data

import kotlin.math.abs

enum class KmAnomalyType(val label: String) {
    OPENING_GAP("Opening KM Mismatch"),
    INVALID_RANGE("Closing < Opening"),
    INCOMPLETE_ENTRY("Incomplete KM"),
    HIGH_SPIKE("Abnormal High KM"),
    DUPLICATE_DATE("Duplicate Date")
}

data class KmAnomalyFlag(
    val date: String,
    val dayOfMonth: Int,
    val type: KmAnomalyType,
    val message: String,
    val differenceKm: Int = 0
)

data class TravelingMonthlyAuditSummary(
    val totalActiveDays: Int,
    val normalDaysCount: Int,
    val flaggedDaysCount: Int,
    val totalKm: Int,
    val totalExpense: Double,
    val anomalies: List<KmAnomalyFlag>,
    val needsTargetedApproval: Boolean
)

/**
 * Automated verification engine for Traveling Sheets.
 * Normal days auto-accumulate for monthly review; only anomalous readings
 * trigger targeted approval review by Admin / SM / ASM.
 */
object TravelingAnomalyVerifier {

    const val DEFAULT_MAX_DAILY_KM = 350

    fun verify(
        days: List<TravelingDayEntry>,
        maxDailyKmThreshold: Int = DEFAULT_MAX_DAILY_KM
    ): TravelingMonthlyAuditSummary {
        val anomalies = mutableListOf<KmAnomalyFlag>()
        val activeDays = days.filter {
            it.openingKm > 0 || it.closingKm > 0 || it.km > 0 || it.amount > 0.0 || it.otherExpense > 0.0
        }

        val seenDates = mutableSetOf<String>()
        var lastValidClosingKm: Int? = null
        var lastClosingDate = ""
        var flaggedEntriesCount = 0

        activeDays.sortedBy { it.dayOfMonth }.forEach { entry ->
            val dateKey = entry.date.trim().ifBlank { "Day ${entry.dayOfMonth}" }
            var entryFlagged = false
            if (!seenDates.add(dateKey)) {
                anomalies += KmAnomalyFlag(
                    date = dateKey,
                    dayOfMonth = entry.dayOfMonth,
                    type = KmAnomalyType.DUPLICATE_DATE,
                    message = "Duplicate entry found for $dateKey."
                )
                entryFlagged = true
            }

            // Incomplete KM check
            if ((entry.openingKm > 0 && entry.closingKm == 0) || (entry.openingKm == 0 && entry.closingKm > 0)) {
                anomalies += KmAnomalyFlag(
                    date = dateKey,
                    dayOfMonth = entry.dayOfMonth,
                    type = KmAnomalyType.INCOMPLETE_ENTRY,
                    message = "$dateKey: Both Opening & Closing KM are required."
                )
                entryFlagged = true
            }

            // Invalid range check
            if (entry.openingKm > 0 && entry.closingKm > 0 && entry.closingKm < entry.openingKm) {
                val diff = entry.openingKm - entry.closingKm
                anomalies += KmAnomalyFlag(
                    date = dateKey,
                    dayOfMonth = entry.dayOfMonth,
                    type = KmAnomalyType.INVALID_RANGE,
                    message = "$dateKey: Closing (${entry.closingKm}) is less than Opening (${entry.openingKm}) by $diff KM.",
                    differenceKm = -diff
                )
                entryFlagged = true
            }

            // Continuity gap check against previous valid Closing KM
            if (entry.openingKm > 0 && lastValidClosingKm != null) {
                val gap = entry.openingKm - lastValidClosingKm!!
                if (gap != 0) {
                    val sign = if (gap > 0) "+$gap" else "$gap"
                    anomalies += KmAnomalyFlag(
                        date = dateKey,
                        dayOfMonth = entry.dayOfMonth,
                        type = KmAnomalyType.OPENING_GAP,
                        message = "$dateKey: Opening ${entry.openingKm} ≠ Prev Closing $lastValidClosingKm ($lastClosingDate) [Diff: $sign KM].",
                        differenceKm = abs(gap)
                    )
                    entryFlagged = true
                }
            }

            // Abnormal single-day spike check
            if (entry.km > maxDailyKmThreshold) {
                anomalies += KmAnomalyFlag(
                    date = dateKey,
                    dayOfMonth = entry.dayOfMonth,
                    type = KmAnomalyType.HIGH_SPIKE,
                    message = "$dateKey: High distance ${entry.km} KM (threshold: $maxDailyKmThreshold KM).",
                    differenceKm = entry.km - maxDailyKmThreshold
                )
                entryFlagged = true
            }

            if (entryFlagged) {
                flaggedEntriesCount++
            }

            if (entry.closingKm > 0) {
                lastValidClosingKm = entry.closingKm
                lastClosingDate = dateKey
            }
        }

        return TravelingMonthlyAuditSummary(
            totalActiveDays = activeDays.size,
            normalDaysCount = (activeDays.size - flaggedEntriesCount).coerceAtLeast(0),
            flaggedDaysCount = flaggedEntriesCount,
            totalKm = activeDays.sumOf { it.km },
            totalExpense = activeDays.sumOf { it.subtotal },
            anomalies = anomalies,
            needsTargetedApproval = anomalies.isNotEmpty()
        )
    }
}
