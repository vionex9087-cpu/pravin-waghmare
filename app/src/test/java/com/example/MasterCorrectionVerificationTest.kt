package com.example

import com.example.data.CompanyProfileInfo
import com.example.data.KmAnomalyType
import com.example.data.LiveVerificationSnapshot
import com.example.data.OfficerTodoStore
import com.example.data.TravelingAnomalyVerifier
import com.example.data.TravelingDayEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MasterCorrectionVerificationTest {

    @Test
    fun travelingAnomalyVerifier_flagsGapSpikeInvalidAndDuplicate() {
        val entries = listOf(
            TravelingDayEntry(dayOfMonth = 1, date = "01/12/2026", dayName = "Tue", openingKm = 1000, closingKm = 1080),
            // Gap of +20 KM from 1080 -> 1100, and spike of 400 KM (1100 -> 1500)
            TravelingDayEntry(dayOfMonth = 2, date = "02/12/2026", dayName = "Wed", openingKm = 1100, closingKm = 1500),
            // Duplicate date + invalid range (closing < opening)
            TravelingDayEntry(dayOfMonth = 2, date = "02/12/2026", dayName = "Wed", openingKm = 1500, closingKm = 1480)
        )
        val summary = TravelingAnomalyVerifier.verify(entries)
        assertTrue(summary.needsTargetedApproval)
        assertTrue(summary.anomalies.any { it.type == KmAnomalyType.OPENING_GAP && it.differenceKm == 20 })
        assertTrue(summary.anomalies.any { it.type == KmAnomalyType.HIGH_SPIKE })
        assertTrue(summary.anomalies.any { it.type == KmAnomalyType.DUPLICATE_DATE })
        assertTrue(summary.anomalies.any { it.type == KmAnomalyType.INVALID_RANGE })
        assertEquals(1, summary.normalDaysCount)
    }

    @Test
    fun travelingAnomalyVerifier_normalContinuousMonthNeedsNoTargetedApproval() {
        val entries = listOf(
            TravelingDayEntry(dayOfMonth = 1, date = "01/12/2026", dayName = "Tue", openingKm = 1000, closingKm = 1090),
            TravelingDayEntry(dayOfMonth = 2, date = "02/12/2026", dayName = "Wed", openingKm = 1090, closingKm = 1185)
        )
        val summary = TravelingAnomalyVerifier.verify(entries)
        assertFalse(summary.needsTargetedApproval)
        assertEquals(2, summary.normalDaysCount)
        assertEquals(185, summary.totalKm)
    }

    @Test
    fun officerTodoStore_penalizesUnverifiedYesClaimsAgainstLiveRecords() {
        val allYes = OfficerTodoStore.DEFAULT_ACTIVITIES.map {
            it.copy(completed = true, remark = "Done")
        }
        val emptySnapshot = LiveVerificationSnapshot()
        val unverifiedScore = OfficerTodoStore.calculateVerifiedScore(allYes, emptySnapshot)

        val fullSnapshot = LiveVerificationSnapshot(
            hasPunchToday = true,
            collectionsCountToday = 2,
            ordersCountToday = 3,
            hasTargetActivity = true
        )
        val verifiedScore = OfficerTodoStore.calculateVerifiedScore(allYes, fullSnapshot)

        assertEquals(10, OfficerTodoStore.DEFAULT_ACTIVITIES.size)
        assertTrue(verifiedScore.totalScorePercent > unverifiedScore.totalScorePercent)
        assertEquals(100, verifiedScore.totalScorePercent)
        assertTrue(unverifiedScore.unverifiedYesCount > 0)
    }

    @Test
    fun companyBankDetails_validatesIfscAndAccountNumber() {
        assertTrue(CompanyProfileInfo.isValidIfscCode(""))
        assertTrue(CompanyProfileInfo.isValidIfscCode("SBIN0001234"))
        assertFalse(CompanyProfileInfo.isValidIfscCode("INVALID123"))
        assertFalse(CompanyProfileInfo.isValidIfscCode("SBIN1001234")) // 5th char must be 0

        assertTrue(CompanyProfileInfo.isValidBankAccountNumber(""))
        assertTrue(CompanyProfileInfo.isValidBankAccountNumber("123456789012"))
        assertFalse(CompanyProfileInfo.isValidBankAccountNumber("12345")) // too short
        assertFalse(CompanyProfileInfo.isValidBankAccountNumber("1234ABCD5678")) // non-digits
    }
}
