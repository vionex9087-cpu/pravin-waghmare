package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import com.example.data.DailyPunchLogRecord
import com.example.data.DailyWorkPolicy
import com.example.data.DealerFormRecord
import com.example.data.OutstandingDealerMatcher
import com.example.data.OutstandingItemRecord
import com.example.data.ProfileUpdateRequest
import com.example.data.PunchApprovalStatus
import com.example.data.UserFormRecord
import com.example.data.UserProfile
import com.example.ui.model.DashboardModule
import com.example.ui.screens.DailyPunchAndApprovalsDialog
import com.example.ui.screens.DailyPunchFocusMode
import com.example.ui.screens.DashboardScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProfileAndOutstandingEnhancementsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun outstandingDealerMatcher_scopesNonAdminToManagedDealers_andAdminSeesAll() {
        val managed = listOf(
            DealerFormRecord(
                id = "d1",
                userId = "u_fo1",
                dealerCode = "037",
                firmName = "A S Agro Agency",
                proprietorName = "Anil Shinde",
                contact = "9876543210"
            ),
            DealerFormRecord(
                id = "d2",
                userId = "u_fo1",
                dealerCode = "052",
                firmName = "Krushi Kendra",
                proprietorName = "Ramesh Joshi",
                contact = "9123456789"
            )
        )
        val adminUploaded = listOf(
            OutstandingItemRecord(id = "o1", userId = "admin", dealerName = "A S Agro Agency", mobileNumber = "9999999999", outstandingAmount = 15000.0),
            OutstandingItemRecord(id = "o2", userId = "admin", dealerName = "Different Name", mobileNumber = "+91 9123456789", outstandingAmount = 22000.0),
            OutstandingItemRecord(id = "o3", userId = "admin", dealerName = "052 - Branch Shop", mobileNumber = "8888888888", outstandingAmount = 8000.0),
            OutstandingItemRecord(id = "o4", userId = "admin", dealerName = "Other Officer Shop", mobileNumber = "7777777777", outstandingAmount = 40000.0),
            OutstandingItemRecord(id = "o5", userId = "u_fo1", dealerName = "Direct Tag Shop", mobileNumber = "6666666666", outstandingAmount = 5000.0)
        )
        val officer = UserProfile(
            loggedInUserId = "u_fo1",
            fullName = "Mahesh Patil",
            role = "Field Officer",
            isOwnerAdmin = false,
            accessLevel = "USER"
        )
        val admin = officer.copy(loggedInUserId = "admin", isOwnerAdmin = true, accessLevel = "ADMIN", role = "Owner")

        val officerRows = OutstandingDealerMatcher.filterForUser(adminUploaded, managed, officer)
        assertEquals(listOf("o1", "o2", "o3", "o5"), officerRows.map { it.id })

        val adminRows = OutstandingDealerMatcher.filterForUser(adminUploaded, emptyList(), admin)
        assertEquals(5, adminRows.size)
    }

    @Test
    fun profileUpdateRequest_applyToPreservesLoginAndAccessFields() {
        val original = UserFormRecord(
            id = "u_fo1",
            fullName = "Mahesh Patil",
            mobileNo = "9000000001",
            emailId = "old@example.com",
            villageCity = "Miraj",
            district = "Sangli",
            loginId = "mahesh01",
            password = "SecretPassword123",
            systemRole = "USER",
            accessMode = "CUSTOM",
            allowedModuleIds = "orders,traveling",
            designation = "Field Officer",
            isOwnerAdmin = false,
            accountStatus = "ACTIVE"
        )
        val req = ProfileUpdateRequest(
            userId = "u_fo1",
            requesterName = "Mahesh Patil",
            fullName = "Mahesh B. Patil",
            mobileNo = "9876543210",
            emailId = "new@example.com",
            villageCity = "Sangli",
            district = "Sangli",
            bankName = "SBI",
            accountNo = "1234567890",
            ifscCode = "sbin0001234"
        )
        val updated = req.applyTo(original)
        // Updated personal/bank fields
        assertEquals("Mahesh B. Patil", updated.fullName)
        assertEquals("9876543210", updated.mobileNo)
        assertEquals("new@example.com", updated.emailId)
        assertEquals("Sangli", updated.villageCity)
        assertEquals("SBI", updated.bankName)
        assertEquals("1234567890", updated.accountNo)
        assertEquals("SBIN0001234", updated.ifscCode)
        // Preserved login & access fields
        assertEquals("mahesh01", updated.loginId)
        assertEquals("SecretPassword123", updated.password)
        assertEquals("USER", updated.systemRole)
        assertEquals("CUSTOM", updated.accessMode)
        assertEquals("orders,traveling", updated.allowedModuleIds)
        assertEquals("Field Officer", updated.designation)
        assertEquals(false, updated.isOwnerAdmin)
        assertEquals("ACTIVE", updated.accountStatus)
    }

    @Test
    fun dashboard_swapsPunchInTileToPunchOutAfterOpeningKmRecorded() {
        val todayKey = DailyWorkPolicy.computeDateKey(System.currentTimeMillis())
        val officer = UserProfile(
            loggedInUserId = "u_fo1",
            fullName = "Mahesh Patil",
            role = "Sales Officer",
            isOwnerAdmin = false,
            accessLevel = "USER",
            allowedModuleIds = DashboardModule.entries.map { it.id }.toSet()
        )
        val todayLog = DailyPunchLogRecord(
            id = "log_today",
            userId = "u_fo1",
            officerName = "Mahesh Patil",
            workDateKey = todayKey,
            openingKm = 12450,
            closingKm = 0,
            status = PunchApprovalStatus.OPEN
        )
        composeRule.setContent {
            MaterialTheme {
                DashboardScreen(
                    userProfile = officer,
                    dailyPunchLogs = listOf(todayLog),
                    onModuleClick = {},
                    onSelectBottomTab = {},
                    onUserBannerClick = {},
                    onNotificationsClick = {}
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodes(hasTestTag("tile_punch_in")).fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("dashboard_grid").performScrollToNode(hasTestTag("tile_punch_out"))
        composeRule.onNodeWithTag("tile_punch_out").assertIsDisplayed()
    }

    @Test
    fun punchOutMode_hidesAllOpeningPunchInDetails() {
        val todayKey = DailyWorkPolicy.computeDateKey(System.currentTimeMillis())
        val officer = UserProfile(
            loggedInUserId = "u_fo1",
            fullName = "Mahesh Patil",
            role = "Sales Officer",
            isOwnerAdmin = false,
            accessLevel = "USER"
        )
        val todayLog = DailyPunchLogRecord(
            id = "log_today_open",
            userId = "u_fo1",
            officerName = "Mahesh Patil",
            workDateKey = todayKey,
            openingKm = 12450,
            closingKm = 0,
            status = PunchApprovalStatus.OPEN
        )
        composeRule.setContent {
            MaterialTheme {
                DailyPunchAndApprovalsDialog(
                    userProfile = officer,
                    punchLogs = listOf(todayLog),
                    approvalHistory = emptyList(),
                    onPunchIn = { _, _, _, _, _, _ -> },
                    onPunchOut = { _, _, _, _, _, _, _, _, _, _ -> },
                    onReviewLog = { _, _, _, _ -> },
                    onDismiss = {},
                    focusMode = DailyPunchFocusMode.PUNCH_OUT
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodes(hasTestTag("dp_opening_punched_summary")).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodes(hasTestTag("dp_opening_km_input")).fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("dp_closing_km_input").assertIsDisplayed()
        composeRule.onNodeWithText("Punch Out — Closing KM", useUnmergedTree = true).assertIsDisplayed()
        assertTrue(composeRule.onAllNodes(hasTestTag("dp_punch_out_button")).fetchSemanticsNodes().isNotEmpty())
    }
}
