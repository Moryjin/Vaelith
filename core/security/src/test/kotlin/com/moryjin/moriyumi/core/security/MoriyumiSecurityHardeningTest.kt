package com.moryjin.moriyumi.core.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoriyumiSecurityHardeningTest {

    @Test
    fun pinHashingUses600kAndPreservesLegacy120kVerification() {
        val salt = MoriyumiSecurityEngine.generateSaltHex(16)
        val newHash = MoriyumiSecurityEngine.hashPin("123456", salt)
        assertTrue(newHash.startsWith("v3:600000:"))
        assertFalse(MoriyumiSecurityEngine.needsPinHashUpgrade(newHash))
        assertTrue(MoriyumiSecurityEngine.verifyPin("123456", salt, newHash))
        assertFalse(MoriyumiSecurityEngine.verifyPin("654321", salt, newHash))

        // Existing legacy 4-digit PIN (120k bare hex) still verifies without locking out user
        val legacyHash = MoriyumiSecurityEngine.hashPinLegacy("4321", salt)
        assertTrue(MoriyumiSecurityEngine.needsPinHashUpgrade(legacyHash))
        assertTrue(MoriyumiSecurityEngine.verifyPin("4321", salt, legacyHash))
        assertTrue(MoriyumiSecurityEngine.isLegacyShortPin("4321"))
        assertFalse(MoriyumiSecurityEngine.validateNewPin("4321"))
        assertTrue(MoriyumiSecurityEngine.validateNewPin("432109"))
    }

    @Test
    fun exponentialBackoffTriggersAtFiveFailures() {
        assertEquals(0L, MoriyumiSecurityEngine.computeLockoutDurationMs(0))
        assertEquals(0L, MoriyumiSecurityEngine.computeLockoutDurationMs(4))
        assertEquals(30_000L, MoriyumiSecurityEngine.computeLockoutDurationMs(5))
        assertEquals(60_000L, MoriyumiSecurityEngine.computeLockoutDurationMs(6))
        assertEquals(120_000L, MoriyumiSecurityEngine.computeLockoutDurationMs(7))
        assertEquals(300_000L, MoriyumiSecurityEngine.computeLockoutDurationMs(8))
        assertEquals(900_000L, MoriyumiSecurityEngine.computeLockoutDurationMs(9))
    }

    @Test
    fun myv3BackupEncryptsWithAadAndRejectsTamperingAndReadsLegacyMyv2() {
        val plain = """{"version":7,"notes":[{"id":"1","title":"سرّي"}]}"""
        val myv3 = MoriyumiSecurityEngine.encryptAesGcmHex(plain, "strong-passphrase-2026")
        assertTrue(myv3.startsWith("MYV3:600000:"))
        assertEquals(plain, MoriyumiSecurityEngine.decryptAesGcmHex(myv3, "strong-passphrase-2026").getOrThrow())

        // Wrong passphrase must fail
        assertTrue(MoriyumiSecurityEngine.decryptAesGcmHex(myv3, "wrong-pass").isFailure)

        // Tampering with iteration count in MYV3 header must fail AAD check
        val tamperedHeader = myv3.replaceFirst("MYV3:600000:", "MYV3:600001:")
        assertTrue(MoriyumiSecurityEngine.decryptAesGcmHex(tamperedHeader, "strong-passphrase-2026").isFailure)

        // Invalid IV length or truncated ciphertext must fail
        val parts = myv3.split(":")
        val shortIv = "${parts[0]}:${parts[1]}:${parts[2]}:aabb:${parts[4]}"
        val shortCt = "${parts[0]}:${parts[1]}:${parts[2]}:${parts[3]}:aabb"
        assertTrue(MoriyumiSecurityEngine.decryptAesGcmHex(shortIv, "strong-passphrase-2026").isFailure)
        assertTrue(MoriyumiSecurityEngine.decryptAesGcmHex(shortCt, "strong-passphrase-2026").isFailure)
    }

    @Test
    fun compositeKeystoreRootPlusPinFactorEnforcesBothFactorsAndNoteIdAad() {
        val rootSecret = MoriyumiSecurityEngine.generateRandomKeyBytes(32)
        val wrongRoot = MoriyumiSecurityEngine.generateRandomKeyBytes(32)
        val salt = MoriyumiSecurityEngine.generateSaltHex(16)
        val pinFactor = MoriyumiSecurityEngine.derivePinFactorBytes("987654", salt, iterations = 100_000)
        val wrongPinFactor = MoriyumiSecurityEngine.derivePinFactorBytes("000000", salt, iterations = 100_000)

        val kek = MoriyumiSecurityEngine.deriveCompositeSecretKey(rootSecret, pinFactor)
        val dek = MoriyumiSecurityEngine.generateRandomKeyBytes(32)
        val wrappedDek = MoriyumiSecurityEngine.wrapKey(kek, dek, "VAELITH-DEK-V1")

        // Valid composite KEK unwraps DEK cleanly
        assertArrayEquals(dek, MoriyumiSecurityEngine.unwrapKey(kek, wrappedDek, "VAELITH-DEK-V1").getOrThrow())

        // Wrong PIN fails even with valid Keystore root
        val wrongPinKek = MoriyumiSecurityEngine.deriveCompositeSecretKey(rootSecret, wrongPinFactor)
        assertTrue(MoriyumiSecurityEngine.unwrapKey(wrongPinKek, wrappedDek, "VAELITH-DEK-V1").isFailure)

        // Wrong Keystore root fails even with valid PIN!
        val wrongRootKek = MoriyumiSecurityEngine.deriveCompositeSecretKey(wrongRoot, pinFactor)
        assertTrue(MoriyumiSecurityEngine.unwrapKey(wrongRootKek, wrappedDek, "VAELITH-DEK-V1").isFailure)

        // Secret payload binds noteId as AAD (cannot swap ciphertext to another noteId)
        val payload = """{"title":"سري","content":"محتوى سري للغاية"}"""
        val enc = MoriyumiSecurityEngine.encryptSecretPayload(dek, "note-A", payload)
        assertFalse(enc.contains("محتوى سري"))
        assertEquals(payload, MoriyumiSecurityEngine.decryptSecretPayload(dek, "note-A", enc).getOrThrow())
        assertTrue(MoriyumiSecurityEngine.decryptSecretPayload(dek, "note-B", enc).isFailure)

        // Optional recovery key round-trip
        val recKey = MoriyumiSecurityEngine.generateRecoveryKey()
        val recKek = MoriyumiSecurityEngine.deriveRecoveryKek(recKey, salt)
        val recWrapped = MoriyumiSecurityEngine.wrapKey(recKek, dek, "VAELITH-RECOVERY-DEK-V1")
        assertArrayEquals(dek, MoriyumiSecurityEngine.unwrapKey(recKek, recWrapped, "VAELITH-RECOVERY-DEK-V1").getOrThrow())
    }

    @Test
    fun `api24 pbkdf2 hmac-sha256 fallback matches JCA PBKDF2WithHmacSHA256 byte-for-byte`() {
        val salt = byteArrayOf(0x01, 0x23, 0x45, 0x67, 0x78, 0x56, 0x34, 0x12, 0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77, 0x00)
        val secret = "VÆLITH-Pin-2026-عربي!"
        val iters = 2_000
        val jcaSpec = javax.crypto.spec.PBEKeySpec(secret.toCharArray(), salt, iters, 256)
        val expected = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(jcaSpec).encoded
        val fallback = MoriyumiSecurityEngine.derivePbkdf2HmacSha256Fallback(secret, salt, iters, 32)
        assertArrayEquals("Pure-Kotlin RFC 2898 fallback must match JCA PBKDF2WithHmacSHA256 identically", expected, fallback)
    }
}
