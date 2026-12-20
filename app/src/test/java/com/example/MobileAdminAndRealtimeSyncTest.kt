package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AccessPermissionResolver
import com.example.data.AdminRegisterRequest
import com.example.data.BlackwormDatabase
import com.example.data.CloudSyncEngine
import com.example.data.DealerFormRecord
import com.example.ui.model.DashboardModule
import com.example.data.DesignationCatalog
import com.example.data.FormsRepository
import com.example.data.SyncStatusCatalog
import com.example.data.TargetSheetRepository
import com.example.data.UserFormRecord
import com.example.data.UserProfileStore
import com.example.data.UserProvisionRequest
import com.example.data.toDomain
import com.example.ui.viewmodel.AppUserViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class MobileAdminAndRealtimeSyncTest {

    private suspend fun <T> awaitCallback(
        timeoutMs: Long = 10_000L,
        block: (onDone: (Result<T>) -> Unit) -> Unit
    ): Result<T> {
        val deferred = CompletableDeferred<Result<T>>()
        block { deferred.complete(it) }
        return withTimeout(timeoutMs) {
            while (!deferred.isCompleted) {
                ShadowLooper.idleMainLooper()
                delay(15)
            }
            deferred.await()
        }
    }

    private fun createFormsRepo(db: BlackwormDatabase): FormsRepository = FormsRepository(
        userFormDao = db.userFormDao(),
        dealerFormDao = db.dealerFormDao(),
        travelingSheetDao = db.travelingSheetDao(),
        targetSheetDao = db.targetSheetDao(),
        appNotificationDao = db.appNotificationDao(),
        priceListDao = db.priceListDao(),
        outstandingDao = db.outstandingDao(),
        syncConflictDao = db.syncConflictDao()
    )

    @Test
    fun adminRegistration_100UsersCreation_retryDeduplication_andCrossDeviceLogin() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BlackwormDatabase.getInstance(context)
        val store = UserProfileStore(context)
        val repo = TargetSheetRepository(db.targetSheetDao(), store)
        val formsRepo = createFormsRepo(db)
        val net = FakeOnlineNetworkMonitor(context, initialOnline = true)
        val backend = InMemoryCloudAuthBackend()

        val adminVm = AppUserViewModel(
            appContext = context,
            repository = repo,
            formsRepository = formsRepo,
            database = db,
            profileStore = store,
            networkMonitor = net,
            cloudAuthClient = backend
        )

        runBlocking {
            withContext(Dispatchers.IO) { db.clearAllTables() }
            store.wipeAllRegistrationAndPrefs()

            // 1. Mobile Admin First-Time Registration
            val regRes = awaitCallback<String> { done ->
                adminVm.registerNewCompanyAndAdmin(
                    activityContext = context,
                    fullName = "Rajeshwar Patil",
                    mobileNumber = "9822112233",
                    emailId = "owner@blackworm.in",
                    dateOfBirth = "15/08/1982",
                    loginId = "owner_rajesh",
                    password = "OwnerPass#2026",
                    confirmPassword = "OwnerPass#2026",
                    companyName = "BLACKWORM AGRITECH PVT LTD",
                    linkGoogleCloud = true,
                    onResult = done
                )
            }
            assertTrue("Admin registration failed: $regRes", regRes.isSuccess)
            withTimeout(5_000L) {
                while (!adminVm.profileState.value.isAuthenticated) {
                    ShadowLooper.idleMainLooper()
                    delay(15)
                }
            }

            val companyId = adminVm.profileState.value.companyId
            assertTrue("Expected permanent BW-* Company ID, got: $companyId", companyId.startsWith("BW-"))
            assertNotEquals(UserProfileStore.DEFAULT_COMPANY_ID, companyId)
            assertTrue(adminVm.profileState.value.isAdmin)
            assertTrue(
                "Expected Admin custom token sign-in",
                backend.lastCustomTokenSignedIn?.contains(companyId) == true
            )

            // 2. Create 100 Employee Accounts directly from Admin mobile form
            val createdIds = mutableListOf<String>()
            val restrictedModules = AccessPermissionResolver.serializeModuleIds(
                setOf(
                    DashboardModule.TARGET_SHEET.id,
                    DashboardModule.DEALER_MANAGEMENT.id,
                    DashboardModule.TRAVELING.id
                )
            )
            val syncEngine = CloudSyncEngine(context, db)
            for (i in 1..100) {
                val mobile = "90000${(10000 + i).toString().takeLast(5)}"
                val login = "field_user_${i.toString().padStart(3, '0')}"
                val pass = "Pass@${i.toString().padStart(4, '0')}"
                val res = awaitCallback<String> { done ->
                    adminVm.saveUserForm(
                        UserFormRecord(
                            fullName = "Officer Number $i",
                            mobileNo = mobile,
                            designation = if (i % 5 == 0) "ASM" else "TSM",
                            loginId = login,
                            password = pass,
                            allowedModuleIds = restrictedModules
                        ),
                        onResult = done
                    )
                }
                assertTrue("Failed saving user #$i: $res", res.isSuccess)
                createdIds += res.getOrThrow()
            }

            assertEquals(100, createdIds.distinct().size)
            assertEquals(100, backend.getUserCount(companyId))

            val savedUsers = withContext(Dispatchers.IO) {
                db.userFormDao().getAllSnapshot().map { it.toDomain() }
            }
            assertEquals(100, savedUsers.size)
            assertEquals(100, savedUsers.map { it.empCode }.distinct().size)
            assertEquals(100, savedUsers.map { it.loginId }.distinct().size)
            savedUsers.forEach { u ->
                assertEquals(SyncStatusCatalog.SYNCED, u.syncStatus)
                val sanitizedJson = syncEngine.buildSanitizedUserPayloadJson(
                    record = u,
                    createdAtMillis = u.createdAtMillis,
                    updatedAtMillis = u.updatedAtMillis,
                    isCloudAdmin = true,
                    adminVaultHash = store.getOwnerVaultMetadata().ownerPasswordHash,
                    adminUid = "admin",
                    companyId = companyId
                )
                assertFalse(sanitizedJson.contains("\"password\""))
                assertFalse(sanitizedJson.contains("\"passwordHash\""))
                assertFalse(sanitizedJson.contains("Pass@"))
            }

            // 3. Failure injection + duplicate-safe retry for user #101
            backend.failNextCreateWithUnavailable = true
            val user101Draft = UserFormRecord(
                fullName = "Officer Number 101",
                mobileNo = "9899000101",
                designation = "Sales Officer",
                loginId = "field_user_101",
                password = "Pass@0101",
                allowedModuleIds = restrictedModules
            )
            val failedAttempt = awaitCallback<String> { done ->
                adminVm.saveUserForm(user101Draft, onResult = done)
            }
            assertTrue("Expected failure when backend unavailable", failedAttempt.isFailure)
            assertEquals(100, withContext(Dispatchers.IO) { db.userFormDao().getAllSnapshot().size })
            assertEquals(100, backend.getUserCount(companyId))

            val retryAttempt = awaitCallback<String> { done ->
                adminVm.saveUserForm(user101Draft, onResult = done)
            }
            assertTrue("Expected retry to succeed: $retryAttempt", retryAttempt.isSuccess)
            assertEquals(101, withContext(Dispatchers.IO) { db.userFormDao().getAllSnapshot().size })
            assertEquals(101, backend.getUserCount(companyId))

            // 4. Cross-device login on wiped Device 2 with ONLY Login ID & Password (NO Google Login)
            store.wipeAllRegistrationAndPrefs()
            withContext(Dispatchers.IO) { db.clearAllTables() }

            val device2Vm = AppUserViewModel(
                appContext = context,
                repository = TargetSheetRepository(db.targetSheetDao(), store),
                formsRepository = formsRepo,
                database = db,
                profileStore = store,
                networkMonitor = net,
                cloudAuthClient = backend
            )

            val badPass = awaitCallback<String> { done ->
                device2Vm.loginWithCredentialsUnified(context, "field_user_042", "WrongPass!", onResult = done)
            }
            assertTrue(badPass.isFailure)
            assertFalse(device2Vm.profileState.value.isAuthenticated)

            val empLogin = awaitCallback<String> { done ->
                device2Vm.loginWithCredentialsUnified(context, "field_user_042", "Pass@0042", onResult = done)
            }
            assertTrue("Cross-device employee login failed: $empLogin", empLogin.isSuccess)
            withTimeout(5_000L) {
                while (!device2Vm.profileState.value.isAuthenticated) {
                    ShadowLooper.idleMainLooper()
                    delay(15)
                }
            }
            val empProfile = device2Vm.profileState.value
            assertFalse(empProfile.isAdmin)
            assertEquals(companyId, empProfile.companyId)
            assertEquals("BLACKWORM AGRITECH PVT LTD", empProfile.companyProfile.displayCompanyName)
            assertEquals("Officer Number 42", empProfile.fullName)
            assertTrue(empProfile.canAccessModule(DashboardModule.TARGET_SHEET))
            assertTrue(empProfile.canAccessModule(DashboardModule.DEALER_MANAGEMENT))
            assertFalse("Employee must not have User Management access", empProfile.canAccessModule(DashboardModule.USER_FORM))
            assertFalse("Employee must not have ungranted Reports access", empProfile.canAccessModule(DashboardModule.REPORTS))

            // 5. Admin deactivates user #42 -> subsequent cross-device login MUST fail immediately
            val emp42Id = createdIds[41]
            store.wipeAllRegistrationAndPrefs()
            withContext(Dispatchers.IO) { db.clearAllTables() }
            val adminRelogin = awaitCallback<String> { done ->
                device2Vm.loginWithCredentialsUnified(context, "owner_rajesh", "OwnerPass#2026", onResult = done)
            }
            assertTrue("Admin cross-device login failed: $adminRelogin", adminRelogin.isSuccess)
            withTimeout(5_000L) {
                while (!device2Vm.profileState.value.isAdmin) {
                    ShadowLooper.idleMainLooper()
                    delay(15)
                }
            }

            val deactivateRes = awaitCallback<Unit> { done ->
                device2Vm.setUserActiveStatus(emp42Id, active = false, onResult = done)
            }
            assertTrue("Deactivate failed: $deactivateRes", deactivateRes.isSuccess)

            device2Vm.logout()
            withTimeout(5_000L) {
                while (device2Vm.profileState.value.isAuthenticated) {
                    ShadowLooper.idleMainLooper()
                    delay(15)
                }
            }

            val blockedLogin = awaitCallback<String> { done ->
                device2Vm.loginWithCredentialsUnified(context, "field_user_042", "Pass@0042", onResult = done)
            }
            assertTrue("Deactivated employee login must be rejected", blockedLogin.isFailure)
            assertTrue(
                blockedLogin.exceptionOrNull()?.message.orEmpty().contains("deactivated", ignoreCase = true)
            )

            // 6. Multi-company isolation + offline mutation queuing
            val adminRes2 = awaitCallback<String> { done ->
                device2Vm.loginWithCredentialsUnified(context, "owner_rajesh", "OwnerPass#2026", onResult = done)
            }
            assertTrue(adminRes2.isSuccess)
            withTimeout(5_000L) {
                while (!device2Vm.profileState.value.isAdmin) {
                    ShadowLooper.idleMainLooper()
                    delay(15)
                }
            }

            val company2Attempt = backend.registerCompanyAdmin(
                AdminRegisterRequest(
                    fullName = "Other Company Owner",
                    mobileNumber = "9765432100",
                    emailId = "other@agri.in",
                    dateOfBirth = "01/01/1980",
                    loginId = "owner_company_b",
                    password = "CompanyB#2026",
                    companyName = "OTHER AGRI CORP"
                )
            )
            assertTrue(company2Attempt.isSuccess)
            val companyBId = company2Attempt.getOrThrow().companyId
            assertNotEquals(companyId, companyBId)

            val dupLoginCheck = backend.createCompanyUser(
                UserProvisionRequest(
                    companyId = companyBId,
                    userId = "b_user_1",
                    fullName = "Duplicate Login User",
                    mobileNumber = "9123456789",
                    designation = "Field Officer",
                    loginId = "field_user_001",
                    password = "Pass@9999"
                )
            )
            assertTrue("Duplicate login ID across companies must fail", dupLoginCheck.isFailure)

            net.setOnline(false)
            val dealerOfflineRes = awaitCallback<DealerFormRecord> { done ->
                device2Vm.saveDealerForm(
                    DealerFormRecord(
                        firmName = "Sahyadri Agro Agency",
                        proprietorName = "Suresh Kale",
                        contact = "9822334455",
                        district = "Pune",
                        taluka = "Baramati",
                        village = "Malegaon"
                    ),
                    onResult = done
                )
            }
            assertTrue("Expected offline dealer save to succeed locally", dealerOfflineRes.isSuccess)
            assertEquals(SyncStatusCatalog.PENDING_SYNC, dealerOfflineRes.getOrThrow().syncStatus)

            store.wipeAllRegistrationAndPrefs()
            withContext(Dispatchers.IO) { db.clearAllTables() }
        }
    }
}
