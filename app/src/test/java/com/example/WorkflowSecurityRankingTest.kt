package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.data.BlackwormDatabase
import com.example.data.CollectionReceiptRecord
import com.example.data.DailyPunchLogRecord
import com.example.data.DailyWorkPolicy
import com.example.data.DealerFormRecord
import com.example.data.ExpenseApprovalStatus
import com.example.data.ExpenseCategory
import com.example.data.ExpensePolicyEvaluator
import com.example.data.FormsRepository
import com.example.data.LoginRateLimiter
import com.example.data.MonthTargetEntry
import com.example.data.OfficerRankingEngine
import com.example.data.OrderLineItem
import com.example.data.OrderRecord
import com.example.data.OrderStatus
import com.example.data.PunchApprovalStatus
import com.example.data.RoleAccessGuard
import com.example.data.TargetSheet
import com.example.data.UserFormRecord
import com.example.data.UserProfile
import com.example.data.toEntity
import com.example.ui.screens.OrdersScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.viewmodel.UiState
import com.example.util.PhotoStorageHelper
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
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class WorkflowSecurityRankingTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun buildRepository(db: BlackwormDatabase): FormsRepository = FormsRepository(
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
        orderDao = db.orderDao()
    )

    private fun timeAt(year: Int, monthZeroBased: Int, day: Int, hour24: Int, minute: Int): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour24)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun uploadValidation_blocksUnsafeFilesAndOversizedPayloads_allowsDocumentsAndImages() {
        val blockedApk = PhotoStorageHelper.validateFileMetadata(
            fileName = "malicious_update.apk",
            mimeType = "application/vnd.android.package-archive",
            sizeBytes = 1024L
        )
        assertTrue(blockedApk.isFailure)
        assertTrue(blockedApk.exceptionOrNull() is SecurityException)

        val blockedScript = PhotoStorageHelper.validateFileMetadata(
            fileName = "runner.sh",
            mimeType = "application/x-sh",
            sizeBytes = 256L
        )
        assertTrue(blockedScript.isFailure)

        val oversizedPdf = PhotoStorageHelper.validateFileMetadata(
            fileName = "huge_catalog.pdf",
            mimeType = "application/pdf",
            sizeBytes = PhotoStorageHelper.MAX_UPLOAD_BYTES + 1L
        )
        assertTrue(oversizedPdf.isFailure)
        assertTrue(oversizedPdf.exceptionOrNull() is IllegalArgumentException)

        val validPdf = PhotoStorageHelper.validateFileMetadata(
            fileName = "target_sheet_2026.pdf",
            mimeType = "application/pdf",
            sizeBytes = 4L * 1024L * 1024L
        )
        assertTrue(validPdf.isSuccess)

        val validPhoto = PhotoStorageHelper.validateFileMetadata(
            fileName = "meter_reading.jpg",
            mimeType = "image/jpeg",
            sizeBytes = 850_000L
        )
        assertTrue(validPhoto.isSuccess)
    }

    @Test
    fun dailyWorkPolicy_enforcesNoonGraceCutoff_andSupportsUnlockRequestAndAdminUnlock() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BlackwormDatabase.getInstance(context)
        val repo = buildRepository(db)

        val yestKey = "2026-04-11"
        val morningGrace = timeAt(2026, Calendar.APRIL, 12, 10, 30)
        val afterNoonCutoff = timeAt(2026, Calendar.APRIL, 12, 12, 5)

        val openYesterdayLog = DailyPunchLogRecord(
            id = "dp_u_fo1_2026-04-11",
            userId = "u_fo1",
            officerName = "Mahesh Patil",
            designation = "Field Officer",
            workDateKey = yestKey,
            dateLabel = "11/04/2026",
            openingKm = 12000,
            status = PunchApprovalStatus.OPEN,
            isLocked = false
        )

        val graceEligibility = DailyWorkPolicy.evaluatePunchOutEligibility(
            log = openYesterdayLog,
            targetWorkDateKey = yestKey,
            nowMillis = morningGrace
        )
        assertTrue(graceEligibility is DailyWorkPolicy.PunchOutEligibility.Allowed)
        assertTrue((graceEligibility as DailyWorkPolicy.PunchOutEligibility.Allowed).isGraceWindow)

        val missedEligibility = DailyWorkPolicy.evaluatePunchOutEligibility(
            log = openYesterdayLog,
            targetWorkDateKey = yestKey,
            nowMillis = afterNoonCutoff
        )
        assertTrue(missedEligibility is DailyWorkPolicy.PunchOutEligibility.MissedWindow)

        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }
            db.dailyPunchLogDao().upsert(openYesterdayLog.toEntity(openYesterdayLog.id))

            // Punch-out past 12:00 PM fails with missed window error
            val blockedPunchOut = repo.punchOutClosingKm(
                userId = "u_fo1",
                officerName = "Mahesh Patil",
                designation = "Field Officer",
                closingKm = 12070,
                closingPhotoPath = "closing.jpg",
                routePlaces = "Tasgaon",
                travelExpenseAmount = 300.0,
                otherExpenseAmount = 50.0,
                billPhotoPath = "",
                lat = 17.0,
                lng = 74.6,
                workDateKeyOverride = yestKey,
                expenseType = ExpenseCategory.FUEL,
                nowMillis = afterNoonCutoff
            )
            assertTrue(blockedPunchOut.isFailure)

            // Officer submits missed punch unlock request
            val unlockRequested = repo.requestMissedPunchUnlock(
                logId = openYesterdayLog.id,
                userId = "u_fo1",
                officerName = "Mahesh Patil",
                designation = "Field Officer",
                reason = "Network outage near farm"
            ).getOrThrow()
            assertEquals(DailyWorkPolicy.STATUS_MISSED, unlockRequested.status)
            assertTrue(unlockRequested.isLocked)
            assertTrue(unlockRequested.missedUnlockRequested)

            val foActor = UserProfile(loggedInUserId = "u_fo1", fullName = "Mahesh Patil", role = "Field Officer", isOwnerAdmin = false, accessLevel = "USER")
            val asmActor = UserProfile(loggedInUserId = "u_asm1", fullName = "Amol Deshmukh", role = "ASM", isOwnerAdmin = false, accessLevel = "USER")

            // Field Officer cannot self-unlock
            val selfUnlock = repo.reviewDailyPunchLog(
                logId = openYesterdayLog.id,
                action = "UNLOCK",
                actorUserId = foActor.loggedInUserId,
                actorName = foActor.fullName,
                actorRole = foActor.role,
                remark = "Self",
                actorProfile = foActor
            )
            assertTrue(selfUnlock.isFailure)
            assertTrue(selfUnlock.exceptionOrNull() is SecurityException)

            // ASM unlocks it -> Officer can now complete Punch-Out even after 12:00 PM
            val unlocked = repo.reviewDailyPunchLog(
                logId = openYesterdayLog.id,
                action = "UNLOCK",
                actorUserId = asmActor.loggedInUserId,
                actorName = asmActor.fullName,
                actorRole = asmActor.role,
                remark = "Approved late closure",
                actorProfile = asmActor
            ).getOrThrow()
            assertEquals(PunchApprovalStatus.OPEN, unlocked.status)
            assertFalse(unlocked.isLocked)

            val completedAfterUnlock = repo.punchOutClosingKm(
                userId = "u_fo1",
                officerName = "Mahesh Patil",
                designation = "Field Officer",
                closingKm = 12070,
                closingPhotoPath = "closing.jpg",
                routePlaces = "Tasgaon",
                travelExpenseAmount = 300.0,
                otherExpenseAmount = 50.0,
                billPhotoPath = "",
                lat = 17.0,
                lng = 74.6,
                workDateKeyOverride = yestKey,
                expenseType = ExpenseCategory.FUEL,
                nowMillis = afterNoonCutoff
            ).getOrThrow()
            assertEquals(70, completedAfterUnlock.totalKm)
            assertEquals(PunchApprovalStatus.PENDING, completedAfterUnlock.status)
            assertTrue(completedAfterUnlock.isLocked)
        }
    }

    @Test
    fun expensePolicy_autoApprovesWithinCaps_flagsExceptions_andGuardsReviews() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BlackwormDatabase.getInstance(context)
        val repo = buildRepository(db)

        // Within limits: 80 KM -> ₹360 fuel allowance, claim ₹300 + ₹100 = ₹400 (no receipt needed <= ₹500)
        val autoEval = ExpensePolicyEvaluator.evaluate(
            category = ExpenseCategory.FUEL,
            totalKm = 80,
            travelAmount = 300.0,
            otherAmount = 100.0,
            hasBillAttachment = false
        )
        assertEquals(ExpenseApprovalStatus.AUTO_APPROVED, autoEval.status)

        // Missing bill above ₹500 -> PENDING
        val missingBillEval = ExpensePolicyEvaluator.evaluate(
            category = ExpenseCategory.FUEL,
            totalKm = 200,
            travelAmount = 700.0,
            otherAmount = 0.0,
            hasBillAttachment = false
        )
        assertEquals(ExpenseApprovalStatus.PENDING, missingBillEval.status)

        // Over fuel limit -> PENDING even with bill
        val overFuelEval = ExpensePolicyEvaluator.evaluate(
            category = ExpenseCategory.FUEL,
            totalKm = 40, // limit = max(150, 180) = 180
            travelAmount = 350.0,
            otherAmount = 0.0,
            hasBillAttachment = true
        )
        assertEquals(ExpenseApprovalStatus.PENDING, overFuelEval.status)

        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }

            val open = repo.punchInOpeningKm(
                userId = "u_fo2",
                officerName = "Ramesh Kale",
                designation = "Field Officer",
                openingKm = 5000,
                openingPhotoPath = "open.jpg",
                routePlaces = "Sangli - Miraj",
                lat = 16.8,
                lng = 74.5
            ).getOrThrow()

            val now = System.currentTimeMillis()
            repo.punchOutClosingKm(
                userId = "u_fo2",
                officerName = "Ramesh Kale",
                designation = "Field Officer",
                closingKm = 5040, // 40 KM
                closingPhotoPath = "close.jpg",
                routePlaces = "Sangli - Miraj",
                travelExpenseAmount = 450.0, // Exceeds 180 limit -> PENDING
                otherExpenseAmount = 200.0,
                billPhotoPath = "bill.jpg",
                lat = 16.85,
                lng = 74.6,
                workDateKeyOverride = open.workDateKey,
                expenseType = ExpenseCategory.FUEL,
                nowMillis = now
            ).getOrThrow()

            val expenses = db.expenseEntryDao().getAllSnapshot()
            assertEquals(1, expenses.size)
            val exp = expenses.first()
            assertEquals(ExpenseApprovalStatus.PENDING, exp.status)
            assertEquals(650.0, exp.totalAmount, 0.01)

            val fo = UserProfile(loggedInUserId = "u_fo2", fullName = "Ramesh Kale", role = "Field Officer", isOwnerAdmin = false, accessLevel = "USER")
            val dispatch = UserProfile(loggedInUserId = "u_disp", fullName = "Dispatch Team", role = "Dispatch Officer", isOwnerAdmin = false, accessLevel = "USER")
            val asm = UserProfile(loggedInUserId = "u_asm", fullName = "ASM Sir", role = "ASM", isOwnerAdmin = false, accessLevel = "USER")

            assertTrue(repo.reviewExpenseEntry(exp.id, ExpenseApprovalStatus.APPROVED, fo).exceptionOrNull() is SecurityException)
            assertTrue(repo.reviewExpenseEntry(exp.id, ExpenseApprovalStatus.APPROVED, dispatch).exceptionOrNull() is SecurityException)

            val approved = repo.reviewExpenseEntry(exp.id, ExpenseApprovalStatus.APPROVED, asm, "Verified toll").getOrThrow()
            assertEquals(ExpenseApprovalStatus.APPROVED, approved.status)
            assertEquals("ASM Sir", approved.reviewedByName)
        }
    }

    @Test
    fun orderWorkflow_enforcesMultiStageTransitionsAndRoleAccessGuards() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BlackwormDatabase.getInstance(context)
        val repo = buildRepository(db)

        val fo = UserProfile(loggedInUserId = "u_fo", fullName = "Sagar Mane", role = "Field Officer", isOwnerAdmin = false, accessLevel = "USER")
        val asm = UserProfile(loggedInUserId = "u_asm", fullName = "Nilesh Joshi", role = "ASM", isOwnerAdmin = false, accessLevel = "USER")
        val dispatch = UserProfile(loggedInUserId = "u_disp", fullName = "Vikram Pawar", role = "Dispatch Department", isOwnerAdmin = false, accessLevel = "USER")
        val otherFo = UserProfile(loggedInUserId = "u_fo_other", fullName = "Other Officer", role = "Field Officer", isOwnerAdmin = false, accessLevel = "USER")

        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }

            val created = repo.createAndSubmitOrder(
                actorProfile = fo,
                companyId = "comp_1",
                dealerName = "Mahalaxmi Agro Kendra",
                dealerMobile = "9876543210",
                dealerVillage = "Tasgaon",
                items = listOf(
                    OrderLineItem(productName = "Blackworm Humic", packSize = "1L", qty = 10.0, rate = 500.0, gstPercent = 18.0)
                )
            ).getOrThrow()

            assertEquals(OrderStatus.SUBMITTED, created.status)
            assertEquals(5000.0, created.subtotalAmount, 0.01)
            assertEquals(900.0, created.gstAmount, 0.01)
            assertEquals(5900.0, created.totalAmount, 0.01)
            assertEquals("ORD-100", created.orderNo)

            // Role violations blocked
            assertTrue(repo.advanceOrderStage(created.id, OrderStatus.APPROVED, fo).exceptionOrNull() is SecurityException)
            assertTrue(repo.advanceOrderStage(created.id, OrderStatus.APPROVED, dispatch).exceptionOrNull() is SecurityException)
            assertTrue(repo.advanceOrderStage(created.id, OrderStatus.DISPATCHED, fo, lrDocketNo = "LR1").exceptionOrNull() is SecurityException)

            // ASM approves
            val approved = repo.advanceOrderStage(created.id, OrderStatus.APPROVED, asm, remark = "Stock ok").getOrThrow()
            assertEquals(OrderStatus.APPROVED, approved.status)

            // Dispatch packs & dispatches (requires LR or Vehicle)
            assertTrue(repo.advanceOrderStage(created.id, OrderStatus.DISPATCHED, dispatch).isFailure)
            val packed = repo.advanceOrderStage(
                orderId = created.id,
                nextStatus = OrderStatus.PACKING,
                actorProfile = dispatch,
                packingBoxes = 4,
                packingWeightKg = 45.0
            ).getOrThrow()
            assertEquals(OrderStatus.PACKING, packed.status)
            assertEquals(4, packed.packingBoxes)

            val dispatched = repo.advanceOrderStage(
                orderId = created.id,
                nextStatus = OrderStatus.DISPATCHED,
                actorProfile = dispatch,
                lrDocketNo = "LR-7788",
                transporterName = "VRL Logistics",
                vehicleNo = "MH10AB1234"
            ).getOrThrow()
            assertEquals(OrderStatus.DISPATCHED, dispatched.status)
            assertEquals("LR-7788", dispatched.lrDocketNo)

            // Unrelated FO cannot deliver; Creator FO can confirm POD delivery
            assertTrue(repo.advanceOrderStage(created.id, OrderStatus.DELIVERED, otherFo).exceptionOrNull() is SecurityException)
            val delivered = repo.advanceOrderStage(
                orderId = created.id,
                nextStatus = OrderStatus.DELIVERED,
                actorProfile = fo,
                deliveredToName = "Raju Shet"
            ).getOrThrow()
            assertEquals(OrderStatus.DELIVERED, delivered.status)
            assertEquals("Raju Shet", delivered.deliveredToName)
        }
    }

    @Test
    fun officerRankingEngine_excludesOwners_groupsByDesignation_andRanksAccurately() {
        val users = listOf(
            UserFormRecord(id = "u_owner", fullName = "SHRIDHAR BALKRISHNA SHINDE", designation = "Owner", isOwnerAdmin = true, accountStatus = "ACTIVE"),
            UserFormRecord(id = "u_fo1", fullName = "Mahesh Patil", designation = "Field Officer", accountStatus = "ACTIVE"),
            UserFormRecord(id = "u_fo2", fullName = "Ramesh Kale", designation = "FO", accountStatus = "ACTIVE"),
            UserFormRecord(id = "u_asm1", fullName = "Amol Deshmukh", designation = "Area Sales Manager", accountStatus = "ACTIVE")
        )
        val allMonthsHigh = (1..12).map { MonthTargetEntry(sr = it, monthName = "M$it", targetLakh = 10.0, achieveLakh = 11.0) }
        val allMonthsLow = (1..12).map { MonthTargetEntry(sr = it, monthName = "M$it", targetLakh = 10.0, achieveLakh = 3.0) }

        val targetSheets = listOf(
            TargetSheet(id = "ts1", userId = "u_fo1", officerName = "Mahesh Patil", months = allMonthsHigh),
            TargetSheet(id = "ts2", userId = "u_fo2", officerName = "Ramesh Kale", months = allMonthsLow),
            TargetSheet(id = "ts3", userId = "u_owner", officerName = "SHRIDHAR BALKRISHNA SHINDE", months = allMonthsHigh)
        )
        val collections = listOf(
            CollectionReceiptRecord(id = "c1", userId = "u_fo1", collectedByName = "Mahesh Patil", collectedAmount = 95000.0),
            CollectionReceiptRecord(id = "c2", userId = "u_fo2", collectedByName = "Ramesh Kale", collectedAmount = 20000.0)
        )
        val orders = listOf(
            OrderRecord(id = "o1", orderNo = "ORD-1", userId = "u_fo1", officerName = "Mahesh Patil", officerDesignation = "Field Officer", totalAmount = 120000.0, status = OrderStatus.APPROVED),
            OrderRecord(id = "o2", orderNo = "ORD-2", userId = "u_fo2", officerName = "Ramesh Kale", officerDesignation = "Field Officer", totalAmount = 10000.0, status = OrderStatus.SUBMITTED) // unapproved doesn't count
        )
        val punches = listOf(
            DailyPunchLogRecord(id = "p1", userId = "u_fo1", officerName = "Mahesh Patil", designation = "Field Officer", totalKm = 65, status = PunchApprovalStatus.APPROVED),
            DailyPunchLogRecord(id = "p2", userId = "u_asm1", officerName = "Amol Deshmukh", designation = "ASM", totalKm = 40, status = PunchApprovalStatus.APPROVED)
        )

        val groups = OfficerRankingEngine.computeRankings(
            users = users,
            targetSheets = targetSheets,
            collections = collections,
            orders = orders,
            punchLogs = punches
        )

        // Owners excluded, ASM & Field Officer present
        assertTrue(groups.none { it.officers.any { o -> o.officerName.contains("SHRIDHAR") } })
        assertEquals(listOf("ASM", "Field Officer"), groups.map { it.designation })

        val foGroup = groups.first { it.designation == "Field Officer" }
        assertEquals(2, foGroup.officers.size)
        assertEquals("Mahesh Patil", foGroup.officers[0].officerName)
        assertEquals(1, foGroup.officers[0].rankInDesignation)
        assertTrue(foGroup.officers[0].starRating > foGroup.officers[1].starRating)
        assertTrue(foGroup.officers[0].starRating in 1.0..5.0)
    }

    @Test
    fun loginRateLimiter_locksOutAfterFiveFailures_andResetsOnSuccess() {
        LoginRateLimiter.clearAllForTests()
        val t0 = 1_700_000_000_000L
        assertTrue(LoginRateLimiter.checkAllowed(null, "User01", t0).isSuccess)

        repeat(4) { i ->
            LoginRateLimiter.recordFailure(null, "user01", t0 + i * 1000L)
            assertTrue(LoginRateLimiter.checkAllowed(null, "User01", t0 + i * 1000L + 500L).isSuccess)
        }

        // 5th failure triggers 60s lockout
        LoginRateLimiter.recordFailure(null, "USER01", t0 + 5000L)
        val blocked = LoginRateLimiter.checkAllowed(null, "user01", t0 + 10_000L)
        assertTrue(blocked.isFailure)
        assertTrue(blocked.exceptionOrNull() is SecurityException)

        // After 61 seconds lockout expires
        assertTrue(LoginRateLimiter.checkAllowed(null, "user01", t0 + 66_000L).isSuccess)

        // Successful login resets failures
        LoginRateLimiter.recordFailure(null, "user02", t0)
        LoginRateLimiter.recordSuccess(null, "user02")
        assertTrue(LoginRateLimiter.checkAllowed(null, "user02", t0 + 100L).isSuccess)
    }

    @Test
    fun ordersScreen_createOrderFormAndStageFiltersWorkEndToEnd() {
        var submittedDealer = ""
        var submittedItemsCount = 0

        composeRule.setContent {
            MaterialTheme {
                OrdersScreen(
                    userProfile = UserProfile(loggedInUserId = "u_fo", fullName = "Mahesh Patil", role = "Field Officer", isOwnerAdmin = false, accessLevel = "USER"),
                    orders = listOf(
                        OrderRecord(
                            id = "ord_1",
                            orderNo = "ORD-101",
                            userId = "u_fo",
                            officerName = "Mahesh Patil",
                            dealerName = "Existing Agro",
                            totalAmount = 4200.0,
                            status = OrderStatus.SUBMITTED
                        ),
                        OrderRecord(
                            id = "ord_2",
                            orderNo = "ORD-102",
                            userId = "u_fo",
                            officerName = "Mahesh Patil",
                            dealerName = "Dispatched Agro",
                            totalAmount = 8800.0,
                            status = OrderStatus.DISPATCHED,
                            lrDocketNo = "LR-99"
                        )
                    ),
                    dealers = listOf(DealerFormRecord(id = "d1", dealerCode = "D-01", firmName = "Krishi Seva")),
                    onBack = {},
                    onCreateOrder = { _, dealerName, _, _, items, _, cb ->
                        submittedDealer = dealerName
                        submittedItemsCount = items.size
                        cb(Result.success(OrderRecord(id = "new_1", orderNo = "ORD-103", dealerName = dealerName, status = OrderStatus.SUBMITTED)))
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("orders_screen").assertIsDisplayed()
        composeRule.onNodeWithText("ORD-101", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("order_status_filter_dropdown").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("order_filter_dispatched").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("ORD-102", substring = true).assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("ORD-101", substring = true).fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("new_order_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("order_entry_form").assertIsDisplayed()

        composeRule.onNodeWithTag("order_dealer_name_input").performScrollTo().performTextInput("Kisan Kendra")
        composeRule.onNodeWithTag("order_product_name_input").performScrollTo().performTextInput("Bio Zyme")
        composeRule.onNodeWithTag("order_qty_input").performScrollTo().performTextReplacement("5")
        composeRule.onNodeWithTag("order_rate_input").performScrollTo().performTextInput("240")
        composeRule.onNodeWithTag("order_add_line_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("submit_order_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("Kisan Kendra", submittedDealer)
        assertEquals(1, submittedItemsCount)
    }

    @Test
    fun reportsScreen_rankingTabDisplaysDesignationGroupsAndExcludesOwner() {
        composeRule.setContent {
            MaterialTheme {
                ReportsScreen(
                    userProfile = UserProfile(fullName = "Amol Deshmukh", role = "ASM", isOwnerAdmin = false, accessLevel = "USER"),
                    punchLogs = listOf(
                        DailyPunchLogRecord(id = "p1", userId = "u_fo1", officerName = "Mahesh Patil", designation = "Field Officer", totalKm = 60, status = PunchApprovalStatus.APPROVED)
                    ),
                    travelingSheetsState = UiState.Success(emptyList()),
                    targetSheetsState = UiState.Success(
                        listOf(
                            TargetSheet(
                                id = "ts1",
                                userId = "u_fo1",
                                officerName = "Mahesh Patil",
                                months = (1..12).map { MonthTargetEntry(sr = it, monthName = "M$it", targetLakh = 10.0, achieveLakh = 9.0) }
                            )
                        )
                    ),
                    users = listOf(
                        UserFormRecord(id = "u_owner", fullName = "Owner Hidden From Rank", designation = "Owner", isOwnerAdmin = true, accountStatus = "ACTIVE"),
                        UserFormRecord(id = "u_fo1", fullName = "Mahesh Patil", designation = "Field Officer", accountStatus = "ACTIVE")
                    ),
                    onBack = {},
                    orders = listOf(
                        OrderRecord(id = "o1", orderNo = "ORD-1", userId = "u_fo1", officerName = "Mahesh Patil", officerDesignation = "Field Officer", totalAmount = 50000.0, status = OrderStatus.APPROVED)
                    ),
                    collectionReceipts = listOf(
                        CollectionReceiptRecord(id = "c1", userId = "u_fo1", collectedByName = "Mahesh Patil", collectedAmount = 25000.0)
                    )
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("reports_ranking_tab").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("officer_ranking_section").assertIsDisplayed()
        composeRule.onNodeWithText("Mahesh Patil").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Owner Hidden From Rank").fetchSemanticsNodes().size)
    }
}
