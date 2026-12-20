package com.example.data

import java.util.Locale

/**
 * Filters Admin-uploaded Outstanding rows so non-admin users see ONLY rows
 * linked to dealers present in their own Dealer Management (or rows tagged to them).
 */
object OutstandingDealerMatcher {

    fun normalizeName(raw: String): String =
        raw.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    fun normalizePhoneLast10(raw: String): String =
        raw.filter { it.isDigit() }.takeLast(10).takeIf { it.length >= 10 }.orEmpty()

    fun filterForUser(
        allItems: List<OutstandingItemRecord>,
        managedDealers: List<DealerFormRecord>,
        userProfile: UserProfile
    ): List<OutstandingItemRecord> {
        if (userProfile.isAdmin) return allItems

        val dealerCodes = managedDealers
            .map { it.dealerCode.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() && it != "100" }
            .toSet()

        val dealerNames = managedDealers.flatMap { dealer ->
            listOf(dealer.firmName, dealer.proprietorName)
                .map { normalizeName(it) }
                .filter { it.isNotEmpty() }
        }.toSet()

        val dealerPhones = managedDealers.flatMap { dealer ->
            listOf(dealer.contact, dealer.responsibleContact)
                .map { normalizePhoneLast10(it) }
                .filter { it.isNotEmpty() }
        }.toSet()

        val loggedInId = userProfile.loggedInUserId.trim()
        val loggedInName = normalizeName(userProfile.fullName)

        return allItems.filter { item ->
            val directOwner = (loggedInId.isNotEmpty() && item.userId.trim() == loggedInId) ||
                (loggedInName.isNotEmpty() && normalizeName(item.updatedByName) == loggedInName)
            if (directOwner) return@filter true

            if (managedDealers.isEmpty()) return@filter false

            val itemPhone = normalizePhoneLast10(item.mobileNumber)
            if (itemPhone.isNotEmpty() && itemPhone in dealerPhones) return@filter true

            val itemNameNorm = normalizeName(item.dealerName)
            if (itemNameNorm.isNotEmpty() && itemNameNorm in dealerNames) return@filter true

            // Also match if dealer name embeds the managed dealer code token or full firm name
            if (itemNameNorm.isNotEmpty()) {
                val matchesFirmSubstring = dealerNames.any { firm ->
                    firm.length >= 4 && (itemNameNorm.contains(firm) || firm.contains(itemNameNorm))
                }
                if (matchesFirmSubstring) return@filter true

                val itemTokens = itemNameNorm.split(" ").filter { it.isNotBlank() }.toSet()
                if (dealerCodes.any { code -> code in itemTokens }) return@filter true
            }
            false
        }
    }
}
