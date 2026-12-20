package com.example.data

import com.example.ui.model.DashboardModule

data class CompanyProfileInfo(
    val companyId: String = "BW-IND-101",
    val companyName: String = DEFAULT_COMPANY_NAME,
    val tagline: String = DEFAULT_TAGLINE,
    val cinNumber: String = DEFAULT_CIN,
    val gstNumber: String = DEFAULT_GST,
    val address: String = DEFAULT_ADDRESS,
    val email: String = DEFAULT_EMAIL,
    val mobileNumber: String = DEFAULT_MOBILE,
    val customerCareNumber: String = "",
    val bankAccountHolderName: String = "",
    val bankName: String = "",
    val bankBranchName: String = "",
    val bankAccountNumber: String = "",
    val bankIfscCode: String = "",
    val bankAccountType: String = "Current",
    val bankUpiId: String = "",
    val bankUpdatedBy: String = "",
    val updatedAtMillis: Long = 0L
) {
    val displayCompanyName: String
        get() = companyName.trim().ifBlank { DEFAULT_COMPANY_NAME }

    val displayTagline: String
        get() = tagline.trim().ifBlank { DEFAULT_TAGLINE }

    val displayCin: String
        get() = cinNumber.trim().ifBlank { DEFAULT_CIN }

    val displayGst: String
        get() = gstNumber.trim().ifBlank { DEFAULT_GST }

    val displayAddress: String
        get() = address.trim().ifBlank { DEFAULT_ADDRESS }

    val displayEmail: String
        get() = email.trim().ifBlank { DEFAULT_EMAIL }

    val displayMobile: String
        get() = mobileNumber.trim().ifBlank { DEFAULT_MOBILE }

    val hasBankDetails: Boolean
        get() = bankAccountNumber.isNotBlank() || bankName.isNotBlank() || bankIfscCode.isNotBlank()

    val cinGstDisplayLine: String
        get() = listOfNotNull(
            displayCin.takeIf { it.isNotBlank() }?.let { "CIN - $it" },
            displayGst.takeIf { it.isNotBlank() }?.let { "GST - $it" }
        ).joinToString("   ")

    val contactDisplayLine: String
        get() = listOfNotNull(
            displayEmail.takeIf { it.isNotBlank() }?.let { "Email - $it" },
            displayMobile.takeIf { it.isNotBlank() }?.let { "Mob - $it" },
            customerCareNumber.trim().takeIf { it.isNotBlank() }?.let { "Customer Care - $it" }
        ).joinToString("  |  ")

    companion object {
        const val DEFAULT_COMPANY_NAME = "BLACKWORM AGRITECH PVT LTD"
        const val DEFAULT_TAGLINE = "AGRICULTURE WITH NEW PERSPECTIVE"
        const val DEFAULT_CIN = "U01409PN2022PTC217246"
        const val DEFAULT_GST = "27AALCB3069J1ZC"
        const val DEFAULT_ADDRESS = "Gat No. 17, Vijaynagar (Mhaisal), Tal. Miraj, Dist. Sangli – 416409."
        const val DEFAULT_MOBILE = "+91 7798716201"
        const val DEFAULT_EMAIL = "blackwormagritechpvtltd@gmail.com"

        private val IFSC_REGEX = Regex("^[A-Z]{4}0[A-Z0-9]{6}$")
        private val ACCT_REGEX = Regex("^\\d{9,18}$")

        fun isValidIfscCode(raw: String): Boolean {
            val clean = raw.trim().uppercase()
            return clean.isEmpty() || IFSC_REGEX.matches(clean)
        }

        fun isValidBankAccountNumber(raw: String): Boolean {
            val clean = raw.trim().filter { !it.isWhitespace() }
            return clean.isEmpty() || ACCT_REGEX.matches(clean)
        }
    }
}

data class UserProfile(
    val fullName: String = "",
    val role: String = "Owner",
    val employeeCode: String = "",
    val darkMode: Boolean = false,
    val accessLevel: String = "ADMIN",
    val loggedInUserId: String = "",
    val companyLogoPath: String = "",
    val isOwnerAdmin: Boolean = true,
    val isAuthenticated: Boolean = false,
    val isRegistered: Boolean = false,
    val hasOwnerCredentials: Boolean = false,
    val ownerLoginId: String = "",
    val ownerMobile: String = "",
    val ownerEmail: String = "",
    val ownerDob: String = "",
    val devLoginBypass: Boolean = false,
    val linkedEmail: String = "",
    val companyId: String = "",
    val companyProfile: CompanyProfileInfo = CompanyProfileInfo(),
    val allowedModuleIds: Set<String> = DashboardModule.entries.map { it.id }.toSet()
) {
    val isAdmin: Boolean
        get() = isOwnerAdmin || accessLevel.equals("ADMIN", ignoreCase = true)

    fun canAccessModule(module: DashboardModule): Boolean {
        if (isAdmin) return true
        return module.id in allowedModuleIds
    }
}

data class MonthTargetEntry(
    val sr: Int = 1,
    val monthName: String = "",
    val targetLakh: Double = 0.0,
    val achieveLakh: Double? = null,
    val collectionLakh: Double = 0.0,
    val actualCollLakh: Double? = null
) {
    val achievementPercent: Double?
        get() = if (achieveLakh != null && targetLakh > 0.0) {
            (achieveLakh / targetLakh) * 100.0
        } else null

    val collectionPercent: Double?
        get() = if (actualCollLakh != null && collectionLakh > 0.0) {
            (actualCollLakh / collectionLakh) * 100.0
        } else null
}

data class QuarterSummary(
    val label: String,
    val targetLakh: Double,
    val achieveLakh: Double,
    val hasAchieve: Boolean,
    val collectionLakh: Double,
    val actualCollLakh: Double,
    val hasActualColl: Boolean
) {
    val achievementPercent: Double?
        get() = if (hasAchieve && targetLakh > 0.0) (achieveLakh / targetLakh) * 100.0 else null

    val collectionPercent: Double?
        get() = if (hasActualColl && collectionLakh > 0.0) (actualCollLakh / collectionLakh) * 100.0 else null
}

data class TargetSheet(
    val id: String = "",
    val userId: String = "",
    val docRef: String = "BW/TS/2026-27",
    val officerName: String = "",
    val centerHq: String = "",
    val yearLabel: String = "2026-27",
    val lySaleLakh: Double = 0.0,
    val targetLakh: Double = 0.0,
    val lyOutstdLakh: Double = 0.0,
    val lyCollLakh: Double = 0.0,
    val currOutstdLakh: Double = 0.0,
    val collTargetPercent: Double = 50.0,
    val months: List<MonthTargetEntry> = defaultFiscalMonths(),
    val syncStatus: String = SyncStatusCatalog.PENDING_SYNC,
    val syncError: String = "",
    val ownerUid: String = "",
    val updatedByName: String = "",
    val isDeleted: Boolean = false,
    val syncedAtMillis: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val computedTotalTargetLakh: Double
        get() = months.sumOf { it.targetLakh }

    val computedTotalAchieveLakh: Double
        get() = months.sumOf { it.achieveLakh ?: 0.0 }

    val computedTotalCollectionLakh: Double
        get() = months.sumOf { it.collectionLakh }

    val computedTotalActualCollLakh: Double
        get() = months.sumOf { it.actualCollLakh ?: 0.0 }

    val grandAchievementPercent: Double?
        get() {
            val totalTarget = computedTotalTargetLakh
            val anyAchieve = months.any { it.achieveLakh != null }
            return if (anyAchieve && totalTarget > 0.0) {
                (computedTotalAchieveLakh / totalTarget) * 100.0
            } else null
        }

    val grandCollectionPercent: Double?
        get() {
            val totalColl = computedTotalCollectionLakh
            val anyActual = months.any { it.actualCollLakh != null }
            return if (anyActual && totalColl > 0.0) {
                (computedTotalActualCollLakh / totalColl) * 100.0
            } else null
        }

    fun quarterSummary(quarterIndex: Int): QuarterSummary {
        val start = quarterIndex * 3
        val slice = months.drop(start).take(3)
        val label = "Q${quarterIndex + 1} TOTAL"
        return QuarterSummary(
            label = label,
            targetLakh = slice.sumOf { it.targetLakh },
            achieveLakh = slice.sumOf { it.achieveLakh ?: 0.0 },
            hasAchieve = slice.any { it.achieveLakh != null },
            collectionLakh = slice.sumOf { it.collectionLakh },
            actualCollLakh = slice.sumOf { it.actualCollLakh ?: 0.0 },
            hasActualColl = slice.any { it.actualCollLakh != null }
        )
    }

    companion object {
        val FISCAL_MONTH_NAMES = listOf(
            "APRIL", "MAY", "JUNE",
            "JULY", "AUGUST", "SEPTEMBER",
            "OCTOBER", "NOVEMBER", "DECEMBER",
            "JANUARY", "FEBRUARY", "MARCH"
        )

        fun defaultFiscalMonths(): List<MonthTargetEntry> =
            FISCAL_MONTH_NAMES.mapIndexed { idx, name ->
                MonthTargetEntry(sr = idx + 1, monthName = name)
            }

        fun computeCollectionTarget(achieveLakh: Double?, collTargetPercent: Double): Double? {
            if (achieveLakh == null) return null
            val safePct = collTargetPercent.coerceIn(0.0, 100.0)
            return achieveLakh * (safePct / 100.0)
        }
    }
}
