package com.example

import com.example.data.CloudBackendUnavailableException
import com.example.data.DesignationCatalog
import com.example.data.FirebaseFunctionsAuthClient
import com.example.data.FormDropdownCatalogs
import com.example.data.FormsRepository
import com.example.data.UserProfileStore
import com.example.util.PasswordSecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossDeviceVaultAndAuthTest {

    @Test
    fun localSealAndUnseal_roundtripsAndVerifies() {
        val raw = "bw8472"
        val sealed = PasswordSecurity.sealAdminViewPassword(raw)
        assertTrue(PasswordSecurity.isSealedPassword(sealed))
        assertEquals(raw, PasswordSecurity.unsealAdminViewPassword(sealed))
        assertTrue(PasswordSecurity.verifyPassword(raw, sealed))
        assertFalse(PasswordSecurity.verifyPassword("wrong", sealed))
    }

    @Test
    fun adminCloudVault_roundtripsAcrossMultipleAdminDevicesViaCompanyId() {
        val ownerHash = PasswordSecurity.hashPassword("123456")
        val companyId = "BW-778899"
        val empPass = "Field@2026"

        val sealedForCloud = PasswordSecurity.sealForAdminCloudSync(
            rawPassword = empPass,
            ownerPasswordHash = ownerHash,
            ownerUid = companyId
        )

        assertTrue(sealedForCloud.startsWith("avault$"))
        assertNotEquals(empPass, sealedForCloud)

        // Second Admin phone (different Firebase Auth UID, same Company ID + ownerPasswordHash) unseals plaintext
        val unsealedOnSecondAdminPhone = PasswordSecurity.unsealFromAdminCloudSync(
            cipherText = sealedForCloud,
            ownerPasswordHash = ownerHash,
            ownerUid = companyId
        )
        assertEquals(empPass, unsealedOnSecondAdminPhone)
    }

    @Test
    fun adminCloudVault_rejectsMismatchedOwnerHashOrUid() {
        val ownerHash = PasswordSecurity.hashPassword("123456")
        val wrongHash = PasswordSecurity.hashPassword("654321")
        val ownerUid = "admin-uid-vionex-001"
        val wrongUid = "employee-uid-999"

        val sealed = PasswordSecurity.sealForAdminCloudSync("Pass#99", ownerHash, ownerUid)
        assertTrue(sealed.isNotBlank())

        assertEquals("", PasswordSecurity.unsealFromAdminCloudSync(sealed, wrongHash, ownerUid))
        assertEquals("", PasswordSecurity.unsealFromAdminCloudSync(sealed, ownerHash, wrongUid))
        assertEquals("", PasswordSecurity.unsealFromAdminCloudSync(sealed, "", ownerUid))
        assertEquals("", PasswordSecurity.unsealFromAdminCloudSync("invalid$123", ownerHash, ownerUid))
    }

    @Test
    fun hashOnlyAndSimplePasswordGeneration_behaveAsExpected() {
        val hash = PasswordSecurity.hashPassword("Secret99")
        assertTrue(PasswordSecurity.verifyPassword("Secret99", hash))
        assertFalse(PasswordSecurity.verifyPassword("Secret98", hash))
        // Hash-only entries never leak plaintext via unseal
        assertEquals("", PasswordSecurity.unsealAdminViewPassword(hash))
        assertEquals("", PasswordSecurity.sealForAdminCloudSync(hash, hash, "uid-1"))

        val generated = PasswordSecurity.generateSimplePassword()
        assertEquals(6, generated.length)
        assertTrue(generated.startsWith("bw"))
    }

    @Test
    fun deriveCloudAccessSecret_normalizesCaseAndWhitespaceForMultiDeviceLink() {
        val s1 = PasswordSecurity.deriveCloudAccessSecret("bw-123456", " EMP_01 ", "bw8472 ")
        val s2 = PasswordSecurity.deriveCloudAccessSecret(" BW-123456 ", "emp_01", "bw8472")
        val wrongPass = PasswordSecurity.deriveCloudAccessSecret("BW-123456", "emp_01", "bw0000")
        assertEquals(64, s1.length)
        assertEquals(s1, s2)
        assertNotEquals(s1, wrongPass)
        assertEquals("", PasswordSecurity.deriveCloudAccessSecret("", "emp_01", "bw8472"))
    }

    @Test
    fun firebaseFunctionsErrorCodeMapping_routesUnavailableToFirestoreFallback() {
        assertTrue(
            FirebaseFunctionsAuthClient.mapFunctionErrorCodeName(
                "NOT_FOUND",
                "NOT_FOUND"
            ) is CloudBackendUnavailableException
        )
        assertTrue(
            FirebaseFunctionsAuthClient.mapFunctionErrorCodeName(
                "UNIMPLEMENTED",
                "UNIMPLEMENTED"
            ) is CloudBackendUnavailableException
        )
        assertTrue(
            FirebaseFunctionsAuthClient.mapFunctionErrorCodeName(
                "UNAVAILABLE",
                "UNAVAILABLE"
            ) is CloudBackendUnavailableException
        )
        assertTrue(
            FirebaseFunctionsAuthClient.mapFunctionErrorCodeName(
                "DEADLINE_EXCEEDED",
                "TIMEOUT"
            ) is CloudBackendUnavailableException
        )
        assertTrue(
            FirebaseFunctionsAuthClient.mapFunctionErrorCodeName(
                "INVALID_ARGUMENT",
                "Duplicate Login ID"
            ) is IllegalArgumentException
        )
        assertTrue(
            FirebaseFunctionsAuthClient.mapFunctionErrorCodeName(
                "PERMISSION_DENIED",
                "Denied"
            ) is SecurityException
        )
    }

    @Test
    fun ownerDesignationCatalog_identifiesOwnerRoles() {
        assertTrue(DesignationCatalog.isOwnerDesignation("Owner"))
        assertTrue(DesignationCatalog.isOwnerDesignation(" owner "))
        assertTrue(DesignationCatalog.isOwnerDesignation("Owner (MD)"))
        assertFalse(DesignationCatalog.isOwnerDesignation("Field Officer"))
    }

    @Test
    fun stateCatalog_stripsMarathiSuffixOnSelectionAndExport() {
        assertEquals("Maharashtra", FormDropdownCatalogs.toEnglishState("Maharashtra (महाराष्ट्र)"))
        assertEquals("Andhra Pradesh", FormDropdownCatalogs.toEnglishState("Andhra Pradesh (आंध्र प्रदेश)"))
        assertEquals("Maharashtra", FormDropdownCatalogs.normalizeState("Maharashtra"))
        assertEquals("Other", FormDropdownCatalogs.toEnglishState("Other"))
    }

    @Test
    fun companyIdDerivation_isDeterministicAndFormatted() {
        assertEquals(UserProfileStore.DEFAULT_COMPANY_ID, UserProfileStore.deriveCompanyIdFromUid(""))
        val c1 = UserProfileStore.deriveCompanyIdFromUid("uid-admin-123")
        val c2 = UserProfileStore.deriveCompanyIdFromUid("uid-admin-123")
        val c3 = UserProfileStore.deriveCompanyIdFromUid("uid-other-999")
        assertEquals(c1, c2)
        assertNotEquals(c1, c3)
        assertTrue(c1.matches(Regex("^BW-[0-9A-F]{6}$")))
    }

    @Test
    fun deterministicSheetIds_areFirestoreSafeAndStable() {
        val tsId = FormsRepository.defaultTargetSheetId("user/123@abc", "2026-27")
        val trId = FormsRepository.defaultTravelingSheetId("user/123@abc", 2026, 4)
        assertTrue(tsId.matches(Regex("^[a-zA-Z0-9_-]+$")))
        assertTrue(trId.matches(Regex("^[a-zA-Z0-9_-]+$")))
        assertEquals(tsId, FormsRepository.defaultTargetSheetId("user/123@abc", "2026-27"))
        assertEquals(trId, FormsRepository.defaultTravelingSheetId("user/123@abc", 2026, 4))
    }
}
