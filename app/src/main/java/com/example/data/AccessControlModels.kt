package com.example.data

import com.example.ui.model.DashboardModule

object DesignationCatalog {
    const val OWNER = "Owner"
    const val OTHER_OPTION = "Other / Custom Designation"

    val options: List<String> = listOf(
        "Owner",
        "Regional Manager",
        "ASM",
        "TSM",
        "Field Officer",
        "Development Officer",
        "SR Development Officer",
        "Sales Officer",
        "Sales Executive",
        "SR Sales Executive",
        "Office Staff",
        "Dispatch Officer",
        "Factory Staff",
        "Godown Incharge",
        "Admin Officer",
        "Authorised Dealer",
        OTHER_OPTION
    )

    val presetOptions: List<String> = options.filter { it != OTHER_OPTION }

    fun isPreset(value: String): Boolean =
        presetOptions.any { it.equals(value.trim(), ignoreCase = true) }

    fun isOwnerDesignation(value: String): Boolean {
        val clean = value.trim()
        return clean.equals(OWNER, ignoreCase = true) ||
            clean.equals("Owner (MD)", ignoreCase = true)
    }

    fun defaultSystemRoleFor(designation: String): String {
        val clean = designation.trim()
        return when {
            isOwnerDesignation(clean) -> "Owner (MD)"
            clean.isNotBlank() && !clean.equals(OTHER_OPTION, ignoreCase = true) -> clean
            else -> "Field Officer"
        }
    }
}

object FormDropdownCatalogs {
    val states: List<String> = listOf(
        "Andhra Pradesh (आंध्र प्रदेश)",
        "Arunachal Pradesh (अरुणाचल प्रदेश)",
        "Assam (आसाम)",
        "Bihar (बिहार)",
        "Chhattisgarh (छत्तीसगड)",
        "Goa (गोवा)",
        "Gujarat (गुजरात)",
        "Haryana (हरियाणा)",
        "Himachal Pradesh (हिमाचल प्रदेश)",
        "Jharkhand (झारखंड)",
        "Karnataka (कर्नाटक)",
        "Kerala (केरळ)",
        "Madhya Pradesh (मध्य प्रदेश)",
        "Maharashtra (महाराष्ट्र)",
        "Manipur (मणिपूर)",
        "Meghalaya (मेघालय)",
        "Mizoram (मिझोराम)",
        "Nagaland (नागालँड)",
        "Odisha (ओडिशा)",
        "Punjab (पंजाब)",
        "Rajasthan (राजस्थान)",
        "Sikkim (सिक्कीम)",
        "Tamil Nadu (तामिळनाडू)",
        "Telangana (तेलंगणा)",
        "Tripura (त्रिपुरा)",
        "Uttar Pradesh (उत्तर प्रदेश)",
        "Uttarakhand (उत्तराखंड)",
        "West Bengal (पश्चिम बंगाल)",
        "Other"
    )

    private val devanagariRegex = Regex("[\\u0900-\\u097F]")

    fun toEnglishState(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val matched = states.firstOrNull { option ->
            option != "Other" && (
                option.equals(trimmed, ignoreCase = true) ||
                    option.startsWith("$trimmed (", ignoreCase = true)
                )
        }
        if (matched != null) {
            return matched.substringBefore(" (").trim()
        }
        val openIdx = trimmed.indexOf('(')
        if (openIdx > 0 && trimmed.endsWith(")")) {
            val inside = trimmed.substring(openIdx)
            if (devanagariRegex.containsMatchIn(inside)) {
                return trimmed.substring(0, openIdx).trim()
            }
        }
        return trimmed
    }

    fun normalizeState(raw: String): String = toEnglishState(raw)

    val systemRoles: List<String> = listOf(
        "Owner (MD)",
        "Area Sales Manager",
        "Regional Manager",
        "Field Officer",
        "Development Officer",
        "SR Development Officer",
        "Sales Officer",
        "Sales Executive",
        "SR Sales Executive",
        "ASM",
        "Office Admin",
        "Dispatch Officer",
        "Factory Staff",
        "Godown Incharge",
        "Authorised Dealer",
        "Custom"
    )

    val securityChequeOptions: List<String> = listOf(
        "NO (नाही)",
        "YES (होय)"
    )

    val accountStatusOptions: List<String> = listOf(
        "ACTIVE",
        "INACTIVE"
    )

    val depositPaymentModes: List<String> = listOf(
        "Cheque",
        "Cash",
        "UPI",
        "NEFT / RTGS",
        "DD",
        "N/A",
        "Other"
    )
}

object EmployeeCodeGenerator {
    private const val START_SERIAL = 100
    private val trailingDigitsRegex = Regex("(\\d+)$")

    fun generateNextCodePair(existingUsers: List<UserFormRecord>): Pair<String, String> {
        val usedCodes = buildSet {
            existingUsers.forEach { u ->
                if (u.empCode.isNotBlank()) add(u.empCode.trim().uppercase())
                if (u.autoCodeLabel.isNotBlank()) add(u.autoCodeLabel.trim().uppercase())
            }
        }

        val maxNumber = existingUsers
            .flatMap { listOf(it.empCode, it.autoCodeLabel) }
            .mapNotNull { code ->
                trailingDigitsRegex.find(code.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()
            }
            .maxOrNull() ?: 0

        var counter = maxOf(START_SERIAL, maxNumber + 1)
        while (true) {
            val empCode = "BW-EMP-${counter.toString().padStart(3, '0')}"
            val autoLabel = "#EMP-${counter.toString().padStart(3, '0')}"
            if (empCode.uppercase() !in usedCodes && autoLabel.uppercase() !in usedCodes) {
                return empCode to autoLabel
            }
            counter++
        }
    }

    fun generateSimpleLoginId(
        fullName: String,
        empCode: String,
        existingUsers: List<UserFormRecord>
    ): String {
        val usedLogins = existingUsers
            .mapNotNull { it.loginId.trim().lowercase().takeIf { id -> id.isNotEmpty() } }
            .toSet()

        val namePrefix = fullName.trim()
            .split(Regex("\\s+"))
            .firstOrNull()
            .orEmpty()
            .filter { it.isLetter() }
            .lowercase()
            .take(8)
            .ifEmpty { "user" }

        val codeDigits = trailingDigitsRegex.find(empCode.trim())
            ?.groupValues?.getOrNull(1)
            ?.toIntOrNull()
            ?: START_SERIAL

        var suffixNum = maxOf(START_SERIAL, codeDigits)
        while (true) {
            val candidate = "$namePrefix${suffixNum.toString().padStart(2, '0')}"
            if (candidate.lowercase() !in usedLogins) {
                return candidate
            }
            suffixNum++
        }
    }
}

object AccessPermissionResolver {
    const val ALL_MARKER = "*"

    fun allAvailableModules(): List<DashboardModule> = DashboardModule.entries

    fun allModuleIds(): Set<String> = DashboardModule.entries.map { it.id }.toSet()

    fun defaultUserModuleIds(): Set<String> =
        DashboardModule.entries
            .filter { it != DashboardModule.USER_FORM }
            .map { it.id }
            .toSet()

    fun resolveAllowedModuleIds(record: UserFormRecord): Set<String> {
        val currentIds = allModuleIds()
        if (record.isOwnerAdmin || DesignationCatalog.isOwnerDesignation(record.designation)) {
            return currentIds
        }
        val raw = record.allowedModuleIds.trim()
        if (raw == ALL_MARKER) {
            return currentIds
        }
        if (raw.isNotEmpty()) {
            return raw.split(',')
                .map { it.trim() }
                .filter { it in currentIds }
                .toSet()
        }
        // Fallback for pre-existing legacy rows created before granular permissions
        return when (record.accessMode.trim().uppercase()) {
            "ALL MODULES" -> currentIds
            "SALES & TARGETS" -> setOf(
                DashboardModule.TARGET_SHEET.id,
                DashboardModule.ORDERS.id,
                DashboardModule.COLLECTIONS.id,
                DashboardModule.OUTSTANDING.id,
                DashboardModule.PRICE_LIST.id,
                DashboardModule.DEALER_MANAGEMENT.id,
                DashboardModule.TRAVELING.id,
                DashboardModule.SCHEMES.id,
                DashboardModule.REPORTS.id,
                DashboardModule.SETTINGS.id
            ).intersect(currentIds)
            "LIMITED ACCESS" -> setOf(
                DashboardModule.TARGET_SHEET.id,
                DashboardModule.TRAVELING.id,
                DashboardModule.SETTINGS.id
            ).intersect(currentIds)
            else -> defaultUserModuleIds()
        }
    }

    fun serializeModuleIds(selectedIds: Set<String>): String {
        val validCurrent = allModuleIds()
        val normalized = selectedIds.intersect(validCurrent)
        if (normalized.isEmpty()) return "NONE"
        if (normalized.size == validCurrent.size) return ALL_MARKER
        return DashboardModule.entries
            .map { it.id }
            .filter { it in normalized }
            .joinToString(",")
    }

    fun parseSerializedModuleIds(raw: String): Set<String> {
        val currentIds = allModuleIds()
        val trimmed = raw.trim()
        return when {
            trimmed == ALL_MARKER -> currentIds
            trimmed.equals("NONE", ignoreCase = true) || trimmed.isEmpty() -> emptySet()
            else -> trimmed.split(',').map { it.trim() }.filter { it in currentIds }.toSet()
        }
    }

    fun formatAccessSummary(selectedIds: Set<String>, isOwner: Boolean = false): String {
        val total = DashboardModule.entries.size
        if (isOwner) return "ALL $total MODULES (OWNER)"
        val activeCount = selectedIds.intersect(allModuleIds()).size
        return when (activeCount) {
            0 -> "NO MODULES"
            total -> "ALL $total MODULES"
            else -> "$activeCount / $total MODULES"
        }
    }
}

object DealerCodeGenerator {
    private const val START_SERIAL = 100

    fun generateNextSerialCode(existingDealers: List<DealerFormRecord>): String {
        val usedCodes = existingDealers
            .mapNotNull { it.dealerCode.trim().takeIf { code -> code.isNotEmpty() } }
            .toSet()
        val maxNum = existingDealers
            .mapNotNull { it.dealerCode.trim().toIntOrNull() }
            .maxOrNull()
        var candidate = if (maxNum == null) START_SERIAL else maxOf(START_SERIAL, maxNum + 1)
        while (candidate.toString() in usedCodes) {
            candidate++
        }
        return candidate.toString()
    }
}
