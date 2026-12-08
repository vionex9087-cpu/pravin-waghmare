package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.BlackwormDatabase
import com.example.data.FormsRepository
import com.example.data.TargetSheetRepository
import com.example.data.TravelingDayEntry
import com.example.data.TravelingSheetRecord
import com.example.data.UserFormRecord
import com.example.data.UserProfileStore
import com.example.ui.components.LocalCompanyLogoPath
import com.example.ui.screens.EmployeeDetailContent
import com.example.ui.screens.TravelingSheetFormScreen
import com.example.ui.screens.UserFormSheetScreen
import com.example.ui.viewmodel.AppUserViewModel
import com.example.util.NetworkMonitor
import com.example.util.PasswordSecurity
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
@Config(sdk = [34], qualifiers = "w411dp-h915dp")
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
        composeRule.onNodeWithTag("uf_saved_password_value", useUnmergedTree = true)
            .assertTextEquals("••••••••")

        // Tap eye icon -> shows saved plaintext password to Admin
        composeRule.onNodeWithTag("uf_view_password_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("uf_saved_password_value", useUnmergedTree = true)
            .assertTextEquals("FieldPass#42")

        // Tap eye icon again -> re-masks password
        composeRule.onNodeWithTag("uf_view_password_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("uf_saved_password_value", useUnmergedTree = true)
            .assertTextEquals("••••••••")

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
            route = "Miraj",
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
        composeRule.onNodeWithText("Miraj", substring = true).assertIsDisplayed()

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
}
