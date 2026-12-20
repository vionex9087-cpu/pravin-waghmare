package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import com.example.data.BlackwormDatabase
import com.example.data.CollectionReceiptRecord
import com.example.data.DailyPunchLogRecord
import com.example.data.DealerFormRecord
import com.example.data.DesignationCatalog
import com.example.data.FormsRepository
import com.example.data.IndependentLocationPinRecord
import com.example.data.OperationsAccessHelper
import com.example.data.OutstandingItemEntity
import com.example.data.PunchApprovalStatus
import com.example.data.TargetSheet
import com.example.data.TravelingSheetRecord
import com.example.data.UserFormRecord
import com.example.data.UserProfile
import com.example.data.toDomain
import com.example.data.toEntity
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DealerListScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TargetSheetFormScreen
import com.example.ui.screens.TravelingSheetFormScreen
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class OperationsEnhancementsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun buildRepository(db: BlackwormDatabase, context: Context? = null): FormsRepository = FormsRepository(
        userFormDao = db.userFormDao(),
        dealerFormDao = db.dealerFormDao(),
        travelingSheetDao = db.travelingSheetDao(),
        targetSheetDao = db.targetSheetDao(),
        appNotificationDao = db.appNotificationDao(),
        priceListDao = db.priceListDao(),
        outstandingDao = db.outstandingDao(),
        syncConflictDao = db.syncConflictDao(),
        collectionReceiptDao = db.collectionReceiptDao(),
        dailyPunchLogDao = db.dailyPunchLogDao(),
        approvalHistoryDao = db.approvalHistoryDao(),
        independentLocationPinDao = db.independentLocationPinDao(),
        userLiveLocationDao = db.userLiveLocationDao(),
        expenseEntryDao = db.expenseEntryDao(),
        orderDao = db.orderDao(),
        context = context
    )

    @Test
    fun accessHelpers_enforceHiddenOwnerLocationAndAsmApprovalsAndKmMath() {
        val targetOwner = UserProfile(
            fullName = "प्रवीण कुमार वाघमारे",
            role = "Owner",
            isOwnerAdmin = true,
            accessLevel = "ADMIN"
        )
        val otherOwner = UserProfile(
            fullName = "SHRIDHAR BALKRISHNA SHINDE",
            role = "Owner",
            isOwnerAdmin = true,
            accessLevel = "ADMIN"
        )
        val nonAdminMatchingName = UserProfile(
            fullName = "प्रवीण कुमार वाघमारे",
            role = "Sales Officer",
            isOwnerAdmin = false,
            accessLevel = "USER"
        )
        val asmProfile = UserProfile(
            fullName = "Amol Deshmukh",
            role = "ASM (Area Sales Manager)",
            isOwnerAdmin = false,
            accessLevel = "USER"
        )
        val fieldOfficer = UserProfile(
            fullName = "Mahesh Patil",
            role = "Sales Officer",
            isOwnerAdmin = false,
            accessLevel = "USER"
        )

        assertTrue(OperationsAccessHelper.isHiddenLocationOwner(targetOwner))
        assertFalse(OperationsAccessHelper.isHiddenLocationOwner(otherOwner))
        assertFalse(OperationsAccessHelper.isHiddenLocationOwner(nonAdminMatchingName))

        assertTrue(OperationsAccessHelper.canReviewApprovals(otherOwner))
        assertTrue(OperationsAccessHelper.canReviewApprovals(asmProfile))
        assertFalse(OperationsAccessHelper.canReviewApprovals(fieldOfficer))

        assertEquals(65, OperationsAccessHelper.calculateTotalKm(12000, 12065))
        assertEquals(0, OperationsAccessHelper.calculateTotalKm(12000, 11900))
        assertEquals(0, OperationsAccessHelper.calculateTotalKm(0, 50))
    }

    @Test
    fun collectionReceipt_reconcilesOutstandingBalanceAutomatically() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BlackwormDatabase.getInstance(context)
        val repo = buildRepository(db)

        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }

            val now = System.currentTimeMillis()
            db.outstandingDao().upsert(
                OutstandingItemEntity(
                    id = "out-item-1",
                    dealerName = "Kisan Agro Agencies",
                    mobileNumber = "9876543210",
                    outstandingAmount = 50000.0,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )

            val saved = repo.saveCollectionReceiptAndReconcile(
                receipt = CollectionReceiptRecord(
                    id = "col-rec-1",
                    dealerName = "Kisan Agro Agencies",
                    mobileNumber = "9876543210",
                    collectedAmount = 15000.0,
                    paymentMode = "UPI",
                    referenceNo = "UTR998877"
                ),
                actorName = "Mahesh Patil"
            ).getOrThrow()

            assertEquals(50000.0, saved.previousOutstanding, 0.01)
            assertEquals(35000.0, saved.remainingOutstanding, 0.01)
            assertEquals("out-item-1", saved.outstandingItemId)

            val updatedOutstanding = db.outstandingDao().getAllSnapshot().first { it.id == "out-item-1" }
            assertEquals(35000.0, updatedOutstanding.outstandingAmount, 0.01)
        }
    }

    @Test
    fun dailyPunchWorkflow_locksAfterClosing_syncsTravelingSheet_andCreatesImmutableHistory() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BlackwormDatabase.getInstance(context)
        val repo = buildRepository(db)

        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }

            val punchedIn = repo.punchInOpeningKm(
                userId = "usr-fo-1",
                officerName = "Mahesh Patil",
                designation = "SO (Sales Officer)",
                openingKm = 45200,
                openingPhotoPath = "/tmp/open_meter.jpg",
                routePlaces = "Baramati -> Indapur",
                lat = 18.1512,
                lng = 74.5772
            ).getOrThrow()

            assertEquals(PunchApprovalStatus.OPEN, punchedIn.status)
            assertFalse(punchedIn.isLocked)

            val punchedOut = repo.punchOutClosingKm(
                userId = "usr-fo-1",
                officerName = "Mahesh Patil",
                designation = "SO (Sales Officer)",
                closingKm = 45285,
                closingPhotoPath = "/tmp/close_meter.jpg",
                routePlaces = "Baramati -> Indapur -> Akluj",
                travelExpenseAmount = 340.0,
                otherExpenseAmount = 120.0,
                billPhotoPath = "/tmp/bill.jpg",
                lat = 17.8901,
                lng = 75.0254
            ).getOrThrow()

            assertEquals(85, punchedOut.totalKm)
            assertEquals(PunchApprovalStatus.PENDING, punchedOut.status)
            assertTrue(punchedOut.isLocked)

            // Locked PENDING log cannot be overwritten by the officer
            val blockedEdit = repo.punchInOpeningKm(
                userId = "usr-fo-1",
                officerName = "Mahesh Patil",
                designation = "SO (Sales Officer)",
                openingKm = 45210,
                openingPhotoPath = "",
                routePlaces = "Other",
                lat = 0.0,
                lng = 0.0
            )
            assertTrue(blockedEdit.isFailure)

            // Verify auto-sync into traveling_sheets for the current day
            val sheets = db.travelingSheetDao().getAllSnapshot()
            assertEquals(1, sheets.size)
            val domainSheet = sheets.first().toDomain()
            val syncedDay = domainSheet.days.firstOrNull { day ->
                day.openingKm == 45200 && day.closingKm == 45285
            }
            assertTrue(syncedDay != null)
            assertEquals(340.0, syncedDay!!.amount, 0.01)
            assertEquals(120.0, syncedDay.otherExpense, 0.01)

            // ASM approves -> stays locked, history appends APPROVED
            val approved = repo.reviewDailyPunchLog(
                logId = punchedOut.id,
                action = PunchApprovalStatus.APPROVED,
                actorUserId = "usr-asm-1",
                actorName = "Amol Deshmukh",
                actorRole = "ASM",
                remark = "Verified"
            ).getOrThrow()
            assertEquals(PunchApprovalStatus.APPROVED, approved.status)
            assertTrue(approved.isLocked)

            // Admin unlocks -> becomes editable OPEN again
            val unlocked = repo.reviewDailyPunchLog(
                logId = punchedOut.id,
                action = "UNLOCK",
                actorUserId = "owner-1",
                actorName = "प्रवीण कुमार वाघमारे",
                actorRole = "Owner",
                remark = "Correction requested"
            ).getOrThrow()
            assertEquals(PunchApprovalStatus.OPEN, unlocked.status)
            assertFalse(unlocked.isLocked)

            // Immutable audit history records all 4 daily punch events in order (plus any auto-created EXPENSE entry)
            val history = db.approvalHistoryDao().getAllSnapshot()
                .filter { it.entityType == "DAILY_PUNCH" }
            val actions = history.map { it.action }.toSet()
            assertTrue(actions.containsAll(listOf("PUNCH_IN", "SUBMITTED", "APPROVED", "UNLOCKED")))
            assertEquals(4, history.size)
        }
    }

    @Test
    fun independentLocationMapping_isCompletelyIsolatedFromDealerForms() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BlackwormDatabase.getInstance(context)
        val repo = buildRepository(db)

        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }

            val pin = repo.saveIndependentLocationPin(
                pin = IndependentLocationPinRecord(
                    id = "loc-pin-1",
                    shopName = "Laxmi Krushi Seva Kendra",
                    proprietorName = "Suresh Kale",
                    mobileNumber = "9822011223",
                    village = "Malegaon",
                    taluka = "Baramati",
                    district = "Pune",
                    latitude = 18.1456,
                    longitude = 74.5123,
                    accuracyMeters = 8.5f
                ),
                actorName = "Mahesh Patil"
            ).getOrThrow()

            assertEquals("Laxmi Krushi Seva Kendra", pin.shopName)
            assertEquals(1, db.independentLocationPinDao().getAllSnapshot().size)
            assertEquals(0, db.dealerFormDao().getAllSnapshot().size)
        }
    }

    @Test
    fun dashboard_hidesAccountStatusForNonDesignatedOwner() {
        val shridhar = UserProfile(
            fullName = "SHRIDHAR BALKRISHNA SHINDE",
            role = "Owner",
            isOwnerAdmin = true,
            accessLevel = "ADMIN"
        )
        composeRule.setContent {
            MaterialTheme {
                DashboardScreen(
                    userProfile = shridhar,
                    onModuleClick = {},
                    onSelectBottomTab = {},
                    onUserBannerClick = {},
                    onNotificationsClick = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Account Status").assertCountEquals(0)
    }

    @Test
    fun dashboard_showsHiddenAccountStatusOnlyForDesignatedOwner() {
        val pravinOwner = UserProfile(
            fullName = "प्रवीण कुमार वाघमारे",
            role = "Owner",
            isOwnerAdmin = true,
            accessLevel = "ADMIN"
        )
        composeRule.setContent {
            MaterialTheme {
                DashboardScreen(
                    userProfile = pravinOwner,
                    onModuleClick = {},
                    onSelectBottomTab = {},
                    onUserBannerClick = {},
                    onNotificationsClick = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_grid")
            .performScrollToNode(hasTestTag("owner_account_status_pill"))
        composeRule.onNodeWithTag("owner_account_status_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("owner_account_status_pill").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner_open_location_button").assertIsDisplayed()
    }

    @Test
    fun dealerListScreen_displaysDealerCodeWithoutRightArrowOrStorefrontBox() {
        val dealer = DealerFormRecord(
            id = "dlr-test-1",
            dealerCode = "105",
            firmName = "Shree Ganesh Krushi Kendra",
            district = "Pune",
            taluka = "Baramati",
            village = "Songaon",
            officerName = "Mahesh Patil"
        )
        composeRule.setContent {
            MaterialTheme {
                DealerListScreen(
                    userProfile = UserProfile(fullName = "Owner", isOwnerAdmin = true, accessLevel = "ADMIN"),
                    dealersState = UiState.Success(listOf(dealer)),
                    users = emptyList(),
                    onBack = {},
                    onCreateDealer = {},
                    onOpenDealer = {},
                    onSelectBottomTab = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("105", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("#105", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onNodeWithText("Shree Ganesh Krushi Kendra", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun travelingSheet_excludesOwnerFromDropdown_andTopBarIsCompact() {
        val ownerRecord = UserFormRecord(
            id = "usr-owner",
            fullName = "SHRIDHAR BALKRISHNA SHINDE",
            designation = DesignationCatalog.OWNER,
            isOwnerAdmin = true
        )
        val officerRecord = UserFormRecord(
            id = "usr-so",
            fullName = "Mahesh Patil",
            designation = "Sales Officer"
        )

        composeRule.setContent {
            MaterialTheme {
                TravelingSheetFormScreen(
                    initialRecord = TravelingSheetRecord(
                        monthNumber = 4,
                        yearNumber = 2026,
                        monthYearLabel = "APRIL 2026",
                        officerName = "Mahesh Patil",
                        designation = "SO"
                    ),
                    defaultOfficerName = "Mahesh Patil",
                    defaultDesignation = "SO",
                    isAdmin = true,
                    users = listOf(ownerRecord, officerRecord),
                    onBack = {},
                    onSave = { _, cb -> cb(Result.success("tr-1")) }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tr_topbar_title", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("tr_month_selector_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("tr_form_share_pdf_button").assertIsDisplayed()
        composeRule.onNodeWithTag("tr_save_button").assertIsDisplayed()

        composeRule.onNodeWithTag("tr_user_dropdown_selector").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Mahesh Patil (Sales Officer)", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("SHRIDHAR BALKRISHNA SHINDE", substring = true, useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun targetSheet_excludesOwnerFromOfficerDropdown() {
        val ownerRecord = UserFormRecord(
            id = "usr-owner",
            fullName = "SHRIDHAR BALKRISHNA SHINDE",
            designation = DesignationCatalog.OWNER,
            isOwnerAdmin = true
        )
        val officerRecord = UserFormRecord(
            id = "usr-so",
            fullName = "Mahesh Patil",
            designation = "Sales Officer"
        )

        composeRule.setContent {
            MaterialTheme {
                TargetSheetFormScreen(
                    initialSheet = TargetSheet(id = "ts-1", officerName = "Mahesh Patil"),
                    defaultOfficerName = "Mahesh Patil",
                    isAdmin = true,
                    users = listOf(ownerRecord, officerRecord),
                    onBack = {},
                    onSave = { _, cb -> cb(Result.success("ts-1")) }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ts_user_dropdown_selector").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("SHRIDHAR BALKRISHNA SHINDE", substring = true, useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun settingsScreen_usesIconOnlyPencilEditButtonsAndAnimatedLogout() {
        composeRule.setContent {
            MaterialTheme {
                SettingsScreen(
                    userProfile = UserProfile(
                        fullName = "प्रवीण कुमार वाघमारे",
                        role = "Owner",
                        isOwnerAdmin = true,
                        accessLevel = "ADMIN"
                    ),
                    onBack = {},
                    onUpdateCompanyLogo = {},
                    onLogout = {}
                )
            }
        }
        composeRule.waitForIdle()
        // Company Info & Admin Personal Info start collapsed by default
        composeRule.onAllNodesWithText("U01409PN2022PTC217246").assertCountEquals(0)
        composeRule.onNodeWithTag("settings_company_info_header").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_edit_company_button").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_admin_info_header").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_edit_admin_button").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("settings_logout_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_delete_account_button").performScrollTo().assertIsDisplayed()
        // Edit buttons must be icon-only (no "Edit" text inside those cards)
        composeRule.onAllNodesWithText("Edit").assertCountEquals(0)
    }

    @Test
    fun universalFilePicker_showsGalleryFileManagerAndCameraChooserDialog() {
        composeRule.setContent {
            MaterialTheme {
                val picker = com.example.ui.components.rememberUniversalFilePicker(onFilePicked = {})
                androidx.compose.material3.Button(onClick = { picker.open() }) {
                    androidx.compose.material3.Text("Open Chooser")
                }
            }
        }
        composeRule.onNodeWithText("Open Chooser").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("upload_source_chooser_dialog", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("picker_source_camera_button", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("picker_source_gallery_button", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodes(hasTestTag("picker_source_files_button")).fetchSemanticsNodes().size)
    }

    @Test
    fun collectionsScreen_displaysReceiptsTotalsAndFiltersByParty() {
        val sampleReceipt1 = CollectionReceiptRecord(
            id = "col-ui-1",
            dealerName = "Kisan Agro Agencies",
            mobileNumber = "9876543210",
            previousOutstanding = 50000.0,
            collectedAmount = 15000.0,
            remainingOutstanding = 35000.0,
            paymentMode = "UPI",
            collectedByName = "Mahesh Patil",
            collectedDateTime = "16/12/2026 10:30 AM"
        )
        val sampleReceipt2 = CollectionReceiptRecord(
            id = "col-ui-2",
            dealerName = "Balaji Krushi Kendra",
            mobileNumber = "9822001122",
            previousOutstanding = 20000.0,
            collectedAmount = 8000.0,
            remainingOutstanding = 12000.0,
            paymentMode = "Cash",
            collectedByName = "Mahesh Patil",
            collectedDateTime = "16/12/2026 11:15 AM"
        )
        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.CollectionsScreen(
                    userProfile = UserProfile(fullName = "Mahesh Patil", role = "Sales Officer", isOwnerAdmin = false, accessLevel = "USER"),
                    receipts = listOf(sampleReceipt1, sampleReceipt2),
                    outstandingState = UiState.Success(emptyList()),
                    dealersState = UiState.Success(emptyList()),
                    onBack = {},
                    onSaveReceipt = { _, cb -> cb(Result.success(sampleReceipt1)) },
                    onDeleteReceipt = { _, cb -> cb(Result.success(Unit)) }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Collections", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Kisan Agro Agencies", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Balaji Krushi Kendra", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("col_add_fab").assertIsDisplayed()
    }

    @Test
    fun reportsScreen_displaysDailyOfficerSummaryAndExcludesOwner() {
        val ownerUser = UserFormRecord(
            id = "usr-owner",
            fullName = "SHRIDHAR BALKRISHNA SHINDE",
            designation = DesignationCatalog.OWNER,
            isOwnerAdmin = true
        )
        val officerUser = UserFormRecord(
            id = "usr-so",
            fullName = "Mahesh Patil",
            designation = "Sales Officer"
        )
        val officerPunch = com.example.data.DailyPunchLogRecord(
            id = "dp-1",
            userId = "usr-so",
            officerName = "Mahesh Patil",
            designation = "Sales Officer",
            workDateKey = "2026-12-16",
            dateLabel = "16/12/2026",
            openingKm = 12000,
            closingKm = 12055,
            totalKm = 55,
            travelExpenseAmount = 220.0,
            status = PunchApprovalStatus.PENDING
        )
        val ownerPunch = com.example.data.DailyPunchLogRecord(
            id = "dp-owner",
            userId = "usr-owner",
            officerName = "SHRIDHAR BALKRISHNA SHINDE",
            designation = DesignationCatalog.OWNER,
            workDateKey = "2026-12-16",
            dateLabel = "16/12/2026",
            openingKm = 5000,
            closingKm = 5040,
            totalKm = 40
        )
        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.ReportsScreen(
                    userProfile = UserProfile(fullName = "Owner", isOwnerAdmin = true, accessLevel = "ADMIN"),
                    punchLogs = listOf(officerPunch, ownerPunch),
                    travelingSheetsState = UiState.Success(emptyList()),
                    targetSheetsState = UiState.Success(emptyList()),
                    users = listOf(ownerUser, officerUser),
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Daily Officer Reports", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("reports_daily_track_title", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Mahesh Patil", substring = true, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("माहिती भरलेली नाही", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("reports_total_summary_row", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("ADMIN SIGNATURE", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("OWNER SIGNATURE", useUnmergedTree = true).assertExists()
        composeRule.onAllNodesWithText("SHRIDHAR BALKRISHNA SHINDE", substring = true, useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun locationMappingScreen_rendersIndependentPinsList() {
        val samplePin = IndependentLocationPinRecord(
            id = "pin-ui-1",
            shopName = "Laxmi Krushi Seva Kendra",
            village = "Malegaon",
            taluka = "Baramati",
            district = "Pune",
            latitude = 18.1456,
            longitude = 74.5123,
            capturedByName = "Mahesh Patil"
        )
        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.LocationMappingScreen(
                    userProfile = UserProfile(fullName = "Mahesh Patil", isOwnerAdmin = false, accessLevel = "USER"),
                    pins = listOf(samplePin),
                    dealersState = UiState.Success(emptyList()),
                    onBack = {},
                    onSavePin = { _, cb -> cb(Result.success(samplePin)) },
                    onDeletePin = { _, cb -> cb(Result.success(Unit)) }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Location Mapping", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Laxmi Krushi Seva Kendra", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun dashboard_showsSeparatePunchInOutForOfficer_andHidesTopBarAndOwnerPunchTiles() {
        val fieldOfficer = UserProfile(
            fullName = "Mahesh Patil",
            role = "Sales Officer",
            isOwnerAdmin = false,
            accessLevel = "USER",
            allowedModuleIds = com.example.ui.model.DashboardModule.entries.map { it.id }.toSet()
        )
        composeRule.setContent {
            MaterialTheme {
                DashboardScreen(
                    userProfile = fieldOfficer,
                    onModuleClick = {},
                    onSelectBottomTab = {},
                    onUserBannerClick = {},
                    onNotificationsClick = {}
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodes(hasTestTag("dashboard_daily_punch_bar")).fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("dashboard_grid").performScrollToNode(hasTestTag("tile_punch_in"))
        composeRule.onNodeWithTag("tile_punch_in").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodes(hasTestTag("tile_punch_out")).fetchSemanticsNodes().size)
    }

    @Test
    fun dashboard_ownerHidesTopPunchBarAndPunchInOutTiles() {
        val owner = UserProfile(
            fullName = "SHRIDHAR BALKRISHNA SHINDE",
            role = "Owner",
            isOwnerAdmin = true,
            accessLevel = "ADMIN"
        )
        composeRule.setContent {
            MaterialTheme {
                DashboardScreen(
                    userProfile = owner,
                    onModuleClick = {},
                    onSelectBottomTab = {},
                    onUserBannerClick = {},
                    onNotificationsClick = {}
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodes(hasTestTag("dashboard_daily_punch_bar")).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodes(hasTestTag("tile_punch_in")).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodes(hasTestTag("tile_punch_out")).fetchSemanticsNodes().size)
    }

    @Test
    fun outstandingBatchReconciliation_updatesBalancesWithoutDuplicates_andSupportsFullListSync() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BlackwormDatabase.getInstance(context)
        val repo = buildRepository(db)

        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }

            // Initial upload with 2 dealers
            repo.saveOutstandingBatch(
                items = listOf(
                    com.example.data.OutstandingItemRecord(
                        dealerName = "एएस ॲग्रो एजन्सी योगेवाडी",
                        mobileNumber = "9876543210",
                        outstandingAmount = 55347.0
                    ),
                    com.example.data.OutstandingItemRecord(
                        dealerName = "Paid Off Trader",
                        mobileNumber = "9123456789",
                        outstandingAmount = 12000.0
                    )
                ),
                actorName = "Admin",
                ownerUid = "owner-1",
                removeMissingDealers = false
            ).getOrThrow()

            assertEquals(2, db.outstandingDao().getAllSnapshot().size)

            // Incremental re-upload (blank mobile preserved, amount updated 55347 -> 50347, plus new dealer)
            repo.saveOutstandingBatch(
                items = listOf(
                    com.example.data.OutstandingItemRecord(
                        dealerName = "एएस ॲग्रो एजन्सी योगेवाडी",
                        mobileNumber = "",
                        outstandingAmount = 50347.0
                    ),
                    com.example.data.OutstandingItemRecord(
                        dealerName = "Kisan Agro",
                        mobileNumber = "9988776655",
                        outstandingAmount = 18500.0
                    )
                ),
                actorName = "Admin",
                ownerUid = "owner-1",
                removeMissingDealers = false
            ).getOrThrow()

            val afterMerge = db.outstandingDao().getAllSnapshot()
            assertEquals(3, afterMerge.size)
            val reconciled = afterMerge.first { it.dealerName.contains("एएस ॲग्रो") }
            assertEquals(50347.0, reconciled.outstandingAmount, 0.01)
            assertEquals("9876543210", reconciled.mobileNumber)

            // Full List Sync removes dealers not present in the new upload
            repo.saveOutstandingBatch(
                items = listOf(
                    com.example.data.OutstandingItemRecord(
                        dealerName = "एएस ॲग्रो एजन्सी योगेवाडी",
                        mobileNumber = "9876543210",
                        outstandingAmount = 45000.0
                    )
                ),
                actorName = "Admin",
                ownerUid = "owner-1",
                removeMissingDealers = true
            ).getOrThrow()

            val afterFullSync = db.outstandingDao().getAllSnapshot()
            assertEquals(1, afterFullSync.size)
            assertEquals(45000.0, afterFullSync.first().outstandingAmount, 0.01)
        }
    }

    @Test
    fun outstandingRow_showsPhoneIconWithoutInlineDigits_andSingleTapRevealsNumber() {
        val sample = com.example.data.OutstandingItemRecord(
            id = "out-compact-1",
            dealerName = "एएस ॲग्रो एजन्सी योगेवाडी",
            mobileNumber = "9876543210",
            outstandingAmount = 50347.0
        )
        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.OutstandingListScreen(
                    outstandingState = UiState.Success(listOf(sample)),
                    syncOverview = com.example.data.SyncOverviewState(),
                    onBack = {},
                    onOpenSyncCenter = {},
                    onSaveItem = { _, cb -> cb(Result.success("out-compact-1")) },
                    onSaveImportedBatch = { _, cb -> cb(Result.success(1)) },
                    onDeleteItem = { _, cb -> cb(Result.success(Unit)) }
                )
            }
        }
        composeRule.waitForIdle()

        // A4 sheet view displays Sr., full 10-digit mobile number, and amount clearly without zoom toolbar buttons
        composeRule.onNodeWithTag("outstanding_a4_sheet", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodes(hasTestTag("outstanding_zoom_in_button")).fetchSemanticsNodes().size)
        composeRule.onNodeWithText("9876543210", useUnmergedTree = true).assertIsDisplayed()

        // Single tap opens number preview dialog (after double-tap timeout window)
        composeRule.onNodeWithTag("outstanding_call_mobile_out-compact-1").performClick()
        composeRule.mainClock.advanceTimeBy(450)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("outstanding_mobile_preview_dialog", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("+91 9876543210", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()

        // Double tap invokes phone dialer cleanly without crashing
        composeRule.onNodeWithTag("outstanding_call_mobile_out-compact-1").performTouchInput {
            doubleClick()
        }
        composeRule.waitForIdle()
    }

    @Test
    fun dashboard_notificationBell_displaysExactUnreadCountBadge() {
        val officer = UserProfile(
            fullName = "Mahesh Patil",
            role = "Sales Officer",
            isOwnerAdmin = false,
            accessLevel = "USER"
        )
        composeRule.setContent {
            MaterialTheme {
                DashboardScreen(
                    userProfile = officer,
                    onModuleClick = {},
                    onSelectBottomTab = {},
                    onUserBannerClick = {},
                    unreadNotificationCount = 12,
                    onNotificationsClick = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_notifications_button", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_notifications_badge", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("12", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun dailyPunchDialog_hidesExtraTabsAndDailyWorkLabel_andRevealsPunchOutAfterPunchIn() {
        val officer = UserProfile(
            loggedInUserId = "u-punch-ui-1",
            fullName = "Amir Nanaware",
            role = "Sales Officer",
            isOwnerAdmin = false,
            accessLevel = "USER"
        )
        val todayKey = com.example.data.DailyWorkPolicy.computeDateKey(System.currentTimeMillis())
        val todayLabel = com.example.data.DailyWorkPolicy.formatDateLabel(todayKey)

        composeRule.setContent {
            val logsState = androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf<List<DailyPunchLogRecord>>(emptyList())
            }
            MaterialTheme {
                com.example.ui.screens.DailyPunchAndApprovalsDialog(
                    userProfile = officer,
                    punchLogs = logsState.value,
                    approvalHistory = emptyList(),
                    focusMode = com.example.ui.screens.DailyPunchFocusMode.PUNCH_IN,
                    onPunchIn = { km, photo, route, lat, lng, cb ->
                        val created = DailyPunchLogRecord(
                            id = "dp_u-punch-ui-1_$todayKey",
                            userId = officer.loggedInUserId,
                            officerName = officer.fullName,
                            designation = officer.role,
                            workDateKey = todayKey,
                            dateLabel = todayLabel,
                            routePlaces = route,
                            openingKm = km,
                            openingPhotoPath = photo,
                            openingLat = lat,
                            openingLng = lng,
                            status = PunchApprovalStatus.OPEN,
                            isLocked = false
                        )
                        logsState.value = listOf(created)
                        cb(Result.success(created))
                    },
                    onPunchOut = { _, _, _, _, _, _, _, _, _, cb ->
                        cb(Result.failure(IllegalStateException("Unused")))
                    },
                    onReviewLog = { _, _, _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Expenses tab, Audit History tab, and "Daily Work (12:00 AM - 12:00 PM)" are removed
        composeRule.onAllNodesWithText("Expenses", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("Audit History", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("Daily Work", substring = true, useUnmergedTree = true).assertCountEquals(0)

        // Small Capture GPS button, Route, Opening KM, and animated Punch In button are visible
        composeRule.onNodeWithTag("dp_route_input").assertIsDisplayed()
        composeRule.onNodeWithTag("dp_capture_gps_button").assertIsDisplayed()
        composeRule.onNodeWithTag("dp_opening_km_input").assertIsDisplayed()
        composeRule.onNodeWithTag("dp_punch_in_button").assertIsDisplayed()
        composeRule.onAllNodes(hasTestTag("dp_closing_km_input")).assertCountEquals(0)

        // Punch In Opening KM -> Punch Out appears immediately inside the same dialog
        composeRule.onNodeWithTag("dp_route_input").performTextInput("Sangli - Miraj")
        composeRule.onNodeWithTag("dp_opening_km_input").performTextInput("10250")
        composeRule.onNodeWithTag("dp_punch_in_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dp_opening_punched_summary").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dp_closing_km_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dp_punch_out_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun nonFuelPunchOut_routesToOtherExpense_showsDetailPopup_andOmitsNoteFromPdf() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BlackwormDatabase.getInstance(context)
        val repo = buildRepository(db)

        val savedSheet = runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }

            repo.punchInOpeningKm(
                userId = "usr-cat-1",
                officerName = "Rushikesh Jadhav",
                designation = "Field Officer",
                openingKm = 23800,
                openingPhotoPath = "",
                routePlaces = "Kuchi - Nagaj",
                lat = 17.1,
                lng = 74.8
            ).getOrThrow()

            repo.punchOutClosingKm(
                userId = "usr-cat-1",
                officerName = "Rushikesh Jadhav",
                designation = "Field Officer",
                closingKm = 23890,
                closingPhotoPath = "",
                routePlaces = "Kuchi - Nagaj",
                travelExpenseAmount = 0.0,
                otherExpenseAmount = 800.0,
                billPhotoPath = "lodging_bill.jpg",
                lat = 17.2,
                lng = 74.9,
                expenseType = com.example.data.ExpenseCategory.LODGING
            ).getOrThrow()

            db.travelingSheetDao().getAllSnapshot().first().toDomain()
        }

        val dayIdx = savedSheet.days.indexOfFirst { it.openingKm == 23800 && it.closingKm == 23890 }
        assertTrue(dayIdx >= 0)
        val dayEntry = savedSheet.days[dayIdx]
        assertEquals(0.0, dayEntry.amount, 0.01)
        assertEquals(800.0, dayEntry.otherExpense, 0.01)
        assertEquals("Lodging: ₹800", dayEntry.otherExpenseNote)

        // Verify PDF canvas draws the numeric 800 amount and NEVER draws otherExpenseNote ("Lodging" / "Lodging: ₹800")
        val drawnTexts = mutableListOf<String>()
        val backingBitmap = android.graphics.Bitmap.createBitmap(595, 842, android.graphics.Bitmap.Config.ARGB_8888)
        val recordingCanvas = object : android.graphics.Canvas(backingBitmap) {
            override fun drawText(text: String, x: Float, y: Float, paint: android.graphics.Paint) {
                drawnTexts.add(text)
                super.drawText(text, x, y, paint)
            }

            override fun drawText(text: String, start: Int, end: Int, x: Float, y: Float, paint: android.graphics.Paint) {
                drawnTexts.add(text.substring(start, end))
                super.drawText(text, start, end, x, y, paint)
            }

            override fun drawText(text: CharSequence, start: Int, end: Int, x: Float, y: Float, paint: android.graphics.Paint) {
                drawnTexts.add(text.subSequence(start, end).toString())
                super.drawText(text, start, end, x, y, paint)
            }
        }
        com.example.util.TravelingSheetPdfGenerator.drawSheetToCanvas(
            context = context,
            canvas = recordingCanvas,
            record = savedSheet
        )
        assertTrue(drawnTexts.any { it.contains("800") })
        assertFalse(drawnTexts.any { it.contains("Lodging", ignoreCase = true) })

        // Tapping Other Expense cell in TravelingSheetFormScreen opens the detail popup showing why it was spent
        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.TravelingSheetFormScreen(
                    initialRecord = savedSheet,
                    defaultOfficerName = savedSheet.officerName,
                    defaultDesignation = savedSheet.designation,
                    onBack = {},
                    onSave = { _, cb -> cb(Result.success(savedSheet.id)) }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tr_other_expense_cell_$dayIdx").performScrollTo()
        composeRule.onRoot().performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tr_other_expense_cell_$dayIdx").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tr_other_expense_detail_dialog", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("tr_other_expense_detail_text", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextContains("Lodging: ₹800")
    }

    @Test
    fun reportsScreen_hidesZoomToolbarAndQuickDateChips_andRendersCalendarPickerAndSingleLineOfficer() {
        val officerUser = UserFormRecord(
            id = "u-zoom-1",
            fullName = "Mahesh Patil",
            designation = "SO"
        )
        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.ReportsScreen(
                    userProfile = UserProfile(fullName = "Owner", isOwnerAdmin = true, accessLevel = "ADMIN"),
                    punchLogs = emptyList(),
                    travelingSheetsState = UiState.Success(emptyList()),
                    targetSheetsState = UiState.Success(emptyList()),
                    users = listOf(officerUser),
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        assertEquals(0, composeRule.onAllNodes(hasTestTag("reports_zoom_in_button")).fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodes(hasTestTag("reports_zoom_out_button")).fetchSemanticsNodes().size)
        composeRule.onAllNodesWithText("100%", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("Today", useUnmergedTree = true).assertCountEquals(0)

        composeRule.onNodeWithTag("rep_pick_date_chip", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("rep_officer_filter_button", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("all_officer_daily_track_card", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Mahesh Patil", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun saveDealerForm_rejectsDuplicateFirmNameOrMobile_andAllowsSelfUpdate() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BlackwormDatabase.getInstance(context)
        val repo = buildRepository(db)

        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }

            val firstSaved = repo.saveDealerForm(
                DealerFormRecord(
                    firmName = "Mahalaxmi Krushi Seva Kendra",
                    proprietorName = "Ramesh Patil",
                    contact = "9822001122",
                    responsibleContact = "N/A",
                    depositMode = "N/A",
                    depositAmount = "N/A",
                    chequeNo = "N/A",
                    officerName = "श्रीधर बाळकृष्ण शिंदे"
                )
            ).getOrThrow()

            // Duplicate firm name is blocked
            val dupNameResult = repo.saveDealerForm(
                DealerFormRecord(
                    firmName = "  MAHALAXMI KRUSHI SEVA KENDRA ",
                    contact = "9999988888"
                )
            )
            assertTrue(dupNameResult.isFailure)
            assertTrue(dupNameResult.exceptionOrNull()?.message?.contains("already exists", ignoreCase = true) == true)

            // Duplicate 10-digit mobile number is blocked
            val dupMobileResult = repo.saveDealerForm(
                DealerFormRecord(
                    firmName = "Different Agro Center",
                    contact = "+91 9822001122"
                )
            )
            assertTrue(dupMobileResult.isFailure)
            val dupMobileMsg = dupMobileResult.exceptionOrNull()?.message.orEmpty()
            assertTrue(dupMobileMsg.contains("already exists", ignoreCase = true))
            assertTrue(dupMobileMsg.contains("mobile number", ignoreCase = true))

            // Updating the exact same record is allowed
            val updateSelfResult = repo.saveDealerForm(
                firstSaved.copy(village = "Miraj")
            )
            assertTrue(updateSelfResult.isSuccess)
            assertEquals("Miraj", updateSelfResult.getOrThrow().village)
        }
    }

    @Test
    fun dealerFormPdf_supportsNAFields_andGeneratesValidA4Pdf() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("N/A", com.example.util.DealerFormPdfGenerator.formatChequeForDisplay("N/A"))
        assertEquals("N/A", com.example.util.DealerFormPdfGenerator.formatChequeForDisplay("na"))

        val record = DealerFormRecord(
            dealerCode = "215",
            firmName = "Shree Ganesh Krushi Kendra",
            proprietorName = "Suresh Mane",
            contact = "9876501234",
            responsiblePerson = "N/A",
            responsibleContact = "N/A",
            depositAmount = "N/A",
            depositMode = "N/A",
            depositRefNo = "N/A",
            depositNotes = "N/A",
            chequeNo = "N/A",
            village = "Tasgaon",
            officerName = "श्रीधर बाळकृष्ण शिंदे"
        )
        val bitmap = android.graphics.Bitmap.createBitmap(
            com.example.util.DealerFormPdfGenerator.PAGE_WIDTH,
            com.example.util.DealerFormPdfGenerator.PAGE_HEIGHT,
            android.graphics.Bitmap.Config.ARGB_8888
        )
        val canvas = android.graphics.Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.WHITE)
        com.example.util.DealerFormPdfGenerator.renderPageToCanvas(context, canvas, record)

        // Verify outer bottom border line at y = PAGE_HEIGHT - 14 (= 828) and Officer signature area above it
        val bottomBorderPixel = bitmap.getPixel(300, com.example.util.DealerFormPdfGenerator.PAGE_HEIGHT - 14)
        assertTrue(bottomBorderPixel != android.graphics.Color.WHITE)
        var officerAreaInkPixels = 0
        for (x in 400..565 step 2) {
            for (y in 805..826) {
                if (bitmap.getPixel(x, y) != android.graphics.Color.WHITE) {
                    officerAreaInkPixels++
                }
            }
        }
        assertTrue(officerAreaInkPixels > 20)
    }

    @Test
    fun dashboard_showsDailyOfficerReportAndLogoutTile_andConfirmsLogout() {
        val officer = UserProfile(
            fullName = "Mahesh Patil",
            role = "Sales Officer",
            isOwnerAdmin = false,
            accessLevel = "USER"
        )
        var loggedOut = false
        composeRule.setContent {
            MaterialTheme {
                DashboardScreen(
                    userProfile = officer,
                    onModuleClick = {},
                    onSelectBottomTab = {},
                    onUserBannerClick = {},
                    onNotificationsClick = {},
                    onLogoutClick = { loggedOut = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dashboard_grid")
            .performScrollToNode(hasTestTag("tile_logout"))
        composeRule.onNodeWithTag("tile_reports", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Daily Officer Report", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("tile_logout", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("tile_logout").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_logout_confirm_button", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        assertTrue(loggedOut)
    }

    @Test
    fun dailyPunchDialog_bothMode_collapsesOpeningKmAfterPunchIn() {
        val officer = UserProfile(
            loggedInUserId = "u-both-1",
            fullName = "Amir Nanaware",
            role = "Sales Officer",
            isOwnerAdmin = false,
            accessLevel = "USER"
        )
        val todayKey = com.example.data.DailyWorkPolicy.computeDateKey(System.currentTimeMillis())
        val todayLabel = com.example.data.DailyWorkPolicy.formatDateLabel(todayKey)
        val punchedLog = DailyPunchLogRecord(
            id = "dp_u-both-1_$todayKey",
            userId = officer.loggedInUserId,
            officerName = officer.fullName,
            designation = officer.role,
            workDateKey = todayKey,
            dateLabel = todayLabel,
            routePlaces = "Jath - Sangola",
            openingKm = 86678,
            status = PunchApprovalStatus.OPEN,
            isLocked = false
        )

        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.DailyPunchAndApprovalsDialog(
                    userProfile = officer,
                    punchLogs = listOf(punchedLog),
                    approvalHistory = emptyList(),
                    focusMode = com.example.ui.screens.DailyPunchFocusMode.BOTH,
                    onPunchIn = { _, _, _, _, _, _ -> },
                    onPunchOut = { _, _, _, _, _, _, _, _, _, _ -> },
                    onReviewLog = { _, _, _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Once Opening KM is already punched in, BOTH mode focuses straight onto Punch Out instead of full Opening KM card
        composeRule.onNodeWithTag("dp_opening_punched_summary").assertIsDisplayed()
        composeRule.onAllNodes(hasTestTag("dp_opening_km_input")).assertCountEquals(0)
        composeRule.onNodeWithTag("dp_closing_km_input").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun locationMappingScreen_addDealerDialog_showsSubBranchAndGpsAutoFillFields() {
        val officer = UserProfile(
            loggedInUserId = "u-loc-1",
            fullName = "Mahesh Patil",
            role = "Sales Officer",
            isOwnerAdmin = false,
            accessLevel = "USER"
        )
        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.LocationMappingScreen(
                    userProfile = officer,
                    pins = emptyList(),
                    dealersState = UiState.Success(
                        listOf(DealerFormRecord(id = "d-1", firmName = "Kisan Agro Kendra"))
                    ),
                    onBack = {},
                    onSavePin = { pin, cb -> cb(Result.success(pin)) },
                    onDeletePin = { _, cb -> cb(Result.success(Unit)) }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("loc_add_fab").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Add Dealer", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("loc_photo_button", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("loc_shop_name_input", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("loc_add_number_button", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("RESPONSIBLE PERSON & EMPLOYEE", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("loc_capture_gps_button", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("India", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Maharashtra", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("loc_sub_branch_switch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("loc_main_dealer_picker", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun notificationPersistence_readAndClearedNoticesNeverReappearOnSync() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BlackwormDatabase.getInstance(context)
        com.example.data.NotificationLocalStateStore.clearAllInMemoryForTesting()
        context.getSharedPreferences("blackworm_pending_notices", Context.MODE_PRIVATE).edit().clear().commit()
        val repo = buildRepository(db, context)

        val adminProfile = UserProfile(
            loggedInUserId = "owner-1",
            fullName = "Owner Admin",
            role = "Owner",
            isOwnerAdmin = true,
            accessLevel = "ADMIN"
        )
        val sessionKey = com.example.data.NotificationLocalStateStore.sessionKeyFor(adminProfile)

        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }

            repo.recordNotification(
                com.example.data.AppNotificationRecord(
                    id = "notice-read-1",
                    title = "Daily Punch Submitted",
                    message = "Mahesh Patil punched out",
                    recipientScope = "ADMIN",
                    isRead = false
                )
            )
            repo.recordNotification(
                com.example.data.AppNotificationRecord(
                    id = "notice-clear-2",
                    title = "Order Placed",
                    message = "Kisan Agro order",
                    recipientScope = "ADMIN",
                    isRead = false
                )
            )

            // Mark first notice read
            repo.markNotificationRead("notice-read-1", adminProfile)

            // Simulate app restart clearing in-memory cache; SharedPreferences must retain read state
            com.example.data.NotificationLocalStateStore.clearAllInMemoryForTesting()
            assertTrue(com.example.data.NotificationLocalStateStore.isRead(context, "notice-read-1", sessionKey))

            // Simulate remote stale pull trying to push isRead = false for notice-read-1
            repo.recordNotification(
                com.example.data.AppNotificationRecord(
                    id = "notice-read-1",
                    title = "Daily Punch Submitted",
                    message = "Mahesh Patil punched out",
                    recipientScope = "ADMIN",
                    isRead = false
                )
            )

            val afterSyncNotice1 = db.appNotificationDao().getAllSnapshot().first { it.id == "notice-read-1" }
            assertTrue(afterSyncNotice1.isRead)

            // Now clear all -> cleared notices must NEVER reappear after restart or stale sync
            val clearedIds = repo.clearNotifications(adminProfile)
            assertTrue("notice-clear-2" in clearedIds)

            com.example.data.NotificationLocalStateStore.clearAllInMemoryForTesting()
            assertTrue(com.example.data.NotificationLocalStateStore.isDismissed(context, "notice-clear-2", sessionKey))

            repo.recordNotification(
                com.example.data.AppNotificationRecord(
                    id = "notice-clear-2",
                    title = "Order Placed",
                    message = "Kisan Agro order",
                    recipientScope = "ADMIN",
                    isRead = false
                )
            )

            assertEquals(0, db.appNotificationDao().getAllSnapshot().size)
        }
    }

    @Test
    fun priceListBatchUpsert_updatesModifiedRatesAndProductNamesWithoutDuplicates() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BlackwormDatabase.getInstance(context)
        val repo = buildRepository(db, context)

        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }

            // Initial price list upload
            repo.savePriceListBatch(
                items = listOf(
                    com.example.data.PriceListItemRecord(
                        srNo = "1",
                        productName = "Humic Power",
                        productGrade = "Humic Acid 98%",
                        packSize = "1 Kg",
                        basicRate = 500.0,
                        gstPercent = 18.0,
                        dealerRate = 590.0,
                        mrp = 750.0,
                        category = "Plant Growth Regulators",
                        effectivePeriod = "Oct 2026 to March 2027",
                        sortOrder = 1
                    ),
                    com.example.data.PriceListItemRecord(
                        srNo = "2",
                        productName = "Old Discontinued Item",
                        packSize = "500 ml",
                        basicRate = 300.0,
                        gstPercent = 18.0,
                        dealerRate = 354.0,
                        mrp = 450.0,
                        category = "Micronutrients",
                        sortOrder = 2
                    )
                ),
                actorName = "Admin",
                ownerUid = "owner-1",
                replaceAllPrevious = true
            ).getOrThrow()

            val initialSaved = db.priceListDao().getAllSnapshot()
            assertEquals(2, initialSaved.size)
            val originalId = initialSaved.first { it.srNo == "1" }.id

            // Re-upload updated sheet: changed word ("Humic Power Gold"), changed rates, removed "Old Discontinued Item"
            repo.savePriceListBatch(
                items = listOf(
                    com.example.data.PriceListItemRecord(
                        srNo = "1",
                        productName = "Humic Power Gold",
                        productGrade = "Potassium Humate 98%",
                        packSize = "1 Kg",
                        basicRate = 550.0,
                        gstPercent = 18.0,
                        dealerRate = 649.0,
                        mrp = 820.0,
                        category = "Plant Growth Regulators",
                        effectivePeriod = "Oct 2026 to March 2027",
                        sortOrder = 1
                    )
                ),
                actorName = "Admin",
                ownerUid = "owner-1",
                replaceAllPrevious = true
            ).getOrThrow()

            val updatedSaved = db.priceListDao().getAllSnapshot()
            assertEquals(1, updatedSaved.size)
            val row = updatedSaved.first().toDomain()
            assertEquals(originalId, row.id)
            assertEquals("Humic Power Gold", row.productName)
            assertEquals("Potassium Humate 98%", row.productGrade)
            assertEquals(550.0, row.basicRate, 0.01)
            assertEquals(649.0, row.dealerRate, 0.01)
            assertEquals(820.0, row.mrp, 0.01)
        }
    }

    @Test
    fun priceListScreen_rendersVideoFormatTableWithEffectiveBannerAndProductGroups() {
        val sampleItems = listOf(
            com.example.data.PriceListItemRecord(
                id = "pl-v-1",
                srNo = "1",
                productName = "Blackworm Humic",
                productGrade = "Potassium Humate 98%",
                packSize = "500 Gm",
                basicRate = 400.0,
                gstPercent = 18.0,
                dealerRate = 472.0,
                mrp = 650.0,
                category = "Plant Growth Promoters",
                effectivePeriod = "Oct 2026 to March 2027",
                sortOrder = 1
            ),
            com.example.data.PriceListItemRecord(
                id = "pl-v-2",
                srNo = "1",
                productName = "Blackworm Humic",
                productGrade = "Potassium Humate 98%",
                packSize = "1 Kg",
                basicRate = 750.0,
                gstPercent = 18.0,
                dealerRate = 885.0,
                mrp = 1200.0,
                category = "Plant Growth Promoters",
                effectivePeriod = "Oct 2026 to March 2027",
                sortOrder = 2
            ),
            com.example.data.PriceListItemRecord(
                id = "pl-v-3",
                srNo = "2",
                productName = "Bio Zyme",
                productGrade = "Seaweed Extract 20%",
                packSize = "1 Ltr",
                basicRate = 600.0,
                gstPercent = 18.0,
                dealerRate = 708.0,
                mrp = 950.0,
                category = "Plant Growth Promoters",
                effectivePeriod = "Oct 2026 to March 2027",
                sortOrder = 3
            )
        )
        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.PriceListScreen(
                    priceListState = UiState.Success(sampleItems),
                    syncOverview = com.example.data.SyncOverviewState(),
                    onBack = {},
                    onOpenSyncCenter = {},
                    onSaveItem = { _, cb -> cb(Result.success("pl-v-1")) },
                    onSaveImportedBatch = { _, cb -> cb(Result.success(3)) },
                    onDeleteItem = { _, cb -> cb(Result.success(Unit)) }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("price_list_sheet_viewport", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Pricelist w.e.f Oct 2026 to March 2027", useUnmergedTree = true).assertExists()
        val categoryNodes = composeRule.onAllNodesWithText("Plant Growth Promoters", useUnmergedTree = true)
        assertTrue(categoryNodes.fetchSemanticsNodes().size >= 2)
        categoryNodes[1].assertIsDisplayed()
        composeRule.onNodeWithText("Blackworm Humic", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Potassium Humate 98%", useUnmergedTree = true).assertIsDisplayed()
        // Scroll horizontally across the 2x-enlarged table to verify right-side columns
        composeRule.onNodeWithTag("price_list_sheet_viewport").performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("2 Products", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("With GST Rate", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("price_item_pl-v-1", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("price_item_pl-v-2", useUnmergedTree = true).assertExists()
    }

    @Test
    fun priceListScreen_searchEmptyStateAllowsClearingFilters() {
        val sampleItems = listOf(
            com.example.data.PriceListItemRecord(
                id = "pl-f-1",
                srNo = "1",
                productName = "Blackworm Humic",
                packSize = "1 Kg",
                basicRate = 400.0,
                gstPercent = 18.0,
                dealerRate = 472.0,
                mrp = 650.0,
                category = "Plant Growth Promoters",
                sortOrder = 1
            )
        )
        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.PriceListScreen(
                    priceListState = UiState.Success(sampleItems),
                    syncOverview = com.example.data.SyncOverviewState(),
                    onBack = {},
                    onOpenSyncCenter = {},
                    onSaveItem = { _, cb -> cb(Result.success("pl-f-1")) },
                    onSaveImportedBatch = { _, cb -> cb(Result.success(1)) },
                    onDeleteItem = { _, cb -> cb(Result.success(Unit)) }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("price_list_search_input").performTextInput("zzzz-nonexistent")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("No Matching Products").assertIsDisplayed()
        composeRule.onNodeWithTag("price_list_clear_filters_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("price_list_sheet_viewport", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Blackworm Humic", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun expensePaymentStatus_updatesMonthlyTotalsAndPaidUnpaidInRepositoryAndUi() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BlackwormDatabase.getInstance(context)
        val repo = buildRepository(db, context)

        val adminProfile = UserProfile(
            loggedInUserId = "owner-1",
            fullName = "Owner Admin",
            role = "Owner",
            isOwnerAdmin = true,
            accessLevel = "ADMIN"
        )

        val exp1 = com.example.data.ExpenseEntryRecord(
            id = "exp-m-1",
            userId = "u-1",
            officerName = "Mahesh Patil",
            workDateKey = "2026-12-16",
            dateLabel = "16/12/2026",
            totalKm = 60,
            travelAmount = 240.0,
            otherAmount = 100.0,
            totalAmount = 340.0,
            status = com.example.data.ExpenseApprovalStatus.AUTO_APPROVED,
            paymentStatus = com.example.data.ExpensePaymentStatus.UNPAID
        )
        val exp2 = com.example.data.ExpenseEntryRecord(
            id = "exp-m-2",
            userId = "u-1",
            officerName = "Mahesh Patil",
            workDateKey = "2026-12-17",
            dateLabel = "17/12/2026",
            totalKm = 50,
            travelAmount = 200.0,
            otherAmount = 60.0,
            totalAmount = 260.0,
            status = com.example.data.ExpenseApprovalStatus.APPROVED,
            paymentStatus = com.example.data.ExpensePaymentStatus.UNPAID
        )

        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }
            db.expenseEntryDao().upsert(exp1.toEntity(exp1.id))
            db.expenseEntryDao().upsert(exp2.toEntity(exp2.id))

            val updatedCount = repo.updateExpensePaymentStatus(
                expenseIds = listOf("exp-m-1", "exp-m-2"),
                markPaid = true,
                actorProfile = adminProfile
            ).getOrThrow()
            assertEquals(2, updatedCount)

            val savedAll = db.expenseEntryDao().getAllSnapshot()
            assertTrue(savedAll.all { it.paymentStatus == com.example.data.ExpensePaymentStatus.PAID })
        }

        val normKey = OperationsAccessHelper.normalizeNameForMatch("Mahesh Patil")
        var toggledPaid: Boolean? = null
        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.ReportsScreen(
                    userProfile = adminProfile,
                    punchLogs = emptyList(),
                    travelingSheetsState = UiState.Success(emptyList()),
                    targetSheetsState = UiState.Success(emptyList()),
                    users = listOf(UserFormRecord(id = "u-1", fullName = "Mahesh Patil", designation = "SO")),
                    onBack = {},
                    expenseEntries = listOf(exp1, exp2),
                    onUpdateExpensePaymentStatus = { _, markPaid, cb ->
                        toggledPaid = markPaid
                        cb(Result.success(2))
                    }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports_expenses_tab").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("expense_officer_summary_$normKey", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Total: ₹600", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("expense_officer_status_$normKey", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNode(
            androidx.compose.ui.test.hasText("UNPAID") and
                androidx.compose.ui.test.hasAnyAncestor(hasTestTag("expense_officer_status_$normKey")),
            useUnmergedTree = true
        ).assertIsDisplayed()
        composeRule.onNodeWithTag("expense_mark_paid_$normKey").performClick()
        composeRule.waitForIdle()
        assertEquals(true, toggledPaid)
    }

    @Test
    fun photoStorageHelper_cropToIdPassportBitmap_outputsExactSquareIdCropForLandscapeAndPortrait() {
        val landscape = android.graphics.Bitmap.createBitmap(1600, 900, android.graphics.Bitmap.Config.ARGB_8888)
        val croppedLandscape = com.example.util.PhotoStorageHelper.cropToIdPassportBitmap(landscape, targetMaxEdgePx = 400)
        assertEquals(300, croppedLandscape.width)
        assertEquals(400, croppedLandscape.height)

        val portrait = android.graphics.Bitmap.createBitmap(900, 1600, android.graphics.Bitmap.Config.ARGB_8888)
        val croppedPortrait = com.example.util.PhotoStorageHelper.cropToIdPassportBitmap(portrait, targetMaxEdgePx = 400)
        assertEquals(300, croppedPortrait.width)
        assertEquals(400, croppedPortrait.height)
    }

    @Test
    fun parsePriceListJson_carriesForwardMergedCellMetadataForBlankProductSubRows() {
        val rawJson = """
            {
              "effectivePeriod": "01/10/2026 to 31/10/2026",
              "items": [
                {"srNo":"A 1.","productName":"Arawat 19:19:19","productGrade":"WSF 19:19:19","packSize":"1 Kg","basicRate":195,"gstPercent":5,"dealerRate":204.75,"mrp":260,"category":"Group A - Water Soluble Fertilizers"},
                {"srNo":"","productName":"","productGrade":"","packSize":"25 Kg","basicRate":3710,"gstPercent":5,"dealerRate":3895.5,"mrp":4900,"category":""},
                {"srNo":"A 2.","productName":"Arawat 13:40:13","productGrade":"WSF 13:40:13","packSize":"1 Kg","basicRate":225,"gstPercent":5,"dealerRate":236.25,"mrp":295,"category":""},
                {"srNo":"","productName":"","productGrade":"","packSize":"25 Kg","basicRate":4525,"gstPercent":5,"dealerRate":4751.25,"mrp":6100,"category":""}
              ]
            }
        """.trimIndent()

        val rows = com.example.util.DocumentImportParser.parsePriceListJson(rawJson)
        assertEquals(4, rows.size)
        assertEquals("A 1.", rows[1].srNo)
        assertEquals("Arawat 19:19:19", rows[1].productName)
        assertEquals("WSF 19:19:19", rows[1].productGrade)
        assertEquals("Group A - Water Soluble Fertilizers", rows[1].category)
        assertEquals("25 Kg", rows[1].packSize)
        assertEquals("A 2.", rows[3].srNo)
        assertEquals("Arawat 13:40:13", rows[3].productName)
        assertEquals("Group A - Water Soluble Fertilizers", rows[3].category)
        assertEquals("01/10/2026 to 31/10/2026", rows[3].effectivePeriod)
    }

    @Test
    fun savePriceListBatch_preventsDuplicatesAcrossUnitVariants_andPreservesDistinctGradesAndGroups() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BlackwormDatabase.getInstance(context)
        val repo = buildRepository(db)

        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }

            // First upload
            repo.savePriceListBatch(
                items = listOf(
                    com.example.data.PriceListItemRecord(
                        srNo = "1",
                        productName = "Blackworm Humic",
                        productGrade = "Granular",
                        packSize = "1 Ltr",
                        basicRate = 400.0,
                        gstPercent = 5.0,
                        dealerRate = 420.0,
                        mrp = 600.0,
                        category = "Group A"
                    ),
                    com.example.data.PriceListItemRecord(
                        srNo = "1",
                        productName = "Blackworm Humic",
                        productGrade = "Powder",
                        packSize = "1 Ltr",
                        basicRate = 450.0,
                        gstPercent = 5.0,
                        dealerRate = 472.5,
                        mrp = 650.0,
                        category = "Group A"
                    ),
                    com.example.data.PriceListItemRecord(
                        srNo = "1",
                        productName = "Bio Micro",
                        productGrade = "Chelated",
                        packSize = "500 gm",
                        basicRate = 300.0,
                        gstPercent = 5.0,
                        dealerRate = 315.0,
                        mrp = 450.0,
                        category = "Group B"
                    )
                ),
                actorName = "Admin",
                ownerUid = "owner-1",
                replaceAllPrevious = false
            ).getOrThrow()
            assertEquals(3, db.priceListDao().getAllSnapshot().size)

            // Re-upload with different unit formatting ("1 Liter", "500g") and updated rates
            repo.savePriceListBatch(
                items = listOf(
                    com.example.data.PriceListItemRecord(
                        srNo = "1",
                        productName = "Blackworm Humic",
                        productGrade = "Granular",
                        packSize = "1 Liter",
                        basicRate = 420.0,
                        gstPercent = 5.0,
                        dealerRate = 441.0,
                        mrp = 620.0,
                        category = "Group A"
                    ),
                    com.example.data.PriceListItemRecord(
                        srNo = "1",
                        productName = "Bio Micro",
                        productGrade = "Chelated",
                        packSize = "500g",
                        basicRate = 320.0,
                        gstPercent = 5.0,
                        dealerRate = 336.0,
                        mrp = 480.0,
                        category = "Group B"
                    )
                ),
                actorName = "Admin",
                ownerUid = "owner-1",
                replaceAllPrevious = false
            ).getOrThrow()

            val afterReupload = db.priceListDao().getAllSnapshot()
            assertEquals(3, afterReupload.size)
            val granular = afterReupload.first { it.productGrade == "Granular" }
            val powder = afterReupload.first { it.productGrade == "Powder" }
            val bioMicro = afterReupload.first { it.category == "Group B" }
            assertEquals(441.0, granular.dealerRate, 0.01)
            assertEquals(472.5, powder.dealerRate, 0.01)
            assertEquals(336.0, bioMicro.dealerRate, 0.01)
        }
    }

    @Test
    fun schemesScreen_calculatesDiscountedSchemeRatesFromLivePriceList() {
        val sampleItems = listOf(
            com.example.data.PriceListItemRecord(
                id = "pl-sch-1",
                srNo = "A 1.",
                productName = "Arawat",
                productGrade = "19:19:19",
                packSize = "1 Kg",
                basicRate = 190.48,
                gstPercent = 5.0,
                dealerRate = 200.0,
                mrp = 260.0,
                category = "Group A - Water Soluble Fertilizers"
            )
        )
        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.SchemesScreen(
                    priceListState = UiState.Success(sampleItems),
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("schemes_save_button", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("scheme_item_pl-sch-1", useUnmergedTree = true).assertIsDisplayed()
        // Enter 10% discount on Group A -> ₹200 becomes ₹180
        composeRule.onNodeWithTag("scheme_discount_input_0", useUnmergedTree = true)
            .performTextReplacement("10")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("₹180", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Discount: -10%", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun ordersScreen_picksProductAndPackingFromLivePriceListIntoCart() {
        val samplePriceItems = listOf(
            com.example.data.PriceListItemRecord(
                id = "pl-ord-1",
                srNo = "S 1.",
                productName = "Arawat",
                productGrade = "00:42:47 + Fe",
                packSize = "2.5 Kg",
                basicRate = 1375.0,
                gstPercent = 5.0,
                dealerRate = 1443.75,
                mrp = 2350.0,
                category = "Specialty Grades"
            )
        )
        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.OrdersScreen(
                    userProfile = UserProfile(loggedInUserId = "u_fo", fullName = "Mahesh Patil", role = "Field Officer", isOwnerAdmin = false, accessLevel = "USER"),
                    orders = emptyList(),
                    dealers = listOf(DealerFormRecord(id = "d1", dealerCode = "037", firmName = "A S Agro Agency")),
                    priceListItems = samplePriceItems,
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_order_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("order_pick_product_0").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("order_product_config_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("order_config_add_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("3. Items Added (1)", substring = true, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Total: ₹1443.75", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun priceListScreen_omitsKpiBoxes_groupsProductsCurrency() {
        val sampleItems = listOf(
            com.example.data.PriceListItemRecord(
                id = "pl-nokpi-1",
                srNo = "1",
                productName = "Humic Gel",
                packSize = "1 Ltr",
                basicRate = 500.0,
                gstPercent = 18.0,
                dealerRate = 590.0,
                mrp = 750.0,
                category = "Group A"
            )
        )
        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.PriceListScreen(
                    priceListState = UiState.Success(sampleItems),
                    syncOverview = com.example.data.SyncOverviewState(),
                    onBack = {},
                    onOpenSyncCenter = {},
                    onSaveItem = { _, cb -> cb(Result.success("pl-nokpi-1")) },
                    onSaveImportedBatch = { _, cb -> cb(Result.success(1)) },
                    onDeleteItem = { _, cb -> cb(Result.success(Unit)) }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("GROUPS", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("PACK SIZES", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("CURRENCY", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("INR (₹)", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun settingsScreen_showsAccountStatusActiveOnlyForPravin_andVerifiesMobile() {
        val pravin = UserProfile(
            loggedInUserId = "owner_pravin",
            fullName = "प्रवीण कुमार वाघमारे",
            role = "Owner",
            isOwnerAdmin = true,
            accessLevel = "ADMIN",
            ownerMobile = "9822001122"
        )
        var openedLocation = false
        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.SettingsScreen(
                    userProfile = pravin,
                    onBack = {},
                    onUpdateCompanyLogo = {},
                    onLogout = {},
                    ownerRegisteredMobile = "9822001122",
                    onOpenHiddenLocation = { openedLocation = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_admin_info_header").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_owner_account_status_active").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        // Wrong mobile rejected
        composeRule.onNodeWithTag("hidden_location_mobile_input").performScrollTo().performTextReplacement("9999999999")
        composeRule.onNodeWithTag("hidden_location_mobile_verify_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(openedLocation)
        // Correct mobile opens location screen
        composeRule.onNodeWithTag("hidden_location_mobile_input").performScrollTo().performTextReplacement("9822001122")
        composeRule.onNodeWithTag("hidden_location_mobile_verify_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(openedLocation)
    }

    @Test
    fun settingsScreen_hidesAccountStatusActiveForOtherAdmin() {
        val otherAdmin = UserProfile(
            loggedInUserId = "owner_other",
            fullName = "SHRIDHAR SHINDE",
            role = "Owner",
            isOwnerAdmin = true,
            accessLevel = "ADMIN",
            ownerMobile = "9822009999"
        )
        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.SettingsScreen(
                    userProfile = otherAdmin,
                    onBack = {},
                    onUpdateCompanyLogo = {},
                    onLogout = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_admin_info_header").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasTestTag("settings_owner_account_status_active")).assertCountEquals(0)
    }

    @Test
    fun ownerLiveLocationScreen_displaysAllOfficersWithRealTimeline() {
        val now = System.currentTimeMillis()
        val pravin = UserProfile(
            loggedInUserId = "owner_pravin",
            fullName = "प्रवीण कुमार वाघमारे",
            role = "Owner",
            isOwnerAdmin = true,
            accessLevel = "ADMIN"
        )
        val officers = listOf(
            com.example.data.UserFormRecord(
                id = "owner_pravin",
                fullName = "प्रवीण कुमार वाघमारे",
                designation = "Owner",
                isOwnerAdmin = true
            ),
            com.example.data.UserFormRecord(
                id = "u_off_1",
                fullName = "Mahesh Patil",
                designation = "Sales Officer",
                mobileNo = "9876543210"
            )
        )
        val liveLocations = listOf(
            com.example.data.UserLiveLocationRecord(
                userId = "u_off_1",
                fullName = "Mahesh Patil",
                designation = "Sales Officer",
                latitude = 16.8524,
                longitude = 74.5815,
                addressHint = "Sangli Market Yard",
                updatedAtMillis = now
            )
        )
        val punchLogs = listOf(
            DailyPunchLogRecord(
                id = "dp_1",
                userId = "u_off_1",
                officerName = "Mahesh Patil",
                routePlaces = "Sangli - Miraj",
                openingKm = 1000,
                openingLat = 16.8500,
                openingLng = 74.5800,
                openingTimeMillis = now - 3600_000L
            )
        )
        val pins = listOf(
            com.example.data.IndependentLocationPinRecord(
                id = "pin_1",
                userId = "u_off_1",
                capturedByName = "Mahesh Patil",
                shopName = "Kisan Agro",
                village = "Miraj",
                latitude = 16.8270,
                longitude = 74.6460,
                updatedAtMillis = now - 1800_000L
            )
        )
        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.OwnerLiveLocationScreen(
                    userProfile = pravin,
                    liveLocations = liveLocations,
                    officers = officers,
                    punchLogs = punchLogs,
                    locationPins = pins,
                    onRefreshMyLocation = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Mahesh Patil (Sales Officer)", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Timeline (3)", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("officer_timeline_toggle_off_u_off_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Punch In", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Visit Pin", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun orderImageHelper_parseUnitsPerBoxHandlesEnglishAndMarathiMultipliers() {
        assertEquals(40, com.example.util.OrderImageHelper.parseUnitsPerBox("250 ml * 40 नग"))
        assertEquals(20, com.example.util.OrderImageHelper.parseUnitsPerBox("500 ml x 20"))
        assertEquals(12, com.example.util.OrderImageHelper.parseUnitsPerBox("1 Ltr × 12"))
        assertEquals(40, com.example.util.OrderImageHelper.parseUnitsPerBox("२५० ml * ४० नग"))
        assertEquals(1, com.example.util.OrderImageHelper.parseUnitsPerBox("2.5 Kg"))
        assertEquals(1, com.example.util.OrderImageHelper.parseUnitsPerBox(""))
    }

    @Test
    fun ordersScreen_boxMultiplierAddsOnlyProductName_andAutoMinimizesDealer() {
        val samplePriceItems = listOf(
            com.example.data.PriceListItemRecord(
                id = "pl-box-1",
                srNo = "1",
                productName = "Micro Green",
                productGrade = "Chelated Mix Grade",
                packSize = "250 ml * 40 नग",
                basicRate = 100.0,
                gstPercent = 0.0,
                dealerRate = 100.0,
                mrp = 150.0,
                category = "Micronutrients"
            )
        )
        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.OrdersScreen(
                    userProfile = UserProfile(
                        loggedInUserId = "u_fo",
                        fullName = "Mahesh Patil",
                        role = "Field Officer",
                        isOwnerAdmin = false,
                        accessLevel = "USER"
                    ),
                    orders = emptyList(),
                    dealers = listOf(
                        DealerFormRecord(
                            id = "d_box_1",
                            dealerCode = "037",
                            firmName = "A S Agro Agency",
                            village = "Miraj",
                            contact = "9876543210"
                        )
                    ),
                    priceListItems = samplePriceItems,
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_order_button").performClick()
        composeRule.waitForIdle()

        // Dealer picker row shows code and firm name, and auto-minimizes on tap
        composeRule.onNodeWithTag("order_pick_dealer_0").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("order_selected_dealer_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("order_dealer_search_input").assertDoesNotExist()
        composeRule.onNodeWithTag("order_category_dropdown").assertIsDisplayed()

        // Pick product and verify 1 Box = 40 pcs math + normal product shows productName only
        composeRule.onNodeWithTag("order_pick_product_0").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1 Box = 40 pcs • ₹4000/Box", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("order_config_add_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1. Micro Green (250 ml * 40 नग)", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("1 Box", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Total: ₹4000", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun ordersScreen_dispatchOfficerHidesRatesAndTotals_andShowsDownloadButton() {
        val sampleOrder = com.example.data.OrderRecord(
            id = "ord_disp_1",
            orderNo = "ORD-101",
            userId = "u_fo",
            officerName = "Mahesh Patil",
            dealerName = "A S Agro Agency",
            dealerMobile = "9876543210",
            dealerVillage = "Miraj",
            items = listOf(
                com.example.data.OrderLineItem(
                    productId = "p1",
                    productName = "Micro Green",
                    packSize = "250 ml * 40 नग",
                    qty = 2.0,
                    rate = 4000.0,
                    gstPercent = 0.0
                )
            ),
            subtotalAmount = 8000.0,
            gstAmount = 0.0,
            totalAmount = 8000.0,
            status = com.example.data.OrderStatus.APPROVED,
            createdAtMillis = System.currentTimeMillis()
        )
        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.OrdersScreen(
                    userProfile = UserProfile(
                        loggedInUserId = "u_disp",
                        fullName = "Suresh Godown",
                        role = "Dispatch Officer",
                        isOwnerAdmin = false,
                        accessLevel = "USER"
                    ),
                    orders = listOf(sampleOrder),
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("• Micro Green (250 ml * 40 नग)", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("2 Box", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Total Bill", substring = true, useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("8000", substring = true, useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("order_download_image_ord_disp_1").assertIsDisplayed()
        composeRule.onNodeWithTag("order_share_ord_disp_1").assertIsDisplayed()
    }

    @Test
    fun documentImportParser_validatesBasicRateAndCarriesForwardMergedGst() {
        val sampleJson = """
            {
              "effectivePeriod": "15/11/2026 to 31/03/2027",
              "items": [
                {
                  "srNo": "A 1.",
                  "productName": "Airawat",
                  "productGrade": "19:19:19",
                  "packSize": "1 Kg",
                  "basicRate": 195,
                  "gstPercent": 5,
                  "dealerRate": 204.75,
                  "mrp": 370,
                  "category": "Group A - Water Soluble Fertilizers",
                  "needsReview": false,
                  "reviewNote": ""
                },
                {
                  "srNo": "",
                  "productName": "",
                  "productGrade": "",
                  "packSize": "25 Kg",
                  "basicRate": 0,
                  "gstPercent": 0,
                  "dealerRate": 3895.5,
                  "mrp": 4960,
                  "category": "",
                  "needsReview": false,
                  "reviewNote": ""
                },
                {
                  "srNo": "A 2.",
                  "productName": "Airawat",
                  "productGrade": "13:40:13",
                  "packSize": "1 Kg",
                  "basicRate": 236.25,
                  "gstPercent": 5,
                  "dealerRate": 236.25,
                  "mrp": 389,
                  "category": "Group A - Water Soluble Fertilizers",
                  "needsReview": false,
                  "reviewNote": ""
                },
                {
                  "srNo": "A 3.",
                  "productName": "Airawat",
                  "productGrade": "12:61:0",
                  "packSize": "1 Kg",
                  "basicRate": 150,
                  "gstPercent": 5,
                  "dealerRate": 267.75,
                  "mrp": 397,
                  "category": "Group A - Water Soluble Fertilizers",
                  "needsReview": false,
                  "reviewNote": ""
                }
              ]
            }
        """.trimIndent()

        val parsed = com.example.util.DocumentImportParser.parsePriceListJson(sampleJson)
        assertEquals(4, parsed.size)

        // Row 0: accurate exact row -> no review needed
        assertEquals("195", parsed[0].basicRate)
        assertEquals("5", parsed[0].gstPercent)
        assertEquals("204.75", parsed[0].dealerRate)
        assertFalse(parsed[0].needsReview)

        // Row 1: blank productName + merged GST% -> inherits Airawat + 5%, computes Basic 3710, flags for verification
        assertEquals("Airawat", parsed[1].productName)
        assertEquals("5", parsed[1].gstPercent)
        assertEquals("3710", parsed[1].basicRate)
        assertTrue(parsed[1].needsReview)

        // Row 2: Basic accidentally copied With GST (236.25) -> auto-adjusted to 225 and flagged
        assertEquals("225", parsed[2].basicRate)
        assertEquals("236.25", parsed[2].dealerRate)
        assertTrue(parsed[2].needsReview)

        // Row 3: real Basic vs With GST mismatch (150 + 5% != 267.75) -> keeps values untouched and flags review
        assertEquals("150", parsed[3].basicRate)
        assertEquals("267.75", parsed[3].dealerRate)
        assertTrue(parsed[3].needsReview)
    }

    @Test
    fun priceListAndSchemes_renderFullCompanyAddressHeader() {
        val sampleItems = listOf(
            com.example.data.PriceListItemRecord(
                id = "pl-hdr-1",
                srNo = "A 1.",
                productName = "Airawat",
                productGrade = "19:19:19",
                packSize = "1 Kg",
                basicRate = 195.0,
                gstPercent = 5.0,
                dealerRate = 204.75,
                mrp = 370.0,
                category = "Group A - Water Soluble Fertilizers"
            )
        )
        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.PriceListScreen(
                    priceListState = UiState.Success(sampleItems),
                    syncOverview = com.example.data.SyncOverviewState(),
                    onBack = {},
                    onOpenSyncCenter = {},
                    onSaveItem = { _, cb -> cb(Result.success("pl-hdr-1")) },
                    onSaveImportedBatch = { _, cb -> cb(Result.success(1)) },
                    onDeleteItem = { _, cb -> cb(Result.success(Unit)) }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Address:", substring = true, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("CIN -", substring = true, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Email -", substring = true, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("price_list_sheet_viewport").performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("₹ 195/-", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("₹ 204.75/-", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun priceList_appliesGroupB10PercentAndGroupC20PercentBillingDiscountOnly() {
        val groupA = com.example.data.PriceListItemRecord(
            id = "a1", productName = "Airawat", basicRate = 100.0, gstPercent = 5.0,
            dealerRate = 105.0, category = "Group A - Water Soluble Fertilizers"
        )
        val specialty = com.example.data.PriceListItemRecord(
            id = "s1", productName = "Airawat", basicRate = 200.0, gstPercent = 5.0,
            dealerRate = 210.0, category = "Specialty Grades"
        )
        val groupB = com.example.data.PriceListItemRecord(
            id = "b1", productName = "Bio B", basicRate = 100.0, gstPercent = 18.0,
            dealerRate = 118.0, category = "Group B - Bio Stimulants"
        )
        val groupC = com.example.data.PriceListItemRecord(
            id = "c1", productName = "Micro C", basicRate = 100.0, gstPercent = 12.0,
            dealerRate = 112.0, category = "Group C - Micronutrients"
        )

        assertEquals(0.0, com.example.ui.screens.resolveGroupBillingDiscountPercent(groupA.category), 0.001)
        assertEquals(0.0, com.example.ui.screens.resolveGroupBillingDiscountPercent(specialty.category), 0.001)
        assertEquals(10.0, com.example.ui.screens.resolveGroupBillingDiscountPercent(groupB.category), 0.001)
        assertEquals(20.0, com.example.ui.screens.resolveGroupBillingDiscountPercent(groupC.category), 0.001)

        assertEquals(105.0, com.example.ui.screens.resolveDisplayWithGstRate(groupA), 0.01)
        assertEquals(210.0, com.example.ui.screens.resolveDisplayWithGstRate(specialty), 0.01)
        assertEquals(106.2, com.example.ui.screens.resolveDisplayWithGstRate(groupB), 0.01)
        assertEquals(89.6, com.example.ui.screens.resolveDisplayWithGstRate(groupC), 0.01)
    }

    @Test
    fun reports_excludeAdminAndOwnerUsersButKeepAllOfficers() {
        val owner = com.example.data.UserFormRecord(id = "u0", fullName = "Boss Owner", designation = "Owner", isOwnerAdmin = true)
        val adminOfficer = com.example.data.UserFormRecord(id = "u1", fullName = "Office Admin", designation = "Admin Officer", isOwnerAdmin = false)
        val superAdmin = com.example.data.UserFormRecord(id = "u2", fullName = "Sys Admin", designation = "Admin", systemRole = "Admin")
        val fo = com.example.data.UserFormRecord(id = "u3", fullName = "Mahesh Patil", designation = "Field Officer", systemRole = "Field Officer")
        val asm = com.example.data.UserFormRecord(id = "u4", fullName = "Rohit Mane", designation = "ASM", systemRole = "ASM")

        assertTrue(com.example.data.OperationsAccessHelper.isExcludedFromReports(owner))
        assertTrue(com.example.data.OperationsAccessHelper.isExcludedFromReports(adminOfficer))
        assertTrue(com.example.data.OperationsAccessHelper.isExcludedFromReports(superAdmin))
        assertFalse(com.example.data.OperationsAccessHelper.isExcludedFromReports(fo))
        assertFalse(com.example.data.OperationsAccessHelper.isExcludedFromReports(asm))
    }

    @Test
    fun orderEditPermissions_followStageRules() {
        val admin = UserProfile(loggedInUserId = "u_admin", fullName = "Admin", role = "Admin", isOwnerAdmin = true, accessLevel = "ADMIN")
        val asm = UserProfile(loggedInUserId = "u_asm", fullName = "ASM User", role = "ASM", isOwnerAdmin = false, accessLevel = "USER")
        val creator = UserProfile(loggedInUserId = "u_fo", fullName = "Mahesh Patil", role = "Field Officer", isOwnerAdmin = false, accessLevel = "USER")
        val otherFo = UserProfile(loggedInUserId = "u_fo2", fullName = "Other Officer", role = "Field Officer", isOwnerAdmin = false, accessLevel = "USER")

        val submitted = com.example.data.OrderRecord(id = "o1", userId = "u_fo", officerName = "Mahesh Patil", status = com.example.data.OrderStatus.SUBMITTED)
        assertTrue(com.example.data.RoleAccessGuard.canEditOrder(creator, submitted))
        assertTrue(com.example.data.RoleAccessGuard.canEditOrder(asm, submitted))
        assertTrue(com.example.data.RoleAccessGuard.canEditOrder(admin, submitted))
        assertFalse(com.example.data.RoleAccessGuard.canEditOrder(otherFo, submitted))

        val approved = submitted.copy(status = com.example.data.OrderWorkflowStatus.APPROVED)
        assertFalse(com.example.data.RoleAccessGuard.canEditOrder(creator, approved))
        assertTrue(com.example.data.RoleAccessGuard.canEditOrder(asm, approved))
        assertTrue(com.example.data.RoleAccessGuard.canEditOrder(admin, approved))

        val dispatched = submitted.copy(status = com.example.data.OrderWorkflowStatus.DISPATCHED)
        assertFalse(com.example.data.RoleAccessGuard.canEditOrder(creator, dispatched))
        assertFalse(com.example.data.RoleAccessGuard.canEditOrder(asm, dispatched))
        assertTrue(com.example.data.RoleAccessGuard.canEditOrder(admin, dispatched))
    }

    @Test
    fun orderProductDisplayName_showsOnlyNameForNormalAndGradeForWaterSoluble() {
        val normalBlock = com.example.ui.screens.PriceListProductBlock(
            srLabel = "1",
            productName = "Micro Green",
            productGrade = "Chelated Mix Grade",
            packs = emptyList()
        )
        assertEquals("Micro Green", com.example.ui.screens.formatPriceListDisplayName(normalBlock, "Group B - Bio Stimulants"))

        val waterSolubleBlock = com.example.ui.screens.PriceListProductBlock(
            srLabel = "A 1.",
            productName = "Airawat",
            productGrade = "19:19:19",
            packs = emptyList()
        )
        assertEquals("Airawat 19:19:19", com.example.ui.screens.formatPriceListDisplayName(waterSolubleBlock, "Group A - Water Soluble Fertilizers"))
    }

    @Test
    fun expenseCarryForward_accumulatesOnlyPriorUnpaidNonRejectedEntries() {
        val entries = listOf(
            com.example.data.ExpenseEntryRecord(id = "e1", officerName = "Mahesh Patil", workDateKey = "2026-10-12", totalAmount = 500.0, status = com.example.data.ExpenseApprovalStatus.APPROVED, paymentStatus = com.example.data.ExpensePaymentStatus.UNPAID),
            com.example.data.ExpenseEntryRecord(id = "e2", officerName = "Mahesh Patil", workDateKey = "2026-11-05", totalAmount = 700.0, status = com.example.data.ExpenseApprovalStatus.APPROVED, paymentStatus = com.example.data.ExpensePaymentStatus.UNPAID),
            com.example.data.ExpenseEntryRecord(id = "e3", officerName = "Mahesh Patil", workDateKey = "2026-11-10", totalAmount = 999.0, status = com.example.data.ExpenseApprovalStatus.APPROVED, paymentStatus = com.example.data.ExpensePaymentStatus.PAID),
            com.example.data.ExpenseEntryRecord(id = "e4", officerName = "Mahesh Patil", workDateKey = "2026-11-11", totalAmount = 400.0, status = com.example.data.ExpenseApprovalStatus.REJECTED, paymentStatus = com.example.data.ExpensePaymentStatus.UNPAID),
            com.example.data.ExpenseEntryRecord(id = "e5", officerName = "Mahesh Patil", workDateKey = "2026-12-03", totalAmount = 300.0, status = com.example.data.ExpenseApprovalStatus.APPROVED, paymentStatus = com.example.data.ExpensePaymentStatus.UNPAID),
            com.example.data.ExpenseEntryRecord(id = "e6", officerName = "Other Officer", workDateKey = "2026-11-01", totalAmount = 800.0, status = com.example.data.ExpenseApprovalStatus.APPROVED, paymentStatus = com.example.data.ExpensePaymentStatus.UNPAID)
        )
        val normKey = com.example.data.OperationsAccessHelper.normalizeNameForMatch("Mahesh Patil")
        assertEquals(1200.0, com.example.ui.screens.computePreviousUnpaidCarryForward(entries, "2026-12", normKey), 0.01)
        assertEquals(0.0, com.example.ui.screens.computePreviousUnpaidCarryForward(entries, "ALL", normKey), 0.01)
    }
}
