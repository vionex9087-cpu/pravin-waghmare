package com.example.data

import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

data class RankedOfficerSummary(
    val rankInDesignation: Int,
    val userId: String,
    val officerName: String,
    val designation: String,
    val score: Double,
    val starRating: Double,
    val targetAchievementPct: Double,
    val collectionAmountRs: Double,
    val approvedOrderValueRs: Double,
    val approvedOrderCount: Int,
    val punchCount: Int,
    val totalKm: Int
)

data class DesignationRankingGroup(
    val designation: String,
    val officers: List<RankedOfficerSummary>
)

/**
 * Dynamically groups all non-Owner employees by their designation (supports any team size:
 * 25, 50, or 1,000+ officers) and ranks each officer within their designation using
 * Target Achievement %, Collections, Approved Orders, and Daily KM Consistency.
 */
object OfficerRankingEngine {

    private data class MutableOfficerAccumulator(
        var userId: String = "",
        var displayName: String = "",
        var displayDesignation: String = "",
        var targetTillDateLakh: Double = 0.0,
        var achievedTillDateLakh: Double = 0.0,
        var explicitAchievementPct: Double? = null,
        var collectionRs: Double = 0.0,
        var approvedOrderValueRs: Double = 0.0,
        var approvedOrderCount: Int = 0,
        var punchCount: Int = 0,
        var approvedPunchCount: Int = 0,
        var totalKm: Int = 0
    )

    fun computeRankings(
        users: List<UserFormRecord>,
        targetSheets: List<TargetSheet>,
        collections: List<CollectionReceiptRecord>,
        orders: List<OrderRecord>,
        punchLogs: List<DailyPunchLogRecord>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<DesignationRankingGroup> {
        val ownerOrAdminNamesNormalized = users
            .filter { OperationsAccessHelper.isExcludedFromReports(it) }
            .map { OperationsAccessHelper.normalizeNameForMatch(it.fullName) }
            .filter { it.isNotBlank() }
            .toSet()
        val ownerOrAdminUserIds = users
            .filter { OperationsAccessHelper.isExcludedFromReports(it) }
            .map { it.id.trim() }
            .filter { it.isNotBlank() }
            .toSet()

        fun isExcludedOwner(userId: String, name: String, designation: String): Boolean {
            if (userId.isNotBlank() && userId.trim() in ownerOrAdminUserIds) return true
            if (OperationsAccessHelper.isAdminOrOwnerDesignation(designation)) return true
            val norm = OperationsAccessHelper.normalizeNameForMatch(name)
            return norm.isNotBlank() && norm in ownerOrAdminNamesNormalized
        }

        val byKey = linkedMapOf<String, MutableOfficerAccumulator>()
        val keyByUserId = mutableMapOf<String, String>()
        val keyByNormName = mutableMapOf<String, String>()

        fun getOrCreateAccumulator(
            userId: String,
            name: String,
            designation: String
        ): MutableOfficerAccumulator? {
            if (isExcludedOwner(userId, name, designation)) return null
            val cleanUid = userId.trim()
            val normName = OperationsAccessHelper.normalizeNameForMatch(name)
            if (cleanUid.isBlank() && normName.isBlank()) return null

            val existingKey = (if (cleanUid.isNotBlank()) keyByUserId[cleanUid] else null)
                ?: (if (normName.isNotBlank()) keyByNormName[normName] else null)

            if (existingKey != null) {
                val acc = byKey[existingKey]!!
                if (acc.userId.isBlank() && cleanUid.isNotBlank()) {
                    acc.userId = cleanUid
                    keyByUserId[cleanUid] = existingKey
                }
                if (acc.displayName.isBlank() && name.isNotBlank()) {
                    acc.displayName = name.trim()
                }
                if ((acc.displayDesignation.isBlank() || acc.displayDesignation == "Officer") && designation.isNotBlank()) {
                    acc.displayDesignation = normalizeDesignationLabel(designation)
                }
                return acc
            }

            val canonicalKey = cleanUid.takeIf { it.isNotBlank() }?.let { "id:$it" } ?: "nm:$normName"
            val created = MutableOfficerAccumulator(
                userId = cleanUid,
                displayName = name.trim().ifBlank { "Officer" },
                displayDesignation = normalizeDesignationLabel(designation)
            )
            byKey[canonicalKey] = created
            if (cleanUid.isNotBlank()) keyByUserId[cleanUid] = canonicalKey
            if (normName.isNotBlank()) keyByNormName[normName] = canonicalKey
            return created
        }

        // 1. Seed from all active non-Admin/non-Owner UserFormRecords
        users.filter {
            !it.isDeleted &&
                it.fullName.isNotBlank() &&
                it.accountStatus.equals("ACTIVE", ignoreCase = true) &&
                !OperationsAccessHelper.isExcludedFromReports(it)
        }.forEach { u ->
            getOrCreateAccumulator(
                userId = u.id,
                name = u.fullName,
                designation = u.designation.ifBlank { u.systemRole }
            )
        }

        // 2. Fiscal months elapsed for till-date target achievement
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val month1To12 = cal.get(Calendar.MONTH) + 1
        val fiscalElapsed = if (month1To12 >= 4) (month1To12 - 3) else (month1To12 + 9)

        targetSheets.forEach { sheet ->
            val acc = getOrCreateAccumulator(sheet.userId, sheet.officerName, "") ?: return@forEach
            val slice = sheet.months.take(fiscalElapsed.coerceIn(1, 12))
            val tTill = slice.sumOf { it.targetLakh }
            val aTill = slice.sumOf { it.achieveLakh ?: 0.0 }
            acc.targetTillDateLakh += tTill
            acc.achievedTillDateLakh += aTill
            val grandAch = sheet.grandAchievementPercent ?: 0.0
            if (tTill <= 0.0 && grandAch > 0.0) {
                acc.explicitAchievementPct = grandAch
            }
        }

        collections.forEach { rec ->
            val acc = getOrCreateAccumulator(rec.userId, rec.collectedByName, "") ?: return@forEach
            acc.collectionRs += rec.collectedAmount.coerceAtLeast(0.0)
        }

        orders.forEach { ord ->
            if (ord.status == OrderStatus.APPROVED ||
                ord.status == OrderStatus.PACKING ||
                ord.status == OrderStatus.DISPATCHED ||
                ord.status == OrderStatus.DELIVERED
            ) {
                val acc = getOrCreateAccumulator(ord.userId, ord.officerName, ord.officerDesignation) ?: return@forEach
                acc.approvedOrderValueRs += ord.totalAmount.coerceAtLeast(0.0)
                acc.approvedOrderCount += 1
            }
        }

        punchLogs.forEach { log ->
            val acc = getOrCreateAccumulator(log.userId, log.officerName, log.designation) ?: return@forEach
            acc.punchCount += 1
            if (log.status == PunchApprovalStatus.APPROVED || log.status == PunchApprovalStatus.PENDING) {
                acc.approvedPunchCount += 1
            }
            acc.totalKm += log.totalKm.coerceAtLeast(0)
        }

        // 3. Group dynamically by normalized designation
        val groupedByDesig = linkedMapOf<String, MutableList<MutableOfficerAccumulator>>()
        byKey.values.forEach { acc ->
            val desig = acc.displayDesignation.ifBlank { "Field Officer" }
            groupedByDesig.getOrPut(desig) { mutableListOf() }.add(acc)
        }

        return groupedByDesig.entries
            .sortedBy { it.key.lowercase(Locale.US) }
            .map { (designation, members) ->
                val maxColl = members.maxOfOrNull { it.collectionRs }?.takeIf { it > 0.0 } ?: 1.0
                val maxOrderVal = members.maxOfOrNull { it.approvedOrderValueRs }?.takeIf { it > 0.0 } ?: 1.0
                val maxPunch = members.maxOfOrNull { it.punchCount }?.takeIf { it > 0 } ?: 1

                val scored = members.map { acc ->
                    val achPct = when {
                        acc.targetTillDateLakh > 0.0 -> (acc.achievedTillDateLakh / acc.targetTillDateLakh) * 100.0
                        acc.explicitAchievementPct != null -> acc.explicitAchievementPct!!
                        else -> 0.0
                    }.coerceAtLeast(0.0)

                    // Weighted score out of 100
                    val targetPts = ((achPct.coerceAtMost(125.0)) / 125.0) * 40.0
                    val collPts = if (acc.collectionRs > 0.0) {
                        ((acc.collectionRs / maxColl).coerceIn(0.0, 1.0)) * 25.0
                    } else 0.0
                    val orderPts = if (acc.approvedOrderValueRs > 0.0) {
                        ((acc.approvedOrderValueRs / maxOrderVal).coerceIn(0.0, 1.0)) * 20.0
                    } else 0.0
                    val punchPts = if (acc.punchCount > 0) {
                        val consistency = acc.punchCount.toDouble() / maxPunch.toDouble()
                        val quality = (acc.approvedPunchCount.toDouble() / acc.punchCount.toDouble()).coerceIn(0.4, 1.0)
                        (consistency * quality).coerceIn(0.0, 1.0) * 15.0
                    } else 0.0

                    val totalScore = (targetPts + collPts + orderPts + punchPts).coerceIn(0.0, 100.0)
                    val starsRaw = 1.0 + (totalScore / 100.0) * 4.0
                    val starsRounded = ((starsRaw * 10.0).roundToInt() / 10.0).coerceIn(1.0, 5.0)

                    RankedOfficerSummary(
                        rankInDesignation = 0,
                        userId = acc.userId,
                        officerName = acc.displayName,
                        designation = designation,
                        score = (totalScore * 10.0).roundToInt() / 10.0,
                        starRating = starsRounded,
                        targetAchievementPct = (achPct * 10.0).roundToInt() / 10.0,
                        collectionAmountRs = acc.collectionRs,
                        approvedOrderValueRs = acc.approvedOrderValueRs,
                        approvedOrderCount = acc.approvedOrderCount,
                        punchCount = acc.punchCount,
                        totalKm = acc.totalKm
                    )
                }.sortedWith(
                    compareByDescending<RankedOfficerSummary> { it.score }
                        .thenByDescending { it.collectionAmountRs }
                        .thenByDescending { it.approvedOrderValueRs }
                        .thenByDescending { it.punchCount }
                        .thenBy { it.officerName.lowercase(Locale.US) }
                ).mapIndexed { index, summary ->
                    summary.copy(rankInDesignation = index + 1)
                }

                DesignationRankingGroup(
                    designation = designation,
                    officers = scored
                )
            }
    }

    private fun normalizeDesignationLabel(raw: String): String {
        val clean = raw.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) return "Field Officer"
        return when (clean.uppercase(Locale.US)) {
            "ASM", "AREA SALES MANAGER", "AREA SALES MANAGER (ASM)" -> "ASM"
            "TSM", "TERRITORY SALES MANAGER" -> "TSM"
            "SO", "SALES OFFICER" -> "Sales Officer"
            "FO", "FIELD OFFICER" -> "Field Officer"
            "DISPATCH", "DISPATCH OFFICER" -> "Dispatch Officer"
            else -> clean
        }
    }
}
