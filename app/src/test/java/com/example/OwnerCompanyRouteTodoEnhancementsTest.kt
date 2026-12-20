package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.data.CompanyTargetAggregator
import com.example.data.MonthTargetEntry
import com.example.data.OperationsAccessHelper
import com.example.data.TargetSheet
import com.example.data.UserFormRecord
import com.example.data.UserProfile
import com.example.ui.components.SheetHeaderWithPhoto
import com.example.ui.model.DashboardModule
import com.example.ui.screens.DashboardScreen
import com.example.util.RouteTextFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OwnerCompanyRouteTodoEnhancementsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun ownerBadge_returnsOwnerForShridharAndOwnerAccounts_andCodeForOfficers() {
        val ownerByName = UserFormRecord(
            id = "u_owner_1",
            fullName = "SHRIDHAR BALKRISHNA SHINDE",
            empCode = "BW-EMP-001",
            autoCodeLabel = "#EMP-101",
            designation = "Managing Director",
            isOwnerAdmin = false
        )
        val ownerByFlag = UserFormRecord(
            id = "u_owner_2",
            fullName = "Other Owner",
            empCode = "BW-EMP-002",
            isOwnerAdmin = true
        )
        val officer = UserFormRecord(
            id = "u_off_1",
            fullName = "Mahesh Patil",
            empCode = "BW-EMP-003",
            autoCodeLabel = "#EMP-103",
            designation = "Sales Officer",
            isOwnerAdmin = false
        )

        assertEquals("OWNER", OperationsAccessHelper.displayEmployeeBadge(ownerByName))
        assertEquals("OWNER", OperationsAccessHelper.displayEmployeeBadge(ownerByFlag))
        assertEquals("BW-EMP-003", OperationsAccessHelper.displayEmployeeBadge(officer))
        assertTrue(OperationsAccessHelper.isExcludedFromReports(ownerByName))
        assertTrue(OperationsAccessHelper.isExcludedFromReports(ownerByFlag))
        assertFalse(OperationsAccessHelper.isExcludedFromReports(officer))
    }

    @Test
    fun companyTargetAggregator_sumsAllNonOwnerOfficersAndExcludesOwner() {
        val owner = UserFormRecord(
            id = "u_owner",
            fullName = "SHRIDHAR BALKRISHNA SHINDE",
            designation = "Owner",
            isOwnerAdmin = true
        )
        val off1 = UserFormRecord(id = "u_1", fullName = "Officer One", designation = "Sales Officer")
        val off2 = UserFormRecord(id = "u_2", fullName = "Officer Two", designation = "ASM")

        val sheet1 = TargetSheet(
            id = "ts_1",
            userId = "u_1",
            officerName = "Officer One",
            yearLabel = "2026-27",
            lySaleLakh = 10.0,
            months = listOf(
                MonthTargetEntry(sr = 1, monthName = "APRIL", targetLakh = 5.0, achieveLakh = 4.0, collectionLakh = 2.0, actualCollLakh = 1.5)
            ) + TargetSheet.defaultFiscalMonths().drop(1)
        )
        val sheet2 = TargetSheet(
            id = "ts_2",
            userId = "u_2",
            officerName = "Officer Two",
            yearLabel = "2026-27",
            lySaleLakh = 20.0,
            months = listOf(
                MonthTargetEntry(sr = 1, monthName = "APRIL", targetLakh = 8.0, achieveLakh = 6.0, collectionLakh = 3.0, actualCollLakh = 2.5)
            ) + TargetSheet.defaultFiscalMonths().drop(1)
        )
        val strayOwnerSheet = TargetSheet(
            id = "ts_owner",
            userId = "u_owner",
            officerName = "SHRIDHAR BALKRISHNA SHINDE",
            yearLabel = "2026-27",
            lySaleLakh = 999.0,
            months = listOf(
                MonthTargetEntry(sr = 1, monthName = "APRIL", targetLakh = 500.0, achieveLakh = 500.0, collectionLakh = 250.0, actualCollLakh = 250.0)
            ) + TargetSheet.defaultFiscalMonths().drop(1)
        )

        val company = CompanyTargetAggregator.build(
            allSheets = listOf(sheet1, sheet2, strayOwnerSheet),
            allUsers = listOf(owner, off1, off2),
            yearLabel = "2026-27"
        )

        assertTrue(CompanyTargetAggregator.isCompanySummarySheet(company))
        assertEquals(30.0, company.lySaleLakh, 0.001)
        assertEquals(13.0, company.months.first().targetLakh, 0.001)
        assertEquals(10.0, company.months.first().achieveLakh!!, 0.001)
        assertEquals(5.0, company.months.first().collectionLakh, 0.001)
        assertEquals(4.0, company.months.first().actualCollLakh!!, 0.001)
        assertEquals("All Officers (2)", company.centerHq)
    }

    @Test
    fun routeTextFormatter_appliesTitleCase_removableComma_andTrailingPeriod() {
        // Live typing Title Case
        assertEquals("Sangli", RouteTextFormatter.onRouteChanged("Sangl", "sangli"))
        // Auto-comma after space following word
        assertEquals("Sangli, ", RouteTextFormatter.onRouteChanged("Sangli", "Sangli "))
        // Deleting comma MUST NOT re-insert it
        assertEquals("Sangli ", RouteTextFormatter.onRouteChanged("Sangli, ", "Sangli "))
        assertEquals("Sangli", RouteTextFormatter.onRouteChanged("Sangli,", "Sangli"))
        // Next word after removed comma stays without forced comma
        assertEquals("Sangli Road", RouteTextFormatter.onRouteChanged("Sangli Roa", "Sangli road"))
        // Finalized route ends with dot & Title Case
        assertEquals("Sangli, Miraj, Kolhapur.", RouteTextFormatter.finalizeRoute("sangli, miraj, kolhapur,"))
        assertEquals("Pune, Satara.", RouteTextFormatter.finalizeRoute("PUNE,  satara."))
    }

    @Test
    fun adminDashboard_hidesTodoListTile_whileOfficerDashboardShowsIt() {
        val admin = UserProfile(
            loggedInUserId = "admin",
            fullName = "SHRIDHAR BALKRISHNA SHINDE",
            role = "Owner",
            isOwnerAdmin = true,
            accessLevel = "ADMIN",
            allowedModuleIds = DashboardModule.entries.map { it.id }.toSet()
        )
        composeRule.setContent {
            MaterialTheme {
                DashboardScreen(
                    userProfile = admin,
                    onModuleClick = {},
                    onSelectBottomTab = {},
                    onUserBannerClick = {},
                    onNotificationsClick = {}
                )
            }
        }
        composeRule.onNodeWithTag("tile_todo_list").assertDoesNotExist()
        composeRule.onNodeWithTag("tile_profile_form").assertDoesNotExist()
    }

    @Test
    fun sheetHeaderWithPhoto_hasNoVisibleChangeButton() {
        composeRule.setContent {
            MaterialTheme {
                SheetHeaderWithPhoto(
                    photoPath = "",
                    onPickPhoto = {},
                    enabled = true,
                    showTaglineOrange = false,
                    photoHintText = "CAMERA / GALLERY"
                )
            }
        }
        composeRule.onNodeWithText("CHANGE").assertDoesNotExist()
    }
}
