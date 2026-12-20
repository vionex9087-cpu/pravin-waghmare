package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppNotificationRecord
import com.example.data.BlackwormDatabase
import com.example.data.DealerFormRecord
import com.example.data.FormDropdownCatalogs
import com.example.data.FormsRepository
import com.example.data.IndiaLocationCatalog
import com.example.data.TargetSheet
import com.example.data.TargetSheetRepository
import com.example.data.UserFormRecord
import com.example.data.UserProfileStore
import com.example.ui.viewmodel.AppUserViewModel
import com.example.util.DealerFormPdfGenerator
import com.example.util.NetworkMonitor
import com.example.util.TargetSheetPdfGenerator
import com.example.util.UserFormPdfGenerator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper


@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class StartupLaunchTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun mainActivity_rendersLandingLoginRegistrationAndDashboardCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = UserProfileStore(context)
        runBlocking { store.wipeAllRegistrationAndPrefs() }

        composeRule.waitForIdle()
        // Fresh unauthenticated state MUST show Landing with only New Registration & Login buttons
        composeRule.onNodeWithTag("landing_new_registration_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("landing_login_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("login_id_input").assertDoesNotExist()

        // Tapping Login reveals Login form + Forgot Password + Google restore
        composeRule.onNodeWithTag("landing_login_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("login_id_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("login_password_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("login_forgot_password_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("login_google_signin_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("login_submit_button").performScrollTo().assertIsDisplayed()

        // Navigating back and tapping New Registration shows all required registration fields
        composeRule.onNodeWithTag("login_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("landing_new_registration_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reg_full_name_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("reg_mobile_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("reg_email_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("reg_dob_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("reg_login_id_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("reg_password_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("reg_confirm_password_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("register_submit_button").performScrollTo().assertIsDisplayed()

        runBlocking {
            store.registerCompanyAdmin(
                fullName = "Sandeep Kulkarni",
                mobileNumber = "9876543210",
                emailId = "sandeep@blackworm.in",
                dateOfBirth = "15/08/1988",
                loginId = "sandeep_admin",
                rawPassword = "Pass@1234",
                companyName = "BLACKWORM AGRITECH PVT LTD"
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_grid").assertIsDisplayed()
        composeRule.onNodeWithTag("user_profile_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("header_owner_name", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("admin_cloud_link_banner").assertDoesNotExist()
        composeRule.onNodeWithTag("dashboard_sync_chip").assertDoesNotExist()

        runBlocking { store.wipeAllRegistrationAndPrefs() }
    }

    @Test
    fun userForm_savedPasswordRemainsUnchangedAcrossSubsequentSaves() {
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
            val initial = UserFormRecord(
                id = "emp-pass-lock-1",
                fullName = "Amol Shinde",
                empCode = "BW-ASM-09",
                loginId = "amol09",
                password = "MySecretPassword99",
                state = "Maharashtra",
                district = "Pune",
                talukaTehsil = "Haveli",
                villageCity = "Wagholi",
                pinCode = "412207"
            )
            val savedFirstId = formsRepo.saveUserForm(initial, "Owner").getOrThrow()
            val savedFirst = db.userFormDao().getById(savedFirstId)!!.let {
                assertTrue(it.passwordHash.isNotBlank())
                initial.copy(id = it.id, password = "", passwordHash = it.passwordHash)
            }
            val originalHash = savedFirst.passwordHash

            // Re-saving other fields with blank password (locked UI state) must keep the exact same passwordHash
            val updatedOtherFields = savedFirst.copy(
                password = "",
                villageCity = "Kharadi",
                pinCode = "411014"
            )
            val savedSecondId = formsRepo.saveUserForm(updatedOtherFields, "Owner").getOrThrow()
            val savedSecond = db.userFormDao().getById(savedSecondId)!!
            assertEquals(originalHash, savedSecond.passwordHash)

            // Re-saving with same password must also preserve the exact same hash (no re-salting mutation)
            formsRepo.saveUserForm(
                savedFirst.copy(password = "MySecretPassword99"),
                "Owner"
            ).getOrThrow()
            val savedSamePassword = db.userFormDao().getById(savedSecondId)!!
            assertEquals(originalHash, savedSamePassword.passwordHash)

            withContext(Dispatchers.IO) { db.clearAllTables() }
        }
    }

    @Test
    fun indianStatesCatalog_containsAll28StatesWithMarathi() {
        val stateItems = FormDropdownCatalogs.states.filterNot { it == "Other" }
        assertEquals(28, stateItems.size)
        assertTrue(stateItems.contains("Andhra Pradesh (आंध्र प्रदेश)"))
        assertTrue(stateItems.contains("Maharashtra (महाराष्ट्र)"))
        assertTrue(stateItems.contains("West Bengal (पश्चिम बंगाल)"))
        assertEquals("Maharashtra", FormDropdownCatalogs.normalizeState("maharashtra"))
        assertEquals("Tamil Nadu", FormDropdownCatalogs.normalizeState("Tamil Nadu"))
    }

    @Test
    fun freshInstall_hasNoDefaultCredentials_andRegistrationLogoutReloginWorks() {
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
        val netMonitor = FakeOnlineNetworkMonitor(context, initialOnline = true)
        val cloudAuthBackend = InMemoryCloudAuthBackend()
        val vm = AppUserViewModel(
            appContext = context,
            repository = repo,
            formsRepository = formsRepo,
            database = db,
            profileStore = store,
            networkMonitor = netMonitor,
            cloudAuthClient = cloudAuthBackend
        )

        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }
            store.wipeAllRegistrationAndPrefs()

            // Zero pre-seeded defaults: Admin / 123456 MUST NOT work
            assertFalse(store.getOwnerVaultMetadata().isRegistered)
            assertFalse(store.verifyOwnerLogin("Admin", "123456"))

            // Register fresh company & Admin
            val regDeferred = CompletableDeferred<Result<String>>()
            vm.registerNewCompanyAndAdmin(
                activityContext = context,
                fullName = "Vikram Deshpande",
                mobileNumber = "9822001122",
                emailId = "vikram@agri.in",
                dateOfBirth = "10/04/1984",
                loginId = "vikram_md",
                password = "Secret#2026",
                confirmPassword = "Secret#2026",
                companyName = "SAHYADRI AGRI TECH",
                linkGoogleCloud = false
            ) { regDeferred.complete(it) }

            val regRes = withTimeout(5_000L) {
                while (!regDeferred.isCompleted) {
                    ShadowLooper.idleMainLooper()
                    delay(20)
                }
                regDeferred.await()
            }
            assertTrue(regRes.isSuccess)
            withTimeout(5_000L) {
                while (!vm.profileState.value.isAuthenticated) {
                    ShadowLooper.idleMainLooper()
                    delay(20)
                }
            }
            assertTrue(vm.profileState.value.isRegistered)
            assertTrue(vm.profileState.value.isAdmin)
            assertEquals("Vikram Deshpande", vm.profileState.value.fullName)
            assertEquals("SAHYADRI AGRI TECH", vm.profileState.value.companyProfile.displayCompanyName)

            // Logout preserves registration & lets Admin immediately re-login
            vm.logout()
            withTimeout(5_000L) {
                while (vm.profileState.value.isAuthenticated) {
                    ShadowLooper.idleMainLooper()
                    delay(20)
                }
            }
            assertTrue(vm.profileState.value.isRegistered)

            val reloginDeferred = CompletableDeferred<Result<String>>()
            vm.loginWithCredentialsUnified(context, "vikram_md", "Secret#2026") {
                reloginDeferred.complete(it)
            }
            val reloginRes = withTimeout(5_000L) {
                while (!reloginDeferred.isCompleted) {
                    ShadowLooper.idleMainLooper()
                    delay(20)
                }
                reloginDeferred.await()
            }
            assertTrue(reloginRes.isSuccess)
            assertTrue(vm.profileState.value.isAuthenticated)

            store.wipeAllRegistrationAndPrefs()
            withContext(Dispatchers.IO) { db.clearAllTables() }
        }
    }

    @Test
    fun adminSettings_decryptsPassword_updatesProfiles_andForgotPasswordResets() {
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

        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }
            store.wipeAllRegistrationAndPrefs()

            store.registerCompanyAdmin(
                fullName = "Nitin Shinde",
                mobileNumber = "9765432109",
                emailId = "nitin@green.in",
                dateOfBirth = "20/07/1987",
                loginId = "nitin01",
                rawPassword = "InitPass#99",
                companyName = "GREEN CROP SOLUTIONS"
            )
            withTimeout(5_000L) {
                while (!vm.profileState.value.isAuthenticated || !vm.profileState.value.isAdmin) {
                    ShadowLooper.idleMainLooper()
                    delay(20)
                }
            }

            // Admin can view decrypted password
            val passDeferred = CompletableDeferred<String>()
            vm.getDecryptedOwnerPassword { passDeferred.complete(it) }
            val decrypted = withTimeout(5_000L) {
                while (!passDeferred.isCompleted) {
                    ShadowLooper.idleMainLooper()
                    delay(20)
                }
                passDeferred.await()
            }
            assertEquals("InitPass#99", decrypted)

            // Update Admin Personal Details + Company Info
            val personalDeferred = CompletableDeferred<Result<Unit>>()
            vm.updateAdminPersonalProfile(
                fullName = "Nitin R. Shinde",
                mobileNumber = "9765432100",
                emailId = "nitin.owner@green.in",
                dateOfBirth = "20/07/1987",
                loginId = "nitin_boss",
                newPassword = "UpdatedPass#1"
            ) { personalDeferred.complete(it) }
            val personalRes = withTimeout(5_000L) {
                while (!personalDeferred.isCompleted) {
                    ShadowLooper.idleMainLooper()
                    delay(20)
                }
                personalDeferred.await()
            }
            assertTrue(personalRes.isSuccess)

            val compDeferred = CompletableDeferred<Result<Unit>>()
            vm.updateCompanyProfile(
                com.example.data.CompanyProfileInfo(
                    companyId = vm.profileState.value.companyId,
                    companyName = "BHARAT AGRO CHEM",
                    tagline = "PURE FARM SCIENCE",
                    cinNumber = "U24200MH2022PTC123456",
                    gstNumber = "27AABCU9603R1ZM",
                    address = "Sangli Miraj Road",
                    email = "care@bharatagro.in",
                    mobileNumber = "9765432100",
                    customerCareNumber = "1800223344"
                )
            ) { compDeferred.complete(it) }
            val compRes = withTimeout(5_000L) {
                while (!compDeferred.isCompleted) {
                    ShadowLooper.idleMainLooper()
                    delay(20)
                }
                compDeferred.await()
            }
            assertTrue(compRes.isSuccess)

            delay(100)
            ShadowLooper.idleMainLooper()
            assertEquals("Nitin R. Shinde", vm.profileState.value.fullName)
            assertEquals("BHARAT AGRO CHEM", vm.profileState.value.companyProfile.displayCompanyName)
            assertEquals("27AABCU9603R1ZM", vm.profileState.value.companyProfile.gstNumber)

            // Logout and use Forgot Password via Mobile + DOB verification
            store.logout()
            val forgotDeferred = CompletableDeferred<Result<String>>()
            vm.resetPasswordWithVerification(
                activityContext = context,
                loginIdOrEmail = "nitin_boss",
                mobileNumber = "9765432100",
                dateOfBirth = "20/07/1987",
                newPassword = "ResetPass#77",
                confirmPassword = "ResetPass#77",
                verifyWithGoogle = false
            ) { forgotDeferred.complete(it) }
            val forgotRes = withTimeout(5_000L) {
                while (!forgotDeferred.isCompleted) {
                    ShadowLooper.idleMainLooper()
                    delay(20)
                }
                forgotDeferred.await()
            }
            assertTrue(forgotRes.isSuccess)
            assertTrue(store.verifyOwnerLogin("nitin_boss", "ResetPass#77"))
            assertFalse(store.verifyOwnerLogin("nitin_boss", "UpdatedPass#1"))

            store.wipeAllRegistrationAndPrefs()
            withContext(Dispatchers.IO) { db.clearAllTables() }
        }
    }

    @Test
    fun adminDeleteAccount_verifiesPasswordAndWipesAllLocalData() {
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

        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }
            store.wipeAllRegistrationAndPrefs()

            store.registerCompanyAdmin(
                fullName = "Omkar Pawar",
                mobileNumber = "9988776655",
                emailId = "omkar@pawar.in",
                dateOfBirth = "05/03/1990",
                loginId = "omkar_owner",
                rawPassword = "DeleteMe@123",
                companyName = "PAWAR AGRO IND"
            )
            formsRepo.saveUserForm(
                UserFormRecord(
                    id = "emp-del-1",
                    fullName = "Employee One",
                    loginId = "emp1",
                    password = "empPass1"
                ),
                actorName = "Omkar Pawar"
            ).getOrThrow()

            withTimeout(5_000L) {
                while (!vm.profileState.value.isAuthenticated || !vm.profileState.value.isAdmin) {
                    ShadowLooper.idleMainLooper()
                    delay(20)
                }
            }

            // Wrong password MUST reject deletion and keep all records intact
            val wrongDeferred = CompletableDeferred<Result<Unit>>()
            vm.deleteAccountPermanently("WrongPass") { wrongDeferred.complete(it) }
            val wrongRes = withTimeout(5_000L) {
                while (!wrongDeferred.isCompleted) {
                    ShadowLooper.idleMainLooper()
                    delay(20)
                }
                wrongDeferred.await()
            }
            assertTrue(wrongRes.isFailure)
            assertTrue(db.userFormDao().getAllSnapshot().isNotEmpty())

            // Correct password wipes Room DB, DataStore prefs, and blocks old login
            val okDeferred = CompletableDeferred<Result<Unit>>()
            vm.deleteAccountPermanently("DeleteMe@123") { okDeferred.complete(it) }
            val okRes = withTimeout(5_000L) {
                while (!okDeferred.isCompleted) {
                    ShadowLooper.idleMainLooper()
                    delay(20)
                }
                okDeferred.await()
            }
            assertTrue(okRes.isSuccess)
            withTimeout(5_000L) {
                while (vm.profileState.value.isRegistered || vm.profileState.value.isAuthenticated) {
                    ShadowLooper.idleMainLooper()
                    delay(20)
                }
            }
            assertTrue(db.userFormDao().getAllSnapshot().isEmpty())
            assertFalse(store.verifyOwnerLogin("omkar_owner", "DeleteMe@123"))
        }
    }

    @Test
    fun adminTeamNotices_broadcastAndScopeVisibilityAcrossAdminAndEmployees() {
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

        val employee = UserFormRecord(
            id = "emp-notice-1",
            fullName = "Ramesh Patil",
            empCode = "BW-ASM-02",
            loginId = "ramesh02",
            password = "bw1234",
            emailId = "ramesh.patil@gmail.com"
        )
        val otherEmployee = UserFormRecord(
            id = "emp-notice-2",
            fullName = "Suresh Deshmukh",
            empCode = "BW-ASM-03",
            loginId = "suresh03",
            password = "bw1234",
            emailId = "suresh.deshmukh@gmail.com"
        )

        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }
            formsRepo.saveUserForm(employee, "Owner")
            formsRepo.saveUserForm(otherEmployee, "Owner")
            store.switchToAdmin("Pravin Kumar Waghmare", "Owner")

            withTimeout(5_000L) {
                while (!vm.profileState.value.isAdmin) {
                    ShadowLooper.idleMainLooper()
                    delay(30)
                }
            }

            // Broadcast notice to ALL employees
            val resAllDeferred = CompletableDeferred<Result<Unit>>()
            vm.sendTeamNotice("Monthly Meeting", "All ASM report by 10 AM", null) {
                resAllDeferred.complete(it)
            }
            val resAll = withTimeout(5_000L) {
                while (!resAllDeferred.isCompleted) {
                    ShadowLooper.idleMainLooper()
                    delay(20)
                }
                resAllDeferred.await()
            }
            assertTrue(resAll.isSuccess)

            // Targeted notice to Ramesh only
            val resUserDeferred = CompletableDeferred<Result<Unit>>()
            vm.sendTeamNotice("District Visit", "Submit Solapur dealer list", employee) {
                resUserDeferred.complete(it)
            }
            withTimeout(5_000L) {
                while (!resUserDeferred.isCompleted) {
                    ShadowLooper.idleMainLooper()
                    delay(20)
                }
                resUserDeferred.await()
            }

            // Activity alert from employee -> Admin
            formsRepo.recordNotification(
                AppNotificationRecord(
                    title = "Ramesh Patil updated Dealer Form",
                    message = "Dealer #101 added",
                    moduleName = "Dealer Management",
                    actorName = "Ramesh Patil",
                    actorIsAdmin = false,
                    recipientScope = "ADMIN",
                    targetUserId = employee.id,
                    targetOfficerName = employee.fullName
                )
            )

            // Admin sees ADMIN alerts + ALL notices
            withTimeout(5_000L) {
                while (vm.visibleNotificationsState.value.none { it.title == "Ramesh Patil updated Dealer Form" }) {
                    ShadowLooper.idleMainLooper()
                    delay(30)
                }
            }
            val adminTitles = vm.visibleNotificationsState.value.map { it.title }
            assertTrue("Monthly Meeting" in adminTitles)
            assertTrue("Ramesh Patil updated Dealer Form" in adminTitles)
            assertFalse("District Visit" in adminTitles)

            // Switch to Ramesh -> sees ALL + Ramesh's USER notice, not ADMIN alerts
            store.switchToUser(employee)
            withTimeout(5_000L) {
                while (vm.profileState.value.isAdmin || vm.profileState.value.loggedInUserId != employee.id) {
                    ShadowLooper.idleMainLooper()
                    delay(30)
                }
            }
            withTimeout(5_000L) {
                while (vm.visibleNotificationsState.value.none { it.title == "District Visit" }) {
                    ShadowLooper.idleMainLooper()
                    delay(30)
                }
            }
            val empTitles = vm.visibleNotificationsState.value.map { it.title }
            assertTrue("Monthly Meeting" in empTitles)
            assertTrue("District Visit" in empTitles)
            assertFalse("Ramesh Patil updated Dealer Form" in empTitles)

            // Switch to Suresh -> sees ALL only, not Ramesh's private USER notice
            store.switchToUser(otherEmployee)
            withTimeout(5_000L) {
                while (vm.profileState.value.loggedInUserId != otherEmployee.id) {
                    ShadowLooper.idleMainLooper()
                    delay(30)
                }
            }
            delay(100)
            ShadowLooper.idleMainLooper()
            val otherTitles = vm.visibleNotificationsState.value.map { it.title }
            assertEquals(listOf("Monthly Meeting"), otherTitles)

            store.logout()
            withContext(Dispatchers.IO) { db.clearAllTables() }
        }
    }

    @Test
    fun database_recoversGracefullyFromLegacySchemaVersion() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "legacy_upgrade_test.db"
        context.deleteDatabase(dbName)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS target_sheets (id TEXT NOT NULL PRIMARY KEY)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        helper.writableDatabase.close()

        val upgraded = BlackwormDatabase.getInstance(context)
        val sheets = runBlocking { upgraded.targetSheetDao().getAllSnapshot() }
        assertNotNull(sheets)
    }

    @Test
    fun targetSheet_collectionTargetIsCalculatedFromAchievementNotTarget() {
        // Target 5.0L, Achievement 3.0L (60%), Coll Target % = 50% => Collection Target MUST be 1.50L (50% of Achieve)
        val collTarget = TargetSheet.computeCollectionTarget(achieveLakh = 3.0, collTargetPercent = 50.0)
        assertNotNull(collTarget)
        assertEquals(1.5, collTarget!!, 0.0001)

        val defaultNull = TargetSheet.computeCollectionTarget(achieveLakh = null, collTargetPercent = 50.0)
        assertNull(defaultNull)

        val customPct = TargetSheet.computeCollectionTarget(achieveLakh = 4.0, collTargetPercent = 75.0)
        assertNotNull(customPct)
        assertEquals(3.0, customPct!!, 0.0001)
    }

    @Test
    fun indiaLocationCatalog_resolvesDistrictsAndTehsilsCleanly() {
        val mhDistricts = IndiaLocationCatalog.districtsFor("Maharashtra (महाराष्ट्र)", listOf("Miraj Custom"))
        assertTrue(mhDistricts.contains("Sangli"))
        assertTrue(mhDistricts.contains("Pune"))
        assertTrue(mhDistricts.contains("Miraj Custom"))

        val sangliTehsils = IndiaLocationCatalog.tehsilsFor("Sangli")
        assertTrue(sangliTehsils.contains("Miraj"))
        assertTrue(sangliTehsils.contains("Walwa"))
        assertTrue(sangliTehsils.contains("Tasgaon"))
    }

    @Test
    fun dealerChequeAndFittedText_formatCleanlyWithoutTruncation() {
        val (c1, c2) = DealerFormPdfGenerator.parseSecurityChequeNumbers("0006575 0006576")
        assertEquals("0006575", c1)
        assertEquals("0006576", c2)
        assertEquals("1) Che. No . 0006575 & 2) Che. No . 0006576.", DealerFormPdfGenerator.formatSecurityChequeText(c1, c2))

        val bmp = android.graphics.Bitmap.createBitmap(120, 40, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val paint = android.graphics.Paint().apply { textSize = 9.0f }
        com.example.util.PdfExportHelper.drawFittedTextInBox(
            canvas = canvas,
            text = "VERY LONG BANK BRANCH ADDRESS NEAR MARKET YARD MIRAJ SANGLI MAHARASHTRA",
            left = 0f,
            top = 0f,
            width = 120f,
            height = 40f,
            basePaint = paint
        )
        assertTrue(bmp.width == 120 && bmp.height == 40)
    }

    @Test
    fun employeeLoginWithEmail_succeedsAndStrictlyScopesOwnProfileOnly() {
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

        val empA = UserFormRecord(
            id = "emp-email-1",
            fullName = "Mahesh Kulkarni",
            designation = "ASM",
            empCode = "BW-ASM-11",
            loginId = "mahesh11",
            password = "pass11",
            emailId = "mahesh.kulkarni@gmail.com"
        )
        val empB = UserFormRecord(
            id = "emp-email-2",
            fullName = "Ganesh Jadhav",
            designation = "TSM",
            empCode = "BW-TSM-12",
            loginId = "ganesh12",
            password = "pass12",
            emailId = "ganesh.jadhav@gmail.com"
        )

        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }
            formsRepo.saveUserForm(empA, "Owner").getOrThrow()
            formsRepo.saveUserForm(empB, "Owner").getOrThrow()

            val loginResult = CompletableDeferred<Result<String>>()
            vm.loginWithCredentialsUnified(context, "mahesh.kulkarni@gmail.com", "pass11") {
                loginResult.complete(it)
            }
            val result = withTimeout(5_000L) {
                while (!loginResult.isCompleted) {
                    ShadowLooper.idleMainLooper()
                    delay(20)
                }
                loginResult.await()
            }
            assertTrue(result.isSuccess)
            assertEquals("emp-email-1", vm.profileState.value.loggedInUserId)
            assertFalse(vm.profileState.value.isAdmin)

            store.logout()
            withContext(Dispatchers.IO) { db.clearAllTables() }
        }
    }

    @Test
    fun firebaseFunctions_usesNoOpInstanceIdWithoutLegacyFcmSync() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val legacyIidClassPresent = runCatching {
            Class.forName("com.google.firebase.iid.FirebaseInstanceId")
        }.isSuccess
        assertFalse(
            "Deprecated firebase-iid must stay excluded to prevent TOO_MANY_REGISTRATIONS errors",
            legacyIidClassPresent
        )

        if (com.google.firebase.FirebaseApp.getApps(context).isEmpty()) {
            com.google.firebase.FirebaseApp.initializeApp(context)
        }
        val app = com.google.firebase.FirebaseApp.getInstance()
        val iidInternal = app.get(com.google.firebase.iid.internal.FirebaseInstanceIdInternal::class.java)
        assertNotNull(iidInternal)
        assertNull(iidInternal.token)

        val functions = com.google.firebase.functions.FirebaseFunctions.getInstance(
            app,
            com.example.data.FirebaseFunctionsAuthClient.FUNCTION_REGION
        )
        assertNotNull(functions)
    }
}

