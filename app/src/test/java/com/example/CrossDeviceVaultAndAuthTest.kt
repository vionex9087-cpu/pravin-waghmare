package com.example

import com.example.data.DesignationCatalog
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
    fun adminCloudVault_roundtripsAcrossAdminSessionsWithMatchingHashAndUid() {
        val ownerHash = PasswordSecurity.hashPassword("123456")
        val ownerUid = "admin-uid-vionex-001"
        val empPass = "Field@2026"

        val sealedForCloud = PasswordSecurity.sealForAdminCloudSync(
            rawPassword = empPass,
            ownerPasswordHash = ownerHash,
            ownerUid = ownerUid
        )

        assertTrue(sealedForCloud.startsWith("avault$"))
        assertNotEquals(empPass, sealedForCloud)

        // Second Admin phone with the same ownerPasswordHash + Admin UID can unseal & view plaintext
        val unsealedOnSecondAdminPhone = PasswordSecurity.unsealFromAdminCloudSync(
            cipherText = sealedForCloud,
            ownerPasswordHash = ownerHash,
            ownerUid = ownerUid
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
    fun ownerDesignationCatalog_identifiesOwnerRoles() {
        assertTrue(DesignationCatalog.isOwnerDesignation("Owner"))
        assertTrue(DesignationCatalog.isOwnerDesignation(" owner "))
        assertFalse(DesignationCatalog.isOwnerDesignation("Field Officer"))
    }
}
