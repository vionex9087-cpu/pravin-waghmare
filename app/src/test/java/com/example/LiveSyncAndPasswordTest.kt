package com.example

import android.content.Context
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.BlackwormDatabase
import com.example.data.DealerFormRecord
import com.example.data.DesignationCatalog
import com.example.data.FormDropdownCatalogs
import com.example.data.FormsRepository
import com.example.data.SyncOverviewState
import com.example.data.TargetSheet
import com.example.data.TargetSheetRepository
import com.example.data.TravelingDayEntry
import com.example.data.TravelingSheetRecord
import com.example.data.UserFormRecord
import com.example.data.UserProfile
import com.example.data.UserProfileStore
import com.example.data.currentDisplayDateTime
import com.example.data.toDomain
import com.example.data.toEntity
import com.example.ui.components.LocalCompanyLogoPath
import com.example.ui.components.rememberUniversalFilePicker
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DealerFormSheetScreen
import com.example.ui.screens.DealerListScreen
import com.example.ui.screens.EmployeeDetailContent
import com.example.ui.screens.PriceListScreen
import com.example.ui.screens.TargetSheetFormScreen
import com.example.ui.screens.TravelingSheetFormScreen
import com.example.ui.screens.UserFormSheetScreen
import com.example.ui.screens.UserManagementScreen
import com.example.ui.viewmodel.AppUserViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.DealerFormPdfGenerator
import com.example.util.NetworkMonitor
import com.example.util.PasswordSecurity
import com.example.util.UserFormPdfGenerator
import com.example.util.configureAppCheck
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class LiveSyncAndPasswordTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun passwordSecurity_sealAndUnseal_worksAndResetUpdatesSealedVault() {
        val sealed = PasswordSecurity.sealAdminViewPassword("SecretPass@2026")
        assertTrue(PasswordSecurity.isSealedPassword(sealed))
        assertEquals("SecretPass@2026", PasswordSecurity.unsealAdminViewPassword(sealed))
        assertTrue(PasswordSecurity.verifyPassword("SecretPass@2026", sealed))
        assertFalse(PasswordSecurity.verifyPassword("WrongPass", sealed))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BlackwormDatabase.getInstance(context)
        val formsRepo = FormsRepository(
            userFormDao = db.userFormDao(),
            dealerFormDao = db.dealerFormDao(),
            travelingSheetDao = db.travelingSheetDao(),
            targetSheetDao = db.targetSheetDao(),
            appNotificationDao = db.appNotificationDao(),
            priceListDao = db.priceListDao(),
            outstandingDao = db.outstandingDao(),
            syncConflictDao = db.syncConflictDao()
        )
        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }
            val record = UserFormRecord(
                id = "emp-seal-1",
                fullName = "Vikram Pawar",
                empCode = "BW-ASM-21",
                loginId = "vikram21",
                password = "OldPassword1",
                state = "Maharashtra (महाराष्ट्र)",
                district = "Pune",
                talukaTehsil = "Haveli",
                villageCity = "Wagholi",
                pinCode = "412207"
            )
            formsRepo.saveUserForm(record, "Owner").getOrThrow()
            val savedEntity = db.userFormDao().getById("emp-seal-1")!!
            assertTrue(PasswordSecurity.isSealedPassword(savedEntity.password))
            assertEquals("OldPassword1", PasswordSecurity.unsealAdminViewPassword(savedEntity.password))

            // Reset password persists both new hash and new sealed password
            formsRepo.resetUserPassword("emp-seal-1", "NewPass@99").getOrThrow()
            val resetEntity = db.userFormDao().getById("emp-seal-1")!!
            assertTrue(PasswordSecurity.verifyPassword("NewPass@99", resetEntity.passwordHash))
            assertEquals("NewPass@99", PasswordSecurity.unsealAdminViewPassword(resetEntity.password))

            withContext(Dispatchers.IO) { db.clearAllTables() }
        }
    }

    @Test
    fun userFormSheet_adminCanViewSavedPassword_employeeHidesLoginAccessAndModules() {
        val sealedPass = PasswordSecurity.sealAdminViewPassword("FieldPass#42")
        val hashedPass = PasswordSecurity.hashPassword("FieldPass#42")
        val user = UserFormRecord(
            id = "emp-ui-1",
            fullName = "Nilesh Mane",
            designation = "ASM",
            empCode = "BW-ASM-31",
            emailId = "nilesh.mane@gmail.com",
            loginId = "nilesh31",
            password = sealedPass,
            passwordHash = hashedPass,
            state = "Maharashtra (महाराष्ट्र)",
            district = "Sangli",
            talukaTehsil = "Miraj",
            villageCity = "Miraj",
            pinCode = "416410"
        )

        var isAdminState by mutableStateOf(true)

        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalCompanyLogoPath provides "") {
                    UserFormSheetScreen(
                        initialRecord = user,
                        existingUsers = listOf(user),
                        isAdmin = isAdminState,
                        onBack = {},
                        onSave = { _, cb -> cb(Result.success(user.id)) }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("uf_login_access_section").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("uf_password_locked_cell").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("TEAM CLOUD LINK", substring = true).assertDoesNotExist()
        // Admin immediately sees the saved password upon opening Profile Form
        composeRule.onNodeWithTag("uf_saved_password_value", useUnmergedTree = true)
            .assertTextEquals("FieldPass#42")

        // Tap eye icon -> masks saved password
        composeRule.onNodeWithTag("uf_view_password_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("uf_saved_password_value", useUnmergedTree = true)
            .assertTextEquals("••••••••")

        // Tap eye icon again -> reveals saved plaintext password again
        composeRule.onNodeWithTag("uf_view_password_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("uf_saved_password_value", useUnmergedTree = true)
            .assertTextEquals("FieldPass#42")

        // Switch to Employee mode -> entire Login & Access section is hidden
        isAdminState = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("uf_login_access_section").assertDoesNotExist()
        composeRule.onNodeWithTag("uf_password_locked_cell").assertDoesNotExist()
        composeRule.onNodeWithTag("uf_view_password_button").assertDoesNotExist()
    }

    @Test
    fun employeeDetailContent_hidesEnabledModulesAndLoginIdFromEmployees() {
        val user = UserFormRecord(
            id = "emp-detail-1",
            fullName = "Sagar Kadam",
            designation = "TSM",
            empCode = "BW-TSM-05",
            emailId = "sagar.kadam@gmail.com",
            loginId = "sagar05"
        )

        composeRule.setContent {
            MaterialTheme {
                EmployeeDetailContent(
                    user = user,
                    isAdmin = false,
                    onEditFullForm = {},
                    onSharePdf = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sagar Kadam").assertIsDisplayed()
        composeRule.onNodeWithText("Login ID:").assertDoesNotExist()
        composeRule.onNodeWithText("sagar05").assertDoesNotExist()
        composeRule.onNodeWithText("Enabled Modules", substring = true).assertDoesNotExist()
    }

    @Test
    fun directEmployeeLoginWithIdAndPassword_opensSessionDirectlyWithLinkedEmail() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BlackwormDatabase.getInstance(context)
        val store = UserProfileStore(context)
        val repo = TargetSheetRepository(db.targetSheetDao(), store)
        val formsRepo = FormsRepository(
            userFormDao = db.userFormDao(),
            dealerFormDao = db.dealerFormDao(),
            travelingSheetDao = db.travelingSheetDao(),
            targetSheetDao = db.targetSheetDao(),
            appNotificationDao = db.appNotificationDao(),
            priceListDao = db.priceListDao(),
            outstandingDao = db.outstandingDao(),
            syncConflictDao = db.syncConflictDao()
        )
        val vm = AppUserViewModel(
            appContext = context,
            repository = repo,
            formsRepository = formsRepo,
            database = db,
            profileStore = store,
            networkMonitor = NetworkMonitor(context)
        )

        val emp = UserFormRecord(
            id = "emp-direct-login-1",
            fullName = "Prashant Jadhav",
            designation = "ASM",
            empCode = "BW-ASM-44",
            loginId = "prashant44",
            password = "DirectPass#44",
            emailId = "Prashant.Jadhav@Gmail.com"
        )

        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }
            store.logout()
            formsRepo.saveUserForm(emp, "Owner").getOrThrow()

            val loginResult = CompletableDeferred<Result<String>>()
            vm.loginWithCredentialsUnified(context, "prashant44", "DirectPass#44") {
                loginResult.complete(it)
            }
            val result = withTimeout(5_000L) {
                while (!loginResult.isCompleted) {
                    ShadowLooper.idleMainLooper()
                    delay(20)
                }
                loginResult.await()
            }

            assertTrue("Expected direct login without email prompt, got: $result", result.isSuccess)
            withTimeout(5_000L) {
                while (!vm.profileState.value.isAuthenticated || vm.profileState.value.loggedInUserId != emp.id) {
                    ShadowLooper.idleMainLooper()
                    delay(20)
                }
            }
            assertFalse(vm.profileState.value.isAdmin)
            assertEquals("prashant.jadhav@gmail.com", vm.profileState.value.linkedEmail)

            store.logout()
            withContext(Dispatchers.IO) { db.clearAllTables() }
        }
    }

    @Test
    fun travelingSheetFormScreen_refreshesLiveWhenRemoteSyncUpdatesSheet() {
        val day1 = TravelingDayEntry(
            dayOfMonth = 1,
            date = "01/04/2026",
            dayName = "WED",
            route = "Tasgaon HQ",
            openingKm = 100,
            closingKm = 150
        )
        val initial = TravelingSheetRecord(
            id = "tr-live-1",
            officerName = "Amol Shinde",
            designation = "ASM",
            monthNumber = 4,
            yearNumber = 2026,
            monthYearLabel = "APRIL-2026",
            days = listOf(day1),
            updatedAtMillis = 1000L
        )
        val remoteUpdate = initial.copy(
            days = listOf(day1.copy(route = "Sangli Miraj Kupwad", closingKm = 195)),
            updatedAtMillis = 5000L
        )

        var sheetsState by mutableStateOf(listOf(initial))

        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalCompanyLogoPath provides "") {
                    TravelingSheetFormScreen(
                        initialRecord = initial,
                        defaultOfficerName = "Amol Shinde",
                        defaultDesignation = "ASM",
                        isAdmin = false,
                        allSheets = sheetsState,
                        onBack = {},
                        onSave = { _, cb -> cb(Result.success(initial.id)) }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Tasgaon HQ", substring = true).assertIsDisplayed()

        // Simulate real-time Firestore push arriving while Traveling Sheet is open
        sheetsState = listOf(remoteUpdate)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sangli Miraj Kupwad", substring = true).assertIsDisplayed()
    }

    @Test
    fun startupSafetyGuards_appCheckAndCleanBoot_doNotThrow() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        configureAppCheck(context, null)
        BlackwormApplication.markCleanBoot(context)
        val prefs = context.getSharedPreferences(BlackwormApplication.PREFS_NAME, Context.MODE_PRIVATE)
        assertEquals(0, prefs.getInt(BlackwormApplication.KEY_STARTUP_CRASH_COUNT, -1))
    }

    @Test
    fun travelingSheetCompactSerialization_preservesAllDayFieldsOnRoundtrip() {
        val days = listOf(
            TravelingDayEntry(
                dayOfMonth = 1,
                date = "01/04/2026",
                dayName = "WED",
                isSunday = false,
                route = "Miraj - Sangli",
                openingKm = 1200,
                closingKm = 1265,
                manualKm = null,
                amount = 260.0,
                otherExpense = 50.0
            ),
            TravelingDayEntry(
                dayOfMonth = 5,
                date = "05/04/2026",
                dayName = "SUN",
                isSunday = true,
                route = "SUNDAY / OFF",
                openingKm = 0,
                closingKm = 0,
                manualKm = 15,
                amount = 60.0,
                otherExpense = 0.0
            )
        )
        val record = TravelingSheetRecord(
            id = "tr_test_1",
            userId = "u_1",
            officerName = "Amol Shinde",
            designation = "ASM",
            monthNumber = 4,
            yearNumber = 2026,
            monthYearLabel = "APRIL-2026",
            days = days
        )
        val entity = record.toEntity("tr_test_1", 1000L, 2000L)
        val roundtrip = entity.toDomain()

        assertEquals(2, roundtrip.days.size)
        assertEquals("Miraj - Sangli", roundtrip.days[0].route)
        assertEquals(1200, roundtrip.days[0].openingKm)
        assertEquals(1265, roundtrip.days[0].closingKm)
        assertEquals(null, roundtrip.days[0].manualKm)
        assertEquals(260.0, roundtrip.days[0].amount, 0.001)
        assertEquals(50.0, roundtrip.days[0].otherExpense, 0.001)

        assertTrue(roundtrip.days[1].isSunday)
        assertEquals("SUNDAY / OFF", roundtrip.days[1].route)
        assertEquals(15, roundtrip.days[1].manualKm)
        assertEquals(60.0, roundtrip.days[1].amount, 0.001)
    }

    @Test
    fun saveUserForm_blocksDuplicateNameAndDuplicateMobile() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BlackwormDatabase.getInstance(context)
        val formsRepo = FormsRepository(
            userFormDao = db.userFormDao(),
            dealerFormDao = db.dealerFormDao(),
            travelingSheetDao = db.travelingSheetDao(),
            targetSheetDao = db.targetSheetDao(),
            appNotificationDao = db.appNotificationDao(),
            priceListDao = db.priceListDao(),
            outstandingDao = db.outstandingDao(),
            syncConflictDao = db.syncConflictDao()
        )
        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }
            val first = UserFormRecord(
                id = "dup-user-1",
                fullName = "Shridhar Shinde",
                empCode = "BW-ASM-71",
                loginId = "shridhar71",
                password = "Pass@71",
                mobileNo = "9876543210"
            )
            formsRepo.saveUserForm(first, "Owner").getOrThrow()

            // Duplicate normalized fullName (extra spaces + different case)
            val dupName = UserFormRecord(
                id = "dup-user-2",
                fullName = "  shridhar   SHINDE ",
                empCode = "BW-ASM-72",
                loginId = "shridhar72",
                password = "Pass@72",
                mobileNo = "9123456789"
            )
            val dupNameRes = formsRepo.saveUserForm(dupName, "Owner")
            assertTrue(dupNameRes.isFailure)

            // Duplicate 10-digit mobile with +91 country code
            val dupMobile = UserFormRecord(
                id = "dup-user-3",
                fullName = "Rajesh Patil",
                empCode = "BW-ASM-73",
                loginId = "rajesh73",
                password = "Pass@73",
                mobileNo = "+919876543210"
            )
            val dupMobileRes = formsRepo.saveUserForm(dupMobile, "Owner")
            assertTrue(dupMobileRes.isFailure)

            // Updating the same user with own ID succeeds
            val selfEdit = first.copy(designation = "RSM")
            val selfRes = formsRepo.saveUserForm(selfEdit, "Owner")
            assertTrue(selfRes.isSuccess)

            withContext(Dispatchers.IO) { db.clearAllTables() }
        }
    }

    @Test
    fun userManagementAndDealerList_updatedChromeWithoutCloudBanner() {
        val sampleUser = UserFormRecord(
            id = "u-ui-1",
            fullName = "Sanket Kulkarni",
            empCode = "BW-ASM-81"
        )
        val sampleDealer = DealerFormRecord(
            id = "d-ui-1",
            dealerCode = "101",
            firmName = "Krushi Seva Kendra",
            officerName = "Sanket Kulkarni"
        )

        var screenMode by mutableStateOf("users")
        composeRule.setContent {
            MaterialTheme {
                when (screenMode) {
                    "users" -> UserManagementScreen(
                        isAdmin = true,
                        allowedModuleIds = null,
                        formsState = UiState.Success(listOf(sampleUser)),
                        onBack = {},
                        onOpenFullProfileForm = {},
                        onSelectBottomTab = {}
                    )
                    else -> DealerListScreen(
                        userProfile = UserProfile(isOwnerAdmin = true, fullName = "Owner"),
                        dealersState = UiState.Success(listOf(sampleDealer)),
                        users = listOf(sampleUser),
                        onBack = {},
                        onCreateDealer = {},
                        onOpenDealer = {},
                        onSelectBottomTab = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("user_management_cloud_banner").assertDoesNotExist()
        composeRule.onNodeWithText("Company Team Cloud Active", substring = true).assertDoesNotExist()

        screenMode = "dealers"
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("create_dealer_form_fab").assertIsDisplayed()
        composeRule.onNodeWithTag("df_search_input").assertIsDisplayed()
    }

    @Test
    fun travelingAndTargetSheets_showCompactTopBarActionsAndMonthPill() {
        val day1 = TravelingDayEntry(
            dayOfMonth = 1,
            date = "01/04/2026",
            dayName = "WED",
            route = "SANGLI - MIRAJ - KUPWAD - TASGAON - PALUS - VITA"
        )
        val travel = TravelingSheetRecord(
            id = "tr-compact-1",
            officerName = "Amol Shinde",
            designation = "ASM",
            monthNumber = 4,
            yearNumber = 2026,
            monthYearLabel = "APRIL-2026",
            days = listOf(day1)
        )
        val target = TargetSheet(
            id = "ts-compact-1",
            officerName = "Amol Shinde",
            yearLabel = "2026-27"
        )

        var mode by mutableStateOf("travel")
        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalCompanyLogoPath provides "") {
                    if (mode == "travel") {
                        TravelingSheetFormScreen(
                            initialRecord = travel,
                            defaultOfficerName = "Amol Shinde",
                            defaultDesignation = "ASM",
                            isAdmin = true,
                            allSheets = listOf(travel),
                            onBack = {},
                            onSave = { _, cb -> cb(Result.success(travel.id)) }
                        )
                    } else {
                        TargetSheetFormScreen(
                            initialSheet = target,
                            defaultOfficerName = "Amol Shinde",
                            isAdmin = true,
                            allSheets = listOf(target),
                            onBack = {},
                            onSave = { _, cb -> cb(Result.success(target.id)) }
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tr_month_selector_pill").assertIsDisplayed()
        composeRule.onNodeWithText("Apr 26", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("tr_save_button").assertIsDisplayed()

        mode = "target"
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ts_save_button").assertIsDisplayed()
        composeRule.onNodeWithText("Save", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Save Sheet", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun dealerFormSheetScreen_opensForNewAndExistingDealerWithoutCrashing() {
        val sampleDealer = DealerFormRecord(
            id = "df-open-1",
            dealerCode = "105",
            firmName = "Mahalaxmi Agro Agency",
            proprietorName = "Suresh Patil",
            officerName = "Amol Shinde"
        )
        var currentDealer by mutableStateOf<DealerFormRecord?>(null)
        val ownerProfile = UserProfile(
            fullName = "Amol Shinde",
            role = "Owner",
            isOwnerAdmin = true,
            loggedInUserId = "owner-1"
        )
        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalCompanyLogoPath provides "") {
                    val active = currentDealer
                    if (active == null) {
                        com.example.ui.screens.DealerListScreen(
                            userProfile = ownerProfile,
                            dealersState = UiState.Success(listOf(sampleDealer)),
                            users = emptyList(),
                            onBack = {},
                            onCreateDealer = {
                                currentDealer = DealerFormRecord(dealerCode = "106", officerName = "Amol Shinde")
                            },
                            onOpenDealer = { picked ->
                                currentDealer = picked
                            },
                            onSelectBottomTab = {}
                        )
                    } else {
                        com.example.ui.screens.DealerFormSheetScreen(
                            initialRecord = active,
                            defaultOfficerName = "Amol Shinde",
                            onBack = { currentDealer = null },
                            onSave = { rec, cb -> cb(Result.success(rec)) }
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        // 1) Tap existing dealer card from Dealer Management list -> opens Dealer Form
        composeRule.onNodeWithTag("dealer_form_card_${sampleDealer.id}").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("df_save_button").assertIsDisplayed()
        composeRule.onNodeWithTag("df_form_share_pdf_button").assertIsDisplayed()
        composeRule.onNodeWithText("Mahalaxmi Agro Agency", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("df_firm_name_input").performClick()
        composeRule.waitForIdle()

        // 2) Go back and tap Add Dealer (+) -> opens new blank Dealer Form
        composeRule.onNodeWithTag("df_form_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("create_dealer_form_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("df_save_button").assertIsDisplayed()
        composeRule.onNodeWithTag("df_firm_name_input").assertIsDisplayed()
    }

    @Test
    fun systemRoleCatalogUsesAsm_andDealerFormAutoPopulatesFormattedDateTime() {
        assertTrue(DesignationCatalog.options.contains("ASM"))
        assertFalse(DesignationCatalog.options.contains("SM"))
        assertTrue(FormDropdownCatalogs.systemRoles.contains("ASM"))
        assertFalse(FormDropdownCatalogs.systemRoles.contains("SM"))

        val autoNow = currentDisplayDateTime()
        val pattern = Regex("""^\d{2} / [A-Z][a-z]{2} / \d{4} \. \d{2}:\d{2} (AM|PM)$""")
        assertTrue("Unexpected DateTime format: $autoNow", pattern.matches(autoNow))

        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalCompanyLogoPath provides "") {
                    DealerFormSheetScreen(
                        initialRecord = DealerFormRecord(dealerCode = "108", officerName = "Amol Shinde"),
                        defaultOfficerName = "Amol Shinde",
                        onBack = {},
                        onSave = { rec, cb -> cb(Result.success(rec)) }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("df_sign_datetime_cell").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(autoNow, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun dashboardHeader_displaysFullNameAndDesignationOnSameLine_andTilesRenderCleanly() {
        var clickedTraveling = false
        val profile = UserProfile(
            fullName = "SHRIDHAR BALKRISHNA SHINDE",
            role = "Owner",
            isOwnerAdmin = true,
            isAuthenticated = true
        )

        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalCompanyLogoPath provides "") {
                    DashboardScreen(
                        userProfile = profile,
                        onModuleClick = { if (it.id == "traveling") clickedTraveling = true },
                        onSelectBottomTab = {},
                        onUserBannerClick = {},
                        onNotificationsClick = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val nameBounds = composeRule.onNodeWithTag("header_owner_name", useUnmergedTree = true)
            .assertIsDisplayed()
            .getBoundsInRoot()
        val roleBounds = composeRule.onNodeWithTag("header_owner_role", useUnmergedTree = true)
            .assertIsDisplayed()
            .getBoundsInRoot()

        // Name and designation pill must sit side-by-side on the exact same horizontal row (not stacked vertically)
        assertTrue("Role pill must be to the right of name", roleBounds.left >= nameBounds.right - 2.dp)
        val verticalOverlap = roleBounds.top < nameBounds.bottom && roleBounds.bottom > nameBounds.top
        assertTrue("Name and role must share a single horizontal line", verticalOverlap)

        composeRule.onNodeWithTag("tile_traveling").assertIsDisplayed().performClick()
        assertTrue(clickedTraveling)
    }

    @Test
    fun travelingSheet_hidesThreeLineMenu_showsFullTitleAndCompactOfficerDropdown() {
        val sampleUser = UserFormRecord(
            id = "u-tr-1",
            fullName = "Amol Shinde",
            designation = "ASM"
        )
        val sheet = TravelingSheetRecord(
            id = "tr-ui-1",
            officerName = "Shridhar Shinde",
            designation = "Owner",
            monthNumber = 4,
            yearNumber = 2026,
            monthYearLabel = "APRIL-2026",
            days = listOf(
                TravelingDayEntry(
                    dayOfMonth = 1,
                    date = "01/04/2026",
                    dayName = "WED",
                    route = "SANGLI - MIRAJ",
                    openingKm = 100,
                    closingKm = 150
                )
            )
        )

        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalCompanyLogoPath provides "") {
                    TravelingSheetFormScreen(
                        initialRecord = sheet,
                        defaultOfficerName = "Shridhar Shinde",
                        defaultDesignation = "Owner",
                        isAdmin = true,
                        users = listOf(sampleUser),
                        allSheets = listOf(sheet),
                        onOpenAllSheets = {},
                        onBack = {},
                        onSave = { _, cb -> cb(Result.success(sheet.id)) }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        // 3 horizontal lines icon must be removed, and "Traveling" title must display cleanly
        composeRule.onNodeWithTag("tr_all_sheets_button").assertDoesNotExist()
        composeRule.onNodeWithTag("tr_topbar_title", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Traveling")

        // Compact officer selector box (~24dp tall, <= 28dp)
        val selectorBounds = composeRule.onNodeWithTag("tr_user_dropdown_selector")
            .assertIsDisplayed()
            .getBoundsInRoot()
        assertTrue(
            "Officer selector should be compact (height=${selectorBounds.bottom - selectorBounds.top})",
            (selectorBounds.bottom - selectorBounds.top) <= 28.dp
        )

        // All headers including OPENING KM / CLOSING KM / OTHER EXPENSE are displayed cleanly
        composeRule.onNodeWithText("OPENING KM", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("CLOSING KM", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("OTHER EXPENSE", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun targetSheet_hidesThreeLineMenu_compactsSelector_andDisplaysFullLongOfficerName() {
        val longOfficer = UserFormRecord(
            id = "u-long-1",
            fullName = "SHRIDHAR BALKRISHNA SHINDE",
            designation = "ASM",
            empCode = "BW-EMP-100"
        )
        val sheet = TargetSheet(
            id = "ts-long-1",
            userId = longOfficer.id,
            officerName = "SHRIDHAR BALKRISHNA SHINDE",
            centerHq = "SANGLI"
        )

        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalCompanyLogoPath provides "") {
                    TargetSheetFormScreen(
                        initialSheet = sheet,
                        defaultOfficerName = "SHRIDHAR BALKRISHNA SHINDE",
                        isAdmin = true,
                        users = listOf(longOfficer),
                        allSheets = listOf(sheet),
                        onOpenAllSheets = {},
                        onBack = {},
                        onSave = { _, cb -> cb(Result.success(sheet.id)) }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ts_all_sheets_button").assertDoesNotExist()
        val pdfBounds = composeRule.onNodeWithTag("ts_form_share_pdf_button")
            .assertIsDisplayed()
            .getBoundsInRoot()
        val saveBounds = composeRule.onNodeWithTag("ts_save_button")
            .assertIsDisplayed()
            .getBoundsInRoot()
        composeRule.onNodeWithText("Save Sheet", useUnmergedTree = true).assertDoesNotExist()

        val selectorBounds = composeRule.onNodeWithTag("ts_user_dropdown_selector")
            .assertIsDisplayed()
            .getBoundsInRoot()
        assertTrue(
            "Target officer selector should be compact (~24dp, got ${selectorBounds.bottom - selectorBounds.top})",
            (selectorBounds.bottom - selectorBounds.top) <= 28.dp
        )
        assertTrue(
            "PDF button should sit right of officer dropdown on the same horizontal row",
            pdfBounds.left >= selectorBounds.right - 2.dp &&
                pdfBounds.top < selectorBounds.bottom &&
                pdfBounds.bottom > selectorBounds.top
        )
        assertTrue(
            "Save button should sit right of PDF button on the same horizontal row",
            saveBounds.left >= pdfBounds.right - 2.dp &&
                saveBounds.top < selectorBounds.bottom &&
                saveBounds.bottom > selectorBounds.top
        )
        composeRule.onNode(
            hasTestTag("ts_user_dropdown_selector") and hasText("SHRIDHAR BALKRISHNA SHINDE")
        ).assertIsDisplayed()
        composeRule.onNode(
            hasTestTag("ts_user_dropdown_selector") and hasAnyDescendant(hasText("SHRIDHAR BALKRISHNA SHINDE")),
            useUnmergedTree = true
        ).assertIsDisplayed()
    }

    @Test
    fun travelingSheet_displaysFullLongOfficerNameInCompactDropdown() {
        val longOfficer = UserFormRecord(
            id = "u-tr-long",
            fullName = "SHRIDHAR BALKRISHNA SHINDE",
            designation = "ASM"
        )
        val sheet = TravelingSheetRecord(
            id = "tr-long-1",
            userId = longOfficer.id,
            officerName = "SHRIDHAR BALKRISHNA SHINDE",
            designation = "OWNER",
            monthNumber = 4,
            yearNumber = 2026,
            monthYearLabel = "APRIL-2026"
        )

        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalCompanyLogoPath provides "") {
                    TravelingSheetFormScreen(
                        initialRecord = sheet,
                        defaultOfficerName = "SHRIDHAR BALKRISHNA SHINDE",
                        defaultDesignation = "Owner",
                        isAdmin = true,
                        users = listOf(longOfficer),
                        allSheets = listOf(sheet),
                        onBack = {},
                        onSave = { _, cb -> cb(Result.success(sheet.id)) }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val selectorBounds = composeRule.onNodeWithTag("tr_user_dropdown_selector")
            .assertIsDisplayed()
            .getBoundsInRoot()
        assertTrue(
            "Traveling selector height=${selectorBounds.bottom - selectorBounds.top}",
            (selectorBounds.bottom - selectorBounds.top) <= 28.dp
        )
        composeRule.onNode(
            hasTestTag("tr_user_dropdown_selector") and hasText("SHRIDHAR BALKRISHNA SHINDE")
        ).assertIsDisplayed()
        composeRule.onNode(
            hasTestTag("tr_user_dropdown_selector") and hasAnyDescendant(hasText("SHRIDHAR BALKRISHNA SHINDE")),
            useUnmergedTree = true
        ).assertIsDisplayed()
    }

    @Test
    fun profileFormAndUserList_hideSystemRole_pairRows_singleLineCard_andPreserveBackupPassword() {
        assertTrue(DesignationCatalog.options.contains("Regional Manager"))
        assertTrue(DesignationCatalog.options.contains("TSM"))
        assertTrue(DesignationCatalog.options.contains("ASM"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BlackwormDatabase.getInstance(context)
        val formsRepo = FormsRepository(
            userFormDao = db.userFormDao(),
            dealerFormDao = db.dealerFormDao(),
            travelingSheetDao = db.travelingSheetDao(),
            targetSheetDao = db.targetSheetDao(),
            appNotificationDao = db.appNotificationDao(),
            priceListDao = db.priceListDao(),
            outstandingDao = db.outstandingDao(),
            syncConflictDao = db.syncConflictDao()
        )
        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }
            val user = UserFormRecord(
                id = "emp-backup-1",
                fullName = "SHRIDHAR BALKRISHNA SHINDE",
                designation = "Owner",
                empCode = "BW-EMP-100",
                loginId = "shridhar100",
                password = "VaultPass#88"
            )
            formsRepo.saveUserForm(user, "Owner").getOrThrow()
            val bundle = com.example.data.DataProtectionBackupManager.buildCompressedCloudBundle(
                userFormDao = db.userFormDao(),
                dealerFormDao = db.dealerFormDao(),
                targetSheetDao = db.targetSheetDao(),
                travelingSheetDao = db.travelingSheetDao(),
                priceListDao = db.priceListDao(),
                outstandingDao = db.outstandingDao()
            )
            withContext(Dispatchers.IO) { db.clearAllTables() }
            com.example.data.DataProtectionBackupManager.restoreFromCompressedBase64(
                compressedBase64 = bundle.compressedBase64,
                expectedSha256 = bundle.sha256Checksum,
                userFormDao = db.userFormDao(),
                dealerFormDao = db.dealerFormDao(),
                targetSheetDao = db.targetSheetDao(),
                travelingSheetDao = db.travelingSheetDao(),
                priceListDao = db.priceListDao(),
                outstandingDao = db.outstandingDao()
            ).getOrThrow()
            val restored = db.userFormDao().getById("emp-backup-1")!!
            assertTrue(PasswordSecurity.isSealedPassword(restored.password))
            assertEquals("VaultPass#88", PasswordSecurity.unsealAdminViewPassword(restored.password))
            withContext(Dispatchers.IO) { db.clearAllTables() }
        }

        val sampleUser = UserFormRecord(
            id = "emp-layout-1",
            fullName = "SHRIDHAR BALKRISHNA SHINDE",
            designation = "TSM",
            empCode = "BW-EMP-100",
            dateOfBirth = "01/05/1990",
            emailId = "shridhar@example.com",
            aadhaarNo = "123456789012",
            pinCode = "416410",
            panCardNo = "ABCDE1234F",
            loginId = "shridhar100",
            password = PasswordSecurity.sealAdminViewPassword("LayoutPass#1"),
            passwordHash = PasswordSecurity.hashPassword("LayoutPass#1"),
            chequeNo = "112233|445566"
        )

        var mode by mutableStateOf("list")
        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalCompanyLogoPath provides "") {
                    if (mode == "list") {
                        UserManagementScreen(
                            isAdmin = true,
                            allowedModuleIds = null,
                            formsState = UiState.Success(listOf(sampleUser)),
                            onBack = {},
                            onOpenFullProfileForm = {},
                            onSelectBottomTab = {}
                        )
                    } else {
                        UserFormSheetScreen(
                            initialRecord = sampleUser,
                            existingUsers = listOf(sampleUser),
                            isAdmin = true,
                            onBack = {},
                            onSave = { _, cb -> cb(Result.success(sampleUser.id)) }
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        val codeBounds = composeRule.onNodeWithText("BW-EMP-100", useUnmergedTree = true)
            .assertIsDisplayed()
            .getBoundsInRoot()
        val listNameBounds = composeRule.onNodeWithText("SHRIDHAR BALKRISHNA SHINDE", useUnmergedTree = true)
            .assertIsDisplayed()
            .getBoundsInRoot()
        assertTrue(
            "Employee code and full name must share one single horizontal line",
            listNameBounds.left >= codeBounds.right - 2.dp &&
                listNameBounds.top < codeBounds.bottom &&
                listNameBounds.bottom > codeBounds.top
        )

        mode = "form"
        composeRule.waitForIdle()
        composeRule.onNodeWithText("SYSTEM ROLE -", useUnmergedTree = true).assertDoesNotExist()
        val fullNameLbl = composeRule.onNodeWithText("FULL NAME -", useUnmergedTree = true)
            .performScrollTo()
            .getBoundsInRoot()
        val dobLbl = composeRule.onNodeWithText("DATE OF BIRTH -", useUnmergedTree = true)
            .getBoundsInRoot()
        assertTrue(
            "FULL NAME and DATE OF BIRTH should be side-by-side",
            dobLbl.left > fullNameLbl.right &&
                dobLbl.top < fullNameLbl.bottom &&
                dobLbl.bottom > fullNameLbl.top
        )

        val emailLbl = composeRule.onNodeWithText("EMAIL ID -", useUnmergedTree = true)
            .performScrollTo()
            .getBoundsInRoot()
        val aadhaarLbl = composeRule.onNodeWithText("AADHAAR NO -", useUnmergedTree = true)
            .getBoundsInRoot()
        assertTrue(
            "EMAIL ID and AADHAAR NO should be side-by-side",
            aadhaarLbl.left > emailLbl.right &&
                aadhaarLbl.top < emailLbl.bottom &&
                aadhaarLbl.bottom > emailLbl.top
        )

        val pinLbl = composeRule.onNodeWithText("PIN CODE -", useUnmergedTree = true)
            .performScrollTo()
            .getBoundsInRoot()
        val panLbl = composeRule.onNodeWithText("PAN CARD NO -", useUnmergedTree = true)
            .getBoundsInRoot()
        assertTrue(
            "PIN CODE and PAN CARD NO should be side-by-side",
            panLbl.left > pinLbl.right &&
                panLbl.top < pinLbl.bottom &&
                panLbl.bottom > pinLbl.top
        )

        val secChequeLbl = composeRule.onNodeWithText("SECURITY CHEQUE -", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .getBoundsInRoot()
        val chequeNoLbl = composeRule.onNodeWithText("CHEQUE NO -", useUnmergedTree = true)
            .assertIsDisplayed()
            .getBoundsInRoot()
        assertTrue(
            "SECURITY CHEQUE - and CHEQUE NO - should share one horizontal row",
            chequeNoLbl.left > secChequeLbl.right &&
                chequeNoLbl.top < secChequeLbl.bottom &&
                chequeNoLbl.bottom > secChequeLbl.top
        )
        composeRule.onNodeWithTag("uf_cheque_1_input", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("uf_cheque_2_input", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithTag("uf_saved_password_value", useUnmergedTree = true)
            .performScrollTo()
            .assertTextEquals("LayoutPass#1")

        assertEquals(
            "1) Che. No . 112233 & 2) Che. No . 445566.",
            DealerFormPdfGenerator.formatChequeForDisplay(sampleUser.chequeNo)
        )
        assertTrue(FormDropdownCatalogs.securityChequeOptions.contains("YES (होय)"))
        assertTrue(FormDropdownCatalogs.securityChequeOptions.contains("NO (नाही)"))
    }

    @Test
    fun dealerForm_combinesChequeRefNoAndDepositNoteOnSingleRow() {
        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalCompanyLogoPath provides "") {
                    DealerFormSheetScreen(
                        initialRecord = DealerFormRecord(dealerCode = "109", officerName = "Amol Shinde"),
                        defaultOfficerName = "Amol Shinde",
                        onBack = {},
                        onSave = { rec, cb -> cb(Result.success(rec)) }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val refLbl = composeRule.onNodeWithText("CHEQUE / REF NO -", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .getBoundsInRoot()
        val noteLbl = composeRule.onNodeWithText("DEPOSIT NOTE -", useUnmergedTree = true)
            .assertIsDisplayed()
            .getBoundsInRoot()
        assertTrue(
            "CHEQUE / REF NO and DEPOSIT NOTE should be in the same horizontal row",
            noteLbl.left > refLbl.right &&
                noteLbl.top < refLbl.bottom &&
                noteLbl.bottom > refLbl.top
        )
    }

    @Test
    fun dealerListScreen_displaysAddFormButtonAndSingleLineLocationWithoutCode() {
        val sampleDealer = DealerFormRecord(
            id = "d-single-line-1",
            dealerCode = "BW-DLR-999",
            firmName = "Kisan Seva Kendra",
            district = "Sangli",
            taluka = "Tasgaon",
            village = "Savarde",
            state = "Maharashtra",
            pinCode = "416312",
            officerName = "Shridhar Shinde"
        )
        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalCompanyLogoPath provides "") {
                    DealerListScreen(
                        userProfile = UserProfile(fullName = "Owner", isOwnerAdmin = true),
                        dealersState = UiState.Success(listOf(sampleDealer)),
                        users = emptyList(),
                        onBack = {},
                        onCreateDealer = {},
                        onOpenDealer = {},
                        onSelectBottomTab = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Add Form", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Kisan Seva Kendra", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Sangli • Tasgaon • Savarde • Shridhar Shinde", useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("BW-DLR-999", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("416312", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun universalFilePicker_opensDirectNativePickerWithoutIntermediateDialog() {
        composeRule.setContent {
            MaterialTheme {
                val picker = rememberUniversalFilePicker(onFilePicked = {})
                Button(onClick = { picker.open() }) {
                    Text("Open Universal Picker")
                }
            }
        }

        composeRule.onNodeWithText("Open Universal Picker").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("universal_picker_dialog", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("All Files & WhatsApp Folders", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun passwordSecurity_crossDeviceAccessSecret_isDeterministicAndScoped() {
        val secretA = PasswordSecurity.deriveCloudAccessSecret(" bw-comp1 ", " BWEMP100 ", "Pass@123")
        val secretB = PasswordSecurity.deriveCloudAccessSecret("BW-COMP1", "bwemp100", "Pass@123")
        assertEquals(64, secretA.length)
        assertEquals(secretA, secretB)

        val digestA = PasswordSecurity.sha256Hex(secretA)
        assertEquals(64, digestA.length)
        assertTrue(digestA.all { it in '0'..'9' || it in 'a'..'f' })

        val otherCompanySecret = PasswordSecurity.deriveCloudAccessSecret("BW-COMP2", "bwemp100", "Pass@123")
        val otherLoginSecret = PasswordSecurity.deriveCloudAccessSecret("BW-COMP1", "bwemp101", "Pass@123")
        val otherPassSecret = PasswordSecurity.deriveCloudAccessSecret("BW-COMP1", "bwemp100", "Pass@124")
        assertFalse(secretA == otherCompanySecret)
        assertFalse(secretA == otherLoginSecret)
        assertFalse(secretA == otherPassSecret)
        assertEquals("", PasswordSecurity.deriveCloudAccessSecret("", "bwemp100", "Pass@123"))
        assertEquals("", PasswordSecurity.deriveCloudAccessSecret("BW-COMP1", "", "Pass@123"))
        assertEquals("", PasswordSecurity.deriveCloudAccessSecret("BW-COMP1", "bwemp100", ""))
    }

    @Test
    fun dealerForm_pairsPinWithPanAndAadhaarWithGstAndSyncsBottomVillageWithoutDateIcon() {
        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalCompanyLogoPath provides "") {
                    DealerFormSheetScreen(
                        initialRecord = DealerFormRecord(
                            dealerCode = "109",
                            village = "Savarde",
                            officerName = "Amol Shinde"
                        ),
                        defaultOfficerName = "Amol Shinde",
                        onBack = {},
                        onSave = { rec, cb -> cb(Result.success(rec)) }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val pinLbl = composeRule.onNodeWithText("PIN CODE -", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .getBoundsInRoot()
        val panLbl = composeRule.onNodeWithText("PAN NO -", useUnmergedTree = true)
            .assertIsDisplayed()
            .getBoundsInRoot()
        assertTrue(
            "PIN CODE - and PAN NO - should share one horizontal row",
            panLbl.left > pinLbl.right &&
                panLbl.top < pinLbl.bottom &&
                panLbl.bottom > pinLbl.top
        )

        val aadhaarLbl = composeRule.onNodeWithText("AADHAAR NO -", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .getBoundsInRoot()
        val gstLbl = composeRule.onNodeWithText("GST NO -", useUnmergedTree = true)
            .assertIsDisplayed()
            .getBoundsInRoot()
        assertTrue(
            "AADHAAR NO - and GST NO - should share one horizontal row",
            gstLbl.left > aadhaarLbl.right &&
                gstLbl.top < aadhaarLbl.bottom &&
                gstLbl.bottom > aadhaarLbl.top
        )

        composeRule.onNodeWithTag("df_decl_village_value", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNode(
            hasTestTag("df_decl_village_value") and hasAnyDescendant(hasText("Savarde")),
            useUnmergedTree = true
        ).assertExists()

        composeRule.onNodeWithTag("df_sign_datetime_cell", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNode(
            hasTestTag("df_sign_datetime_cell") and hasAnyDescendant(hasContentDescription("Pick date")),
            useUnmergedTree = true
        ).assertDoesNotExist()

        composeRule.onNodeWithTag("df_dealer_stamp_placeholder", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("PROPRIETOR SIGN & STAMP", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun universalFilePicker_launchesDirectlyWhenEmptyAndShowsPhotoOptionsWhenPhotoExists() {
        var photoPath by mutableStateOf("")
        var removeCount = 0

        composeRule.setContent {
            MaterialTheme {
                val picker = rememberUniversalFilePicker(
                    currentPhotoPath = photoPath,
                    onRemovePhoto = {
                        removeCount++
                        photoPath = ""
                    },
                    onFilePicked = {}
                )
                Button(onClick = { picker.open() }) {
                    Text("Open Smart Picker")
                }
            }
        }

        composeRule.onNodeWithText("Open Smart Picker").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("universal_picker_dialog", useUnmergedTree = true).assertDoesNotExist()

        photoPath = "/tmp/sample_existing_photo.jpg"
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Open Smart Picker").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_options_dialog", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("View Full Photo", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Change / Upload New Photo", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Remove Photo", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        assertEquals(1, removeCount)
        assertEquals("", photoPath)
    }

    @Test
    fun dealerFormPdfHelpers_formatChequeAndSignatureDateCleanly() {
        val (c1, c2) = DealerFormPdfGenerator.parseSecurityChequeNumbers("0006575 & 0006576")
        assertEquals("0006575", c1)
        assertEquals("0006576", c2)
        assertEquals(
            "1) Che. No . 0006575 & 2) Che. No . 0006576.",
            DealerFormPdfGenerator.formatSecurityChequeText(c1, c2)
        )
        assertEquals(
            "1) Che. No . 112233 & 2) Che. No . 445566.",
            DealerFormPdfGenerator.formatChequeForDisplay("112233|445566")
        )
        val formattedSignDate = com.example.data.formatSignDateTimeForDisplay("10/12/2026")
        assertTrue(formattedSignDate.startsWith("10 / Dec / 2026 . "))
        assertEquals(
            "10 / Dec / 2026 . 09:30 AM",
            com.example.data.formatSignDateTimeForDisplay("10 / Dec / 2026 . 09:30 AM")
        )
        assertEquals("", DealerFormPdfGenerator.formatChequeForDisplay("   "))
    }

    @Test
    fun priceListScreen_hidesSubtitleAndSyncChip_andShowsCleanUploadButton() {
        composeRule.setContent {
            MaterialTheme {
                PriceListScreen(
                    priceListState = UiState.Success(emptyList()),
                    syncOverview = SyncOverviewState(
                        isCloudLinked = false,
                        isOnline = false,
                        pendingCount = 3
                    ),
                    onBack = {},
                    onOpenSyncCenter = {},
                    onSaveItem = { _, cb -> cb(Result.success("pl-1")) },
                    onSaveImportedBatch = { _, cb -> cb(Result.success(0)) },
                    onDeleteItem = { _, cb -> cb(Result.success(Unit)) }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("price_list_upload_button").assertIsDisplayed()
        composeRule.onNodeWithText("Upload File", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Any file (PDF, Excel, CSV, Photo)", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("Link Cloud", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("Synced", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("Pending (3)", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun firebaseFunctionsAuthClient_mapsNotFoundAndUnimplementedToCloudBackendUnavailable() {
        val notFound = com.example.data.FirebaseFunctionsAuthClient.mapFunctionErrorCode(
            com.google.firebase.functions.FirebaseFunctionsException.Code.NOT_FOUND,
            "NOT_FOUND"
        )
        assertTrue(notFound is com.example.data.CloudBackendUnavailableException)

        val unimplemented = com.example.data.FirebaseFunctionsAuthClient.mapFunctionErrorCode(
            com.google.firebase.functions.FirebaseFunctionsException.Code.UNIMPLEMENTED,
            "UNIMPLEMENTED"
        )
        assertTrue(unimplemented is com.example.data.CloudBackendUnavailableException)

        val invalidArg = com.example.data.FirebaseFunctionsAuthClient.mapFunctionErrorCode(
            com.google.firebase.functions.FirebaseFunctionsException.Code.INVALID_ARGUMENT,
            "Duplicate Login ID"
        )
        assertTrue(invalidArg is IllegalArgumentException)
    }

    @Test
    fun cloudSyncEngine_unsealsAdminViewPasswordAcrossMultipleAdminDevicesViaCompanyId() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BlackwormDatabase.getInstance(context)
        val engine = com.example.data.CloudSyncEngine(context, db)
        val ownerVaultHash = PasswordSecurity.hashPassword("MasterAdmin@2026")
        val companyId = "BW-MULTI9"

        val user = UserFormRecord(
            id = "u_multi_9",
            fullName = "Rohan Kulkarni",
            loginId = "rohan9",
            password = "UserSecret#99"
        )
        val payloadJson = engine.buildSanitizedUserPayloadJson(
            record = user,
            createdAtMillis = 1000L,
            updatedAtMillis = 2000L,
            isCloudAdmin = true,
            adminVaultHash = ownerVaultHash,
            adminUid = "admin_device_1_uid",
            companyId = companyId
        )
        val remoteJson = org.json.JSONObject(payloadJson)
        assertFalse(remoteJson.has("password"))
        assertTrue(remoteJson.optString("adminViewPw").startsWith("avault$"))

        // Device 2 signed in with a completely different Google UID restores the Admin-view password via companyId
        val restoredSealed = engine.restoreAdminPasswordFromJson(
            remoteObj = remoteJson,
            isCloudAdmin = true,
            adminVaultHash = ownerVaultHash,
            adminUid = "admin_device_2_uid",
            companyId = companyId,
            remoteOwnerUid = "admin_device_1_uid",
            fallbackLocalPassword = ""
        )
        assertTrue(PasswordSecurity.isSealedPassword(restoredSealed))
        assertEquals("UserSecret#99", PasswordSecurity.unsealAdminViewPassword(restoredSealed))
    }

    @Test
    fun outstandingListScreen_usesScanIcon_singleLineRow_andReminderVerificationDialog() {
        val sample = com.example.data.OutstandingItemRecord(
            id = "out-1",
            dealerName = "Shree Ganesh Krushi Seva Kendra",
            mobileNumber = "9876543210",
            outstandingAmount = 24500.0
        )

        composeRule.setContent {
            MaterialTheme {
                com.example.ui.screens.OutstandingListScreen(
                    outstandingState = UiState.Success(listOf(sample)),
                    syncOverview = SyncOverviewState(isCloudLinked = false, pendingCount = 2),
                    onBack = {},
                    onOpenSyncCenter = {},
                    onSaveItem = { _, cb -> cb(Result.success("out-1")) },
                    onSaveImportedBatch = { _, cb -> cb(Result.success(0)) },
                    onDeleteItem = { _, cb -> cb(Result.success(Unit)) }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("outstanding_upload_button").assertIsDisplayed()
        composeRule.onNodeWithText("Upload File", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("Dealer • Mobile • Amount", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("Link Cloud", useUnmergedTree = true).assertDoesNotExist()

        val shopBounds = composeRule.onNodeWithTag("outstanding_shop_name_out-1", useUnmergedTree = true)
            .assertIsDisplayed()
            .getBoundsInRoot()
        val mobileBounds = composeRule.onNodeWithTag("outstanding_call_mobile_out-1", useUnmergedTree = true)
            .assertIsDisplayed()
            .getBoundsInRoot()
        val amountBounds = composeRule.onNodeWithTag("outstanding_whatsapp_amount_out-1", useUnmergedTree = true)
            .assertIsDisplayed()
            .getBoundsInRoot()

        assertTrue(mobileBounds.left >= shopBounds.right - 2.dp)
        assertTrue(amountBounds.left >= mobileBounds.right - 2.dp)

        // Tapping amount opens verification dialog before sending WhatsApp message
        composeRule.onNodeWithTag("outstanding_whatsapp_amount_out-1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("outstanding_whatsapp_confirm_dialog", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("outstanding_whatsapp_send_confirm", useUnmergedTree = true).assertIsDisplayed()
    }
}



