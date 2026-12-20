package com.example.data

object CompanyTargetAggregator {
    const val COMPANY_SHEET_ID = "__COMPANY_TARGET_SHEET__"
    const val COMPANY_OFFICER_NAME = "COMPANY TARGET SHEET"

    fun isCompanySummarySheet(sheet: TargetSheet): Boolean =
        sheet.id == COMPANY_SHEET_ID

    fun build(
        allSheets: List<TargetSheet>,
        allUsers: List<UserFormRecord> = emptyList(),
        yearLabel: String = "2026-27"
    ): TargetSheet {
        val excludedUserIds = allUsers
            .filter { OperationsAccessHelper.isExcludedFromReports(it) }
            .mapNotNull { it.id.trim().takeIf { id -> id.isNotEmpty() } }
            .toSet()
        val excludedNames = allUsers
            .filter { OperationsAccessHelper.isExcludedFromReports(it) }
            .mapNotNull { OperationsAccessHelper.normalizeNameForMatch(it.fullName).takeIf { n -> n.isNotEmpty() } }
            .toSet()

        val officerSheets = allSheets.filter { sheet ->
            if (sheet.isDeleted || isCompanySummarySheet(sheet)) return@filter false
            val matchesYear = yearLabel.isBlank() ||
                sheet.yearLabel.isBlank() ||
                sheet.yearLabel.equals(yearLabel, ignoreCase = true)
            val isOwner = (sheet.userId.isNotBlank() && sheet.userId in excludedUserIds) ||
                OperationsAccessHelper.normalizeNameForMatch(sheet.officerName) in excludedNames ||
                OperationsAccessHelper.isAdminOrOwnerDesignation(sheet.officerName)
            matchesYear && !isOwner
        }

        val aggregatedMonths = TargetSheet.FISCAL_MONTH_NAMES.mapIndexed { idx, monthName ->
            var targetSum = 0.0
            var achieveSum = 0.0
            var hasAchieve = false
            var collSum = 0.0
            var actualCollSum = 0.0
            var hasActualColl = false

            officerSheets.forEach { sheet ->
                val entry = sheet.months.getOrNull(idx) ?: return@forEach
                targetSum += entry.targetLakh
                if (entry.achieveLakh != null) {
                    achieveSum += entry.achieveLakh
                    hasAchieve = true
                }
                collSum += entry.collectionLakh
                if (entry.actualCollLakh != null) {
                    actualCollSum += entry.actualCollLakh
                    hasActualColl = true
                }
            }

            MonthTargetEntry(
                sr = idx + 1,
                monthName = monthName,
                targetLakh = targetSum,
                achieveLakh = if (hasAchieve) achieveSum else null,
                collectionLakh = collSum,
                actualCollLakh = if (hasActualColl) actualCollSum else null
            )
        }

        val totalTarget = aggregatedMonths.sumOf { it.targetLakh }
        val totalCollTarget = aggregatedMonths.sumOf { it.collectionLakh }
        val totalAchieve = aggregatedMonths.sumOf { it.achieveLakh ?: 0.0 }
        val blendedCollPct = if (totalAchieve > 0.0) {
            ((totalCollTarget / totalAchieve) * 100.0).coerceIn(0.0, 100.0)
        } else {
            officerSheets.map { it.collTargetPercent }.takeIf { it.isNotEmpty() }?.average() ?: 50.0
        }

        val resolvedYear = yearLabel.ifBlank {
            officerSheets.firstOrNull { it.yearLabel.isNotBlank() }?.yearLabel ?: "2026-27"
        }

        return TargetSheet(
            id = COMPANY_SHEET_ID,
            userId = COMPANY_SHEET_ID,
            docRef = "BW/TS/COMPANY/$resolvedYear",
            officerName = COMPANY_OFFICER_NAME,
            centerHq = "All Officers (${officerSheets.size})",
            yearLabel = resolvedYear,
            lySaleLakh = officerSheets.sumOf { it.lySaleLakh },
            targetLakh = totalTarget,
            lyOutstdLakh = officerSheets.sumOf { it.lyOutstdLakh },
            lyCollLakh = officerSheets.sumOf { it.lyCollLakh },
            currOutstdLakh = officerSheets.sumOf { it.currOutstdLakh },
            collTargetPercent = blendedCollPct,
            months = aggregatedMonths,
            syncStatus = SyncStatusCatalog.SYNCED,
            updatedByName = "Auto-Calculated",
            updatedAtMillis = officerSheets.maxOfOrNull { it.updatedAtMillis } ?: 0L
        )
    }
}
